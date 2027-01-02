package com.example.nextgen

import android.util.AtomicFile
import android.system.Os
import java.security.MessageDigest
import java.io.File
import java.io.FileOutputStream
import java.util.Properties
import java.util.UUID
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Fail closed for aliases and incomplete copies. The original is never removed before publication. */
internal object SafeFileEngine {
    fun isInside(child: File, parent: File): Boolean {
        val root = parent.canonicalPath
        return child.canonicalPath.startsWith(root.trimEnd(File.separatorChar) + File.separator)
    }

    fun requirePlain(file: File) {
        // Also reject symlinks in the ancestor path: never traverse an alias during a recursive mutation.
        val absolute = file.absolutePath
        // Android's own well-known storage aliases are legitimate; deeper links are not.
        val alias = listOf("/data/user/0", "/data/data", "/sdcard", "/storage/self/primary")
            .firstOrNull { absolute == it || absolute.startsWith("$it/") }
        val expected = if (alias == null) file.absoluteFile else
            File(File(alias).canonicalFile, absolute.removePrefix(alias).trimStart('/'))
        require(file.canonicalFile == expected) { "Đường dẫn liên kết không được hỗ trợ cho thao tác an toàn." }
    }

    fun validateTree(file: File) {
        requirePlain(file)
        if (file.isDirectory) {
            val children = file.listFiles() ?: error("Không thể đọc thư mục ${file.name}.")
            children.forEach(::validateTree)
        }
    }

    suspend fun copyVerified(source: File, target: File) =
        VerificationSession().copyVerified(source, target)

    suspend fun verifySameTree(source: File, copy: File) =
        VerificationSession().verifySameTree(source, copy)

    /**
     * Scoped to one sequential operation; never share between concurrent mutations.
     * Lazy buffers avoid allocating for rename-only batches and are reused for every file.
     * No change to SHA-256, fsync, cancellation, tree and byte-for-byte re-verification.
     */
    internal class VerificationSession {
        private val copyBuffer by lazy(LazyThreadSafetyMode.NONE) { ByteArray(1024 * 1024) }
        private val compareLeft by lazy(LazyThreadSafetyMode.NONE) { ByteArray(1024 * 1024) }
        private val compareRight by lazy(LazyThreadSafetyMode.NONE) { ByteArray(1024 * 1024) }

