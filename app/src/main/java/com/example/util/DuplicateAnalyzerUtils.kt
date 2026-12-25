package com.example.util

import com.example.model.AnalyzeFilter
import com.example.model.CleanerCategory
import com.example.model.CleanerGroup
import com.example.model.CleanerItem
import com.example.model.ComprehensiveStorageAnalysis
import com.example.model.DuplicateCluster
import com.example.model.DuplicateKeepRule
import com.example.model.DuplicateMediaFilter
import com.example.model.DuplicateSortOption
import com.example.model.FileCategory
import java.io.File
import java.util.Locale

object DuplicateAnalyzerUtils {

    private val COPY_SUFFIX_REGEX = Regex(
        pattern = """(\s*[-_]\s*copy|\s*\(\d+\)|\s+copy(\s+\d+)?|\s*bản sao(\s+\d+)?)+$""",
        option = RegexOption.IGNORE_CASE
    )

    private val PREFERRED_FOLDER_MARKERS = listOf(
        "/dcim/camera",
        "/dcim/",
        "/pictures/",
        "/music/",
        "/documents/",
        "/movies/",
        "/videos/"
    )

    private val SECONDARY_FOLDER_MARKERS = listOf(
        "/download/",
        "/downloads/",
        "/screenshots/",
        "/screenshot/",
        "/temp/",
        "/cache/",
        "/whatsapp/",
        "/zalo/",
        "/telegram/"
    )

    fun chooseKeeper(items: List<CleanerItem>, rule: DuplicateKeepRule): CleanerItem {
        require(items.isNotEmpty()) { "Cluster items must not be empty" }
        return when (rule) {
            DuplicateKeepRule.OLDEST -> items.minWith(
                compareBy<CleanerItem> { it.lastModified }
                    .thenBy { it.path.length }
                    .thenBy { it.path }
            )

            DuplicateKeepRule.NEWEST -> items.maxWith(
                compareBy<CleanerItem> { it.lastModified }
                    .thenByDescending { it.path.length }
                    .thenByDescending { it.path }
            )

            DuplicateKeepRule.SHORTEST_NAME -> items.minWith(
                compareBy<CleanerItem> { if (looksLikeCopyName(it.name)) 1 else 0 }
                    .thenBy { it.name.length }
                    .thenBy { it.lastModified }
                    .thenBy { it.path }
            )

            DuplicateKeepRule.MAIN_FOLDER -> items.minWith(
                compareBy<CleanerItem> { folderPriorityRank(it.parentPath) }
                    .thenBy { if (looksLikeCopyName(it.name)) 1 else 0 }
                    .thenBy { it.lastModified }
                    .thenBy { it.path }
            )
        }
    }

    /**
     * Returns the set of file paths recommended for removal under [rule],
     * strictly skipping any path present in [protectedPaths].
     */
    fun computeAutoSelectedPaths(
        clusters: List<DuplicateCluster>,
        rule: DuplicateKeepRule,
        protectedPaths: Set<String> = emptySet()
    ): Set<String> {
        val result = LinkedHashSet<String>()
        for (cluster in clusters) {
            if (cluster.items.size < 2) continue
            val keeper = chooseKeeper(cluster.items, rule)
            // If user manually protected some items, still respect all protected paths
            for (item in cluster.items) {
                if (item.path == keeper.path) continue
                if (item.path in protectedPaths) continue
                result.add(item.path)
            }
        }
        return result
    }

    fun looksLikeCopyName(fileName: String): Boolean {
        val dot = fileName.lastIndexOf('.')
        val base = if (dot > 0) fileName.substring(0, dot) else fileName
        return COPY_SUFFIX_REGEX.containsMatchIn(base.trim())
    }

    fun folderPriorityRank(parentPath: String): Int {
        val normalized = parentPath.replace('\\', '/').lowercase(Locale.ROOT) + "/"
        if (SECONDARY_FOLDER_MARKERS.any { normalized.contains(it) }) return 2
        if (PREFERRED_FOLDER_MARKERS.any { normalized.contains(it) }) return 0
        return 1
    }

    fun matchesMediaFilter(fileName: String, filter: DuplicateMediaFilter): Boolean {
        if (filter == DuplicateMediaFilter.ALL) return true
        val ext = File(fileName).extension.lowercase(Locale.ROOT)
        val cat = FileCategory.fromFile(false, ext, null)
        return when (filter) {
            DuplicateMediaFilter.ALL -> true
            DuplicateMediaFilter.IMAGES -> cat == FileCategory.IMAGE
            DuplicateMediaFilter.VIDEOS -> cat == FileCategory.VIDEO
            DuplicateMediaFilter.AUDIO -> cat == FileCategory.AUDIO
            DuplicateMediaFilter.DOCUMENTS -> cat == FileCategory.DOCUMENT
            DuplicateMediaFilter.APPS -> cat == FileCategory.APK
        }
    }

