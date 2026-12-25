package com.example.data

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import com.example.model.AnalyzeFilter
import com.example.model.AnalyzeOverviewBreakdown
import com.example.model.CategoryCounts
import com.example.model.CleanerCategory
import com.example.model.CleanerGroup
import com.example.model.CleanerItem
import com.example.model.ClipboardOperation
import com.example.model.ComprehensiveStorageAnalysis
import com.example.model.DuplicateCluster
import com.example.model.FileCategory
import com.example.model.FileItem
import com.example.model.QuickFilter
import com.example.model.SortDirection
import com.example.model.SortOption
import com.example.model.StorageFolderStat
import com.example.model.StorageSummary
import com.example.model.ZipEntryNode
import com.example.util.FileIntents
import com.example.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class FileRepository(private val context: Context) {

    fun hasAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            val root = Environment.getExternalStorageDirectory()
            root.exists() && root.canRead()
        }
    }

    fun getPersonalSpaceRoot(): File {
        val dir = context.getExternalFilesDir(null) ?: File(context.filesDir, "PersonalSpace")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun getTrashDirectory(): File {
        val trash = File(context.filesDir, ".tepsach_trash")
        if (!trash.exists()) {
            trash.mkdirs()
        }
        return trash
    }

    fun getPrimaryRoot(): File {
        return if (hasAllFilesAccess()) {
            Environment.getExternalStorageDirectory()
        } else {
            getPersonalSpaceRoot()
        }
    }

    fun getRootLabel(hasFullAccess: Boolean): String {
        return "Local Data"
    }

    suspend fun getStorageSummary(root: File, hasFullAccess: Boolean): StorageSummary =
        withContext(Dispatchers.IO) {
            val target = if (root.exists()) root else getPersonalSpaceRoot()
            val stats = runCatching { StatFs(target.absolutePath) }.getOrNull()
            val total = stats?.totalBytes ?: 0L
            val free = stats?.availableBytes ?: 0L
            val used = (total - free).coerceAtLeast(0L)
            StorageSummary(
                rootPath = target.absolutePath,
                rootLabel = "Local Data",
                totalBytes = total,
                freeBytes = free,
                usedBytes = used,
                isFullStorageAccess = hasFullAccess
            )
        }

    suspend fun computeCategoryCounts(root: File, showHidden: Boolean): CategoryCounts =
        withContext(Dispatchers.IO) {
            if (hasAllFilesAccess()) {
                val fastCounts = runCatching { queryMediaStoreCounts() }.getOrNull()
                if (fastCounts != null) {
                    return@withContext fastCounts
                }
            }

            if (!root.exists() || !root.canRead()) {
                return@withContext CategoryCounts()
            }
            var images = 0
            var audio = 0
            var videos = 0
            var books = 0
            var apps = 0

            val queue = ArrayDeque<File>()
            queue.add(root)
            var visitedDirs = 0
            val maxDirsToScan = 1800

            while (queue.isNotEmpty() && visitedDirs < maxDirsToScan) {
                currentCoroutineContext().ensureActive()
                val current = queue.removeFirst()
                visitedDirs++
                val children = current.listFiles() ?: continue
                for (child in children) {
                    if (!showHidden && (child.isHidden || child.name.startsWith("."))) continue
                    if (isRestrictedAndroidSubdir(child)) continue
                    if (child.isDirectory) {
                        if (child.canRead()) queue.add(child)
                    } else {
                        val ext = child.extension.lowercase(Locale.ROOT)
                        when (FileCategory.fromFile(false, ext, null)) {
                            FileCategory.IMAGE -> images++
                            FileCategory.AUDIO -> audio++
                            FileCategory.VIDEO -> videos++
                            FileCategory.DOCUMENT -> books++
                            FileCategory.APK -> apps++
                            else -> Unit
                        }
                    }
                }
            }

            CategoryCounts(
                images = images,
                audio = audio,
                videos = videos,
                books = books,
                apps = apps,
                isScanning = false
            )
        }

    private suspend fun queryMediaStoreCounts(): CategoryCounts = coroutineScope {
        val imagesDeferred = async(Dispatchers.IO) {
            countMediaStoreUri(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        }
        val audioDeferred = async(Dispatchers.IO) {
            countMediaStoreUri(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)
        }
        val videosDeferred = async(Dispatchers.IO) {
            countMediaStoreUri(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
        }
        val filesUri = MediaStore.Files.getContentUri("external")
        val booksDeferred = async(Dispatchers.IO) {
            countMediaStoreUri(filesUri, DOCUMENT_SQL_SELECTION, DOCUMENT_SQL_ARGS)
        }
        val appsDeferred = async(Dispatchers.IO) {
            countMediaStoreUri(filesUri, APK_SQL_SELECTION, APK_SQL_ARGS)
        }

        CategoryCounts(
            images = imagesDeferred.await(),
            audio = audioDeferred.await(),
            videos = videosDeferred.await(),
            books = booksDeferred.await(),
            apps = appsDeferred.await(),
            isScanning = false
        )
    }

    private fun countMediaStoreUri(
        uri: Uri,
        selection: String? = "${MediaStore.MediaColumns.SIZE} > 0",
        selectionArgs: Array<String>? = null
    ): Int {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns._ID),
                selection,
                selectionArgs,
                null
            )?.use { cursor -> cursor.count } ?: 0
        }.getOrDefault(0)
    }

    suspend fun analyzeTopFolders(root: File, showHidden: Boolean): List<StorageFolderStat> =
        withContext(Dispatchers.IO) {
            if (!root.exists() || !root.canRead()) return@withContext emptyList()
            val topEntries = root.listFiles()?.filter {
                showHidden || (!it.isHidden && !it.name.startsWith("."))
            }.orEmpty()

            topEntries.map { entry ->
                currentCoroutineContext().ensureActive()
                if (entry.isDirectory) {
                    val (bytes, count) = calculateFolderSize(entry, maxDepth = 4)
                    StorageFolderStat(
                        name = entry.name,
                        path = entry.absolutePath,
                        sizeBytes = bytes,
                        itemCount = count
                    )
                } else {
                    StorageFolderStat(
                        name = entry.name,
                        path = entry.absolutePath,
                        sizeBytes = entry.length(),
                        itemCount = 1
                    )
                }
            }.sortedByDescending { it.sizeBytes }
        }

    suspend fun analyzeStorageComprehensive(
        root: File,
        filter: AnalyzeFilter,
        showHidden: Boolean
    ): ComprehensiveStorageAnalysis = withContext(Dispatchers.IO) {
        val summary = getStorageSummary(root, hasAllFilesAccess())
        val overview = computeAnalyzeOverview(root, filter, summary, showHidden)

        if (filter == AnalyzeFilter.INTERNAL) {
            val foldersDeferred = async(Dispatchers.IO) {
                analyzeTopFolders(root, showHidden)
            }
            val scanDeferred = async(Dispatchers.IO) {
                scanLargeRecentAndEmpty(root, showHidden)
            }
            val folders = foldersDeferred.await()
            val (largeFiles, recentFiles, emptyFolders) = scanDeferred.await()

            ComprehensiveStorageAnalysis(
                filter = filter,
                overview = overview.copy(
                    filteredBytes = summary.usedBytes,
                    filteredFileCount = largeFiles.size + recentFiles.size
                ),
                folderStats = folders,
                largeFiles = largeFiles,
                recentFiles = recentFiles,
                emptyFolders = emptyFolders
            )
        } else {
            val quickFilter = when (filter) {
                AnalyzeFilter.PICTURES -> QuickFilter.IMAGES
                AnalyzeFilter.MUSIC -> QuickFilter.AUDIO
                AnalyzeFilter.VIDEOS -> QuickFilter.VIDEOS
                AnalyzeFilter.DOCUMENTS -> QuickFilter.DOCUMENTS
                AnalyzeFilter.APPS -> QuickFilter.APPS
                AnalyzeFilter.INTERNAL -> QuickFilter.IMAGES
            }
            val allMatching = scanByCategory(
                rootDirectory = root,
                filter = quickFilter,
                showHidden = showHidden,
                sortOption = SortOption.SIZE,
                sortDirection = SortDirection.DESCENDING,
                maxResults = 1500
            ).getOrDefault(emptyList())

            val totalCatBytes = allMatching.sumOf { it.sizeBytes }
            val byFolder = allMatching
                .groupBy { File(it.path).parent ?: root.absolutePath }
                .map { (folderPath, groupItems) ->
                    val folderName = File(folderPath).name.ifBlank { "Local Data" }
                    StorageFolderStat(
                        name = folderName,
                        path = folderPath,
                        sizeBytes = groupItems.sumOf { it.sizeBytes },
                        itemCount = groupItems.size
                    )
                }
                .sortedByDescending { it.sizeBytes }

            val minLargeThreshold = when (filter) {
                AnalyzeFilter.VIDEOS, AnalyzeFilter.APPS -> 5L * 1024L * 1024L
                else -> 512L * 1024L
            }
            val largeFiles = allMatching
                .filter { it.sizeBytes >= minLargeThreshold }
                .ifEmpty { allMatching.take(15) }
                .sortedByDescending { it.sizeBytes }
                .take(40)

            val recentFiles = allMatching
                .sortedByDescending { it.lastModified }
                .take(40)

            ComprehensiveStorageAnalysis(
                filter = filter,
                overview = overview.copy(
                    filteredBytes = totalCatBytes,
                    filteredFileCount = allMatching.size
                ),
                folderStats = byFolder,
                largeFiles = largeFiles,
                recentFiles = recentFiles,
                emptyFolders = emptyList()
            )
        }
    }

    private suspend fun computeAnalyzeOverview(
        root: File,
        filter: AnalyzeFilter,
        summary: StorageSummary,
        showHidden: Boolean
    ): AnalyzeOverviewBreakdown = coroutineScope {
        if (hasAllFilesAccess()) {
            val filesUri = MediaStore.Files.getContentUri("external")
            val imgBytesDef = async(Dispatchers.IO) { sumMediaStoreBytes(MediaStore.Images.Media.EXTERNAL_CONTENT_URI) }
            val audBytesDef = async(Dispatchers.IO) { sumMediaStoreBytes(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI) }
            val vidBytesDef = async(Dispatchers.IO) { sumMediaStoreBytes(MediaStore.Video.Media.EXTERNAL_CONTENT_URI) }
            val docBytesDef = async(Dispatchers.IO) { sumMediaStoreBytes(filesUri, DOCUMENT_SQL_SELECTION, DOCUMENT_SQL_ARGS) }
            val apkBytesDef = async(Dispatchers.IO) { sumMediaStoreBytes(filesUri, APK_SQL_SELECTION, APK_SQL_ARGS) }

            val img = imgBytesDef.await()
            val aud = audBytesDef.await()
            val vid = vidBytesDef.await()
            val doc = docBytesDef.await()
            val apk = apkBytesDef.await()
            val known = img + aud + vid + doc + apk
            val others = (summary.usedBytes - known).coerceAtLeast(0L)

            return@coroutineScope AnalyzeOverviewBreakdown(
                imagesBytes = img,
                audioBytes = aud,
                videosBytes = vid,
                documentsBytes = doc,
                appsBytes = apk,
                othersBytes = others,
                totalStorageBytes = summary.totalBytes,
                usedStorageBytes = summary.usedBytes
            )
        }

        // Personal-space fallback summation
        var img = 0L
        var aud = 0L
        var vid = 0L
        var doc = 0L
        var apk = 0L
        var other = 0L
        if (root.exists() && root.canRead()) {
            val queue = ArrayDeque<File>()
            queue.add(root)
            var visited = 0
            while (queue.isNotEmpty() && visited < 800) {
                currentCoroutineContext().ensureActive()
                val dir = queue.removeFirst()
                visited++
                val children = dir.listFiles() ?: continue
                for (child in children) {
                    if (!showHidden && (child.isHidden || child.name.startsWith("."))) continue
                    if (child.isDirectory) {
                        if (child.canRead()) queue.add(child)
                    } else {
                        val size = child.length()
                        when (FileCategory.fromFile(false, child.extension, null)) {
                            FileCategory.IMAGE -> img += size
                            FileCategory.AUDIO -> aud += size
                            FileCategory.VIDEO -> vid += size
                            FileCategory.DOCUMENT -> doc += size
                            FileCategory.APK -> apk += size
                            else -> other += size
                        }
                    }
                }
            }
        }
        val known = img + aud + vid + doc + apk + other
        AnalyzeOverviewBreakdown(
            imagesBytes = img,
            audioBytes = aud,
            videosBytes = vid,
            documentsBytes = doc,
            appsBytes = apk,
            othersBytes = (summary.usedBytes - (img + aud + vid + doc + apk)).coerceAtLeast(other),
            totalStorageBytes = summary.totalBytes,
            usedStorageBytes = summary.usedBytes.coerceAtLeast(known)
        )
    }

    private fun sumMediaStoreBytes(
        uri: Uri,
        selection: String? = "${MediaStore.MediaColumns.SIZE} > 0",
        selectionArgs: Array<String>? = null
    ): Long {
        return runCatching {
            var total = 0L
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.SIZE),
                selection,
                selectionArgs,
                null
            )?.use { cursor ->
                val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                if (sizeCol >= 0) {
                    while (cursor.moveToNext()) {
                        total += cursor.getLong(sizeCol).coerceAtLeast(0L)
                    }
                }
            }
            total
        }.getOrDefault(0L)
    }

    private suspend fun scanLargeRecentAndEmpty(
        root: File,
        showHidden: Boolean
    ): Triple<List<FileItem>, List<FileItem>, List<FileItem>> {
        val protectedTopFolders = setOf(
            "android", "dcim", "download", "downloads", "documents",
            "pictures", "music", "movies", "alarms", "notifications", "ringtones", "podcasts"
        )
        val largeThreshold = 10L * 1024L * 1024L // 10 MB
        val thirtyDaysAgo = System.currentTimeMillis() - 30L * 24L * 60L * 60L * 1000L

        val largeCandidates = ArrayList<FileItem>(64)
        val recentCandidates = ArrayList<FileItem>(64)
        val emptyCandidates = ArrayList<FileItem>(64)

        if (!root.exists() || !root.canRead()) {
            return Triple(emptyList(), emptyList(), emptyList())
        }

        val rootCanonical = runCatching { root.canonicalPath }.getOrDefault(root.absolutePath)
        val queue = ArrayDeque<File>()
        queue.add(root)
        var visitedDirs = 0
        val maxDirs = 2200

        while (queue.isNotEmpty() && visitedDirs < maxDirs) {
            currentCoroutineContext().ensureActive()
            val dir = queue.removeFirst()
            visitedDirs++

            val children = dir.listFiles() ?: continue
            if (children.isEmpty()) {
                val dirCanonical = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
                val isRoot = dirCanonical == rootCanonical
                val isProtected = dir.parentFile?.canonicalPath == rootCanonical &&
                    dir.name.lowercase(Locale.ROOT) in protectedTopFolders
                if (!isRoot && !isProtected && dir.canWrite() && (showHidden || !dir.name.startsWith("."))) {
                    emptyCandidates.add(dir.toFileItem())
                }
                continue
            }

            for (child in children) {
                if (!showHidden && (child.isHidden || child.name.startsWith("."))) continue
                if (isRestrictedAndroidSubdir(child)) continue
                if (child.isDirectory) {
                    if (child.canRead()) queue.add(child)
                } else {
                    val length = child.length()
                    val modified = child.lastModified()
                    if (length >= largeThreshold) {
                        largeCandidates.add(child.toFileItem())
                    }
                    if (modified >= thirtyDaysAgo && length > 0L) {
                        recentCandidates.add(child.toFileItem())
                    }
                }
            }
        }

        val sortedLarge = largeCandidates
            .sortedByDescending { it.sizeBytes }
            .take(60)
        val sortedRecent = recentCandidates
            .sortedByDescending { it.lastModified }
            .take(60)
        val sortedEmpty = emptyCandidates
            .sortedBy { it.name.lowercase(Locale.ROOT) }
            .take(150)

        return Triple(sortedLarge, sortedRecent, sortedEmpty)
    }

    private fun calculateFolderSize(dir: File, maxDepth: Int, depth: Int = 0): Pair<Long, Int> {
        if (depth > maxDepth || !dir.canRead() || isRestrictedAndroidSubdir(dir)) return 0L to 0
        var total = 0L
        var count = 0
        val children = dir.listFiles() ?: return 0L to 0
        for (child in children) {
            if (child.isDirectory) {
                val (subSize, subCount) = calculateFolderSize(child, maxDepth, depth + 1)
                total += subSize
                count += subCount + 1
            } else {
                total += child.length()
                count++
            }
        }
        return total to count
    }

    suspend fun getQuickDirectories(root: File): List<FileItem> = withContext(Dispatchers.IO) {
        val standardNames = listOf("Download", "Documents", "Pictures", "DCIM", "Music", "Movies")
        standardNames.mapNotNull { folderName ->
            val candidate = File(root, folderName)
            if (candidate.exists() && candidate.isDirectory && candidate.canRead()) {
                candidate.toFileItem()
            } else {
                null
            }
        }
    }

    suspend fun listDirectory(
        directory: File,
        showHidden: Boolean,
        sortOption: SortOption,
        sortDirection: SortDirection
    ): Result<List<FileItem>> = withContext(Dispatchers.IO) {
        runCatching {
            if (!directory.exists()) {
                throw IllegalStateException("Thư mục không tồn tại: ${directory.name}")
            }
            if (!directory.canRead()) {
                throw SecurityException("Không có quyền đọc thư mục này.")
            }
            val rawFiles = directory.listFiles()?.toList().orEmpty()
            val mapped = rawFiles
                .filter { showHidden || (!it.isHidden && !it.name.startsWith(".")) }
                .map { it.toFileItem() }
            sortItems(mapped, sortOption, sortDirection)
        }
    }

    suspend fun searchFiles(
        rootDirectory: File,
        query: String,
        showHidden: Boolean,
        sortOption: SortOption,
        sortDirection: SortDirection,
        maxResults: Int = 250
    ): Result<List<FileItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanQuery = query.trim().lowercase(Locale.ROOT)
            if (cleanQuery.isBlank()) return@runCatching emptyList()

            val results = mutableListOf<FileItem>()
            val queue = ArrayDeque<File>()
            queue.add(rootDirectory)

            while (queue.isNotEmpty() && results.size < maxResults) {
                currentCoroutineContext().ensureActive()
                val current = queue.removeFirst()
                val children = current.listFiles() ?: continue
                for (child in children) {
                    if (!showHidden && (child.isHidden || child.name.startsWith("."))) continue
                    if (isRestrictedAndroidSubdir(child)) continue
                    if (child.name.lowercase(Locale.ROOT).contains(cleanQuery)) {
                        results.add(child.toFileItem())
                        if (results.size >= maxResults) break
                    }
                    if (child.isDirectory && child.canRead()) {
                        queue.add(child)
                    }
                }
            }
            sortItems(results, sortOption, sortDirection)
        }
    }

    suspend fun scanByCategory(
        rootDirectory: File,
        filter: QuickFilter,
        showHidden: Boolean,
        sortOption: SortOption,
        sortDirection: SortDirection,
        maxResults: Int = 800
    ): Result<List<FileItem>> = withContext(Dispatchers.IO) {
        runCatching {
            // Fast path: indexed MediaStore SQLite query (instant response!)
            if (hasAllFilesAccess()) {
                val indexed = queryMediaStoreByFilter(
                    filter = filter,
                    showHidden = showHidden,
                    sortOption = sortOption,
                    sortDirection = sortDirection,
                    maxResults = maxResults
                )
                if (indexed.isNotEmpty()) {
                    return@runCatching indexed
                }
            }

            // Fallback path for personal space or non-indexed locations
            val targetCategory = when (filter) {
                QuickFilter.IMAGES -> FileCategory.IMAGE
                QuickFilter.AUDIO -> FileCategory.AUDIO
                QuickFilter.VIDEOS -> FileCategory.VIDEO
                QuickFilter.DOCUMENTS -> FileCategory.DOCUMENT
                QuickFilter.APPS -> FileCategory.APK
                QuickFilter.ARCHIVES -> FileCategory.ARCHIVE
                QuickFilter.CODE -> FileCategory.CODE
            }
            val results = mutableListOf<FileItem>()
            val queue = ArrayDeque<File>()
            queue.add(rootDirectory)

            while (queue.isNotEmpty() && results.size < maxResults) {
                currentCoroutineContext().ensureActive()
                val current = queue.removeFirst()
                val children = current.listFiles() ?: continue
                for (child in children) {
                    if (!showHidden && (child.isHidden || child.name.startsWith("."))) continue
                    if (isRestrictedAndroidSubdir(child)) continue
                    if (child.isDirectory) {
                        if (child.canRead()) queue.add(child)
                    } else {
                        val item = child.toFileItem()
                        if (item.category == targetCategory) {
                            results.add(item)
                            if (results.size >= maxResults) break
                        }
                    }
                }
            }
            sortItems(results, sortOption, sortDirection)
        }
    }

    @Suppress("DEPRECATION")
    private fun queryMediaStoreByFilter(
        filter: QuickFilter,
        showHidden: Boolean,
        sortOption: SortOption,
        sortDirection: SortDirection,
        maxResults: Int
    ): List<FileItem> {
        val filesUri = MediaStore.Files.getContentUri("external")
        val (uri, selection, selectionArgs, category) = when (filter) {
            QuickFilter.IMAGES -> QuerySpec(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                "${MediaStore.MediaColumns.SIZE} > 0",
                null,
                FileCategory.IMAGE
            )

            QuickFilter.AUDIO -> QuerySpec(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                "${MediaStore.MediaColumns.SIZE} > 0",
                null,
                FileCategory.AUDIO
            )

            QuickFilter.VIDEOS -> QuerySpec(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                "${MediaStore.MediaColumns.SIZE} > 0",
                null,
                FileCategory.VIDEO
            )

            QuickFilter.DOCUMENTS -> QuerySpec(
                filesUri,
                DOCUMENT_SQL_SELECTION,
                DOCUMENT_SQL_ARGS,
                FileCategory.DOCUMENT
            )

            QuickFilter.APPS -> QuerySpec(
                filesUri,
                APK_SQL_SELECTION,
                APK_SQL_ARGS,
                FileCategory.APK
            )

            QuickFilter.ARCHIVES -> QuerySpec(
                filesUri,
                ARCHIVE_SQL_SELECTION,
                ARCHIVE_SQL_ARGS,
                FileCategory.ARCHIVE
            )

            QuickFilter.CODE -> QuerySpec(
                filesUri,
                CODE_SQL_SELECTION,
                CODE_SQL_ARGS,
                FileCategory.CODE
            )
        }

        val sortCol = when (sortOption) {
            SortOption.NAME -> MediaStore.MediaColumns.DISPLAY_NAME
            SortOption.SIZE -> MediaStore.MediaColumns.SIZE
            SortOption.DATE -> MediaStore.MediaColumns.DATE_MODIFIED
            SortOption.TYPE -> MediaStore.MediaColumns.MIME_TYPE
        }
        val sortDir = if (sortDirection == SortDirection.ASCENDING) "ASC" else "DESC"
        val projection = arrayOf(
            MediaStore.MediaColumns.DATA,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.MIME_TYPE
        )

        val results = ArrayList<FileItem>(128)
        runCatching {
            context.contentResolver.query(
                uri,
                projection,
                selection,
                selectionArgs,
                "$sortCol $sortDir"
            )?.use { cursor ->
                val dataCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val dateCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                val mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)

                while (cursor.moveToNext() && results.size < maxResults) {
                    val path = if (dataCol >= 0) cursor.getString(dataCol) else null
                    if (path.isNullOrBlank()) continue
                    val file = File(path)
                    if (!file.exists() || file.isDirectory) continue
                    val name = (if (nameCol >= 0) cursor.getString(nameCol) else null) ?: file.name
                    val isHidden = file.isHidden || name.startsWith(".")
                    if (!showHidden && isHidden) continue
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else file.length()
                    val dateSec = if (dateCol >= 0) cursor.getLong(dateCol) else 0L
                    val modifiedMillis = if (dateSec > 0L) dateSec * 1000L else file.lastModified()
                    val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    val mime = (if (mimeCol >= 0) cursor.getString(mimeCol) else null)
                        ?: FileIntents.resolveMimeType(file)

                    results.add(
                        FileItem(
                            path = path,
                            name = name,
                            isDirectory = false,
                            sizeBytes = size,
                            lastModified = modifiedMillis,
                            childCount = 0,
                            extension = ext,
                            mimeType = mime,
                            category = category,
                            isHidden = isHidden,
                            canRead = true,
                            canWrite = file.canWrite(),
                            permissionsLabel = if (file.canWrite()) "-rw" else "-r-"
                        )
                    )
                }
            }
        }
        return if (sortOption == SortOption.TYPE || sortOption == SortOption.NAME) {
            sortItems(results, sortOption, sortDirection)
        } else {
            results
        }
    }

    private data class QuerySpec(
        val uri: Uri,
        val selection: String?,
        val selectionArgs: Array<String>?,
        val category: FileCategory
    )

    companion object {
        @Suppress("DEPRECATION")
        private val DATA_COL = MediaStore.MediaColumns.DATA

        private val DOCUMENT_SQL_SELECTION =
            "${MediaStore.MediaColumns.SIZE} > 0 AND (" +
                "$DATA_COL LIKE ? OR $DATA_COL LIKE ? OR $DATA_COL LIKE ? OR " +
                "$DATA_COL LIKE ? OR $DATA_COL LIKE ? OR $DATA_COL LIKE ? OR " +
                "$DATA_COL LIKE ? OR $DATA_COL LIKE ? OR $DATA_COL LIKE ? OR " +
                "$DATA_COL LIKE ? OR $DATA_COL LIKE ? OR $DATA_COL LIKE ? OR " +
                "$DATA_COL LIKE ? OR $DATA_COL LIKE ? OR $DATA_COL LIKE ? OR " +
                "$DATA_COL LIKE ?)"

        private val DOCUMENT_SQL_ARGS = arrayOf(
            "%.pdf", "%.doc", "%.docx", "%.xls", "%.xlsx", "%.ppt", "%.pptx",
            "%.txt", "%.csv", "%.rtf", "%.odt", "%.epub", "%.mobi", "%.md", "%.xml", "%.log"
        )

        private val APK_SQL_SELECTION =
            "${MediaStore.MediaColumns.SIZE} > 0 AND ($DATA_COL LIKE ? OR $DATA_COL LIKE ?)"
        private val APK_SQL_ARGS = arrayOf("%.apk", "%.aab")

        private val ARCHIVE_SQL_SELECTION =
            "${MediaStore.MediaColumns.SIZE} > 0 AND ($DATA_COL LIKE ? OR $DATA_COL LIKE ? OR $DATA_COL LIKE ? OR $DATA_COL LIKE ? OR $DATA_COL LIKE ? OR $DATA_COL LIKE ?)"
        private val ARCHIVE_SQL_ARGS = arrayOf("%.zip", "%.rar", "%.7z", "%.tar", "%.jar", "%.gz")

        private val CODE_SQL_SELECTION =
            "${MediaStore.MediaColumns.SIZE} > 0 AND ($DATA_COL LIKE ? OR $DATA_COL LIKE ? OR $DATA_COL LIKE ? OR $DATA_COL LIKE ? OR $DATA_COL LIKE ?)"
        private val CODE_SQL_ARGS = arrayOf("%.kt", "%.java", "%.json", "%.xml", "%.md")
    }

    suspend fun resolveFavorites(paths: Set<String>): List<FileItem> = withContext(Dispatchers.IO) {
        paths.mapNotNull { path ->
            val file = File(path)
            if (file.exists() && file.canRead()) file.toFileItem() else null
        }.sortedWith(compareBy<FileItem> { !it.isDirectory }.thenBy { it.name.lowercase(Locale.ROOT) })
    }

    suspend fun createFolder(parent: File, rawName: String): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val name = validateFileName(rawName)
            val newDir = File(parent, name)
            verifyInsideDirectory(parent, newDir)
            if (newDir.exists()) {
                throw IllegalStateException("Thư mục \"$name\" đã tồn tại.")
            }
            if (!newDir.mkdirs()) {
                throw IllegalStateException("Không thể tạo thư mục \"$name\". Kiểm tra quyền ghi.")
            }
            newDir
        }
    }

    suspend fun createTextFile(parent: File, rawName: String, content: String): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val baseName = validateFileName(rawName)
                val finalName = if (baseName.contains(".")) baseName else "$baseName.txt"
                val newFile = File(parent, finalName)
                verifyInsideDirectory(parent, newFile)
                if (newFile.exists()) {
                    throw IllegalStateException("Tệp \"$finalName\" đã tồn tại.")
                }
                newFile.writeText(content)
                newFile
            }
        }

    suspend fun renameFile(source: File, rawNewName: String): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val newName = validateFileName(rawNewName)
            val parent = source.parentFile
                ?: throw IllegalStateException("Không thể xác định thư mục cha.")
            val destination = File(parent, newName)
            verifyInsideDirectory(parent, destination)
            if (destination.exists()) {
                throw IllegalStateException("Tên \"$newName\" đã được sử dụng.")
            }
            if (!source.renameTo(destination)) {
                throw IllegalStateException("Đổi tên thất bại. Kiểm tra quyền truy cập tệp.")
            }
            destination
        }
    }

    suspend fun moveToTrash(paths: Collection<String>): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val trashDir = getTrashDirectory()
            var movedCount = 0
            for (path in paths) {
                currentCoroutineContext().ensureActive()
                val source = File(path)
                if (!source.exists()) continue
                if (source.canonicalPath.startsWith(trashDir.canonicalPath)) {
                    if (source.deleteRecursively()) movedCount++
                    continue
                }
                val target = resolveUniqueTarget(trashDir, source.name)
                if (source.renameTo(target)) {
                    movedCount++
                } else {
                    val copied = if (source.isDirectory) {
                        source.copyRecursively(target, overwrite = false)
                    } else {
                        runCatching { source.copyTo(target, overwrite = false); true }.getOrDefault(false)
                    }
                    if (copied && source.deleteRecursively()) {
                        movedCount++
                    }
                }
            }
            if (movedCount == 0 && paths.isNotEmpty()) {
                throw IllegalStateException("Không thể chuyển vào Thùng rác. Kiểm tra quyền ghi.")
            }
            movedCount
        }
    }

    suspend fun deleteFilesPermanently(paths: Collection<String>): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            var deletedCount = 0
            for (path in paths) {
                currentCoroutineContext().ensureActive()
                val target = File(path)
                if (target.exists() && target.deleteRecursively()) {
                    deletedCount++
                }
            }
            if (deletedCount == 0 && paths.isNotEmpty()) {
                throw IllegalStateException("Không thể xóa tệp đã chọn. Kiểm tra quyền ghi.")
            }
            deletedCount
        }
    }

    suspend fun emptyTrash(): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val trashDir = getTrashDirectory()
            val items = trashDir.listFiles()?.toList().orEmpty()
            var deleted = 0
            for (item in items) {
                if (item.deleteRecursively()) deleted++
            }
            deleted
        }
    }

    suspend fun pasteFiles(
        sourcePaths: Collection<String>,
        destinationDir: File,
        operation: ClipboardOperation
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            require(destinationDir.exists() && destinationDir.isDirectory) {
                "Thư mục đích không hợp lệ."
            }
            var processedCount = 0
            val destCanonical = destinationDir.canonicalPath

            for (path in sourcePaths) {
                currentCoroutineContext().ensureActive()
                val source = File(path)
                if (!source.exists()) continue

                val sourceCanonical = source.canonicalPath
                if (source.isDirectory && (destCanonical == sourceCanonical || destCanonical.startsWith("$sourceCanonical${File.separator}"))) {
                    throw IllegalStateException("Không thể dán thư mục \"${source.name}\" vào chính nó.")
                }

                if (operation == ClipboardOperation.MOVE && source.parentFile?.canonicalPath == destCanonical) {
                    continue
                }

                val targetFile = resolveUniqueTarget(destinationDir, source.name)
                when (operation) {
                    ClipboardOperation.COPY -> {
                        if (source.isDirectory) {
                            source.copyRecursively(targetFile, overwrite = false)
                        } else {
                            source.copyTo(targetFile, overwrite = false)
                        }
                        processedCount++
                    }

                    ClipboardOperation.MOVE -> {
                        val movedDirectly = source.renameTo(targetFile)
                        if (movedDirectly) {
                            processedCount++
                        } else {
                            if (source.isDirectory) {
                                source.copyRecursively(targetFile, overwrite = false)
                            } else {
                                source.copyTo(targetFile, overwrite = false)
                            }
                            if (source.deleteRecursively()) {
                                processedCount++
                            }
                        }
                    }
                }
            }
            processedCount
        }
    }

    suspend fun readTextPreview(file: File, maxBytes: Int = 128 * 1024): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(file.exists() && file.isFile) { "Tệp không tồn tại." }
                val bytesToRead = file.length().coerceAtMost(maxBytes.toLong()).toInt()
                val buffer = ByteArray(bytesToRead)
                file.inputStream().use { input ->
                    var offset = 0
                    while (offset < bytesToRead) {
                        val read = input.read(buffer, offset, bytesToRead - offset)
                        if (read <= 0) break
                        offset += read
                    }
                    val text = buffer.copyOf(offset).decodeToString()
                    if (file.length() > maxBytes) {
                        "$text\n\n--- Đã hiển thị 128 KB đầu tiên của tệp ---"
                    } else {
                        text
                    }
                }
            }
        }

    suspend fun saveTextContent(file: File, content: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(file.exists() && file.isFile && file.canWrite()) {
                    "Không có quyền ghi đè tệp này."
                }
                file.writeText(content)
            }
        }

    data class JunkScanResult(
        val groups: List<CleanerGroup>,
        val scannedFilesCount: Int
    )

    suspend fun scanJunkFiles(
        rootDirectory: File,
        onProgress: (Int) -> Unit = {}
    ): JunkScanResult = withContext(Dispatchers.IO) {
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
            getTrashDirectory()
        )
        for (cacheRoot in cacheRoots) {
            if (!cacheRoot.exists() || !cacheRoot.canRead()) continue
            val children = cacheRoot.listFiles() ?: continue
            for (child in children) {
                currentCoroutineContext().ensureActive()
                val canonical = runCatching { child.canonicalPath }.getOrDefault(child.absolutePath)
                if (!seenPaths.add(canonical)) continue
                val size = if (child.isDirectory) calculateFolderSize(child, maxDepth = 4).first else child.length()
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
                    if (isRestrictedAndroidSubdir(child)) continue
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

                            length in 4_096L..50_000_000L && child.canWrite() -> {
                                sizeBuckets.getOrPut(length) { mutableListOf() }.add(child)
                            }
                        }
                    }
                }
            }
        }

        // 3. Identify true content duplicates via SHA-256 (only for size collisions) and group them cleanly
        val duplicateClusters = mutableListOf<DuplicateCluster>()
        val redundantDuplicateItems = mutableListOf<CleanerItem>()
        for ((fileSize, candidates) in sizeBuckets) {
            if (candidates.size < 2) continue
            currentCoroutineContext().ensureActive()
            val byHash = mutableMapOf<String, MutableList<File>>()
            for (file in candidates) {
                currentCoroutineContext().ensureActive()
                val hash = computeQuickSha256(file) ?: continue
                byHash.getOrPut(hash) { mutableListOf() }.add(file)
            }
            for ((fullHash, identicalFiles) in byHash) {
                if (identicalFiles.size < 2) continue
                // Keep the oldest copy safe (tie-break by shorter path for determinism)
                val sorted = identicalFiles.sortedWith(
                    compareBy<File> { it.lastModified() }.thenBy { it.absolutePath.length }.thenBy { it.absolutePath }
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

        val sortedClusters = duplicateClusters.sortedWith(
            compareByDescending<DuplicateCluster> { it.reclaimableBytes }
                .thenByDescending { it.items.size }
                .thenBy { it.originalFileName.lowercase(Locale.ROOT) }
        )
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

        JunkScanResult(groups = groups, scannedFilesCount = scannedCount)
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
                        calculateFolderSize(target, maxDepth = 4).first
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

    private fun computeQuickSha256(file: File): String? {
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            file.inputStream().use { input ->
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    digest.update(buffer, 0, read)
                }
            }
            val bytes = digest.digest()
            val hexChars = "0123456789abcdef"
            val out = CharArray(bytes.size * 2)
            for (i in bytes.indices) {
                val v = bytes[i].toInt() and 0xFF
                out[i * 2] = hexChars[v ushr 4]
                out[i * 2 + 1] = hexChars[v and 0x0F]
            }
            String(out)
        }.getOrNull()
    }

    private fun validateFileName(rawName: String): String {
        val trimmed = rawName.trim()
        require(trimmed.isNotEmpty()) { "Tên không được để trống." }
        require(trimmed != "." && trimmed != "..") { "Tên không hợp lệ." }
        require(!trimmed.contains("/") && !trimmed.contains("\\") && !trimmed.contains("\u0000")) {
            "Tên không được chứa ký tự đặc biệt (/ hoặc \\)."
        }
        return trimmed
    }

    private fun verifyInsideDirectory(parent: File, target: File) {
        val parentCanonical = parent.canonicalPath.trimEnd(File.separatorChar) + File.separatorChar
        val targetCanonical = target.canonicalPath
        require(targetCanonical.startsWith(parentCanonical)) {
            "Đường dẫn mục tiêu không hợp lệ."
        }
    }

    private fun resolveUniqueTarget(destDir: File, originalName: String): File {
        var candidate = File(destDir, originalName)
        if (!candidate.exists()) return candidate

        val dotIndex = originalName.lastIndexOf('.')
        val hasExtension = dotIndex > 0 && dotIndex < originalName.lastIndex
        val baseName = if (hasExtension) originalName.substring(0, dotIndex) else originalName
        val extension = if (hasExtension) originalName.substring(dotIndex) else ""

        var index = 1
        while (candidate.exists()) {
            candidate = File(destDir, "$baseName ($index)$extension")
            index++
        }
        return candidate
    }

    private fun isRestrictedAndroidSubdir(file: File): Boolean {
        val normalized = file.absolutePath.replace('\\', '/')
        return normalized.endsWith("/Android/data") || normalized.endsWith("/Android/obb")
    }

    private fun sortItems(
        items: List<FileItem>,
        sortOption: SortOption,
        sortDirection: SortDirection
    ): List<FileItem> {
        val baseComparator: Comparator<FileItem> = when (sortOption) {
            SortOption.NAME -> compareBy { it.name.lowercase(Locale.ROOT) }
            SortOption.TYPE -> compareBy<FileItem> { it.extension.lowercase(Locale.ROOT) }
                .thenBy { it.name.lowercase(Locale.ROOT) }
            SortOption.SIZE -> compareBy { it.sizeBytes }
            SortOption.DATE -> compareBy { it.lastModified }
        }
        val directionalComparator = if (sortDirection == SortDirection.ASCENDING) {
            baseComparator
        } else {
            baseComparator.reversed()
        }
        return items.sortedWith(compareBy<FileItem> { !it.isDirectory }.then(directionalComparator))
    }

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

    suspend fun extractZip(zipFile: File, destinationDir: File): Result<Int> = withContext(Dispatchers.IO) {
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

    suspend fun compressToZip(sourcePaths: Collection<String>, rawZipName: String, destinationDir: File): Result<File> =
        withContext(Dispatchers.IO) {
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

    suspend fun batchRenameFiles(renamePairs: List<Pair<String, String>>): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val activePairs = renamePairs.mapNotNull { (srcPath, rawNewName) ->
                    val src = File(srcPath)
                    if (!src.exists()) return@mapNotNull null
                    val validNew = validateFileName(rawNewName)
                    if (src.name == validNew) return@mapNotNull null
                    val parent = src.parentFile ?: throw IllegalStateException("Không xác định được thư mục cha.")
                    val target = File(parent, validNew)
                    verifyInsideDirectory(parent, target)
                    Triple(src, File(parent, ".tmp_batch_${UUID.randomUUID()}"), target)
                }

                val movedToTemp = mutableListOf<Triple<File, File, File>>()
                try {
                    for (triple in activePairs) {
                        currentCoroutineContext().ensureActive()
                        val (src, temp, _) = triple
                        check(src.renameTo(temp)) { "Không thể đổi tên ${src.name}" }
                        movedToTemp.add(triple)
                    }
                    var count = 0
                    for ((_, temp, target) in movedToTemp) {
                        check(!target.exists()) { "Tệp ${target.name} đã tồn tại." }
                        check(temp.renameTo(target)) { "Không thể hoàn tất tên ${target.name}" }
                        count++
                    }
                    count
                } catch (t: Throwable) {
                    movedToTemp.forEach { (src, temp, _) ->
                        if (temp.exists() && !src.exists()) {
                            temp.renameTo(src)
                        }
                    }
                    throw t
                }
            }
        }

    fun buildFileItem(path: String): FileItem? {
        val file = File(path)
        return if (file.exists()) file.toFileItem() else null
    }

    private fun File.toFileItem(): FileItem {
        val isDir = isDirectory
        val ext = if (isDir) "" else extension.lowercase(Locale.ROOT)
        val mime = FileIntents.resolveMimeType(this)
        val children = if (isDir && canRead()) list()?.size ?: 0 else 0
        val permLabel = buildString {
            append(if (isDir) 'd' else '-')
            append(if (canRead()) 'r' else '-')
            append(if (canWrite()) 'w' else '-')
        }
        return FileItem(
            path = absolutePath,
            name = name.ifBlank { absolutePath },
            isDirectory = isDir,
            sizeBytes = if (isDir) 0L else length(),
            lastModified = lastModified(),
            childCount = children,
            extension = ext,
            mimeType = mime,
            category = FileCategory.fromFile(isDir, ext, mime),
            isHidden = isHidden || name.startsWith("."),
            canRead = canRead(),
            canWrite = canWrite(),
            permissionsLabel = permLabel
        )
    }
}
