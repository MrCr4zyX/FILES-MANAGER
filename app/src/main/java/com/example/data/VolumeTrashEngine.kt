package com.example.data

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.system.ErrnoException
import android.system.OsConstants
import com.example.util.MediaDeleteDiagnostics.Stage
import android.system.Os
import com.example.nextgen.SafeFileEngine
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/**
 * Automatic, user-disableable fast trash for regular files. Only the app's own external files directories
 * are eligible. A reserved UUID slot avoids name collisions. No public trash folder.
 * The private legacy trash and its journal remain the recovery authority.
 */
internal class VolumeTrashEngine(private val context: Context) {
    companion object {
        private const val PREFS = "volume_trash50"
        // New key: the switch was removed, so an old "off" value must not keep fast trash disabled.
        private const val KEY = "enabled_v2"
        private const val TRASH_NAME = ".tepsach_trash"

        fun enabled(context: Context): Boolean =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, true)

        fun setEnabled(context: Context, enabled: Boolean) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, enabled).apply()
        }

        /** A slot is an immediate child of the reserved root, not a prefix match. */
        internal fun isPayload(path: File, root: File): Boolean = runCatching {
            SafeFileEngine.requirePlain(path)
            val slot = path.parentFile ?: return@runCatching false
            slot.parentFile?.canonicalFile == root.canonicalFile &&
                UUID.fromString(slot.name).toString() == slot.name
        }.getOrDefault(false)

        /** Do not infer atomicity from a rename result or a copy fallback. */
        internal fun atomicMoveNew(source: File, target: File): Boolean {
            if (Build.VERSION.SDK_INT < 26) return false
            SafeFileEngine.requirePlain(source)
            SafeFileEngine.requirePlain(target)
            check(!target.exists()) { "Đích đã tồn tại." }
            return try {
                Files.move(source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
                check(!source.exists() && target.exists()) { "Chưa xác nhận được di chuyển nguyên tử." }
                true
            } catch (e: java.io.IOException) {
                if (!source.exists() || target.exists()) throw e
                false
            } catch (e: UnsupportedOperationException) {
                if (!source.exists() || target.exists()) throw e
                false
            }
        }
    }

    private fun externalDirs(): List<File> =
        context.getExternalFilesDirs(null).filterNotNull().map { it.canonicalFile }.distinct()

    /**
     * Fast trash sits at the top of each shared volume. Android/data is often a separate mount on
     * Android 11+, so a rename from DCIM or Download into it fails and forces a full copy.
     */
    private fun sharedRoots(): List<File> = externalDirs().map { dir ->
        val volume = dir.path.substringBefore("/Android/data/", "")
        File(if (volume.isEmpty()) dir else File(volume), TRASH_NAME)
    }.distinct()

    // Items trashed by earlier versions stay under the app directory and remain restorable.
    private fun legacyRoots(): List<File> = externalDirs().map { File(it, TRASH_NAME) }

    fun reservedRoots(): List<File> = (sharedRoots() + legacyRoots()).distinct()

    /** Same-volume rename back out of fast trash. Never replaces an existing target. */
    fun tryRestoreMove(source: File, target: File): Boolean =
        !target.exists() && atomicMoveNew(source, target)

    fun mountedRoots(): List<File> = reservedRoots().mapNotNull { root ->
        runCatching {
            val parent = root.parentFile ?: return@runCatching null
            if (Environment.getExternalStorageState(parent) != Environment.MEDIA_MOUNTED) return@runCatching null
            SafeFileEngine.requirePlain(root)
            root.takeIf { it.isDirectory && it.canRead() }
        }.getOrNull()
    }

    fun isMountedPayload(file: File, roots: List<File>): Boolean = roots.any { root ->
        runCatching {
            isPayload(file, root) && file.parentFile?.isDirectory == true &&
                Environment.getExternalStorageState(root.parentFile!!) == Environment.MEDIA_MOUNTED
        }.getOrDefault(false)
    }

    fun isExternalPayload(file: File, roots: List<File>): Boolean = roots.any { isPayload(file, it) }

    fun isReservedContainerOrAncestor(file: File, roots: List<File>): Boolean = roots.any { root ->
        file.canonicalFile == root.canonicalFile || SafeFileEngine.isInside(root, file) ||
            (SafeFileEngine.isInside(file, root) && !isPayload(file, root))
    }

    /**
     * Return null only when the source was not moved and the attempt can safely fall back.
     * Once the journal is prepared, retain it if storage disappears or state is ambiguous.
     */
    fun tryMove(source: File, journal: TrashJournal, roots: List<File>,
                onStage: (Stage) -> Unit = {}): File? {
        if (Build.VERSION.SDK_INT < 30 || !enabled(context) || !(source.isFile || source.isDirectory)) {
            onStage(if (!enabled(context)) Stage.FAST_MOVE_DISABLED else Stage.FAST_MOVE_INELIGIBLE)
            return null
        }
        SafeFileEngine.requirePlain(source)
        val sourceDev = runCatching { Os.stat(source.absolutePath).st_dev }.getOrNull()
        val storage = context.getSystemService(StorageManager::class.java)
        val sourceVolume = runCatching { storage?.getStorageVolume(source) }.getOrNull()
        val parents = sharedRoots().mapNotNull { it.parentFile }
        // Do not move arbitrary internal/private filesystem paths into shared app storage.
        if (sourceVolume == null &&
            !SafeFileEngine.isInside(source, Environment.getExternalStorageDirectory()) &&
            !source.canonicalPath.startsWith("/storage/")) {
            onStage(Stage.FAST_MOVE_INELIGIBLE)
            return null
        }
        // The vault/personal and other app-private files stay in the legacy private trash.
        val appDirs = externalDirs()
        if (parents.any { source.canonicalFile == it } ||
            appDirs.any { source.canonicalFile == it || SafeFileEngine.isInside(source, it) ||
                SafeFileEngine.isInside(it, source) } ||
            SafeFileEngine.isInside(source, context.filesDir) ||
            SafeFileEngine.isInside(source, context.cacheDir)) {
            onStage(Stage.FAST_MOVE_INELIGIBLE)
            return null
        }
        val parent = parents.firstOrNull {
            runCatching {
                if (Environment.getExternalStorageState(it) != Environment.MEDIA_MOUNTED) false
                else {
                    val candidateVolume = storage?.getStorageVolume(it)
                    // Prefer Android's logical volume identity when available. FUSE can expose
                    // different device IDs on one physical volume. ATOMIC_MOVE never copies
                    // across incompatible mounts; on failure the verified fallback is used.
                    val sameVolume = sourceVolume != null && candidateVolume != null &&
                        ((sourceVolume.isPrimary && candidateVolume.isPrimary) ||
                            (sourceVolume.uuid != null && sourceVolume.uuid == candidateVolume.uuid))
                    sameVolume || ((sourceVolume == null || candidateVolume == null) &&
                        sourceDev != null && Os.stat(it.absolutePath).st_dev == sourceDev)
                }
            }.getOrDefault(false)
        } ?: run { onStage(Stage.FAST_MOVE_NO_VOLUME); return null }
        val root = File(parent, TRASH_NAME)
        val available = runCatching {
            SafeFileEngine.requirePlain(root)
            (root.isDirectory || root.mkdir()) && root.canWrite()
        }.getOrDefault(false)
        if (!available) { onStage(Stage.FAST_MOVE_NO_VOLUME); return null }
        runCatching { File(root, ".nomedia").createNewFile() } // keep trashed media out of galleries
        val slot = File(root, UUID.randomUUID().toString())
        if (!slot.mkdir()) { onStage(Stage.FAST_MOVE_NO_VOLUME); return null }
        val target = File(slot, source.name)
        try {
            journal.prepare(source, target)
        } catch (e: Exception) {
            slot.delete()
            throw e
        }
        try {
            onStage(Stage.FAST_MOVE_BEGIN)
            if (atomicMoveNew(source, target)) {
                // Identity check may fail on unusual filesystem implementations. Never
                // destroy the destination or journal in that case.
                // A successful atomic move into the reserved slot is the publication event.
                // Some virtualized filesystems expose a different inode at the new path.
                journal.updateIdentity(target, target)
                check(journal.lookup(target) != null) { "Đã lưu tệp, nhưng chưa xác minh được danh tính trong Thùng rác." }
                onStage(Stage.FAST_MOVE_OK)
                return target
            }
            if (source.exists() && !target.exists() && slot.isDirectory &&
                Environment.getExternalStorageState(parent) == Environment.MEDIA_MOUNTED) {
                journal.remove(target)
                slot.delete()
                onStage(Stage.FAST_MOVE_FALLBACK)
                return null
            }
            error("Không thể xác nhận trạng thái vùng lưu trữ. Giữ nguyên nhật ký.")
        } catch (e: Exception) {
            // On ambiguous failure always preserve the journal and anything at the target.
            throw e
        }
    }

    /**
     * Optional reverse fast path. Unlike rename/ATOMIC_MOVE to a public name, link
     * cannot replace an existing file. Leave both names until the caller confirms
     * the journal and removes the trash name. Unsupported Android filesystems fall
     * back to verified copy. Do not retry after an ambiguous outcome.
     */
    fun tryRestoreLink(source: File, target: File): Boolean {
        if (!enabled(context) || !source.isFile || target.exists()) return false
        SafeFileEngine.requirePlain(source)
        SafeFileEngine.requirePlain(target)
        val before = runCatching { Os.stat(source.absolutePath) }.getOrNull() ?: return false
        val parent = target.parentFile ?: return false
        val destDev = runCatching { Os.stat(parent.absolutePath).st_dev }.getOrNull() ?: return false
        if (before.st_ino == 0L || before.st_dev != destDev) return false
        try {
            Os.link(source.absolutePath, target.absolutePath)
        } catch (e: ErrnoException) {
            if (!source.exists() || target.exists() || e.errno == OsConstants.EEXIST) throw e
            return false
        } catch (e: UnsupportedOperationException) {
            if (!source.exists() || target.exists()) throw e
            return false
        }
        verifyRestoreLink(source, target)
        return true
    }

    fun verifyRestoreLink(source: File, target: File) {
        SafeFileEngine.requirePlain(source); SafeFileEngine.requirePlain(target)
        val left = Os.stat(source.absolutePath)
        val right = Os.stat(target.absolutePath)
        check(source.isFile && target.isFile && left.st_ino != 0L &&
            left.st_dev == right.st_dev && left.st_ino == right.st_ino) {
            "Không xác minh được liên kết khôi phục; giữ lại Thùng rác."
        }
    }

    /** Remove only the now-empty UUID slot after successful restore or purge. */
    fun cleanupSlot(payload: File, roots: List<File>) {
        if (isExternalPayload(payload, roots)) payload.parentFile?.delete()
    }
}