        suspend fun copyVerified(source: File, target: File) {
            currentCoroutineContext().ensureActive()
            requirePlain(source)
            require(!target.exists())
            if (source.isDirectory) {
                val stamp = source.lastModified()
                val children = source.listFiles() ?: error("Không thể đọc thư mục ${source.name}.")
                check(target.mkdir())
                for (child in children) copyVerified(child, File(target, child.name))
                check(source.lastModified() == stamp &&
                    source.list()?.toSet() == children.map { it.name }.toSet()) { "Thư mục nguồn đã thay đổi." }
                target.setLastModified(stamp)
            } else {
                require(source.isFile)
                val size = source.length()
                val stamp = source.lastModified()
                val digest = java.security.MessageDigest.getInstance("SHA-256")
                val buffer = copyBuffer
                // Reserve the path before writing; do not truncate an existing file.
                check(target.createNewFile())
                source.inputStream().use { input ->
                    FileOutputStream(target).use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            digest.update(buffer, 0, n)
                        }
                        output.fd.sync()
                    }
                }
                val expected = digest.digest()
                digest.reset()
                target.inputStream().use { input ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        digest.update(buffer, 0, n)
                    }
                }
                check(target.length() == size && source.length() == size &&
                    source.lastModified() == stamp && expected.contentEquals(digest.digest())) {
                    "Bản sao không khớp nguồn."
                }
                target.setLastModified(stamp)
            }
        }

        internal data class FileStamp(
            val size: Long, val modified: Long, val device: Long?, val inode: Long?, val changedSeconds: Long?
        ) {
            fun sameMetadata(other: FileStamp) = size == other.size && modified == other.modified
            fun hasIdentity() = device != null && inode != null
            fun sameIdentity(other: FileStamp) =
                hasIdentity() && other.hasIdentity() && device == other.device && inode == other.inode
        }

        internal data class MoveCopySeal(val source: FileStamp, val stage: FileStamp)

        private fun stamp(file: File): FileStamp {
            requirePlain(file)
            check(file.isFile) { "Tệp không còn truy cập được." }
            val stat = runCatching { Os.stat(file.absolutePath) }.getOrNull()
            return FileStamp(file.length(), file.lastModified(),
                stat?.takeIf { it.st_ino != 0L }?.st_dev,
                stat?.takeIf { it.st_ino != 0L }?.st_ino, stat?.st_ctime)
        }

        private fun checkUnchanged(before: FileStamp, after: FileStamp) {
            check(before.sameMetadata(after) &&
                (before.changedSeconds == null || after.changedSeconds == null ||
                    before.changedSeconds == after.changedSeconds) &&
                (!before.hasIdentity() || !after.hasIdentity() || before.sameIdentity(after))) {
                "Tệp đã thay đổi; giữ nguyên nguồn."
            }
        }

        /**
         * Flat file only: copy + SHA-256 (source), fsync, then in ONE pass reread
         * both files, compare every byte, and hash destination against copied source.
         * Directories retain full tree verification. The seal is checked AFTER
         * publication; missing/changed inode evidence forces full re-verification.
         */
        suspend fun copyVerifiedForRemoval(source: File, stage: File,
                                          onSynced: () -> Unit = {}): MoveCopySeal? {
            if (!source.isFile) {
                copyVerified(source, stage)
                return null
            }
            currentCoroutineContext().ensureActive()
            val original = stamp(source)
            requirePlain(stage)
            check(stage.createNewFile()) { "Đích tạm đã tồn tại." }
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = copyBuffer
            source.inputStream().use { input ->
                FileOutputStream(stage).use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        digest.update(buffer, 0, n)
                    }
                    output.fd.sync()
                }
            }
            onSynced()
            val expected = digest.digest()
            checkUnchanged(original, stamp(source))
            check(stage.length() == original.size)
            stage.setLastModified(original.modified)
            val staged = stamp(stage)
            // Same source/destination comparison as verifySameTree, plus target SHA-256.
            val actual = MessageDigest.getInstance("SHA-256")
            val a = compareLeft
            val b = compareRight
            java.io.RandomAccessFile(source, "r").use { left ->
                java.io.RandomAccessFile(stage, "r").use { right ->
                    var remaining = original.size
                    while (remaining > 0L) {
                        currentCoroutineContext().ensureActive()
                        val n = minOf(remaining, a.size.toLong()).toInt()
                        left.readFully(a, 0, n); right.readFully(b, 0, n)
                        check(equalBlock(a, b, n)) { "Dữ liệu đã thay đổi; giữ nguyên nguồn." }
                        actual.update(b, 0, n)
                        remaining -= n
                    }
                    check(left.read() == -1 && right.read() == -1) { "Kích thước tệp đã thay đổi." }
                }
            }
            check(expected.contentEquals(actual.digest())) { "SHA-256 của bản sao không khớp." }
            checkUnchanged(original, stamp(source))
            checkUnchanged(staged, stamp(stage))
            return MoveCopySeal(original, staged)
        }

        /** On reliable inode/metadata proof the verified stage is the published file.
         * If the filesystem virtualizes identities or does not report them, reread
         * both full files as before. Never delete on uncertain postconditions. */
        suspend fun verifyPublishedForRemoval(source: File, published: File, seal: MoveCopySeal?) {
            currentCoroutineContext().ensureActive()
            if (seal == null) {
                verifySameTree(source, published)
                return
            }
            val nowSource = stamp(source)
            val nowTarget = stamp(published)
            checkUnchanged(seal.source, nowSource)
            check(seal.stage.sameMetadata(nowTarget)) { "Bản sao đã thay đổi." }
            if (!seal.source.sameIdentity(nowSource) || !seal.stage.sameIdentity(nowTarget)) {
                verifySameTree(source, published)
                checkUnchanged(seal.source, stamp(source))
            }
        }

        /** Recheck the whole source against the published copy before any cross-volume deletion.
         * This protects files added/changed during a long directory copy. */
        suspend fun verifySameTree(source: File, copy: File) {
            currentCoroutineContext().ensureActive()
            requirePlain(source); requirePlain(copy)
            if (source.isDirectory) {
                val stamp = source.lastModified()
                val names = source.list()?.toSet() ?: error("Không thể đọc nguồn.")
                check(copy.isDirectory && copy.list()?.toSet() == names) { "Thư mục đã thay đổi." }
                for (name in names) verifySameTree(File(source, name), File(copy, name))
                check(source.lastModified() == stamp && source.list()?.toSet() == names) { "Thư mục đã thay đổi." }
            } else {
                val stamp = source.lastModified()
                val size = source.length()
                check(source.isFile && copy.isFile && copy.length() == size)
                val a = compareLeft
                val b = compareRight
                java.io.RandomAccessFile(source, "r").use { left ->
                    java.io.RandomAccessFile(copy, "r").use { right ->
                        var remaining = size
                        while (remaining > 0L) {
                            currentCoroutineContext().ensureActive()
                            val n = minOf(remaining, a.size.toLong()).toInt()
                            left.readFully(a, 0, n); right.readFully(b, 0, n)
                            check(equalBlock(a, b, n)) { "Dữ liệu đã thay đổi; giữ nguyên nguồn." }
                            remaining -= n
                        }
                    }
                }
                check(source.length() == size && source.lastModified() == stamp && copy.length() == size)
            }
        }
    }

    // Arrays.equals can use the runtime's optimized full-buffer comparison.
    // The final short block must not compare stale bytes from previous files.
    internal fun equalBlock(left: ByteArray, right: ByteArray, count: Int): Boolean {
        require(count in 0..minOf(left.size, right.size))
        if (count == left.size && count == right.size) return java.util.Arrays.equals(left, right)
        for (i in 0 until count) if (left[i] != right[i]) return false
        return true
    }

    /** Publish a verified stage without deleting/overwriting an existing destination. */
    fun publishNew(stage: File, target: File) {
        requirePlain(stage); requirePlain(target)
        check(!target.exists()) { "Đích đã tồn tại: ${target.name}." }
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            java.nio.file.Files.move(stage.toPath(), target.toPath())
        } else {
            check(!target.exists() && stage.renameTo(target)) { "Không thể hoàn tất ${target.name}; đích có thể đã tồn tại." }
        }
    }
}

