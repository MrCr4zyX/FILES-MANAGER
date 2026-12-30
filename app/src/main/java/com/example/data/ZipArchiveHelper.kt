package com.example.data

import com.example.model.FileOperationProgress
import com.example.model.ZipEntryNode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Focused helper for listing, safely extracting (Zip-Slip protected, selective or full),
 * quick-previewing individual entries, and compressing ZIP archives with cancelable progress.
 */
object ZipArchiveHelper {

    private const val STREAM_BUFFER_SIZE = 128 * 1024
    private const val MAX_ENTRIES = 100_000
    private const val MAX_BYTES = 20L * 1024 * 1024 * 1024
    private const val MAX_PREVIEW_BYTES = 128L * 1024 * 1024

    suspend fun listZipEntries(zipFile: File): Result<List<ZipEntryNode>> = withContext(Dispatchers.IO) {
        runCatching {
            require(zipFile.exists() && zipFile.isFile) { "Tệp ZIP không tồn tại." }
            val result = mutableListOf<ZipEntryNode>()
            ZipFile(zipFile).use { zip ->
                require(zip.size() <= MAX_ENTRIES) { "Gói nén có quá nhiều mục." }
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    currentCoroutineContext().ensureActive()
                    val entry = entries.nextElement()
                    if (entry.name.startsWith("__MACOSX/")) continue
                    val normalizedName = entry.name.trimEnd('/')
                    if (normalizedName.isEmpty()) continue
                    val displayName = normalizedName.substringAfterLast('/')
                    result.add(
                        ZipEntryNode(
                            entryName = entry.name,
                            displayName = displayName,
                            isDirectory = entry.isDirectory,
                            sizeBytes = entry.size.coerceAtLeast(0L),
                            compressedSizeBytes = entry.compressedSize.coerceAtLeast(0L)
                        )
                    )
                }
            }
            result.sortedWith(
                compareBy<ZipEntryNode> { !it.isDirectory }
                    .thenBy { it.entryName.lowercase(Locale.ROOT) }
            )
        }
    }

    suspend fun extractZip(
        zipFile: File,
        destinationDir: File,
        verifyInsideDirectory: (parent: File, target: File) -> Unit,
        resolveUniqueTarget: (destDir: File, originalName: String) -> File,
        selectedEntryNames: Set<String>? = null,
        onProgress: ((FileOperationProgress) -> Unit)? = null,
        onExtracted: (File) -> Unit = {}
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            require(zipFile.exists() && zipFile.isFile) { "Tệp ZIP không tồn tại." }
            if (!destinationDir.exists()) {
                require(destinationDir.mkdirs()) { "Không thể tạo thư mục đích để giải nén." }
            }

            val normalizedSelections = selectedEntryNames
                ?.map { it.trimStart('/') }
                ?.filter { it.isNotEmpty() }
                ?.toSet()

            fun matchesSelection(entryName: String): Boolean {
                if (normalizedSelections == null) return true
                val cleanEntry = entryName.trimStart('/')
                if (cleanEntry in normalizedSelections) return true
                return normalizedSelections.any { sel ->
                    val folderPrefix = if (sel.endsWith("/")) sel else "$sel/"
                    cleanEntry.startsWith(folderPrefix)
                }
            }

            var extractedCount = 0
            ZipFile(zipFile).use { zip ->
                require(zip.size() <= MAX_ENTRIES) { "Gói nén có quá nhiều mục." }
                val matchingEntries = mutableListOf<ZipEntry>()
                val enumEntries = zip.entries()
                while (enumEntries.hasMoreElements()) {
                    currentCoroutineContext().ensureActive()
                    val entry = enumEntries.nextElement()
                    if (entry.name.startsWith("__MACOSX/")) continue
                    val relName = ExtendedArchiveHelper.safePath(entry.name)
                    if (relName.isEmpty()) continue
                    if (matchesSelection(entry.name)) {
                        matchingEntries.add(entry)
                    }
                }

                val totalFiles = matchingEntries.count { !it.isDirectory }
                val totalBytes = matchingEntries.filterNot { it.isDirectory }
                    .sumOf { it.size.coerceAtLeast(0L) }
                require(totalBytes in 0..MAX_BYTES) { "Gói nén vượt giới hạn 20 GB." }
                val startTimeMs = System.currentTimeMillis()
                var bytesProcessed = 0L
                var lastReportMs = 0L
                val buffer = ByteArray(STREAM_BUFFER_SIZE)

                onProgress?.invoke(
                    FileOperationProgress(
                        title = "Đang giải nén ZIP...",
                        currentItemName = zipFile.name,
                        processedItems = 0,
                        totalItems = totalFiles,
                        bytesProcessed = 0L,
                        totalBytes = totalBytes,
                        speedBytesPerSec = 0L,
                        isIndeterminate = totalBytes == 0L && totalFiles == 0
                    )
                )

                for (entry in matchingEntries) {
                    currentCoroutineContext().ensureActive()
                    val relName = ExtendedArchiveHelper.safePath(entry.name)
                    val outFile = File(destinationDir, relName)
                    verifyInsideDirectory(destinationDir, outFile)

                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        val uniqueTarget = resolveUniqueTarget(outFile.parentFile ?: destinationDir, outFile.name)
                        try {
                            zip.getInputStream(entry).use { input ->
                                BufferedOutputStream(uniqueTarget.outputStream(), STREAM_BUFFER_SIZE).use { output ->
                                    var len: Int
                                    while (input.read(buffer).also { len = it } != -1) {
                                        currentCoroutineContext().ensureActive()
                                        require(len.toLong() <= MAX_BYTES - bytesProcessed) { "Vượt giới hạn giải nén 20 GB." }
                                        output.write(buffer, 0, len)
                                        bytesProcessed += len
                                        val now = System.currentTimeMillis()
                                        if (onProgress != null && now - lastReportMs >= 80L) {
                                            lastReportMs = now
                                            val elapsedMs = (now - startTimeMs).coerceAtLeast(1L)
                                            val speed = (bytesProcessed * 1000L) / elapsedMs
                                            onProgress(
                                                FileOperationProgress(
                                                    title = "Đang giải nén ZIP...",
                                                    currentItemName = outFile.name,
                                                    processedItems = extractedCount,
                                                    totalItems = totalFiles,
                                                    bytesProcessed = bytesProcessed,
                                                    totalBytes = totalBytes,
                                                    speedBytesPerSec = speed
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        } catch (t: Throwable) {
                            runCatching { uniqueTarget.delete() }
                            throw t
                        }
                        extractedCount++
                        onExtracted(uniqueTarget)
                    }
                }
            }
            extractedCount
        }
    }

    /**
     * Extracts a single ZIP entry into an app-private preview cache directory for instant viewing.
     */
    suspend fun extractEntryToTempFile(
        zipFile: File,
        entryName: String,
        cacheRootDir: File,
        verifyInsideDirectory: (parent: File, target: File) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(zipFile.exists() && zipFile.isFile) { "Tệp ZIP không tồn tại." }
            val previewRoot = File(cacheRootDir, "zip_preview_cache").apply { mkdirs() }
            // Keep cache tidy when it grows beyond 30 temp previews
            previewRoot.listFiles()?.let { existing ->
                if (existing.size > 30) {
                    existing.sortedBy { it.lastModified() }.take(existing.size - 20).forEach { it.deleteRecursively() }
                }
            }

            ZipFile(zipFile).use { zip ->
                val entry = zip.getEntry(entryName)
                    ?: throw IllegalArgumentException("Không tìm thấy tệp \"$entryName\" trong gói nén.")
                require(!entry.isDirectory) { "Không thể xem trước thư mục." }
                require(entry.size in 0..MAX_PREVIEW_BYTES) { "Tệp quá lớn để xem trước." }

                val relName = ExtendedArchiveHelper.safePath(entry.name)
                val safeCheck = File(previewRoot, relName)
                verifyInsideDirectory(previewRoot, safeCheck)

                val leafName = relName.substringAfterLast('/').ifBlank { "entry.bin" }
                val uniqueDir = File(previewRoot, java.util.UUID.randomUUID().toString()).apply {
                    mkdirs()
                }
                val outFile = File(uniqueDir, leafName)
                verifyInsideDirectory(previewRoot, outFile)

                val buffer = ByteArray(STREAM_BUFFER_SIZE)
                try {
                var previewBytes = 0L
                zip.getInputStream(entry).use { input ->
                    BufferedOutputStream(outFile.outputStream(), STREAM_BUFFER_SIZE).use { output ->
                        var len: Int
                        while (input.read(buffer).also { len = it } != -1) {
                            currentCoroutineContext().ensureActive()
                            require(len.toLong() <= MAX_PREVIEW_BYTES - previewBytes)
                            previewBytes += len
                            output.write(buffer, 0, len)
                        }
                    }
                }
                require(previewBytes == entry.size)
                outFile
                } catch (t: Throwable) { uniqueDir.deleteRecursively(); throw t }
            }
        }
    }

    suspend fun compressToZip(
        sourcePaths: Collection<String>,
        rawZipName: String,
        destinationDir: File,
        validateFileName: (String) -> String,
        resolveUniqueTarget: (destDir: File, originalName: String) -> File,
        onProgress: ((FileOperationProgress) -> Unit)? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourcePaths.isNotEmpty()) { "Hãy chọn ít nhất 1 mục để nén." }
            val cleanName = validateFileName(rawZipName).let {
                if (it.lowercase(Locale.ROOT).endsWith(".zip")) it else "$it.zip"
            }
            if (!destinationDir.exists()) destinationDir.mkdirs()
            val outZip = resolveUniqueTarget(destinationDir, cleanName)
            val outZipCanonical = outZip.canonicalPath
            val buffer = ByteArray(STREAM_BUFFER_SIZE)
            val coroutineCtx = currentCoroutineContext()

            // Pre-scan total file count and byte volume for accurate progress & speed
            var totalFiles = 0
            var totalBytes = 0L
            fun measure(file: File) {
                coroutineCtx.ensureActive()
                if (!file.exists()) return
                if (runCatching { file.canonicalPath }.getOrNull() == outZipCanonical) return
                if (file.isDirectory) {
                    file.listFiles()?.forEach { measure(it) }
                } else {
                    totalFiles++
                    totalBytes += file.length().coerceAtLeast(0L)
                }
            }
            sourcePaths.forEach { measure(File(it)) }

            val startTimeMs = System.currentTimeMillis()
            var processedFiles = 0
            var bytesProcessed = 0L
            var lastReportMs = 0L

            onProgress?.invoke(
                FileOperationProgress(
                    title = "Đang nén thành ZIP...",
                    currentItemName = cleanName,
                    processedItems = 0,
                    totalItems = totalFiles,
                    bytesProcessed = 0L,
                    totalBytes = totalBytes,
                    speedBytesPerSec = 0L,
                    isIndeterminate = totalBytes == 0L && totalFiles == 0
                )
            )

            try {
                ZipOutputStream(BufferedOutputStream(outZip.outputStream(), STREAM_BUFFER_SIZE)).use { zos ->
                    fun addRecursively(file: File, basePrefix: String) {
                        coroutineCtx.ensureActive()
                        if (!file.exists()) return
                        if (file.canonicalPath == outZipCanonical) return
                        val entryPath = if (basePrefix.isEmpty()) file.name else "$basePrefix/${file.name}"
                        if (file.isDirectory) {
                            val children = file.listFiles()
                            if (children.isNullOrEmpty()) {
                                zos.putNextEntry(ZipEntry("$entryPath/"))
                                zos.closeEntry()
                            } else {
                                children.forEach { child -> addRecursively(child, entryPath) }
                            }
                        } else {
                            zos.putNextEntry(ZipEntry(entryPath))
                            BufferedInputStream(file.inputStream(), STREAM_BUFFER_SIZE).use { input ->
                                var len: Int
                                while (input.read(buffer).also { len = it } != -1) {
                                    coroutineCtx.ensureActive()
                                    zos.write(buffer, 0, len)
                                    bytesProcessed += len
                                    val now = System.currentTimeMillis()
                                    if (onProgress != null && now - lastReportMs >= 80L) {
                                        lastReportMs = now
                                        val elapsedMs = (now - startTimeMs).coerceAtLeast(1L)
                                        val speed = (bytesProcessed * 1000L) / elapsedMs
                                        onProgress(
                                            FileOperationProgress(
                                                title = "Đang nén thành ZIP...",
                                                currentItemName = file.name,
                                                processedItems = processedFiles,
                                                totalItems = totalFiles,
                                                bytesProcessed = bytesProcessed,
                                                totalBytes = totalBytes,
                                                speedBytesPerSec = speed
                                            )
                                        )
                                    }
                                }
                            }
                            zos.closeEntry()
                            processedFiles++
                        }
                    }

                    for (path in sourcePaths) {
                        addRecursively(File(path), "")
                    }
                }
            } catch (ce: CancellationException) {
                runCatching { outZip.delete() }
                throw ce
            }
            outZip
        }
    }
}
