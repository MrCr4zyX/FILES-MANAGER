package com.example.data

import com.example.model.FileOperationProgress
import com.example.model.ZipEntryNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.GZIPInputStream

/** Read-only archive adapter. Avoid links, special files, path traversal and partial extraction. */
object ExtendedArchiveHelper {
    fun supports(file: File): Boolean = file.extension.lowercase(Locale.ROOT) in setOf("tar", "gz", "tgz", "7z")
    private const val MAX_ENTRIES = 100_000
    private const val MAX_BYTES = 20L * 1024 * 1024 * 1024
    private data class Entry(val name: String, val directory: Boolean, val size: Long)

    internal fun safePath(raw: String): String {
        val path = raw.trimEnd('/')
        require(path.isNotEmpty() && !path.startsWith('/') && !path.contains('\\') &&
            !path.contains(':') && !path.contains('\u0000') &&
            path.split('/').none { it == ".." || it.isEmpty() }) { "Đường dẫn gói nén không an toàn." }
        return path.split('/').filter { it != "." }.joinToString("/").also { require(it.isNotEmpty()) }
    }

    @Suppress("DEPRECATION")
    private suspend fun walk(file: File, password: String? = null, action: suspend (Entry, InputStream) -> Unit) {
        require(file.isFile && supports(file)) { "Định dạng gói nén không hỗ trợ." }
        val name = file.name.lowercase(Locale.ROOT)
        var count = 0
        var advertised = 0L
        suspend fun emit(entry: Entry, input: InputStream) {
            currentCoroutineContext().ensureActive()
            require(++count <= MAX_ENTRIES) { "Gói nén có quá nhiều mục." }
            val size = entry.size.coerceAtLeast(0L)
            require(size <= MAX_BYTES - advertised) { "Gói nén vượt giới hạn giải nén 20 GB." }
            advertised += size
            action(entry, input)
        }
        if (name.endsWith(".7z")) {
            (if (password == null) SevenZFile(file) else SevenZFile(file, password.toByteArray(Charsets.UTF_16LE))).use { archive ->
                val stream = object : InputStream() {
                    override fun read(): Int = archive.read()
                    override fun read(b: ByteArray, off: Int, len: Int): Int = archive.read(b, off, len)
                }
                while (true) {
                    val e = archive.nextEntry ?: break
                    require(!e.isAntiItem) { "Không hỗ trợ mục xóa trong gói 7z." }
                    emit(Entry(safePath(e.name), e.isDirectory, e.size), stream)
                }
            }
        } else if (name.endsWith(".tar") || name.endsWith(".tar.gz") || name.endsWith(".tgz")) {
            file.inputStream().buffered().use { raw ->
                val input = if (name.endsWith(".tar")) raw else GZIPInputStream(raw)
                TarArchiveInputStream(input).use { tar ->
                    while (true) {
                        val e = tar.nextTarEntry ?: break
                        if (!e.isFile && !e.isDirectory || e.isSymbolicLink || e.isLink) continue
                        if (e.name == "./" || e.name == ".") continue
                        emit(Entry(safePath(e.name), e.isDirectory, e.size), tar)
                    }
                }
            }
        } else {
            GZIPInputStream(file.inputStream().buffered()).use { gz ->
                val nameWithoutGz = file.name.dropLast(3).ifBlank { "uncompressed" }
                emit(Entry(safePath(nameWithoutGz), false, -1), gz)
            }
        }
    }

    suspend fun list(file: File, password: String? = null): Result<List<ZipEntryNode>> = withContext(Dispatchers.IO) {
        runCatching {
            val entries = ArrayList<ZipEntryNode>()
            walk(file, password) { e, _ ->
                entries.add(ZipEntryNode(e.name, e.name.substringAfterLast('/'), e.directory, e.size.coerceAtLeast(0L), 0L))
            }
            entries.sortedWith(compareBy<ZipEntryNode> { !it.isDirectory }.thenBy { it.entryName.lowercase(Locale.ROOT) })
        }
    }

    suspend fun extract(file: File, destination: File, selection: Set<String>? = null,
                        progress: ((FileOperationProgress) -> Unit)? = null, password: String? = null,
                        byteLimit: Long = MAX_BYTES, onExtracted: (File) -> Unit = {}): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            require(destination.isDirectory || destination.mkdirs()) { "Không thể tạo thư mục đích." }
            val root = destination.canonicalFile
            var count = 0
            var bytes = 0L
            var last = 0L
            val buffer = ByteArray(128 * 1024)
            val selectionKeys = selection?.map { it.trimEnd('/') }?.toSet()
            walk(file, password) { e, input ->
                if (selectionKeys != null && selectionKeys.none { e.name == it || e.name.startsWith("$it/") }) return@walk
                val target = File(root, e.name).canonicalFile
                require(target.path.startsWith(root.path + File.separator)) { "Đường dẫn gói nén không hợp lệ." }
                if (e.directory) {
                    require(target.isDirectory || target.mkdirs())
                } else {
                    val parent = target.parentFile ?: error("Thiếu thư mục đích")
                    require(parent.isDirectory || parent.mkdirs())
                    var out = target
                    var suffix = 1
                    while (out.exists()) {
                        val ext = target.extension.let { if (it.isBlank()) "" else ".$it" }
                        out = File(parent, "${target.nameWithoutExtension} (${suffix++})$ext")
                    }
                    val temp = File(parent, ".pro_extract_${UUID.randomUUID()}.part")
                    try {
                        var entryBytes = 0L
                        temp.outputStream().buffered(buffer.size).use { output ->
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val n = input.read(buffer)
                                if (n < 0) break
                                if (n == 0) continue
                                require(n.toLong() <= byteLimit - bytes) { "Vượt giới hạn giải nén 20 GB." }
                                output.write(buffer, 0, n)
                                bytes += n
                                entryBytes += n
                                val now = System.currentTimeMillis()
                                if (now - last >= 100) {
                                    last = now
                                    progress?.invoke(FileOperationProgress("Đang giải nén...", e.name,
                                        processedItems = count, bytesProcessed = bytes, isIndeterminate = true))
                                }
                            }
                        }
                        require(e.size < 0 || entryBytes == e.size) { "Tệp giải nén không đầy đủ." }
                        require(!out.exists() && temp.renameTo(out)) { "Không thể hoàn tất giải nén." }
                        count++
                        onExtracted(out)
                    } finally { temp.delete() }
                }
            }
            count
        }
    }

    suspend fun preview(file: File, entry: String, cache: File, password: String? = null): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val relative = safePath(entry)
            val dir = File(cache, "archive_preview/${UUID.randomUUID()}")
            try {
                extract(file, dir, setOf(relative), password = password, byteLimit = 128L * 1024 * 1024).getOrThrow()
                File(dir, relative).also { require(it.isFile) { "Không tìm thấy nội dung xem trước." } }
            } catch (t: Throwable) {
                dir.deleteRecursively()
                throw t
            }
        }
    }
}
