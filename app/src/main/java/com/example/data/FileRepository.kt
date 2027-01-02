package com.example.data

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import com.example.util.MediaMutationSync
import com.example.util.MediaDeleteDiagnostics as DeleteDiag
import com.example.model.AnalyzeFilter
import com.example.model.AnalyzeOverviewBreakdown
import com.example.model.CategoryCounts
import com.example.model.CleanerGroup
import com.example.model.ClipboardOperation
import com.example.model.ComprehensiveStorageAnalysis
import com.example.model.ConflictResolution
import com.example.model.DuplicateCluster
import com.example.model.FileCategory
import com.example.model.FileConflictPreview
import com.example.model.FileItem
import com.example.model.FileOperationProgress
import com.example.model.PasteExecutionResult
import com.example.model.QuickFilter
import com.example.model.SearchFilterConfig
import com.example.model.SortDirection
import com.example.model.SortOption
import com.example.model.StorageFolderStat
import com.example.model.StorageSummary
import com.example.model.ZipEntryNode
import com.example.data.index.FileIndexRepository
import com.example.util.AdvancedSearchUtils
import com.example.util.EmulatorSampleFilesSeeder
import com.example.util.FileIntents
import com.example.util.VietnameseTextNormalizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.example.nextgen.SafeFileEngine
import com.example.nextgen.SwapJournal
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.util.Locale
import java.util.UUID