    fun filterAndSortClusters(
        clusters: List<DuplicateCluster>,
        mediaFilter: DuplicateMediaFilter,
        query: String,
        sortOption: DuplicateSortOption
    ): List<DuplicateCluster> {
        val normalizedQuery = query.trim().lowercase(Locale.ROOT)
        val filtered = clusters.filter { cluster ->
            val mediaOk = matchesMediaFilter(cluster.originalFileName, mediaFilter) ||
                cluster.items.any { matchesMediaFilter(it.name, mediaFilter) }
            if (!mediaOk) return@filter false
            if (normalizedQuery.isEmpty()) return@filter true
            cluster.originalFileName.lowercase(Locale.ROOT).contains(normalizedQuery) ||
                cluster.signatureShort.lowercase(Locale.ROOT).contains(normalizedQuery) ||
                cluster.items.any {
                    it.name.lowercase(Locale.ROOT).contains(normalizedQuery) ||
                        it.parentPath.lowercase(Locale.ROOT).contains(normalizedQuery)
                }
        }

        return when (sortOption) {
            DuplicateSortOption.RECLAIMABLE_DESC -> filtered.sortedWith(
                compareByDescending<DuplicateCluster> { it.reclaimableBytes }
                    .thenByDescending { it.items.size }
                    .thenBy { it.originalFileName.lowercase(Locale.ROOT) }
            )

            DuplicateSortOption.COUNT_DESC -> filtered.sortedWith(
                compareByDescending<DuplicateCluster> { it.items.size }
                    .thenByDescending { it.reclaimableBytes }
                    .thenBy { it.originalFileName.lowercase(Locale.ROOT) }
            )

            DuplicateSortOption.NEWEST_FIRST -> filtered.sortedWith(
                compareByDescending<DuplicateCluster> { cluster ->
                    cluster.items.maxOfOrNull { it.lastModified } ?: 0L
                }.thenByDescending { it.reclaimableBytes }
            )
        }
    }

    /**
     * Immediately removes [deletedPaths] from [clusters] without re-scanning storage.
     * Clusters with fewer than 2 surviving items are dropped. If the original copy was
     * deleted, the oldest surviving file is safely promoted as the new original.
     */
    fun pruneDuplicateClusters(
        clusters: List<DuplicateCluster>,
        deletedPaths: Set<String>
    ): List<DuplicateCluster> {
        if (deletedPaths.isEmpty() || clusters.isEmpty()) return clusters
        return clusters.mapNotNull { cluster ->
            val remaining = cluster.items.filterNot { it.path in deletedPaths }
            if (remaining.size < 2) return@mapNotNull null
            if (remaining.size == cluster.items.size) return@mapNotNull cluster

            val sorted = remaining.sortedWith(
                compareBy<CleanerItem> { it.lastModified }
                    .thenBy { it.path.length }
                    .thenBy { it.path }
            )
            val newOriginal = sorted.first()
            val originalChanged = newOriginal.path != cluster.originalFilePath
            val shortHash = cluster.signatureShort

            val updatedItems = sorted.mapIndexed { index, item ->
                val isOrig = index == 0
                val updatedReason = if (!originalChanged && item.isOriginalCopy == isOrig) {
                    item.duplicateReason
                } else if (isOrig) {
                    "Bản gốc lâu đời nhất — được giữ lại an toàn (SHA-256: $shortHash)"
                } else if (item.name.equals(newOriginal.name, ignoreCase = true)) {
                    "Cùng tên & trùng 100% nội dung SHA-256 ($shortHash) với \"${newOriginal.name}\""
                } else {
                    "Khác tên nhưng trùng 100% nội dung SHA-256 ($shortHash) với \"${newOriginal.name}\""
                }
                item.copy(
                    isOriginalCopy = isOrig,
                    duplicateReason = updatedReason
                )
            }

            cluster.copy(
                originalFileName = newOriginal.name,
                originalFilePath = newOriginal.path,
                items = updatedItems
            )
        }
    }

