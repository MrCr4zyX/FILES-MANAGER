package com.example.data

import android.content.Context
import android.os.Build
import android.os.Environment
import android.system.Os
import com.example.nextgen.SafeFileEngine
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/**
 * Optional fast trash for regular files. Only the app's own external files directories
 * are eligible. A reserved UUID slot avoids name collisions. No public trash folder.
 * The private legacy trash and its journal remain the recovery authority.
 */
internal class VolumeTrashEngine(private val context: Context) {
    companion object {
        private const val PREFS = "volume_trash50"
        private const val KEY = "enabled"
        private const val TRASH_NAME = ".tepsach_trash"

        fun enabled(context: Context): Boolean =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)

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

    fun reservedRoots(): List<File> = externalDirs().map { File(it, TRASH_NAME) }

    fun mountedRoots(): List<File> = externalDirs().mapNotNull { parent ->
        runCatching {
            if (Environment.getExternalStorageState(parent) != Environment.MEDIA_MOUNTED) return@runCatching null
            val root = File(parent, TRASH_NAME)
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
    fun tryMove(source: File, journal: TrashJournal, roots: List<File>): File? {
        if (Build.VERSION.SDK_INT < 30 || !enabled(context) || !source.isFile) return null
        SafeFileEngine.requirePlain(source)
        val sourceDev = runCatching { Os.stat(source.absolutePath).st_dev }.getOrNull() ?: return null
        val parents = roots.mapNotNull { it.parentFile }
        // The vault/personal and other app-private files stay in the legacy private trash.
        if (parents.any { source.canonicalFile == it || SafeFileEngine.isInside(source, it) } ||
            SafeFileEngine.isInside(source, context.filesDir)) return null
        val parent = parents.firstOrNull {
            runCatching {
                Environment.getExternalStorageState(it) == Environment.MEDIA_MOUNTED &&
                    Os.stat(it.absolutePath).st_dev == sourceDev
            }.getOrDefault(false)
        } ?: return null
        val root = File(parent, TRASH_NAME)
        SafeFileEngine.requirePlain(root)
        if ((!root.isDirectory && !root.mkdir()) || !root.canWrite()) return null
        val slot = File(root, UUID.randomUUID().toString())
        if (!slot.mkdir()) return null
        val target = File(slot, source.name)
        try {
            journal.prepare(source, target)
        } catch (e: Exception) {
            slot.delete()
            throw e
        }
        try {
            if (atomicMoveNew(source, target)) {
                // Identity check may fail on unusual filesystem implementations. Never
                // destroy the destination or journal in that case.
                // A successful atomic move into the reserved slot is the publication event.
                // Some virtualized filesystems expose a different inode at the new path.
                journal.updateIdentity(target, target)
                check(journal.lookup(target) != null) { "Đã lưu tệp, nhưng chưa xác minh được danh tính trong Thùng rác." }
                return target
            }
            if (source.exists() && !target.exists() && slot.isDirectory &&
                Environment.getExternalStorageState(parent) == Environment.MEDIA_MOUNTED) {
                journal.remove(target)
                slot.delete()
                return null
            }
            error("Không thể xác nhận trạng thái vùng lưu trữ. Giữ nguyên nhật ký.")
        } catch (e: Exception) {
            // On ambiguous failure always preserve the journal and anything at the target.
            throw e
        }
    }

    /** Remove only the now-empty UUID slot after successful restore or purge. */
    fun cleanupSlot(payload: File, roots: List<File>) {
        if (isExternalPayload(payload, roots)) payload.parentFile?.delete()
    }
}
