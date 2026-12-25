package com.example.data

import com.example.model.ZipEntryNode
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
 * Focused helper for listing, safely extracting (Zip-Slip protected), and compressing ZIP archives.
 */
object ZipArchiveHelper {

    suspend fun listZipEntries(zipFile: File): Result<List<ZipEntryNode>> = withContext(Dispatchers.IO) {
        runCatching {
            require(zipFile.exists() && zipFile.isFile) { "Tệp ZIP không tồn tại." }
            val result = mutableListOf<ZipEntryNode>()
            ZipFile(zipFile).use { zip ->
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
        resolveUniqueTarget: (destDir: File, originalName: String) -> File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            require(zipFile.exists() && zipFile.isFile) { "Tệp ZIP không tồn tại." }
            if (!destinationDir.exists()) {
                require(destinationDir.mkdirs()) { "Không thể tạo thư mục đích để giải nén." }
            }
            var extractedCount = 0
            ZipFile(zipFile).use { zip ->
                val entries = zip.entries()
                val buffer = ByteArray(16 * 1024)
                while (entries.hasMoreElements()) {
                    currentCoroutineContext().ensureActive()
                    val entry = entries.nextElement()
                    if (entry.name.startsWith("__MACOSX/")) continue
                    val relName = entry.name.trimStart('/').trimEnd('/')
                    if (relName.isEmpty()) continue
                    val outFile = File(destinationDir, relName)
                    verifyInsideDirectory(destinationDir, outFile)

                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        val uniqueTarget = resolveUniqueTarget(outFile.parentFile ?: destinationDir, outFile.name)
                        zip.getInputStream(entry).use { input ->
                            BufferedOutputStream(uniqueTarget.outputStream()).use { output ->
                                var len: Int
                                while (input.read(buffer).also { len = it } != -1) {
                                    output.write(buffer, 0, len)
                                }
                            }
                        }
                        extractedCount++
                    }
                }
            }
            extractedCount
        }
    }

    suspend fun compressToZip(
        sourcePaths: Collection<String>,
        rawZipName: String,
        destinationDir: File,
        validateFileName: (String) -> String,
        resolveUniqueTarget: (destDir: File, originalName: String) -> File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourcePaths.isNotEmpty()) { "Hãy chọn ít nhất 1 mục để nén." }
            val cleanName = validateFileName(rawZipName).let {
                if (it.lowercase(Locale.ROOT).endsWith(".zip")) it else "$it.zip"
            }
            if (!destinationDir.exists()) destinationDir.mkdirs()
            val outZip = resolveUniqueTarget(destinationDir, cleanName)
            val outZipCanonical = outZip.canonicalPath
            val buffer = ByteArray(16 * 1024)
            val coroutineCtx = currentCoroutineContext()

            ZipOutputStream(BufferedOutputStream(outZip.outputStream())).use { zos ->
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
                        BufferedInputStream(file.inputStream()).use { input ->
                            var len: Int
                            while (input.read(buffer).also { len = it } != -1) {
                                zos.write(buffer, 0, len)
                            }
                        }
                        zos.closeEntry()
                    }
                }

                for (path in sourcePaths) {
                    addRecursively(File(path), "")
                }
            }
            outZip
        }
    }
}
