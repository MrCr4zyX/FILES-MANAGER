package com.example.data

import com.example.model.ZipEntryNode
import com.example.model.FileOperationProgress
import com.github.junrar.Archive
import net.lingala.zip4j.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

/** Read/extract adapters. No password persistence, link creation or overwrite. */
object PasswordArchiveHelper {
    private const val MAX_COUNT = 100_000
    private const val MAX_BYTES = 20L * 1024 * 1024 * 1024
    private const val PREVIEW_BYTES = 128L * 1024 * 1024
    private data class Entry(val path: String, val directory: Boolean, val size: Long)
    fun isPackageArchive(file: File) = file.extension.lowercase(Locale.ROOT) in setOf("apks", "xapk", "apkm", "aab")
    fun supports(file: File) = file.extension.lowercase(Locale.ROOT) in setOf("zip", "jar", "rar", "apks", "xapk", "apkm", "aab")

    private suspend fun visit(file: File, password: String?, action: suspend (Entry, (OutputStream) -> Unit) -> Unit) {
        require(file.isFile)
        var count = 0
        val ctx = currentCoroutineContext()
        suspend fun emit(path: String, directory: Boolean, size: Long, writer: (OutputStream) -> Unit) {
            ctx.ensureActive()
            require(++count <= MAX_COUNT) { "Gói nén có quá nhiều mục." }
            require(size >= 0) { "Kích thước mục không hợp lệ." }
            action(Entry(ExtendedArchiveHelper.safePath(path.replace('\\', '/')), directory, size), writer)
        }
        if (file.extension.equals("rar", true)) {
            Archive(file, password).use { archive ->
                for (header in archive.fileHeaders) {
                    // RAR5 redirections (links, junctions or copies) are not regular files.
                    if (header.redirection != null) continue
                    emit(header.fileName, header.isDirectory, header.fullUnpackSize) { output ->
                        archive.extractFile(header, output)
                    }
                }
            }
        } else {
            val chars = password?.toCharArray()
            try {
                ZipFile(file, chars).use { zip ->
                    for (header in zip.fileHeaders) {
                        emit(header.fileName, header.isDirectory, header.uncompressedSize) { output ->
                            zip.getInputStream(header).use { input -> input.copyTo(output, 128 * 1024) }
                        }
                    }
                }
            } finally { chars?.fill('\u0000') }
        }
    }

    suspend fun list(file: File, password: String? = null): Result<List<ZipEntryNode>> = withContext(Dispatchers.IO) {
        runCatching {
            val entries = ArrayList<ZipEntryNode>()
            val names = HashSet<String>()
            visit(file, password) { e, _ ->
                require(names.add(e.path)) { "Gói nén có tên mục trùng lặp." }
                entries.add(ZipEntryNode(e.path, e.path.substringAfterLast('/'), e.directory, e.size, 0L))
            }
            entries.sortedWith(compareBy<ZipEntryNode> { !it.isDirectory }.thenBy { it.entryName.lowercase(Locale.ROOT) })
        }.onFailure { if (it is CancellationException) throw it }
    }

    suspend fun extract(file: File, destination: File, selection: Set<String>? = null,
                        password: String? = null, progress: ((FileOperationProgress) -> Unit)? = null,
                        limit: Long = MAX_BYTES, onExtracted: (File) -> Unit = {}): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            require(destination.isDirectory || destination.mkdirs())
            val root = destination.canonicalFile
            val selected = selection?.map { ExtendedArchiveHelper.safePath(it) }?.toSet()
            val ctx = currentCoroutineContext()
            var total = 0L; var count = 0; var lastReport = 0L
            visit(file, password) { entry, writer ->
                if (selected != null && selected.none { entry.path == it || entry.path.startsWith("$it/") }) return@visit
                val target = File(root, entry.path).canonicalFile
                require(target.path.startsWith(root.path + File.separator))
                if (entry.directory) {
                    require(target.isDirectory || target.mkdirs())
                } else {
                    require(entry.size <= limit - total) { "Gói nén vượt giới hạn dữ liệu." }
                    val parent = target.parentFile ?: error("Thiếu thư mục đích.")
                    require(parent.isDirectory || parent.mkdirs())
                    // Every file gets a new exclusive name; never create archive-supplied links.
                    var out = target; var suffix = 1
                    while (!out.createNewFile()) {
                        val ext = target.extension.let { if (it.isBlank()) "" else ".$it" }
                        out = File(parent, "${target.nameWithoutExtension} (${suffix++})$ext")
                    }
                    try {
                        var size = 0L
                        FileOutputStream(out).buffered(128 * 1024).use { raw ->
                            val bounded = object : OutputStream() {
                                override fun write(b: Int) { write(byteArrayOf(b.toByte()), 0, 1) }
                                override fun write(b: ByteArray, off: Int, len: Int) {
                                    ctx.ensureActive()
                                    require(len.toLong() <= entry.size - size && len.toLong() <= limit - total) { "Dữ liệu giải nén quá giới hạn." }
                                    raw.write(b, off, len); size += len; total += len
                                    val now = android.os.SystemClock.elapsedRealtime()
                                    if (now - lastReport >= 100) {
                                        lastReport = now
                                        progress?.invoke(FileOperationProgress("Đang giải nén...", entry.path, processedItems = count, bytesProcessed = total, isIndeterminate = true))
                                    }
                                }
                            }
                            writer(bounded)
                        }
                        require(size == entry.size) { "Tệp giải nén không đầy đủ." }
                        count++
                        onExtracted(out)
                    } catch (t: Throwable) { out.delete(); throw t }
                }
            }
            count
        }.onFailure { if (it is CancellationException) throw it }
    }

    suspend fun preview(file: File, name: String, cache: File, password: String?): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val path = ExtendedArchiveHelper.safePath(name)
            val dir = File(cache, "archive_preview/${UUID.randomUUID()}")
            try {
                extract(file, dir, setOf(path), password, limit = PREVIEW_BYTES).getOrThrow()
                File(dir, path).also { require(it.isFile) }
            } catch (t: Throwable) { dir.deleteRecursively(); throw t }
        }.onFailure { if (it is CancellationException) throw it }
    }
}