    /**
     * Immediately removes [deletedPaths] from a cached [ComprehensiveStorageAnalysis] so the UI
     * responds instantaneously after deletion. Background storage stats reconcile exact disk totals.
     */
    fun pruneAnalysisAfterDeletion(
        analysis: ComprehensiveStorageAnalysis,
        deletedPaths: Set<String>,
        permanent: Boolean
    ): ComprehensiveStorageAnalysis {
        if (deletedPaths.isEmpty()) return analysis

        val deletedSizeByPath = LinkedHashMap<String, Long>()
        analysis.duplicateClusters.forEach { cluster ->
            cluster.items.forEach { item ->
                if (item.path in deletedPaths) {
                    deletedSizeByPath.putIfAbsent(item.path, item.sizeBytes)
                }
            }
        }
        analysis.largeFiles.forEach { item ->
            if (item.path in deletedPaths) {
                deletedSizeByPath.putIfAbsent(item.path, item.sizeBytes)
            }
        }
        analysis.recentFiles.forEach { item ->
            if (item.path in deletedPaths) {
                deletedSizeByPath.putIfAbsent(item.path, item.sizeBytes)
            }
        }

        val prunedClusters = pruneDuplicateClusters(analysis.duplicateClusters, deletedPaths)
        val prunedLarge = analysis.largeFiles.filterNot { it.path in deletedPaths }
        val prunedRecent = analysis.recentFiles.filterNot { it.path in deletedPaths }
        val prunedEmpty = analysis.emptyFolders.filterNot { it.path in deletedPaths }

        val totalRemovedBytes = deletedSizeByPath.values.sum()
        val prunedFolderStats = if (deletedSizeByPath.isEmpty() || analysis.folderStats.isEmpty()) {
            analysis.folderStats
        } else {
            analysis.folderStats.map { stat ->
                val normalizedStatPath = stat.path.replace('\\', '/').trimEnd('/') + "/"
                var removedInFolder = 0L
                var removedCountInFolder = 0
                deletedSizeByPath.forEach { (deletedPath, size) ->
                    val normalizedDeleted = deletedPath.replace('\\', '/')
                    if (normalizedDeleted == stat.path.replace('\\', '/') ||
                        normalizedDeleted.startsWith(normalizedStatPath)
                    ) {
                        removedInFolder += size
                        removedCountInFolder++
                    }
                }
                if (removedInFolder == 0L && removedCountInFolder == 0) {
                    stat
                } else {
                    stat.copy(
                        sizeBytes = (stat.sizeBytes - removedInFolder).coerceAtLeast(0L),
                        itemCount = (stat.itemCount - removedCountInFolder).coerceAtLeast(0)
                    )
                }
            }
        }

        val baseOverview = analysis.overview
        val updatedUsedStorage = if (permanent) {
            (baseOverview.usedStorageBytes - totalRemovedBytes).coerceAtLeast(0L)
        } else {
            baseOverview.usedStorageBytes
        }

        val updatedOverview = when (analysis.filter) {
            AnalyzeFilter.DUPLICATES -> baseOverview.copy(
                usedStorageBytes = updatedUsedStorage,
                filteredBytes = prunedClusters.sumOf { it.reclaimableBytes },
                filteredFileCount = prunedClusters.sumOf { it.redundantItems.size }
            )

            AnalyzeFilter.INTERNAL -> baseOverview.copy(
                usedStorageBytes = updatedUsedStorage,
                filteredBytes = updatedUsedStorage,
                filteredFileCount = prunedLarge.size + prunedRecent.size
            )

            else -> baseOverview.copy(
                usedStorageBytes = updatedUsedStorage,
                filteredBytes = (baseOverview.filteredBytes - totalRemovedBytes).coerceAtLeast(0L),
                filteredFileCount = (baseOverview.filteredFileCount - deletedSizeByPath.size).coerceAtLeast(0)
            )
        }

        return analysis.copy(
            overview = updatedOverview,
            folderStats = prunedFolderStats,
            largeFiles = prunedLarge,
            recentFiles = prunedRecent,
            emptyFolders = prunedEmpty,
            duplicateClusters = prunedClusters
        )
    }

    /**
     * Immediately removes [deletedPaths] from Cleaner groups, promoting surviving duplicate originals.
     */
    fun pruneCleanerGroups(
        groups: List<CleanerGroup>,
        deletedPaths: Set<String>
    ): List<CleanerGroup> {
        if (deletedPaths.isEmpty() || groups.isEmpty()) return groups
        return groups.mapNotNull { group ->
            if (group.category == CleanerCategory.DUPLICATE_FILES) {
                val remainingClusters = pruneDuplicateClusters(group.duplicateClusters, deletedPaths)
                val remainingRedundant = remainingClusters.flatMap { it.redundantItems }
                if (remainingRedundant.isEmpty()) {
                    null
                } else {
                    group.copy(
                        items = remainingRedundant,
                        duplicateClusters = remainingClusters
                    )
                }
            } else {
                val remainingItems = group.items.filterNot { it.path in deletedPaths }
                if (remainingItems.isEmpty()) null else group.copy(items = remainingItems)
            }
        }
    }
}