class FileRepository internal constructor(
    private val context: Context,
    private val directoryLister: (File) -> Array<File>? = { it.listFiles() },
    private val inputStreamOpener: (File) -> java.io.InputStream = { it.inputStream() },
    private val outputStreamOpener: (File) -> java.io.OutputStream = { it.outputStream() },
    private val moveRenamer: (File, File) -> Boolean = { src, dst -> src.renameTo(dst) }
) {
    constructor(context: Context) : this(
        context = context,
        directoryLister = { it.listFiles() },
        inputStreamOpener = { it.inputStream() },
        outputStreamOpener = { it.outputStream() },
        moveRenamer = { src, dst -> src.renameTo(dst) }
    )

    private val trashJournal by lazy { TrashJournal(context) }
    private val swapJournal by lazy { SwapJournal(File(context.filesDir, "safe_swaps_v29")) }
    private val volumeTrash by lazy { VolumeTrashEngine(context.applicationContext) }
    private val mutationMutex = sharedMutationMutex

    internal suspend fun <T> withFileMutationLock(block: suspend () -> T): T =
        mutationMutex.withLock { block() }

    suspend fun recoverInterruptedSwaps(): Int = withContext(Dispatchers.IO) {
        mutationMutex.withLock {
            val restored = mutableListOf<File>()
            val unresolved = swapJournal.recover { restored.add(it) }
            restored.forEach { file ->
                DirectoryCache.invalidateSubtree(file.absolutePath)
                FileHashCache.invalidateSubtree(file.absolutePath)
                file.parentFile?.let { fileIndexRepository.markCoveringRootsIncomplete(it) }
                MediaMutationSync.changed(context, file)
            }
            unresolved
        }
    }

    private val duplicateAndJunkScanner by lazy {
        DuplicateAndJunkScanner(
            context = context,
            trashDirectoryProvider = ::getTrashDirectory,
            isRestrictedSubdir = ::isRestrictedAndroidSubdir,
            folderSizeCalculator = { dir, maxDepth -> calculateFolderSize(dir, maxDepth) }
        )
    }

    internal val fileIndexRepository by lazy {
        FileIndexRepository(
            context = context,
            isRestrictedSubdir = ::isRestrictedAndroidSubdir
        )
    }

    suspend fun indexStorageRoot(
        rootDirectory: File,
        storageId: String = "primary"
    ): FileIndexRepository.IndexStats = fileIndexRepository.indexDirectoryTree(
        rootDirectory = rootDirectory,
        storageId = storageId
    )

    suspend fun markIndexIncompleteFor(directory: File) {
        fileIndexRepository.markCoveringRootsIncomplete(directory)
    }

    fun hasAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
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

    @Volatile
    private var emulatorSamplesSeeded = false

    suspend fun seedEmulatorSamplesIfNeeded() = withContext(Dispatchers.IO) {
        if (emulatorSamplesSeeded) return@withContext
        val primary = getPrimaryRoot()
        EmulatorSampleFilesSeeder.seedIfNeeded(primary)
        val personal = getPersonalSpaceRoot()
        if (personal.absolutePath != primary.absolutePath) {
            EmulatorSampleFilesSeeder.seedIfNeeded(personal)
        }
        emulatorSamplesSeeded = true
    }

    suspend fun getStorageSummary(root: File, hasFullAccess: Boolean): StorageSummary =
        com.example.util.PerfTrace.measure("storage_summary") { withContext(Dispatchers.IO) {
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
        } }

    suspend fun computeCategoryCounts(root: File, showHidden: Boolean): CategoryCounts =
        withContext(Dispatchers.IO) {
            if (hasAllFilesAccess()) {
                val fastCounts = try { queryMediaStoreCounts(showHidden) }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { null }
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
                    if (isReservedVolumeTrashDirectory(child)) continue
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

    private suspend fun queryMediaStoreCounts(showHidden: Boolean): CategoryCounts = coroutineScope {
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
            visitLivePackageFiles(showHidden) { }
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

    /**
     * Lightweight background refresh of total/used/free storage overview using StatFs and MediaStore
     * without re-walking the filesystem or re-hashing duplicate files.
     */
    suspend fun refreshAnalyzerOverview(
        root: File,
        filter: AnalyzeFilter,
        showHidden: Boolean,
        current: ComprehensiveStorageAnalysis
    ): AnalyzeOverviewBreakdown = withContext(Dispatchers.IO) {
        val summary = getStorageSummary(root, hasAllFilesAccess())
        val overview = computeAnalyzeOverview(root, filter, summary, showHidden)
        when (filter) {
            AnalyzeFilter.DUPLICATES -> overview.copy(
                filteredBytes = current.totalDuplicateReclaimableBytes,
                filteredFileCount = current.totalDuplicateRedundantCount
            )
            AnalyzeFilter.INTERNAL -> overview.copy(
                filteredBytes = summary.usedBytes,
                filteredFileCount = current.largeFiles.size + current.recentFiles.size
            )
            else -> overview.copy(
                filteredBytes = current.overview.filteredBytes,
                filteredFileCount = current.overview.filteredFileCount
            )
        }
    }

    suspend fun analyzeStorageComprehensive(
        root: File,
        filter: AnalyzeFilter,
        showHidden: Boolean
    ): ComprehensiveStorageAnalysis = com.example.util.PerfTrace.measure("analyze_storage") { withContext(Dispatchers.IO) {
        val summary = getStorageSummary(root, hasAllFilesAccess())

        if (filter == AnalyzeFilter.INTERNAL) {
            val needFallbackOverview = !hasAllFilesAccess()
            val overviewJob = if (needFallbackOverview) null else async {
                computeAnalyzeOverview(root, filter, summary, showHidden)
            }
            val unified = com.example.util.PerfTrace.measure("analyze_walk") {
                runUnifiedInternalScan(
                    root = root,
                    showHidden = showHidden,
                    computeFallbackCategoryTotals = needFallbackOverview
                )
            }
            val overview = if (needFallbackOverview) {
                val known = unified.imgBytes + unified.audBytes + unified.vidBytes +
                    unified.docBytes + unified.apkBytes + unified.otherBytes
                AnalyzeOverviewBreakdown(
                    imagesBytes = unified.imgBytes,
                    audioBytes = unified.audBytes,
                    videosBytes = unified.vidBytes,
                    documentsBytes = unified.docBytes,
                    appsBytes = unified.apkBytes,
                    othersBytes = (summary.usedBytes - (unified.imgBytes + unified.audBytes +
                        unified.vidBytes + unified.docBytes + unified.apkBytes))
                        .coerceAtLeast(unified.otherBytes),
                    totalStorageBytes = summary.totalBytes,
                    usedStorageBytes = summary.usedBytes.coerceAtLeast(known)
                )
            } else {
                overviewJob!!.await()
            }

            ComprehensiveStorageAnalysis(
                filter = filter,
                overview = overview.copy(
                    filteredBytes = summary.usedBytes,
                    filteredFileCount = unified.largeFiles.size + unified.recentFiles.size
                ),
                folderStats = unified.folderStats,
                largeFiles = unified.largeFiles,
                recentFiles = unified.recentFiles,
                emptyFolders = unified.emptyFolders,
                duplicateClusters = unified.duplicateClusters
            )
        } else if (filter == AnalyzeFilter.DUPLICATES) {
            val overview = computeAnalyzeOverview(root, filter, summary, showHidden)
            val dupClusters = scanDuplicateClusters(
                rootDirectory = root,
                showHidden = showHidden,
                maxVisitedDirs = 3_000
            )
            val totalRedundantBytes = dupClusters.sumOf { it.reclaimableBytes }
            val totalRedundantCount = dupClusters.sumOf { it.redundantItems.size }

            ComprehensiveStorageAnalysis(
                filter = filter,
                overview = overview.copy(
                    filteredBytes = totalRedundantBytes,
                    filteredFileCount = totalRedundantCount
                ),
                folderStats = emptyList(),
                largeFiles = emptyList(),
                recentFiles = emptyList(),
                emptyFolders = emptyList(),
                duplicateClusters = dupClusters
            )
        } else {
            val overview = computeAnalyzeOverview(root, filter, summary, showHidden)
            val quickFilter = when (filter) {
                AnalyzeFilter.PICTURES -> QuickFilter.IMAGES
                AnalyzeFilter.MUSIC -> QuickFilter.AUDIO
                AnalyzeFilter.VIDEOS -> QuickFilter.VIDEOS
                AnalyzeFilter.DOCUMENTS -> QuickFilter.DOCUMENTS
                AnalyzeFilter.APPS -> QuickFilter.APPS
                AnalyzeFilter.INTERNAL, AnalyzeFilter.DUPLICATES -> QuickFilter.IMAGES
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
    } }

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
            val apkBytesDef = async(Dispatchers.IO) {
                var bytes = 0L
                visitLivePackageFiles(showHidden) { bytes += it.length().coerceAtLeast(0L) }
                bytes
            }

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

    private data class UnifiedInternalScanResult(
        val folderStats: List<StorageFolderStat>,
        val largeFiles: List<FileItem>,
        val recentFiles: List<FileItem>,
        val emptyFolders: List<FileItem>,
        val duplicateClusters: List<DuplicateCluster>,
        val imgBytes: Long = 0L,
        val audBytes: Long = 0L,
        val vidBytes: Long = 0L,
        val docBytes: Long = 0L,
        val apkBytes: Long = 0L,
        val otherBytes: Long = 0L
    )

    /**
     * Single-pass BFS scan feeding Top Folder Stats, Large Files, Recent Files, Empty Folders,
     * Duplicate File Candidates, and (when lacking All Files Access) Overview Category Totals.
     */
    private suspend fun runUnifiedInternalScan(
        root: File,
        showHidden: Boolean,
        computeFallbackCategoryTotals: Boolean
    ): UnifiedInternalScanResult {
        if (!root.exists() || !root.canRead()) {
            return UnifiedInternalScanResult(
                folderStats = emptyList(),
                largeFiles = emptyList(),
                recentFiles = emptyList(),
                emptyFolders = emptyList(),
                duplicateClusters = emptyList()
            )
        }

        val protectedTopFolders = setOf(
            "android", "dcim", "download", "downloads", "documents",
            "pictures", "music", "movies", "alarms", "notifications", "ringtones", "podcasts"
        )
        val largeThreshold = 10L * 1024L * 1024L // 10 MB
        val thirtyDaysAgo = System.currentTimeMillis() - 30L * 24L * 60L * 60L * 1000L
        val minDupBytes = 4_096L
        val maxDupBytes = 2_000_000_000L

        val largeCandidates = ArrayList<FileItem>(64)
        val recentCandidates = ArrayList<FileItem>(64)
        val emptyCandidates = ArrayList<FileItem>(64)
        val sizeBuckets = HashMap<Long, MutableList<File>>()
        val seenDupPaths = HashSet<String>()

        class TopFolderAcc(val name: String, val path: String, var bytes: Long = 0L, var count: Int = 0)
        val topAccMap = LinkedHashMap<String, TopFolderAcc>()

        var imgBytes = 0L
        var audBytes = 0L
        var vidBytes = 0L
        var docBytes = 0L
        var apkBytes = 0L
        var otherBytes = 0L

        val rootCanonical = runCatching { root.canonicalPath }.getOrDefault(root.absolutePath)
        val queue = ArrayDeque<Pair<File, TopFolderAcc?>>()

        val rootChildren = root.listFiles() ?: emptyArray()
        for (entry in rootChildren) {
            currentCoroutineContext().ensureActive()
            val name = entry.name
            if (!showHidden && (name.startsWith(".") || entry.isHidden)) continue
            if (isRestrictedAndroidSubdir(entry)) continue
            val isDir = entry.isDirectory
            val acc = TopFolderAcc(name = name, path = entry.absolutePath)
            topAccMap[entry.absolutePath] = acc
            if (isDir) {
                if (entry.canRead()) {
                    queue.add(entry to acc)
                }
            } else {
                val length = entry.length()
                val modified = entry.lastModified()
                acc.bytes = length
                acc.count = 1
                if (computeFallbackCategoryTotals) {
                    val ext = entry.extension.lowercase(Locale.ROOT)
                    when (FileCategory.fromFile(false, ext, null)) {
                        FileCategory.IMAGE -> imgBytes += length
                        FileCategory.AUDIO -> audBytes += length
                        FileCategory.VIDEO -> vidBytes += length
                        FileCategory.DOCUMENT -> docBytes += length
                        FileCategory.APK -> apkBytes += length
                        else -> otherBytes += length
                    }
                }
                if (length >= largeThreshold) {
                    largeCandidates.add(entry.toFileItem(skipChildCount = true, precomputedIsDir = false, cachedName = name))
                }
                if (modified >= thirtyDaysAgo && length > 0L) {
                    recentCandidates.add(entry.toFileItem(skipChildCount = true, precomputedIsDir = false, cachedName = name))
                }
                val lowerName = name.lowercase(Locale.ROOT)
                if (length in minDupBytes..maxDupBytes &&
                    lowerName != ".tepsach_trash" && lowerName != ".trash" && lowerName != ".trashes"
                ) {
                    sizeBuckets.getOrPut(length) { mutableListOf() }.add(entry)
                }
            }
        }

        var visitedDirs = 1
        val maxDirs = 2_500
        while (queue.isNotEmpty() && visitedDirs < maxDirs) {
            currentCoroutineContext().ensureActive()
            val (dir, topAcc) = queue.removeFirst()
            visitedDirs++

            val children = dir.listFiles() ?: continue
            if (children.isEmpty()) {
                val dirCanonical = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
                val isRoot = dirCanonical == rootCanonical
                val isProtected = dir.parentFile?.canonicalPath == rootCanonical &&
                    dir.name.lowercase(Locale.ROOT) in protectedTopFolders
                if (!isRoot && !isProtected && dir.canWrite() && (showHidden || !dir.name.startsWith("."))) {
                    emptyCandidates.add(dir.toFileItem(skipChildCount = true, precomputedIsDir = true))
                }
                continue
            }

            for (child in children) {
                currentCoroutineContext().ensureActive()
                val name = child.name
                val lowerName = name.lowercase(Locale.ROOT)
                val isTrashDir = lowerName == ".tepsach_trash" || lowerName == ".trash" || lowerName == ".trashes"
                if (!showHidden && (name.startsWith(".") || child.isHidden)) continue
                if (isRestrictedAndroidSubdir(child)) continue

                val isDir = child.isDirectory
                if (topAcc != null) {
                    topAcc.count++
                }
                if (isDir) {
                    if (!isTrashDir && child.canRead()) {
                        queue.add(child to topAcc)
                    }
                } else {
                    val length = child.length()
                    val modified = child.lastModified()
                    if (topAcc != null) {
                        topAcc.bytes += length
                    }
                    if (computeFallbackCategoryTotals) {
                        val ext = child.extension.lowercase(Locale.ROOT)
                        when (FileCategory.fromFile(false, ext, null)) {
                            FileCategory.IMAGE -> imgBytes += length
                            FileCategory.AUDIO -> audBytes += length
                            FileCategory.VIDEO -> vidBytes += length
                            FileCategory.DOCUMENT -> docBytes += length
                            FileCategory.APK -> apkBytes += length
                            else -> otherBytes += length
                        }
                    }
                    if (length >= largeThreshold) {
                        largeCandidates.add(child.toFileItem(skipChildCount = true, precomputedIsDir = false, cachedName = name))
                    }
                    if (modified >= thirtyDaysAgo && length > 0L) {
                        recentCandidates.add(child.toFileItem(skipChildCount = true, precomputedIsDir = false, cachedName = name))
                    }
                    if (length in minDupBytes..maxDupBytes && !isTrashDir) {
                        sizeBuckets.getOrPut(length) { mutableListOf() }.add(child)
                    }
                }
            }
        }

        sizeBuckets.values.removeAll { it.size < 2 }
        for (files in sizeBuckets.values) {
            currentCoroutineContext().ensureActive()
            val usable = files.filter {
                it.canWrite() && seenDupPaths.add(runCatching { it.canonicalPath }.getOrDefault(it.absolutePath))
            }
            files.clear()
            files.addAll(usable)
        }
        val duplicateClusters = com.example.util.PerfTrace.measure("analyze_duplicates") {
            duplicateAndJunkScanner.buildDuplicateClustersFromBuckets(sizeBuckets)
        }
        val folderStats = topAccMap.values
            .map { StorageFolderStat(name = it.name, path = it.path, sizeBytes = it.bytes, itemCount = it.count) }
            .sortedByDescending { it.sizeBytes }

        return UnifiedInternalScanResult(
            folderStats = folderStats,
            largeFiles = largeCandidates.sortedByDescending { it.sizeBytes }.take(60),
            recentFiles = recentCandidates.sortedByDescending { it.lastModified }.take(60),
            emptyFolders = emptyCandidates.sortedBy { it.name.lowercase(Locale.ROOT) }.take(150),
            duplicateClusters = duplicateClusters,
            imgBytes = imgBytes,
            audBytes = audBytes,
            vidBytes = vidBytes,
            docBytes = docBytes,
            apkBytes = apkBytes,
            otherBytes = otherBytes
        )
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

    internal suspend fun openDirectorySnapshot(
        directory: File, showHidden: Boolean, sortOption: SortOption, sortDirection: SortDirection,
        forceRefresh: Boolean = false
    ): DirectoryPageEngine.Snapshot {
        val perfStart = com.example.util.PerfTrace.now()
        try {
        var created: DirectoryPageEngine.Snapshot? = null
        try {
            return withContext(Dispatchers.IO) {
                val snapshot = if (com.example.util.MediaStoreSync.isInAppPrivateStorage(context, directory)) {
                    DirectoryPageEngine.scan(directory, showHidden, sortOption, sortDirection, forceRefresh, allowCache = false)
                } else {
                    DirectoryPageEngine.scanAdaptive(context.cacheDir, directory, showHidden, sortOption, sortDirection, forceRefresh)
                }
                created = snapshot
                snapshot
            }
        } catch (t: Throwable) {
            withContext(NonCancellable + Dispatchers.IO) { created?.close() }
            throw t
        }
        } finally {
            com.example.util.PerfTrace.record("dir_open", perfStart)
        }
    }

    internal suspend fun readDirectoryPage(
        snapshot: DirectoryPageEngine.Snapshot, offset: Int, count: Int
    ): List<FileItem> = com.example.util.PerfTrace.measure("dir_page") { withContext(Dispatchers.IO) {
        check(snapshot.isCurrent()) { "Thư mục vừa thay đổi. Hãy làm mới." }
        val page = snapshot.page(offset, count).map { name ->
            currentCoroutineContext().ensureActive()
            val file = File(snapshot.directory, name)
            check(file.exists()) { "Danh sách tệp đã thay đổi." }
            file.toFileItem(skipChildCount = true, cachedName = name)
        }
        check(snapshot.isCurrent()) { "Thư mục vừa thay đổi. Hãy làm mới." }
        page
    } }

    suspend fun listDirectory(
        directory: File,
        showHidden: Boolean,
        sortOption: SortOption,
        sortDirection: SortDirection,
        forceRefresh: Boolean = false
    ): Result<List<FileItem>> = withContext(Dispatchers.IO) {
        try {
            if (!forceRefresh) {
                DirectoryCache.get(directory, showHidden)?.let { cached ->
                    return@withContext Result.success(sortItems(cached, sortOption, sortDirection))
                }
            }
            if (!directory.exists()) {
                DirectoryCache.invalidateDirectory(directory.absolutePath)
                return@withContext Result.failure(
                    IllegalStateException("Thư mục không tồn tại: ${directory.name}")
                )
            }
            if (!directory.canRead()) {
                return@withContext Result.failure(
                    SecurityException("Không có quyền đọc thư mục này.")
                )
            }
            val rawFiles = directory.listFiles() ?: throw java.io.IOException("Không thể đọc danh sách thư mục.")
            val mapped = if (rawFiles.isEmpty()) {
                emptyList()
            } else {
                val list = ArrayList<FileItem>(rawFiles.size)
                for (file in rawFiles) {
                    currentCoroutineContext().ensureActive()
                    val name = file.name
                    if (name == ".tepsach_trash" && volumeTrash.reservedRoots().any {
                            runCatching { it.canonicalFile == file.canonicalFile }.getOrDefault(false)
                        }) continue
                    if (!showHidden && (name.startsWith(".") || file.isHidden)) continue
                    list.add(file.toFileItem(skipChildCount = true, cachedName = name))
                }
                list
            }
            DirectoryCache.put(directory, showHidden, mapped)
            Result.success(sortItems(mapped, sortOption, sortDirection))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun searchFiles(
        rootDirectory: File,
        query: String,
        showHidden: Boolean,
        sortOption: SortOption,
        sortDirection: SortDirection,
        maxResults: Int = 250,
        filterConfig: SearchFilterConfig = SearchFilterConfig(),
        useIndex: Boolean = true
    ): Result<List<FileItem>> = com.example.util.PerfTrace.measure("search") { withContext(Dispatchers.IO) {
        try {
            val cleanQuery = query.trim().lowercase(Locale.ROOT)
            if (cleanQuery.isBlank() && !filterConfig.hasActiveFilter) {
                return@withContext Result.success(emptyList())
            }

            // Fast path: Room FTS4 index (supports Vietnamese with/without diacritics).
            if (useIndex && !filterConfig.searchInContent) {
                val indexedResults = fileIndexRepository.searchIndexed(
                    rootDirectory = rootDirectory,
                    query = query,
                    showHidden = showHidden,
                    filterConfig = filterConfig,
                    limit = maxResults
                )
                if (indexedResults != null) {
                    if (indexedResults.none { it.category == FileCategory.APK && !File(it.path).isFile }) {
                        return@withContext Result.success(sortItems(indexedResults, sortOption, sortDirection))
                    }
                    // Search-index rows may also lag external deletes. Re-scan rather than show ghosts.
                }
            }

            // Direct filesystem fallback (always available even before indexing finishes).
            val normalizedQuery = VietnameseTextNormalizer.normalize(cleanQuery)
            val nowMillis = System.currentTimeMillis()
            val needContentScan = filterConfig.searchInContent && cleanQuery.isNotEmpty()
            val results = mutableListOf<FileItem>()
            val queue = ArrayDeque<File>()
            queue.add(rootDirectory)
            var visitedDirs = 0
            val maxDirsToScan = 2_400

            while (queue.isNotEmpty() && results.size < maxResults && visitedDirs < maxDirsToScan) {
                currentCoroutineContext().ensureActive()
                val current = queue.removeFirst()
                visitedDirs++
                val children = current.listFiles() ?: continue
                for (child in children) {
                    currentCoroutineContext().ensureActive()
                    val name = child.name
                    if (isReservedVolumeTrashDirectory(child)) continue
                    if (!showHidden && (name.startsWith(".") || child.isHidden)) continue
                    if (isRestrictedAndroidSubdir(child)) continue

                    val isDir = child.isDirectory
                    // Fast reject by normalized filename before allocating FileItem or reading metadata.
                    val nameMatches = normalizedQuery.isEmpty() ||
                        VietnameseTextNormalizer.normalize(name).contains(normalizedQuery)
                    val shouldInspectItem = nameMatches || needContentScan
                    if (shouldInspectItem) {
                        val item = child.toFileItem(
                            skipChildCount = true,
                            precomputedIsDir = isDir,
                            cachedName = name
                        )
                        val matched = if (nameMatches) {
                            AdvancedSearchUtils.matchesMetadataFilters(item, filterConfig, nowMillis)
                        } else {
                            AdvancedSearchUtils.matchesItem(child, item, cleanQuery, filterConfig, nowMillis)
                        }
                        if (matched) {
                            results.add(item)
                            if (results.size >= maxResults) break
                        }
                    }
                    if (isDir && child.canRead()) {
                        queue.add(child)
                    }
                }
            }
            Result.success(sortItems(results, sortOption, sortDirection))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    } }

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
                val indexed = if (filter == QuickFilter.APPS) {
                    val live = ArrayList<FileItem>()
                    val sortColumn = when (sortOption) {
                        SortOption.NAME -> MediaStore.MediaColumns.DISPLAY_NAME
                        SortOption.SIZE -> MediaStore.MediaColumns.SIZE
                        SortOption.DATE -> MediaStore.MediaColumns.DATE_MODIFIED
                        SortOption.TYPE -> MediaStore.MediaColumns.MIME_TYPE
                    }
                    val direction = if (sortDirection == SortDirection.ASCENDING) "ASC" else "DESC"
                    visitLivePackageFiles(showHidden, "$sortColumn $direction", maxResults) { file ->
                        live.add(file.toFileItem(skipChildCount = true, precomputedIsDir = false))
                    }
                    sortItems(live, sortOption, sortDirection)
                } else queryMediaStoreByFilter(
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
                    if (isReservedVolumeTrashDirectory(child)) continue
                    if (!showHidden && (child.isHidden || child.name.startsWith("."))) continue
                    if (isRestrictedAndroidSubdir(child)) continue
                    if (child.isDirectory) {
                        if (child.canRead()) queue.add(child)
                    } else {
                        val item = child.toFileItem(skipChildCount = true, precomputedIsDir = false)
                        if (item.category == targetCategory &&
                            (filter != QuickFilter.APPS || child.isFile)) {
                            results.add(item)
                            if (results.size >= maxResults) break
                        }
                    }
                }
            }
            sortItems(results, sortOption, sortDirection)
        }.onFailure { if (it is CancellationException) throw it }
    }

    /** Validate before applying the result limit: obsolete rows must not consume slots.
     * No MediaStore delete: a deleted path may have been recreated by another app. */
    @Suppress("DEPRECATION")
    private suspend fun visitLivePackageFiles(
        showHidden: Boolean,
        sortOrder: String? = null,
        maxResults: Int = Int.MAX_VALUE,
        emit: (File) -> Unit
    ): Int {
        val coroutine = currentCoroutineContext()
        val seen = HashSet<String>()
        var count = 0
        try {
            context.contentResolver.query(
                MediaStore.Files.getContentUri("external"),
                arrayOf(MediaStore.MediaColumns.DATA),
                APK_SQL_SELECTION, APK_SQL_ARGS, sortOrder
            )?.use { cursor ->
                val col = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                if (col >= 0) {
                    while (count < maxResults && cursor.moveToNext()) {
                        coroutine.ensureActive()
                        val file = LivePackageCatalog.accept(cursor.getString(col), showHidden, seen) ?: continue
                        emit(file)
                        count++
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Scoped-storage/provider failure: caller can use its existing direct-scan fallback.
        }
        return count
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

            QuickFilter.APPS -> error("Use the live package catalogue for APK files.")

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
                    val lastSlash = path.lastIndexOf('/')
                    val fallbackName = if (lastSlash >= 0) path.substring(lastSlash + 1) else path
                    val name = (if (nameCol >= 0) cursor.getString(nameCol) else null) ?: fallbackName
                    val isHidden = name.startsWith(".") || path.contains("/.")
                    if (!showHidden && isHidden) continue
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    if (size <= 0L) continue
                    val dateSec = if (dateCol >= 0) cursor.getLong(dateCol) else 0L
                    val modifiedMillis = if (dateSec > 0L) dateSec * 1000L else 0L
                    val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    val mime = (if (mimeCol >= 0) cursor.getString(mimeCol) else null)
                        ?: FileIntents.resolveMimeType(isDirectory = false, extensionLower = ext)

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
                            canWrite = true,
                            permissionsLabel = "-rw"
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
        private val sharedMutationMutex = Mutex()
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

        private val APK_SQL_ARGS = arrayOf("%.apk", "%.aab", "%.apks", "%.xapk", "%.apkm")
        private val APK_SQL_SELECTION =
            "${MediaStore.MediaColumns.SIZE} > 0 AND (" + APK_SQL_ARGS.joinToString(" OR ") { "$DATA_COL LIKE ?" } + ")"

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

    suspend fun resolveRecentFiles(
        recordedPaths: List<String>,
        fallbackRoot: File,
        showHidden: Boolean,
        limit: Int = 12,
        allowFallbackScan: Boolean = true
    ): List<FileItem> = withContext(Dispatchers.IO) {
        val result = LinkedHashMap<String, FileItem>()
        for (path in recordedPaths) {
            if (result.size >= limit) break
            val file = File(path)
            if (file.exists() && file.isFile && file.canRead()) {
                result[file.absolutePath] = file.toFileItem()
            }
        }
        if (allowFallbackScan && result.size < limit && fallbackRoot.exists() && fallbackRoot.canRead()) {
            val candidates = mutableListOf<FileItem>()
            val queue = ArrayDeque<File>()
            queue.add(fallbackRoot)
            var visitedDirs = 0
            while (queue.isNotEmpty() && visitedDirs < 160) {
                currentCoroutineContext().ensureActive()
                val current = queue.removeFirst()
                visitedDirs++
                val children = current.listFiles() ?: continue
                for (child in children) {
                    if (isReservedVolumeTrashDirectory(child)) continue
                    if (!showHidden && (child.isHidden || child.name.startsWith("."))) continue
                    if (isRestrictedAndroidSubdir(child)) continue
                    if (child.isDirectory) {
                        if (child.canRead()) queue.add(child)
                    } else if (child.length() > 0L && child.absolutePath !in result) {
                        candidates.add(child.toFileItem())
                    }
                }
            }
            candidates
                .sortedByDescending { it.lastModified }
                .take((limit - result.size).coerceAtLeast(0))
                .forEach { result[it.path] = it }
        }
        result.values.toList()
    }

    suspend fun createFolder(parent: File, rawName: String): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val name = validateFileName(rawName)
            val newDir = File(parent, name)
            verifyInsideDirectory(parent, newDir)
            if (newDir.exists()) {
                throw IllegalStateException("Thư mục \"$name\" đã tồn tại.")
            }
            val parentMtimeBefore = parent.lastModified()
            if (!newDir.mkdirs()) {
                throw IllegalStateException("Không thể tạo thư mục \"$name\". Kiểm tra quyền ghi.")
            }
            DirectoryCache.invalidateDirectory(parent.absolutePath)
            fileIndexRepository.upsertFile(newDir)
            fileIndexRepository.syncDirectoryStampOrMarkIncomplete(parent, parentMtimeBefore)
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
                val parentMtimeBefore = parent.lastModified()
                newFile.writeText(content)
                DirectoryCache.invalidateDirectory(parent.absolutePath)
                fileIndexRepository.upsertFile(newFile)
                fileIndexRepository.syncDirectoryStampOrMarkIncomplete(parent, parentMtimeBefore)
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
            val parentMtimeBefore = parent.lastModified()
            val oldMedia = MediaMutationSync.capture(context, source)
            if (!source.renameTo(destination)) {
                throw IllegalStateException("Đổi tên thất bại. Kiểm tra quyền truy cập tệp.")
            }
            MediaMutationSync.notify(context, oldMedia)
            MediaMutationSync.changed(context, destination)
            DirectoryCache.invalidateSubtree(source.absolutePath)
            DirectoryCache.invalidateDirectory(parent.absolutePath)
            FileHashCache.invalidateSubtree(source.absolutePath)
            fileIndexRepository.removeSubtree(source.absolutePath)
            val indexedOk = fileIndexRepository.upsertSubtree(destination)
            if (indexedOk) {
                fileIndexRepository.syncDirectoryStampOrMarkIncomplete(parent, parentMtimeBefore)
            } else {
                fileIndexRepository.markCoveringRootsIncomplete(parent)
            }
            destination
        }
    }

    private data class ExternalTrashSnapshot(val files: List<File>, val unresolved: Int)

    private fun externalTrashSnapshot(legacy: File): ExternalTrashSnapshot {
        val roots = volumeTrash.mountedRoots()
        val items = ArrayList<File>()
        var unresolved = 0
        for (path in trashJournal.paths()) {
            val file = File(path)
            if (file.parentFile?.canonicalFile == legacy) continue
            if (roots.any { VolumeTrashEngine.isPayload(file, it) } && file.isFile && file.canRead()) {
                items.add(file)
                if (trashJournal.lookup(file) == null) unresolved++
            } else {
                // Never prune inaccessible records: removable media may return later.
                unresolved++
            }
        }
        return ExternalTrashSnapshot(items, unresolved)
    }

    suspend fun listRecycleBin(showHidden: Boolean, sortOption: SortOption,
                           sortDirection: SortDirection): Result<List<FileItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val legacy = getTrashDirectory().canonicalFile
                val items = listDirectory(legacy, showHidden, sortOption, sortDirection, true).getOrThrow()
                val external = externalTrashSnapshot(legacy)
                val visible = items + external.files.filter { showHidden || !it.isHidden }
                    .map { it.toFileItem(skipChildCount = true) }
                check(visible.isNotEmpty() || external.unresolved == 0) {
                    "Có mục Thùng rác chưa truy cập được. Hãy kết nối lại vùng lưu trữ."
                }
                sortItems(visible, sortOption, sortDirection)
            }.onFailure { if (it is CancellationException) throw it }
        }

    suspend fun searchRecycleBin(query: String, showHidden: Boolean, sortOption: SortOption,
                             sortDirection: SortDirection, filterConfig: SearchFilterConfig): Result<List<FileItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val legacy = getTrashDirectory().canonicalFile
                val old = searchFiles(legacy, query, showHidden, sortOption, sortDirection,
                    filterConfig = filterConfig, useIndex = false).getOrThrow()
                val external = externalTrashSnapshot(legacy)
                val found = external.files.filter { showHidden || !it.isHidden }
                    .map { it.toFileItem(skipChildCount = true) }
                    .filter { AdvancedSearchUtils.matchesItem(File(it.path), it, query.trim().lowercase(Locale.ROOT), filterConfig) }
                val results = sortItems(old + found, sortOption, sortDirection).take(250)
                check(results.isNotEmpty() || external.unresolved == 0) { "Có mục Thùng rác chưa truy cập được." }
                results
            }.onFailure { if (it is CancellationException) throw it }
        }

    suspend fun moveToTrash(
        paths: Collection<String>,
        onMoved: (original: String, trashed: String) -> Unit = { _, _ -> }
    ): Result<Int> = withContext(Dispatchers.IO) {
        mutationMutex.withLock {
            runCatching {
                val trashDir = getTrashDirectory().canonicalFile
                val volumeRoots = volumeTrash.reservedRoots()
                val ioSession = SafeFileEngine.VerificationSession()
                val primaryRoot = getPrimaryRoot().canonicalFile
                val personalRoot = getPersonalSpaceRoot().canonicalFile
                var movedCount = 0
                for (path in paths.distinct()) {
                    currentCoroutineContext().ensureActive()
                    val source = File(path)
                    if (!source.exists()) continue
                    // Never interpret a prefix match as permission to delete permanently.
                    SafeFileEngine.requirePlain(source)
                    require(source.parentFile != null && source.canonicalFile != primaryRoot &&
                        source.canonicalFile != personalRoot) { "Không thể xóa thư mục gốc." }
                    require(source.canonicalFile != trashDir && !SafeFileEngine.isInside(source, trashDir) &&
                        !SafeFileEngine.isInside(trashDir, source) &&
                        !volumeTrash.isReservedContainerOrAncestor(source, volumeRoots) &&
                        !volumeTrash.isExternalPayload(source, volumeRoots)) { "Không thể chuyển Thùng rác vào chính nó." }
                    val original = source.absoluteFile
                    val diagnosticTrace = DeleteDiag.begin(context, original.absolutePath, DeleteDiag.Operation.TRASH)
                    val oldMedia = MediaMutationSync.capture(context, original)
                    DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.CAPTURED, oldMedia.size)
                    val fastTarget = volumeTrash.tryMove(original, trashJournal, volumeRoots) { stage ->
                        DeleteDiag.mark(context, diagnosticTrace, stage)
                    }
                    if (fastTarget != null) {
                        DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.RENAME_OK)
                        movedCount++
                        DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.REPORTED_OK)
                        onMoved(path, fastTarget.absolutePath)
                        DirectoryCache.invalidateSubtree(original.absolutePath)
                        FileHashCache.invalidateSubtree(original.absolutePath)
                        try {
                            DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.MEDIA_NOTIFY_BEGIN)
                            MediaMutationSync.notify(context, oldMedia, diagnosticTrace)
                            DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.MEDIA_NOTIFY_RETURNED)
                            fileIndexRepository.removeDeletedSubtree(original.absolutePath)
                            original.parentFile?.let { fileIndexRepository.markDeletionParentIncomplete(it) }
                        } catch (e: CancellationException) { throw e } catch (_: Exception) { }
                        continue
                    }
                    val target = resolveUniqueTarget(trashDir, original.name)
                    trashJournal.prepare(original, target)
                    val stage = File(trashDir.parentFile, ".trash_stage_${UUID.randomUUID()}")
                    try {
                        DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.RENAME_BEGIN)
                        if (!target.exists() && original.renameTo(target)) {
                            // Same-volume atomic rename. Keep journal identity in sync.
                            trashJournal.updateIdentity(target, target)
                            check(trashJournal.lookup(target) == original.absolutePath) { "Không xác minh được mục Thùng rác." }
                            DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.RENAME_OK)
                        } else {
                            DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.COPY_BEGIN)
                            val seal = ioSession.copyVerifiedForRemoval(original, stage) {
                                DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.COPY_SYNCED)
                            }
                            DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.COPY_HASH_VERIFIED)
                            trashJournal.updateIdentity(target, stage)
                            SafeFileEngine.publishNew(stage, target)
                            // Entire verified copy is already in trash. Do not abandon its journal on a partial delete.
                            ioSession.verifyPublishedForRemoval(original, target, seal)
                            check(trashJournal.lookup(target) == original.absolutePath) { "Không xác minh được mục Thùng rác." }
                            DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.COPY_VERIFIED)
                            DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.RAW_DELETE_BEGIN)
                            check(original.deleteRecursively()) { "Đã lưu bản sao trong Thùng rác nhưng chưa xóa hết nguồn." }
                            DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.RAW_DELETE_OK)
                        }
                        check(target.exists() && !original.exists()) { "Chưa xác nhận được thao tác chuyển vào Thùng rác." }
                        movedCount++
                        DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.REPORTED_OK)
                        onMoved(path, target.absolutePath)
                    } finally {
                        if (stage.exists()) stage.deleteRecursively()
                        if (!target.exists()) trashJournal.remove(target)
                        DirectoryCache.invalidateSubtree(original.absolutePath)
                        DirectoryCache.invalidateDirectory(trashDir.absolutePath)
                        FileHashCache.invalidateSubtree(original.absolutePath)
                    }
                    // Secondary metadata failure must not erase a successful move or undo record.
                    try {
                        DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.MEDIA_NOTIFY_BEGIN)
                        MediaMutationSync.notify(context, oldMedia, diagnosticTrace)
                        DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.MEDIA_NOTIFY_RETURNED)
                        fileIndexRepository.removeDeletedSubtree(original.absolutePath)
                        original.parentFile?.let { fileIndexRepository.markDeletionParentIncomplete(it) }
                    } catch (e: CancellationException) { throw e } catch (_: Exception) { }
                }
                check(movedCount > 0 || paths.isEmpty()) { "Không thể chuyển vào Thùng rác. Kiểm tra quyền ghi." }
                movedCount
            }.onFailure { if (it is CancellationException) throw it }
        }
    }

    /** Restore only a recorded TOP-LEVEL trash item. Never overwrite another file. */
    suspend fun restoreTrashPaths(paths: Collection<String>): Int = withContext(Dispatchers.IO) {
        mutationMutex.withLock {
            var restored = 0
            val ioSession = SafeFileEngine.VerificationSession()
            val trash = getTrashDirectory().canonicalFile
            val volumeRoots = volumeTrash.reservedRoots()
            for (path in paths.distinct()) {
                currentCoroutineContext().ensureActive()
                val source = File(path)
                val external = volumeTrash.isExternalPayload(source, volumeRoots)
                if (!source.exists() || (source.parentFile?.canonicalFile != trash && !external)) continue
                if (external && !volumeTrash.isMountedPayload(source, volumeRoots)) continue
                if (runCatching { SafeFileEngine.requirePlain(source) }.isFailure) continue
                val original = trashJournal.lookup(source) ?: continue
                val target = File(original)
                val parent = target.parentFile ?: continue
                if (target.exists() || runCatching { SafeFileEngine.requirePlain(target) }.isFailure ||
                    (!parent.isDirectory && !parent.mkdirs())) continue
                val stage = File(parent, ".restore_stage_${UUID.randomUUID()}")
                val diagnosticTrace = DeleteDiag.begin(context, target.absolutePath, DeleteDiag.Operation.RESTORE)
                try {
                    SafeFileEngine.requirePlain(target)
                    require(!SafeFileEngine.isInside(target, trash) && target != trash &&
                        !volumeTrash.isReservedContainerOrAncestor(target, volumeRoots) &&
                        !volumeTrash.isExternalPayload(target, volumeRoots))
                    // A public restore target may be recreated meanwhile; it must not
                    // be overwritten by ATOMIC_MOVE. Try an exclusive no-clobber link,
                    // then the verified stage fallback (including unsupported FUSE).
                    DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.RESTORE_LINK_BEGIN)
                    val linked = volumeTrash.tryRestoreLink(source, target)
                    if (linked) {
                        DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.RESTORE_LINK_READY)
                        check(trashJournal.lookup(source) == original &&
                            (!external || volumeTrash.isMountedPayload(source, volumeRoots))) {
                            "Vùng lưu trữ đã thay đổi."
                        }
                        volumeTrash.verifyRestoreLink(source, target)
                        DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.RAW_DELETE_BEGIN)
                        check(source.delete() && !source.exists()) { "Bản khôi phục đã lưu; vẫn còn dữ liệu trong Thùng rác." }
                        DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.RAW_DELETE_OK)
                        DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.RESTORE_LINK_OK)
                    } else {
                        DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.RESTORE_LINK_FALLBACK)
                        // Keep the legacy rename for app-internal restores only.
                        val privateRename = !external && SafeFileEngine.isInside(target, context.filesDir) &&
                            !target.exists() && source.renameTo(target)
                        if (privateRename || (external && volumeTrash.tryRestoreMove(source, target))) {
                            DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.RENAME_OK)
                        } else {
                            DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.COPY_BEGIN)
                            val seal = ioSession.copyVerifiedForRemoval(source, stage) {
                                DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.COPY_SYNCED)
                            }
                            DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.COPY_HASH_VERIFIED)
                            SafeFileEngine.publishNew(stage, target)
                            ioSession.verifyPublishedForRemoval(source, target, seal)
                            check(trashJournal.lookup(source) == original &&
                                (!external || volumeTrash.isMountedPayload(source, volumeRoots))) {
                                "Vùng lưu trữ đã thay đổi."
                            }
                            DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.COPY_VERIFIED)
                            DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.RAW_DELETE_BEGIN)
                            check(source.deleteRecursively()) { "Bản khôi phục đã lưu; vẫn còn dữ liệu trong Thùng rác." }
                            DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.RAW_DELETE_OK)
                        }
                    }
                    check(target.exists() && !source.exists() &&
                        (!external || volumeTrash.isMountedPayload(source, volumeRoots))) { "Chưa xác nhận được khôi phục." }
                    restored++
                    DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.REPORTED_OK)
                    trashJournal.remove(source)
                    if (external) volumeTrash.cleanupSlot(source, volumeRoots)
                    DirectoryCache.invalidateSubtree(source.absolutePath)
                    DirectoryCache.invalidateDirectory(parent.absolutePath)
                    FileHashCache.invalidateSubtree(target.absolutePath)
                    fileIndexRepository.syncDirectoryStampOrMarkIncomplete(parent, null)
                    DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.MEDIA_NOTIFY_BEGIN)
                    android.media.MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), null, null)
                    DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.MEDIA_NOTIFY_RETURNED)
                } catch (e: CancellationException) { throw e } catch (_: Exception) {
                    // A conflicting target or unavailable storage is left untouched for manual resolution.
                } finally {
                    if (stage.exists()) stage.deleteRecursively()
                }
            }
            restored
        }
    }

    suspend fun restoreFromTrash(moves: List<Pair<String, String>>): Int =
        restoreTrashPaths(moves.asReversed().map { it.second })

    suspend fun deleteFilesPermanently(paths: Collection<String>): Result<Int> = withContext(Dispatchers.IO) {
        mutationMutex.withLock {
        runCatching {
            var deletedCount = 0
            val primaryRoot = getPrimaryRoot().canonicalFile
            val personalRoot = getPersonalSpaceRoot().canonicalFile
            val trashRoot = getTrashDirectory().canonicalFile
            val volumeRoots = volumeTrash.reservedRoots()
            val affectedParents = LinkedHashMap<String, Pair<File, Long>>()
            for (path in paths.distinct()) {
                currentCoroutineContext().ensureActive()
                val target = File(path)
                require(target.parentFile != null && target.canonicalFile != primaryRoot &&
                    target.canonicalFile != personalRoot &&
                    target.canonicalFile != trashRoot &&
                    !SafeFileEngine.isInside(trashRoot, target) &&
                    !volumeTrash.isReservedContainerOrAncestor(target, volumeRoots)) { "Không thể xóa thư mục gốc." }
                val external = volumeTrash.isExternalPayload(target, volumeRoots)
                if (external) require(volumeTrash.isMountedPayload(target, volumeRoots) && trashJournal.lookup(target) != null) { "Không xác minh được mục Thùng rác." }
                val parentDir = target.parentFile
                val parentMtimeBefore = parentDir?.lastModified() ?: 0L
                val diagnosticTrace = DeleteDiag.begin(context, target.absolutePath, DeleteDiag.Operation.PERMANENT)
                val oldMedia = MediaMutationSync.capture(context, target)
                DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.CAPTURED, oldMedia.size)
                if (target.exists()) SafeFileEngine.validateTree(target)
                DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.RAW_DELETE_BEGIN)
                val deleted = target.exists() && target.deleteRecursively() && !target.exists() &&
                    (!external || volumeTrash.isMountedPayload(target, volumeRoots))
                DeleteDiag.mark(context, diagnosticTrace, if (deleted) DeleteDiag.Stage.RAW_DELETE_OK else DeleteDiag.Stage.RAW_DELETE_FAILED)
                DirectoryCache.invalidateSubtree(target.absolutePath)
                FileHashCache.invalidateSubtree(target.absolutePath)
                if (target.exists()) parentDir?.let { fileIndexRepository.markDeletionParentIncomplete(it) }
                if (deleted) {
                    if (target.parentFile?.canonicalFile == trashRoot || external) trashJournal.remove(target.absoluteFile)
                    if (external) volumeTrash.cleanupSlot(target, volumeRoots)
                    DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.MEDIA_NOTIFY_BEGIN)
                    MediaMutationSync.notify(context, oldMedia, diagnosticTrace)
                    DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.MEDIA_NOTIFY_RETURNED)
                    deletedCount++
                    DeleteDiag.mark(context, diagnosticTrace, DeleteDiag.Stage.REPORTED_OK)
                    fileIndexRepository.removeDeletedSubtree(target.absolutePath)
                    parentDir?.let { affectedParents.putIfAbsent(it.absolutePath, it to parentMtimeBefore) }
                }
            }
            affectedParents.values.forEach { (parent, mtimeBefore) ->
                fileIndexRepository.syncDirectoryStampOrMarkIncomplete(parent, mtimeBefore)
            }
            if (deletedCount == 0 && paths.isNotEmpty()) {
                throw IllegalStateException("Không thể xóa tệp đã chọn. Kiểm tra quyền ghi.")
            }
            deletedCount
        }.onFailure { if (it is CancellationException) throw it }
        }
    }

    suspend fun emptyTrash(): Result<Int> = withContext(Dispatchers.IO) {
        mutationMutex.withLock {
        runCatching {
            val trashDir = getTrashDirectory().canonicalFile
            val volumeRoots = volumeTrash.reservedRoots()
            val legacyItems = trashDir.listFiles() ?: error("Không thể đọc Thùng rác.")
            val external = externalTrashSnapshot(trashDir)
            check(external.unresolved == 0) { "Không thể dọn toàn bộ: có mục Thùng rác chưa truy cập hoặc chưa xác minh được." }
            val items = legacyItems.toList() + external.files
            var deleted = 0
            try {
                for (item in items) {
                    currentCoroutineContext().ensureActive()
                    SafeFileEngine.validateTree(item)
                    val isExternal = volumeTrash.isExternalPayload(item, volumeRoots)
                    if (isExternal) check(volumeTrash.isMountedPayload(item, volumeRoots) &&
                        trashJournal.lookup(item) != null) { "Vùng lưu trữ đã thay đổi." }
                    if (item.exists() && item.deleteRecursively() && !item.exists() &&
                        (!isExternal || volumeTrash.isMountedPayload(item, volumeRoots))) {
                        trashJournal.remove(item.absoluteFile)
                        volumeTrash.cleanupSlot(item, volumeRoots)
                        deleted++
                    }
                }
                check(deleted == items.size) { "Đã dọn $deleted/${items.size} mục. Một số mục chưa xóa được." }
                deleted
            } finally {
                // Even a failed or cancelled purge may have removed earlier items.
                DirectoryCache.invalidateSubtree(trashDir.absolutePath)
                FileHashCache.invalidateSubtree(trashDir.absolutePath)
            }
        }.onFailure { if (it is CancellationException) throw it }
        }
    }

    suspend fun detectPasteConflicts(
        sourcePaths: Collection<String>,
        destinationDir: File,
        operation: ClipboardOperation
    ): List<FileConflictPreview> = withContext(Dispatchers.IO) {
        if (!destinationDir.exists() || !destinationDir.isDirectory) return@withContext emptyList()
        val destCanonical = runCatching { destinationDir.canonicalPath }.getOrDefault(destinationDir.absolutePath)
        buildList {
            for (path in sourcePaths) {
                val source = File(path)
                if (!source.exists()) continue
                if (operation == ClipboardOperation.MOVE && source.parentFile?.canonicalPath == destCanonical) {
                    continue
                }
                val candidate = File(destinationDir, source.name)
                if (candidate.exists()) {
                    add(
                        FileConflictPreview(
                            sourcePath = source.absolutePath,
                            fileName = source.name,
                            isDirectory = source.isDirectory || candidate.isDirectory,
                            sourceSizeBytes = if (source.isDirectory) 0L else source.length(),
                            sourceModified = source.lastModified(),
                            existingSizeBytes = if (candidate.isDirectory) 0L else candidate.length(),
                            existingModified = candidate.lastModified()
                        )
                    )
                }
            }
        }
    }

    suspend fun pasteFiles(
        sourcePaths: Collection<String>,
        destinationDir: File,
        operation: ClipboardOperation
    ): Result<Int> = pasteFilesWithProgress(
        sourcePaths = sourcePaths,
        destinationDir = destinationDir,
        operation = operation,
        defaultConflictResolution = ConflictResolution.KEEP_BOTH
    ).map { it.processedCount }

    suspend fun pasteFilesWithProgress(
        sourcePaths: Collection<String>,
        destinationDir: File,
        operation: ClipboardOperation,
        conflictOverrides: Map<String, ConflictResolution> = emptyMap(),
        defaultConflictResolution: ConflictResolution = ConflictResolution.KEEP_BOTH,
        checkpoint: suspend () -> Unit = {},
        onProgress: ((FileOperationProgress) -> Unit)? = null
    ): Result<PasteExecutionResult> = com.example.util.PerfTrace.measure("copy_move") { withContext(Dispatchers.IO) {
        mutationMutex.withLock {
        runCatching {
            require(destinationDir.exists() && destinationDir.isDirectory) {
                "Thư mục đích không hợp lệ."
            }
            val destCanonical = destinationDir.canonicalPath
            val destMtimeBefore = destinationDir.lastModified()
            val actionTitle = if (operation == ClipboardOperation.COPY) "Đang sao chép..." else "Đang di chuyển..."

            val destDevId = runCatching { android.system.Os.stat(destinationDir.absolutePath).st_dev }.getOrNull()
            var totalBytes = 0L
            var totalItems = 0
            suspend fun measureSource(file: File) {
                currentCoroutineContext().ensureActive()
                checkpoint()
                if (!file.exists()) return
                SafeFileEngine.requirePlain(file)
                if (file.isDirectory) {
                    val children = directoryLister(file)
                        ?: throw IllegalStateException("Không thể đọc thư mục \"${file.name}\".")
                    for (child in children) {
                        measureSource(child)
                    }
                } else {
                    totalBytes += file.length().coerceAtLeast(0L)
                }
            }
            onProgress?.invoke(FileOperationProgress(title = "Đang kiểm tra dữ liệu...", isIndeterminate = true))
            sourcePaths.forEach { path ->
                val f = File(path)
                if (f.exists()) {
                    totalItems++
                    val isSameDeviceMove = operation == ClipboardOperation.MOVE &&
                        destDevId != null &&
                        runCatching { android.system.Os.stat(f.absolutePath).st_dev == destDevId }.getOrDefault(false)
                    if (!isSameDeviceMove) {
                        measureSource(f)
                    }
                }
            }

            val startTimeMs = System.currentTimeMillis()
            var bytesProcessed = 0L
            var processedCount = 0
            var skippedCount = 0
            var lastReportMs = 0L
            val buffer = ByteArray(128 * 1024)
            val ctx = currentCoroutineContext()

            fun reportProgress(currentName: String, force: Boolean = false) {
                if (onProgress == null) return
                val now = System.currentTimeMillis()
                if (!force && now - lastReportMs < 80L) return
                lastReportMs = now
                val elapsedMs = (now - startTimeMs).coerceAtLeast(1L)
                val speed = (bytesProcessed * 1000L) / elapsedMs
                onProgress(
                    FileOperationProgress(
                        title = actionTitle,
                        currentItemName = currentName,
                        processedItems = processedCount,
                        totalItems = totalItems,
                        bytesProcessed = bytesProcessed,
                        totalBytes = totalBytes,
                        speedBytesPerSec = speed
                    )
                )
            }

            suspend fun copySingleFileStreaming(srcFile: File, dstFile: File) {
                val expectedSize = srcFile.length()
                val expectedModified = srcFile.lastModified()
                val existedBefore = dstFile.exists()
                var createdFile = false
                dstFile.parentFile?.mkdirs()
                try {
                    inputStreamOpener(srcFile).use { rawIn ->
                        val input = BufferedInputStream(rawIn, buffer.size)
                        check(!existedBefore && dstFile.createNewFile()) { "Đích tạm đã tồn tại." }
                        createdFile = true
                        val rawOut = outputStreamOpener(dstFile)
                        BufferedOutputStream(rawOut, buffer.size).use { output ->
                            var read: Int
                            while (input.read(buffer).also { read = it } != -1) {
                                ctx.ensureActive()
                                checkpoint()
                                output.write(buffer, 0, read)
                                bytesProcessed += read
                                reportProgress(srcFile.name)
                            }
                            output.flush()
                            if (rawOut is java.io.FileOutputStream) rawOut.fd.sync()
                        }
                    }
                    dstFile.setLastModified(expectedModified)
                    check(dstFile.length() == expectedSize && srcFile.length() == expectedSize &&
                        srcFile.lastModified() == expectedModified) {
                        "Tệp nguồn thay đổi hoặc sao chép không đầy đủ."
                    }
                } catch (t: Throwable) {
                    if (createdFile) {
                        runCatching { dstFile.delete() }
                    }
                    throw t
                }
            }

            suspend fun copyRecursivelyStreaming(src: File, dst: File) {
                ctx.ensureActive()
                checkpoint()
                SafeFileEngine.requirePlain(src)
                require(!dst.exists()) { "Đích tạm đã tồn tại." }
                if (src.isDirectory) {
                    val directoryStamp = src.lastModified()
                    val createdDir = if (!dst.exists()) {
                        if (!dst.mkdirs()) {
                            throw IllegalStateException("Không thể tạo thư mục đích \"${dst.name}\".")
                        }
                        true
                    } else {
                        false
                    }
                    try {
                        val children = directoryLister(src)
                            ?: throw IllegalStateException("Không thể đọc thư mục \"${src.name}\".")
                        for (child in children) {
                            copyRecursivelyStreaming(child, File(dst, child.name))
                        }
                        check(src.lastModified() == directoryStamp &&
                            src.list()?.toSet() == children.map { it.name }.toSet()) { "Thư mục nguồn đã thay đổi." }
                        dst.setLastModified(directoryStamp)
                    } catch (t: Throwable) {
                        if (createdDir) {
                            runCatching { dst.deleteRecursively() }
                        }
                        throw t
                    }
                } else {
                    copySingleFileStreaming(src, dst)
                }
            }

            val actualTargets = mutableListOf<Pair<File, Boolean>>()
            val movedSources = mutableListOf<File>()
            val movedParentMtimesBefore = LinkedHashMap<String, Pair<File, Long>>()

            reportProgress(sourcePaths.firstOrNull()?.let { File(it).name }.orEmpty(), force = true)

            for (path in sourcePaths) {
                ctx.ensureActive()
                checkpoint()
                val source = File(path)
                if (!source.exists()) continue

                val sourceCanonical = source.canonicalPath
                if (source.isDirectory && (destCanonical == sourceCanonical || destCanonical.startsWith("$sourceCanonical${File.separator}"))) {
                    throw IllegalStateException("Không thể dán thư mục \"${source.name}\" vào chính nó.")
                }

                if (operation == ClipboardOperation.MOVE && source.parentFile?.canonicalPath == destCanonical) {
                    skippedCount++
                    continue
                }

                val directTarget = File(destinationDir, source.name)
                val resolution = conflictOverrides[source.absolutePath] ?: defaultConflictResolution
                val needsSafeOverwrite: Boolean

                val targetFile: File = if (directTarget.exists()) {
                    val targetCanonical = directTarget.canonicalPath
                    val isSameFile = targetCanonical == sourceCanonical
                    val sourceInsideTarget = sourceCanonical.startsWith("$targetCanonical${File.separator}")
                    when {
                        resolution == ConflictResolution.SKIP -> {
                            skippedCount++
                            continue
                        }
                        resolution == ConflictResolution.OVERWRITE && sourceInsideTarget -> {
                            throw IllegalStateException(
                                "Không thể ghi đè \"${directTarget.name}\" vì nguồn nằm bên trong thư mục đích."
                            )
                        }
                        resolution == ConflictResolution.OVERWRITE && !isSameFile -> {
                            needsSafeOverwrite = true
                            directTarget
                        }
                        else -> {
                            needsSafeOverwrite = false
                            resolveUniqueTarget(destinationDir, source.name)
                        }
                    }
                } else {
                    needsSafeOverwrite = false
                    directTarget
                }

                val oldMedia = if (operation == ClipboardOperation.MOVE) MediaMutationSync.capture(context, source) else emptyList()
                reportProgress(source.name, force = true)
                SafeFileEngine.requirePlain(source)
                SafeFileEngine.requirePlain(targetFile)
                val sourceParentStamp = source.parentFile?.lastModified() ?: 0L
                if (operation == ClipboardOperation.MOVE && !needsSafeOverwrite &&
                    !targetFile.exists() && moveRenamer(source, targetFile)) {
                    processedCount++
                    movedSources.add(source)
                    source.parentFile?.let { movedParentMtimesBefore.putIfAbsent(it.absolutePath, it to sourceParentStamp) }
                    actualTargets.add(targetFile to false)
                    bytesProcessed += if (targetFile.isDirectory) 0L else targetFile.length()
                    reportProgress(source.name, force = true)
                } else {
                    // All non-atomic paths publish from a private, unique stage. Overwrites have a durable backup journal.
                    val stage = File(destinationDir, ".tmp_paste_${UUID.randomUUID()}")
                    val srcParent = source.parentFile
                    val srcParentMtimeBefore = srcParent?.lastModified() ?: 0L
                    try {
                        copyRecursivelyStreaming(source, stage)
                        // Verify the stage before touching the old destination.
                        SafeFileEngine.verifySameTree(source, stage)
                        ctx.ensureActive()
                        swapJournal.publish(stage, targetFile, needsSafeOverwrite)
                        actualTargets.add(targetFile to needsSafeOverwrite)
                        if (operation == ClipboardOperation.MOVE) {
                            SafeFileEngine.verifySameTree(source, targetFile)
                            check(source.deleteRecursively()) { "Đã lưu bản sao đích nhưng chưa xóa hết nguồn." }
                            movedSources.add(source)
                            srcParent?.let { movedParentMtimesBefore.putIfAbsent(it.absolutePath, it to srcParentMtimeBefore) }
                        }
                        processedCount++
                    } finally {
                        if (stage.exists()) stage.deleteRecursively()
                        DirectoryCache.invalidateDirectory(destinationDir.absolutePath)
                        srcParent?.let { DirectoryCache.invalidateDirectory(it.absolutePath) }
                        FileHashCache.invalidateSubtree(targetFile.absolutePath)
                        if (!source.exists()) FileHashCache.invalidateSubtree(source.absolutePath)
                    }
                }
                if (targetFile.exists()) MediaMutationSync.changed(context, targetFile)
                if (!source.exists()) MediaMutationSync.notify(context, oldMedia)
            }

            DirectoryCache.invalidateDirectory(destinationDir.absolutePath)
            FileHashCache.invalidateSubtree(destinationDir.absolutePath)
            if (operation == ClipboardOperation.MOVE) {
                movedSources.forEach { moved ->
                    DirectoryCache.invalidateSubtree(moved.absolutePath)
                    FileHashCache.invalidateSubtree(moved.absolutePath)
                    fileIndexRepository.removeSubtree(moved.absolutePath)
                }
            }
            var allTargetsIndexed = true
            for ((actualTarget, overwritten) in actualTargets) {
                if (overwritten) {
                    fileIndexRepository.removeSubtree(actualTarget.absolutePath)
                }
                if (actualTarget.exists()) {
                    if (!fileIndexRepository.upsertSubtree(actualTarget)) {
                        allTargetsIndexed = false
                    }
                }
            }
            if (actualTargets.isNotEmpty() || movedSources.isNotEmpty()) {
                if (allTargetsIndexed) {
                    fileIndexRepository.syncDirectoryStampOrMarkIncomplete(destinationDir, destMtimeBefore)
                    movedParentMtimesBefore.values.forEach { (parent, mtimeBefore) ->
                        if (parent.canonicalPath != destCanonical) {
                            fileIndexRepository.syncDirectoryStampOrMarkIncomplete(parent, mtimeBefore)
                        }
                    }
                } else {
                    fileIndexRepository.markCoveringRootsIncomplete(destinationDir)
                    movedParentMtimesBefore.values.forEach { (parent, _) ->
                        fileIndexRepository.markCoveringRootsIncomplete(parent)
                    }
                }
            }

            PasteExecutionResult(
                processedCount = processedCount,
                skippedCount = skippedCount,
                destinationPath = destinationDir.absolutePath
            )
        }.onFailure { failure ->
            withContext(NonCancellable + Dispatchers.IO) {
                // Some earlier items in the batch may already be committed.
                (listOf(destinationDir) + sourcePaths.mapNotNull { File(it).parentFile }).distinct().forEach {
                    DirectoryCache.invalidateSubtree(it.absolutePath)
                    FileHashCache.invalidateSubtree(it.absolutePath)
                    runCatching { fileIndexRepository.markCoveringRootsIncomplete(it) }
                }
            }
            if (failure is CancellationException) throw failure
        }
        }
    } }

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
                DirectoryCache.invalidatePathAndParent(file.absolutePath)
                FileHashCache.invalidatePath(file.absolutePath)
                fileIndexRepository.upsertFile(file)
                Unit
            }
        }

    data class JunkScanResult(
        val groups: List<CleanerGroup>,
        val scannedFilesCount: Int
    )

    suspend fun scanJunkFiles(
        rootDirectory: File,
        onProgress: (Int) -> Unit = {}
    ): JunkScanResult = duplicateAndJunkScanner.scanJunkFiles(
        rootDirectory = rootDirectory,
        onProgress = onProgress
    )

    suspend fun cleanJunkPaths(paths: Collection<String>): Result<Pair<Int, Long>> =
        duplicateAndJunkScanner.cleanJunkPaths(paths).onSuccess {
            val parents = LinkedHashSet<String>()
            paths.forEach {
                DirectoryCache.invalidateSubtree(it)
                FileHashCache.invalidateSubtree(it)
                fileIndexRepository.removeSubtree(it)
                File(it).parentFile?.absolutePath?.let(parents::add)
            }
            parents.forEach { parentPath ->
                fileIndexRepository.markCoveringRootsIncomplete(File(parentPath))
            }
        }

    suspend fun scanDuplicateClusters(
        rootDirectory: File,
        showHidden: Boolean = false,
        maxVisitedDirs: Int = 2_500
    ): List<DuplicateCluster> = duplicateAndJunkScanner.scanDuplicateClusters(
        rootDirectory = rootDirectory,
        showHidden = showHidden,
        maxVisitedDirs = maxVisitedDirs
    )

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

    private fun isReservedVolumeTrashDirectory(file: File): Boolean =
        file.name == ".tepsach_trash" && volumeTrash.reservedRoots().any {
            runCatching { it.canonicalFile == file.canonicalFile }.getOrDefault(false)
        }

    private fun isRestrictedAndroidSubdir(file: File): Boolean {
        val normalized = file.absolutePath.replace('\\', '/')
        return normalized.endsWith("/Android/data") || normalized.endsWith("/Android/obb")
    }

    internal fun sortItems(
        items: List<FileItem>,
        sortOption: SortOption,
        sortDirection: SortDirection
    ): List<FileItem> {
        // Compute normalized sort keys once for large directories rather than on every comparison.
        val nameKeys = if (items.size >= 300 && sortOption in setOf(SortOption.NAME, SortOption.TYPE))
            items.associate { it.path to it.name.lowercase(Locale.ROOT) } else emptyMap()
        val typeKeys = if (items.size >= 300 && sortOption == SortOption.TYPE)
            items.associate { it.path to it.extension.lowercase(Locale.ROOT) } else emptyMap()
        val baseComparator: Comparator<FileItem> = when (sortOption) {
            SortOption.NAME -> compareBy { nameKeys[it.path] ?: it.name.lowercase(Locale.ROOT) }
            SortOption.TYPE -> compareBy<FileItem> { typeKeys[it.path] ?: it.extension.lowercase(Locale.ROOT) }
                .thenBy { nameKeys[it.path] ?: it.name.lowercase(Locale.ROOT) }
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

    suspend fun listZipEntries(zipFile: File): Result<List<ZipEntryNode>> =
        if (zipFile.extension.equals("rar", true) || PasswordArchiveHelper.isPackageArchive(zipFile)) PasswordArchiveHelper.list(zipFile)
        else if (ExtendedArchiveHelper.supports(zipFile)) ExtendedArchiveHelper.list(zipFile)
        else {
            val legacy = ZipArchiveHelper.listZipEntries(zipFile)
            if (legacy.isFailure && PasswordArchiveHelper.supports(zipFile)) PasswordArchiveHelper.list(zipFile) else legacy
        }

    suspend fun extractZip(
        zipFile: File,
        destinationDir: File,
        selectedEntryNames: Set<String>? = null,
        onProgress: ((FileOperationProgress) -> Unit)? = null,
        password: String? = null
    ): Result<Int> {
        val perfStart = com.example.util.PerfTrace.now()
        try {
        val mediaPaths = LinkedHashSet<String>()
        val extracted: (File) -> Unit = { file ->
            if (mediaPaths.size < 2048 && MediaMutationSync.isPublicMediaPath(context, file)) mediaPaths.add(file.absolutePath)
        }
        return try {
        (if (zipFile.extension.equals("rar", true) || PasswordArchiveHelper.isPackageArchive(zipFile) || (password != null && PasswordArchiveHelper.supports(zipFile)))
            PasswordArchiveHelper.extract(zipFile, destinationDir, selectedEntryNames, password, onProgress, onExtracted = extracted)
        else if (ExtendedArchiveHelper.supports(zipFile))
            ExtendedArchiveHelper.extract(zipFile, destinationDir, selectedEntryNames, onProgress, password, onExtracted = extracted)
        else ZipArchiveHelper.extractZip(
            zipFile = zipFile,
            destinationDir = destinationDir,
            verifyInsideDirectory = ::verifyInsideDirectory,
            resolveUniqueTarget = ::resolveUniqueTarget,
            selectedEntryNames = selectedEntryNames,
            onProgress = onProgress,
            onExtracted = extracted
        )).onSuccess {
            DirectoryCache.invalidateSubtree(destinationDir.absolutePath)
            fileIndexRepository.markCoveringRootsIncomplete(destinationDir)
        }.onFailure {
            fileIndexRepository.markCoveringRootsIncomplete(destinationDir)
        }
        } finally {
            withContext(Dispatchers.IO + kotlinx.coroutines.NonCancellable) {
                MediaMutationSync.notify(context, mediaPaths)
            }
        }
        } finally {
            com.example.util.PerfTrace.record("extract", perfStart)
        }
    }

    suspend fun extractZipEntryForPreview(
        zipFile: File,
        entryName: String,
        password: String? = null
    ): Result<File> = if (zipFile.extension.equals("rar", true) || PasswordArchiveHelper.isPackageArchive(zipFile) || (password != null && PasswordArchiveHelper.supports(zipFile)))
        PasswordArchiveHelper.preview(zipFile, entryName, context.cacheDir, password)
    else if (ExtendedArchiveHelper.supports(zipFile))
        ExtendedArchiveHelper.preview(zipFile, entryName, context.cacheDir, password)
    else ZipArchiveHelper.extractEntryToTempFile(
        zipFile = zipFile,
        entryName = entryName,
        cacheRootDir = context.cacheDir,
        verifyInsideDirectory = ::verifyInsideDirectory
    )

    suspend fun compressToZip(
        sourcePaths: Collection<String>,
        rawZipName: String,
        destinationDir: File,
        onProgress: ((FileOperationProgress) -> Unit)? = null
    ): Result<File> {
        val perfStart = com.example.util.PerfTrace.now()
        try {
        val destMtimeBefore = destinationDir.lastModified()
        return ZipArchiveHelper.compressToZip(
            sourcePaths = sourcePaths,
            rawZipName = rawZipName,
            destinationDir = destinationDir,
            validateFileName = ::validateFileName,
            resolveUniqueTarget = ::resolveUniqueTarget,
            onProgress = onProgress
        ).onSuccess { outZip ->
            DirectoryCache.invalidateDirectory(destinationDir.absolutePath)
            fileIndexRepository.upsertFile(outZip)
            fileIndexRepository.syncDirectoryStampOrMarkIncomplete(destinationDir, destMtimeBefore)
        }.onFailure {
            fileIndexRepository.markCoveringRootsIncomplete(destinationDir)
        }
        } finally {
            com.example.util.PerfTrace.record("compress", perfStart)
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

                val parentMtimesBefore = LinkedHashMap<String, Pair<File, Long>>()
                activePairs.forEach { (src, _, _) ->
                    src.parentFile?.let { parent ->
                        parentMtimesBefore.putIfAbsent(parent.absolutePath, parent to parent.lastModified())
                    }
                }

                val oldMedia = activePairs.flatMap { (src, _, _) -> MediaMutationSync.capture(context, src) }.take(2048)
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
                    MediaMutationSync.notify(context, oldMedia)
                    activePairs.forEach { (_, _, target) -> MediaMutationSync.changed(context, target) }
                    activePairs.forEach { (src, _, target) ->
                        DirectoryCache.invalidateSubtree(src.absolutePath)
                        DirectoryCache.invalidateSubtree(target.absolutePath)
                        FileHashCache.invalidateSubtree(src.absolutePath)
                        FileHashCache.invalidateSubtree(target.absolutePath)
                        fileIndexRepository.removeSubtree(src.absolutePath)
                    }
                    val incompleteParents = HashSet<String>()
                    activePairs.forEach { (_, _, target) ->
                        if (!fileIndexRepository.upsertSubtree(target)) {
                            target.parentFile?.absolutePath?.let(incompleteParents::add)
                        }
                    }
                    parentMtimesBefore.forEach { (parentPath, pair) ->
                        val (parent, mtimeBefore) = pair
                        if (parentPath in incompleteParents) {
                            fileIndexRepository.markCoveringRootsIncomplete(parent)
                        } else {
                            fileIndexRepository.syncDirectoryStampOrMarkIncomplete(parent, mtimeBefore)
                        }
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
            }.onFailure { if (it is CancellationException) throw it }
        }

    fun buildFileItem(path: String, includeChildCount: Boolean = true): FileItem? {
        val file = File(path)
        return if (file.exists()) file.toFileItem(skipChildCount = !includeChildCount) else null
    }

    private fun File.toFileItem(
        skipChildCount: Boolean = true,
        precomputedIsDir: Boolean? = null,
        cachedName: String? = null
    ): FileItem {
        val isDir = precomputedIsDir ?: isDirectory
        val rawName = cachedName ?: name
        val readable = canRead()
        val writable = canWrite()
        val ext = if (isDir) "" else rawName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val mime = FileIntents.resolveMimeType(isDir, ext)
        val children = when {
            !isDir -> 0
            skipChildCount -> -1
            readable -> list()?.size ?: 0
            else -> 0
        }
        val permLabel = buildString(3) {
            append(if (isDir) 'd' else '-')
            append(if (readable) 'r' else '-')
            append(if (writable) 'w' else '-')
        }
        return FileItem(
            path = absolutePath,
            name = rawName.ifBlank { absolutePath },
            isDirectory = isDir,
            sizeBytes = if (isDir) 0L else length(),
            lastModified = lastModified(),
            childCount = children,
            extension = ext,
            mimeType = mime,
            category = FileCategory.fromFile(isDir, ext, mime),
            isHidden = rawName.startsWith(".") || isHidden,
            canRead = readable,
            canWrite = writable,
            permissionsLabel = permLabel
        )
    }
}
