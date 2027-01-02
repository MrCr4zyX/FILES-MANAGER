package com.example.data

import android.content.Context
import com.example.model.CleanerCategory
import com.example.model.CleanerGroup
import com.example.model.CleanerItem
import com.example.model.DuplicateCluster
import com.example.util.Formatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.Locale

/**
 * Focused offline engine for scanning junk files, empty folders, redundant APKs,
 * and 100%-content duplicate clusters using 2-stage SHA-256 verification.
 */
class DuplicateAndJunkScanner(
    private val context: Context,
    private val trashDirectoryProvider: () -> File,
    private val isRestrictedSubdir: (File) -> Boolean,
    private val folderSizeCalculator: (dir: File, maxDepth: Int) -> Pair<Long, Int>
) {

    suspend fun scanJunkFiles(
        rootDirectory: File,
        onProgress: (Int) -> Unit = {}
    ): FileRepository.JunkScanResult = withContext(Dispatchers.IO) {
        val cacheAndTrashItems = mutableListOf<CleanerItem>()
        val tempAndLogItems = mutableListOf<CleanerItem>()
        val emptyFolderItems = mutableListOf<CleanerItem>()
        val apkItems = mutableListOf<CleanerItem>()
        val sizeBuckets = mutableMapOf<Long, MutableList<File>>()
        val seenPaths = HashSet<String>()
        var scannedCount = 0
        var lastProgressEmitMs = 0L

        fun emitProgressIfDue() {
            val now = System.currentTimeMillis()
            if (now - lastProgressEmitMs >= 120L) {
                lastProgressEmitMs = now
                onProgress(scannedCount)
            }
        }

        // 1. Scan app internal/external cache + app Recycle Bin
        val cacheRoots = listOfNotNull(
            context.cacheDir,
            context.externalCacheDir,
            trashDirectoryProvider()
        )
        for (cacheRoot in cacheRoots) {
            if (!cacheRoot.exists() || !cacheRoot.canRead()) continue
            val children = cacheRoot.listFiles() ?: continue
            for (child in children) {
                currentCoroutineContext().ensureActive()
                val canonical = runCatching { child.canonicalPath }.getOrDefault(child.absolutePath)
                if (!seenPaths.add(canonical)) continue
                val size = if (child.isDirectory) {
                    folderSizeCalculator(child, 4).first
                } else {
                    child.length()
                }
                cacheAndTrashItems.add(
                    CleanerItem(
                        path = child.absolutePath,
                        name = child.name,
                        parentPath = child.parent ?: cacheRoot.absolutePath,
                        sizeBytes = size,
                        isDirectory = child.isDirectory,
                        category = CleanerCategory.APP_CACHE_AND_TRASH,
                        lastModified = child.lastModified()
                    )
                )
                scannedCount++
            }
        }

        // 2. Traverse primary storage safely for temp/log, thumbnails, empty dirs, APKs, and duplicate candidates
        val protectedTopFolders = setOf(
            "android", "dcim", "download", "downloads", "documents",
            "pictures", "music", "movies", "alarms", "notifications", "ringtones", "podcasts"
        )
        val tempExtensions = setOf(
            "tmp", "temp", "log", "bak", "old", "cache", "chk", "dmp", "part", "crdownload", "thumb"
        )
        val tempFolderNames = setOf(".thumbnails", "thumbnails", "cache", "temp", "tmp", "logs")

        if (rootDirectory.exists() && rootDirectory.canRead()) {
            val rootCanonical = runCatching { rootDirectory.canonicalPath }.getOrDefault(rootDirectory.absolutePath)
            val queue = ArrayDeque<Pair<File, Boolean>>()
            queue.add(rootDirectory to false)
            var visitedDirs = 0
            val maxDirs = 2200

            while (queue.isNotEmpty() && visitedDirs < maxDirs) {
                currentCoroutineContext().ensureActive()
                val (dir, insideTempFolder) = queue.removeFirst()
                visitedDirs++

                if (dir.name == ".tepsach_trash") continue
                val children = dir.listFiles() ?: continue
                if (children.isEmpty()) {
                    val dirCanonical = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
                    val isRoot = dirCanonical == rootCanonical
                    val isProtected = dir.parentFile?.canonicalPath == rootCanonical &&
                        dir.name.lowercase(Locale.ROOT) in protectedTopFolders
                    if (!isRoot && !isProtected && dir.canWrite() && seenPaths.add(dirCanonical)) {
                        emptyFolderItems.add(
                            CleanerItem(
                                path = dir.absolutePath,
                                name = dir.name,
                                parentPath = dir.parent ?: rootDirectory.absolutePath,
                                sizeBytes = 0L,
                                isDirectory = true,
                                category = CleanerCategory.EMPTY_FOLDERS,
                                lastModified = dir.lastModified()
                            )
                        )
                    }
                    continue
                }

                for (child in children) {
                    currentCoroutineContext().ensureActive()
                    if (isRestrictedSubdir(child)) continue
                    scannedCount++
                    if (scannedCount % 64 == 0) {
                        emitProgressIfDue()
                    }

                    if (child.isDirectory) {
                        if (child.canRead()) {
                            val childIsTempDir = insideTempFolder ||
                                child.name.lowercase(Locale.ROOT) in tempFolderNames
                            queue.add(child to childIsTempDir)
                        }
                    } else {
                        val canonical = runCatching { child.canonicalPath }.getOrDefault(child.absolutePath)
                        if (!seenPaths.add(canonical)) continue

                        val ext = child.extension.lowercase(Locale.ROOT)
                        val length = child.length()
                        when {
                            insideTempFolder || ext in tempExtensions -> {
                                tempAndLogItems.add(
                                    CleanerItem(
                                        path = child.absolutePath,
                                        name = child.name,
                                        parentPath = child.parent ?: dir.absolutePath,
                                        sizeBytes = length,
                                        isDirectory = false,
                                        category = CleanerCategory.TEMP_AND_LOGS,
                                        lastModified = child.lastModified()
                                    )
                                )
                            }

                            ext == "apk" -> {
                                apkItems.add(
                                    CleanerItem(
                                        path = child.absolutePath,
                                        name = child.name,
                                        parentPath = child.parent ?: dir.absolutePath,
                                        sizeBytes = length,
                                        isDirectory = false,
                                        category = CleanerCategory.REDUNDANT_APKS,
                                        lastModified = child.lastModified()
                                    )
                                )
                            }

                            length in MIN_DUP_FILE_BYTES..MAX_DUP_FILE_BYTES && child.canWrite() -> {
                                sizeBuckets.getOrPut(length) { mutableListOf() }.add(child)
                            }
                        }
                    }
                }
            }
        }

        // 3. Identify true content duplicates via fast 2-stage SHA-256 (partial fingerprint + full hash)
        val sortedClusters = buildDuplicateClustersFromBuckets(sizeBuckets)
        val redundantDuplicateItems = mutableListOf<CleanerItem>()
        sortedClusters.forEach { cluster ->
            redundantDuplicateItems.addAll(cluster.redundantItems)
        }

        onProgress(scannedCount)

        val groups = listOf(
            CleanerGroup(
                category = CleanerCategory.APP_CACHE_AND_TRASH,
                items = cacheAndTrashItems.sortedByDescending { it.sizeBytes }
            ),
            CleanerGroup(
                category = CleanerCategory.TEMP_AND_LOGS,
                items = tempAndLogItems.sortedByDescending { it.sizeBytes }
            ),
            CleanerGroup(
                category = CleanerCategory.EMPTY_FOLDERS,
                items = emptyFolderItems.sortedBy { it.name.lowercase(Locale.ROOT) }
            ),
            CleanerGroup(
                category = CleanerCategory.REDUNDANT_APKS,
                items = apkItems.sortedByDescending { it.sizeBytes }
            ),
            CleanerGroup(
                category = CleanerCategory.DUPLICATE_FILES,
                items = redundantDuplicateItems,
                duplicateClusters = sortedClusters
            )
        ).filter { it.items.isNotEmpty() }

        FileRepository.JunkScanResult(groups = groups, scannedFilesCount = scannedCount)
    }

    suspend fun cleanJunkPaths(paths: Collection<String>): Result<Pair<Int, Long>> =
        withContext(Dispatchers.IO) {
            runCatching {
                var deletedCount = 0
                var freedBytes = 0L
                for (path in paths) {
                    currentCoroutineContext().ensureActive()
                    val target = File(path)
                    if (!target.exists()) continue
                    val estimatedSize = if (target.isDirectory) {
                        folderSizeCalculator(target, 4).first
                    } else {
                        target.length()
                    }
                    if (target.deleteRecursively()) {
                        deletedCount++
                        freedBytes += estimatedSize
                    }
                }
                deletedCount to freedBytes
            }
        }

    suspend fun scanDuplicateClusters(
        rootDirectory: File,
        showHidden: Boolean = false,
        maxVisitedDirs: Int = 2_500
    ): List<DuplicateCluster> = withContext(Dispatchers.IO) {
        if (!rootDirectory.exists() || !rootDirectory.canRead()) return@withContext emptyList()

        val sizeBuckets = mutableMapOf<Long, MutableList<File>>()
        val seenPaths = HashSet<String>()
        val queue = ArrayDeque<File>()
        queue.add(rootDirectory)
        var visitedDirs = 0

        while (queue.isNotEmpty() && visitedDirs < maxVisitedDirs) {
            currentCoroutineContext().ensureActive()
            val dir = queue.removeFirst()
            visitedDirs++

            val children = dir.listFiles() ?: continue
            for (child in children) {
                val lowerName = child.name.lowercase(Locale.ROOT)
                if (lowerName == ".tepsach_trash" || lowerName == ".trash" || lowerName == ".trashes") continue
                if (!showHidden && (child.isHidden || child.name.startsWith("."))) continue
                if (child.isDirectory) {
                    if (child.canRead() && !isRestrictedSubdir(child)) {
                        queue.add(child)
                    }
                } else {
                    val length = child.length()
                    if (length !in MIN_DUP_FILE_BYTES..MAX_DUP_FILE_BYTES || !child.canWrite()) continue
                    val canonical = runCatching { child.canonicalPath }.getOrDefault(child.absolutePath)
                    if (!seenPaths.add(canonical)) continue
                    sizeBuckets.getOrPut(length) { mutableListOf() }.add(child)
                }
            }
        }

        buildDuplicateClustersFromBuckets(sizeBuckets)
    }

    internal suspend fun buildDuplicateClustersFromBuckets(
        sizeBuckets: Map<Long, List<File>>
    ): List<DuplicateCluster> {
        val duplicateClusters = mutableListOf<DuplicateCluster>()
        for ((fileSize, candidates) in sizeBuckets) {
            if (candidates.size < 2) continue
            currentCoroutineContext().ensureActive()

            // Stage 1: Fast partial fingerprint (head + mid + tail 64KB) for large files (> 256KB)
            val preFilteredGroups = if (fileSize > PARTIAL_HASH_THRESHOLD_BYTES) {
                val byPartial = mutableMapOf<String, MutableList<File>>()
                for (file in candidates) {
                    currentCoroutineContext().ensureActive()
                    val mtime = file.lastModified()
                    val cacheKey = FileHashCache.keyFor(file, fileSize, mtime)
                    val partial = FileHashCache.getPartial(cacheKey)
                        ?: computePartialFingerprintSha256(file, fileSize)?.also {
                            FileHashCache.putPartial(cacheKey, it)
                        }
                        ?: continue
                    byPartial.getOrPut(partial) { mutableListOf() }.add(file)
                }
                byPartial.values.filter { it.size >= 2 }
            } else {
                listOf(candidates)
            }

            // Stage 2: Full streaming SHA-256 verification for exact 100% content match
            for (group in preFilteredGroups) {
                val byHash = mutableMapOf<String, MutableList<File>>()
                for (file in group) {
                    currentCoroutineContext().ensureActive()
                    val mtime = file.lastModified()
                    val cacheKey = FileHashCache.keyFor(file, fileSize, mtime)
                    val hash = FileHashCache.getFull(cacheKey)
                        ?: computeQuickSha256(file)?.also {
                            FileHashCache.putFull(cacheKey, it)
                        }
                        ?: continue
                    byHash.getOrPut(hash) { mutableListOf() }.add(file)
                }
                for ((fullHash, identicalFiles) in byHash) {
                    if (identicalFiles.size < 2) continue
                    val sorted = identicalFiles.sortedWith(
                        compareBy<File> { it.lastModified() }
                            .thenBy { it.absolutePath.length }
                            .thenBy { it.absolutePath }
                    )
                    val original = sorted.first()
                    val shortHash = fullHash.take(8).uppercase(Locale.ROOT)
                    val sizeLabel = Formatters.formatFileSize(fileSize)
                    val allSameName = sorted.all { it.name.equals(original.name, ignoreCase = true) }
                    val allSameFolder = sorted.all { it.parent == original.parent }
                    val clusterId = "dup_${fileSize}_$shortHash"

                    val reasonSummary = buildString {
                        append("Trùng 100% nội dung (SHA-256: ")
                        append(shortHash)
                        append(") • Cùng kích thước ")
                        append(sizeLabel)
                        if (allSameName) {
                            append(" • Cùng tên tệp")
                        } else {
                            append(" • Khác tên tệp")
                        }
                        if (allSameFolder) {
                            append(" • Cùng thư mục")
                        }
                    }

                    val clusterItems = sorted.mapIndexed { idx, file ->
                        val isOrig = idx == 0
                        val itemReason = if (isOrig) {
                            "Bản gốc lâu đời nhất — được giữ lại an toàn (SHA-256: $shortHash)"
                        } else if (file.name.equals(original.name, ignoreCase = true)) {
                            "Cùng tên & trùng 100% nội dung SHA-256 ($shortHash) với \"${original.name}\""
                        } else {
                            "Khác tên nhưng trùng 100% nội dung SHA-256 ($shortHash) với \"${original.name}\""
                        }
                        CleanerItem(
                            path = file.absolutePath,
                            name = file.name,
                            parentPath = file.parent ?: "",
                            sizeBytes = fileSize,
                            isDirectory = false,
                            category = CleanerCategory.DUPLICATE_FILES,
                            lastModified = file.lastModified(),
                            duplicateGroupId = clusterId,
                            isOriginalCopy = isOrig,
                            duplicateReason = itemReason,
                            duplicateSignature = shortHash
                        )
                    }

                    duplicateClusters.add(
                        DuplicateCluster(
                            id = clusterId,
                            signatureShort = shortHash,
                            fileSizeBytes = fileSize,
                            reasonSummary = reasonSummary,
                            originalFileName = original.name,
                            originalFilePath = original.absolutePath,
                            items = clusterItems
                        )
                    )
                }
            }
        }

        return duplicateClusters.sortedWith(
            compareByDescending<DuplicateCluster> { it.reclaimableBytes }
                .thenByDescending { it.items.size }
                .thenBy { it.originalFileName.lowercase(Locale.ROOT) }
        )
    }

    private suspend fun computePartialFingerprintSha256(file: File, fileSize: Long): String? {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(HASH_CHUNK_BYTES)
            RandomAccessFile(file, "r").use { raf ->
                val offsets = longArrayOf(
                    0L,
                    ((fileSize - HASH_CHUNK_BYTES) / 2L).coerceAtLeast(0L),
                    (fileSize - HASH_CHUNK_BYTES).coerceAtLeast(0L)
                )
                for (offset in offsets) {
                    currentCoroutineContext().ensureActive()
                    raf.seek(offset)
                    val read = raf.read(buffer)
                    if (read > 0) {
                        digest.update(buffer, 0, read)
                    }
                }
            }
            bytesToHex(digest.digest())
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
    }

    private suspend fun computeQuickSha256(file: File): String? {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(HASH_CHUNK_BYTES)
            file.inputStream().use { input ->
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    currentCoroutineContext().ensureActive()
                    digest.update(buffer, 0, read)
                }
            }
            bytesToHex(digest.digest())
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
    }

    private fun bytesToHex(bytes: ByteArray): String {
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = HEX_CHARS[v ushr 4]
            out[i * 2 + 1] = HEX_CHARS[v and 0x0F]
        }
        return String(out)
    }

    companion object {
        private const val MIN_DUP_FILE_BYTES = 4_096L
        private const val MAX_DUP_FILE_BYTES = 2_000_000_000L
        private const val PARTIAL_HASH_THRESHOLD_BYTES = 256 * 1024L
        private const val HASH_CHUNK_BYTES = 64 * 1024
        private val HEX_CHARS = "0123456789abcdef".toCharArray()
    }
}