/** Write-ahead backup journal for overwrites. Recovery never deletes an ambiguous backup. */
internal class SwapJournal(private val directory: File) {
    private fun record(id: String) = AtomicFile(File(directory, "$id.properties"))

    fun publish(stage: File, target: File, overwrite: Boolean) {
        if (!overwrite) { SafeFileEngine.publishNew(stage, target); return }
        SafeFileEngine.requirePlain(stage)
        SafeFileEngine.validateTree(target)
        check(directory.isDirectory || directory.mkdirs())
        val id = UUID.randomUUID().toString()
        val backup = File(target.parentFile, ".tmp_old_$id")
        val journal = record(id)
        val data = Properties().apply {
            setProperty("target", target.absolutePath)
            setProperty("backup", backup.absolutePath)
        }
        val out = journal.startWrite()
        try { data.store(out, null); journal.finishWrite(out) }
        catch (t: Throwable) { journal.failWrite(out); throw t }
        check(target.exists() && !backup.exists() && target.renameTo(backup)) { "Không thể sao lưu đích trước khi ghi đè." }
        try {
            SafeFileEngine.publishNew(stage, target)
        } catch (t: Throwable) {
            if (!target.exists() && runCatching { SafeFileEngine.publishNew(backup, target) }.isSuccess) journal.delete()
            throw t
        }
        // Successful publication: only now remove old content. If it fails, retain the record.
        if (backup.deleteRecursively()) journal.delete()
    }

    /** Restore interrupted backups only when target is absent. Both present = preserve for review. */
    fun recover(onRestored: (File) -> Unit = {}): Int {
        var unresolved = 0
        val ids = directory.listFiles().orEmpty().filter { it.name.endsWith(".properties") || it.name.endsWith(".properties.bak") }
            .map { it.name.substringBefore(".properties") }.distinct()
        for (id in ids) {
            if (runCatching { UUID.fromString(id).toString() == id }.getOrDefault(false).not()) continue
            val journal = record(id)
            try {
                val p = Properties().apply { journal.openRead().use { load(it) } }
                val target = File(p.getProperty("target"))
                val backup = File(p.getProperty("backup"))
                require(backup.parentFile == target.parentFile && backup.name == ".tmp_old_$id")
                SafeFileEngine.requirePlain(target); SafeFileEngine.requirePlain(backup)
                if (!backup.exists()) {
                    // Missing/unmounted storage is not evidence that a backup is gone.
                    if (target.exists()) journal.delete() else unresolved++
                } else if (!target.exists() && runCatching { SafeFileEngine.publishNew(backup, target) }.isSuccess) {
                    journal.delete()
                    onRestored(target)
                } else unresolved++
            } catch (_: Exception) { unresolved++ }
        }
        return unresolved
    }
}
