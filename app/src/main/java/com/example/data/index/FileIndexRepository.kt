package com.example.data.index

import android.content.Context
import com.example.model.FileCategory
import com.example.model.FileItem
import com.example.model.SearchDateFilter
import com.example.model.SearchFilterConfig
import com.example.model.SearchSizeFilter
import com.example.util.FileIntents
import com.example.util.VietnameseTextNormalizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Repository for incremental, non-blocking local file indexing and FTS4 search.
 * Index is a rebuildable acceleration cache; direct filesystem search remains available as fallback.
 */
class FileIndexRepository(
    context: Context,
    private val dao: FileIndexDao = FileIndexDatabase.getInstance(context).fileIndexDao(),
    private val isRestrictedSubdir: (File) -> Boolean = { file ->
        val normalized = file.absolutePath.replace('\\', '/')
        normalized.endsWith("/Android/data") || normalized.endsWith("/Android/obb")
    },
    private val nowMsProvider: () -> Long = { System.currentTimeMillis() },
    private val indexFreshnessMs: Long = DEFAULT_INDEX_FRESHNESS_MS,
    private val directoryLister: (File) -> Array<File>? = { it.listFiles() }
) {

    data class IndexStats(
        val visitedDirs: Int,
        val upsertedCount: Int,
        val deletedCount: Int,
        val isComplete: Boolean = false
    )

    /** Indexed snapshot only; callers must not treat this as a live filesystem listing. */
    suspend fun indexedDirectoryPage(parent: File, showHidden: Boolean, afterId: Long = 0L,
                                     limit: Int = 100): List<IndexedFileEntity> = withContext(Dispatchers.IO) {
        dao.directoryPage(normalizePath(parent.absolutePath), showHidden, afterId, limit.coerceIn(1, 500))
    }

    /** Null means the snapshot cannot be trusted; callers must fall back to the live filesystem. */
    suspend fun freshIndexedDirectoryPage(parent: File, showHidden: Boolean, afterId: Long = 0L,
                                          limit: Int = 300): List<IndexedFileEntity>? = withContext(Dispatchers.IO) {
        val stamp = parent.lastModified()
        if (!isIndexCompleteAndFresh(parent)) return@withContext null
        val page = indexedDirectoryPage(parent, showHidden, afterId, limit)
        if (parent.lastModified() != stamp || !isIndexCompleteAndFresh(parent)) null else page
    }

    val indexedFileCount: Flow<Int> = dao.observeTotalCount()

    suspend fun hasIndexForRoot(rootDirectory: File): Boolean = withContext(Dispatchers.IO) {
        isIndexCompleteAndFresh(rootDirectory)
    }

    suspend fun isIndexCompleteAndFresh(rootDirectory: File): Boolean = withContext(Dispatchers.IO) {
        if (!rootDirectory.exists() || !rootDirectory.canRead()) return@withContext false
        val requestedPath = normalizePath(rootDirectory.absolutePath)
        val covering = runCatching {
            dao.findCoveringCompleteRoot(requestedPath, File.separator)
        }.getOrNull() ?: return@withContext false

        if (!covering.isComplete || covering.completedAtMs <= 0L) return@withContext false
        val ageMs = nowMsProvider() - covering.completedAtMs
        if (ageMs < 0L || ageMs > indexFreshnessMs) return@withContext false

        val coveringDir = File(covering.rootPath)
        if (!coveringDir.exists()) return@withContext false
        val currentCoveringMtime = coveringDir.lastModified()
        if (covering.rootLastModifiedMs <= 0L || currentCoveringMtime <= 0L ||
            currentCoveringMtime != covering.rootLastModifiedMs
        ) {
            return@withContext false
        }

        if (covering.rootPath != requestedPath) {
            val recordedSubMtime = runCatching {
                dao.getLastModifiedForPath(requestedPath)
            }.getOrNull() ?: return@withContext false
            val currentSubMtime = rootDirectory.lastModified()
            if (recordedSubMtime <= 0L || currentSubMtime <= 0L ||
                currentSubMtime != recordedSubMtime
            ) {
                return@withContext false
            }
        }
        true
    }

    /**
     * Incrementally indexes files under [rootDirectory]. Unchanged entries (matching size & mtime)
     * are skipped without rewriting to SQLite.
     */
    suspend fun indexDirectoryTree(
        rootDirectory: File,
        storageId: String = "primary",
        maxDirs: Int = DEFAULT_MAX_DIRS
    ): IndexStats = withContext(Dispatchers.IO) {
        val rootPath = normalizePath(rootDirectory.absolutePath)
        if (!rootDirectory.exists() || !rootDirectory.canRead()) {
            runCatching {
                dao.upsertRootState(
                    IndexedRootEntity(
                        rootPath = rootPath,
                        isComplete = false,
                        completedAtMs = 0L,
                        rootLastModifiedMs = 0L
                    )
                )
            }
            return@withContext IndexStats(0, 0, 0, isComplete = false)
        }
        // Mark incomplete immediately so any concurrent or interrupted run never serves partial results.
        runCatching {
            dao.upsertRootState(
                IndexedRootEntity(
                    rootPath = rootPath,
                    isComplete = false,
                    completedAtMs = 0L,
                    rootLastModifiedMs = 0L
                )
            )
        }
        val rootMtimeAtStart = rootDirectory.lastModified()
        val queue = ArrayDeque<File>()
        queue.add(rootDirectory)
        var visitedDirs = 0
        var upserted = 0
        var deleted = 0
        var completedFully = true

        try {
            while (queue.isNotEmpty() && visitedDirs < maxDirs) {
                currentCoroutineContext().ensureActive()
                val dir = queue.removeFirst()
                if (isRestrictedSubdir(dir) || isTrashDirectory(dir)) continue
                visitedDirs++

                val parentPath = normalizePath(dir.absolutePath)
                val children = directoryLister(dir)
                if (children == null) {
                    completedFully = false
                    continue
                }
                val existingStamps = dao.getStampsForParent(parentPath).associateBy { it.path }
                val batch = ArrayList<IndexedFileEntity>(children.size)
                val seenChildPaths = ArrayList<String>(children.size)

                for (child in children) {
                    currentCoroutineContext().ensureActive()
                    val name = child.name
                    if (isRestrictedSubdir(child) || isTrashDirectoryName(name)) continue

                    val childPath = normalizePath(child.absolutePath)
                    seenChildPaths.add(childPath)
                    val isDir = child.isDirectory
                    if (isDir) {
                        if (child.canRead()) {
                            queue.add(child)
                        } else {
                            completedFully = false
                        }
                    }

                    val sizeBytes = if (isDir) 0L else child.length()
                    val lastModified = child.lastModified()
                    val stamp = existingStamps[childPath]
                    if (stamp != null && stamp.sizeBytes == sizeBytes && stamp.lastModified == lastModified) {
                        continue
                    }

                    batch.add(
                        buildEntity(
                            path = childPath,
                            parentPath = parentPath,
                            name = name,
                            isDirectory = isDir,
                            sizeBytes = sizeBytes,
                            lastModified = lastModified,
                            isHidden = name.startsWith(".") || child.isHidden,
                            storageId = storageId
                        )
                    )
                    if (batch.size >= UPSERT_BATCH_SIZE) {
                        dao.upsertAll(batch)
                        upserted += batch.size
                        batch.clear()
                    }
                }

                if (batch.isNotEmpty()) {
                    dao.upsertAll(batch)
                    upserted += batch.size
                }

                val seenSet = seenChildPaths.toHashSet()
                for (stale in existingStamps.keys.filter { it !in seenSet }) {
                    currentCoroutineContext().ensureActive()
                    dao.deleteSubtree(stale, "$stale${File.separator}%")
                    deleted++
                }
            }
            if (queue.isNotEmpty()) {
                completedFully = false
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            completedFully = false
            // Keep index resilient; direct search fallback remains active.
        }

        if (rootDirectory.lastModified() != rootMtimeAtStart) completedFully = false
        if (completedFully) {
            runCatching {
                dao.upsertRootState(
                    IndexedRootEntity(
                        rootPath = rootPath,
                        isComplete = true,
                        completedAtMs = nowMsProvider(),
                        rootLastModifiedMs = rootMtimeAtStart
                    )
                )
            }
        }
        IndexStats(visitedDirs, upserted, deleted, isComplete = completedFully)
    }

    /**
     * Queries the local index using FTS4 prefix matching with diacritic-insensitive substring
     * fallback. Returns null unless the directory has a COMPLETE and FRESH index, so callers
     * fall back to direct disk scan.
     */
    suspend fun searchIndexed(
        rootDirectory: File,
        query: String,
        showHidden: Boolean,
        filterConfig: SearchFilterConfig,
        limit: Int = 250,
        offset: Int = 0
    ): List<FileItem>? = withContext(Dispatchers.IO) {
        if (filterConfig.searchInContent) return@withContext null
        if (!isIndexCompleteAndFresh(rootDirectory)) return@withContext null
        val rootPath = normalizePath(rootDirectory.absolutePath)
        val rootPrefix = "$rootPath${File.separator}%"

        val trimmed = query.trim()
        val normalizedQuery = VietnameseTextNormalizer.normalize(trimmed)
        val categoryName = filterConfig.category?.name
        val minSize = filterConfig.sizeFilter.takeIf { it != SearchSizeFilter.ALL }?.minBytes
        val maxSize = filterConfig.sizeFilter.takeIf { it != SearchSizeFilter.ALL }?.maxBytes
        val minModified = filterConfig.dateFilter
            .takeIf { it != SearchDateFilter.ALL }
            ?.maxAgeMillis
            ?.let { System.currentTimeMillis() - it }

        val results = LinkedHashMap<String, IndexedFileEntity>()
        try {
            if (trimmed.isNotEmpty()) {
                val ftsQuery = VietnameseTextNormalizer.toFtsPrefixQuery(trimmed)
                if (ftsQuery != null) {
                    val ftsRows = dao.searchByFts(
                        ftsQuery = ftsQuery,
                        rootPrefix = rootPrefix,
                        showHidden = showHidden,
                        category = categoryName,
                        minSize = minSize,
                        maxSize = maxSize,
                        minModified = minModified,
                        limit = limit,
                        offset = offset
                    )
                    for (row in ftsRows) {
                        results[row.path] = row
                    }
                }
            }
            // Supplement with substring/extension search for partial-infix queries like "report" in "myreport.pdf".
            if (results.size < limit) {
                val subRows = dao.searchBySubstring(
                    rootPrefix = rootPrefix,
                    normalizedQuery = normalizedQuery,
                    likeQuery = "%$normalizedQuery%",
                    showHidden = showHidden,
                    category = categoryName,
                    minSize = minSize,
                    maxSize = maxSize,
                    minModified = minModified,
                    limit = limit,
                    offset = offset
                )
                for (row in subRows) {
                    if (results.size >= limit) break
                    results.putIfAbsent(row.path, row)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            return@withContext null
        }

        results.values.map(::toFileItem)
    }

    suspend fun upsertFile(file: File, storageId: String = "primary") = withContext(Dispatchers.IO) {
        if (isRestrictedSubdir(file) || isTrashDirectory(file)) return@withContext
        runCatching {
            if (!file.exists()) {
                dao.deleteByPath(normalizePath(file.absolutePath))
                return@withContext
            }
            val normalized = normalizePath(file.absolutePath)
            val parent = normalizePath(file.parent ?: File.separator)
            val name = file.name
            val isDir = file.isDirectory
            dao.upsertOne(
                buildEntity(
                    path = normalized,
                    parentPath = parent,
                    name = name,
                    isDirectory = isDir,
                    sizeBytes = if (isDir) 0L else file.length(),
                    lastModified = file.lastModified(),
                    isHidden = name.startsWith(".") || file.isHidden,
                    storageId = storageId
                )
            )
        }
    }

    suspend fun upsertSubtree(target: File, storageId: String = "primary"): Boolean =
        withContext(Dispatchers.IO) {
            if (isRestrictedSubdir(target) || isTrashDirectory(target)) return@withContext true
            val targetPath = normalizePath(target.absolutePath)
            if (!target.exists()) {
                runCatching { dao.deleteSubtree(targetPath, "$targetPath${File.separator}%") }
                return@withContext true
            }
            var completedFully = true
            try {
                upsertFile(target, storageId)
                if (!target.isDirectory) return@withContext true

                val queue = ArrayDeque<File>()
                queue.add(target)
                while (queue.isNotEmpty()) {
                    currentCoroutineContext().ensureActive()
                    val dir = queue.removeFirst()
                    if (isRestrictedSubdir(dir) || isTrashDirectory(dir)) continue

                    val parentPath = normalizePath(dir.absolutePath)
                    val children = directoryLister(dir)
                    if (children == null) {
                        completedFully = false
                        continue
                    }

                    val existingStamps = dao.getStampsForParent(parentPath).associateBy { it.path }
                    val batch = ArrayList<IndexedFileEntity>(children.size)
                    val seenChildPaths = ArrayList<String>(children.size)

                    for (child in children) {
                        currentCoroutineContext().ensureActive()
                        val name = child.name
                        if (isRestrictedSubdir(child) || isTrashDirectoryName(name)) continue

                        val childPath = normalizePath(child.absolutePath)
                        seenChildPaths.add(childPath)
                        val isDir = child.isDirectory
                        if (isDir) {
                            if (child.canRead()) {
                                queue.add(child)
                            } else {
                                completedFully = false
                            }
                        }

                        val sizeBytes = if (isDir) 0L else child.length()
                        val lastModified = child.lastModified()
                        val stamp = existingStamps[childPath]
                        if (stamp != null && stamp.sizeBytes == sizeBytes && stamp.lastModified == lastModified) {
                            continue
                        }

                        batch.add(
                            buildEntity(
                                path = childPath,
                                parentPath = parentPath,
                                name = name,
                                isDirectory = isDir,
                                sizeBytes = sizeBytes,
                                lastModified = lastModified,
                                isHidden = name.startsWith(".") || child.isHidden,
                                storageId = storageId
                            )
                        )
                        if (batch.size >= UPSERT_BATCH_SIZE) {
                            dao.upsertAll(batch)
                            batch.clear()
                        }
                    }

                    if (batch.isNotEmpty()) {
                        dao.upsertAll(batch)
                    }

                    val seenSet = seenChildPaths.toHashSet()
                    for (stale in existingStamps.keys.filter { it !in seenSet }) {
                        currentCoroutineContext().ensureActive()
                        dao.deleteSubtree(stale, "$stale${File.separator}%")
                    }
                }
            } catch (ce: CancellationException) {
                runCatching { dao.markAffectedRootsIncomplete(targetPath, File.separator) }
                throw ce
            } catch (_: Throwable) {
                completedFully = false
            }

            if (!completedFully) {
                runCatching { dao.markAffectedRootsIncomplete(targetPath, File.separator) }
            }
            completedFully
        }

    /** Reconcile direct children only after a visible-directory change. Do not certify a whole
     * subtree as fresh: unseen descendant changes must still fall back to live search. */
    suspend fun reconcileObservedDirectory(directory: File) = withContext(Dispatchers.IO) {
        val path = normalizePath(directory.absolutePath)
        dao.markAffectedRootsIncomplete(path, File.separator)
        if (!directory.isDirectory || !directory.canRead() || isRestrictedSubdir(directory) || isTrashDirectory(directory)) return@withContext
        val children = directoryLister(directory) ?: return@withContext
        if (children.size > 15_000) return@withContext
        val old = dao.getStampsForParent(path).associateBy { it.path }
        val seen = HashSet<String>()
        val batch = ArrayList<IndexedFileEntity>(UPSERT_BATCH_SIZE)
        for (child in children) {
            currentCoroutineContext().ensureActive()
            if (isRestrictedSubdir(child) || isTrashDirectory(child)) continue
            val childPath = normalizePath(child.absolutePath)
            seen.add(childPath)
            val folder = child.isDirectory
            val size = if (folder) 0L else child.length()
            val modified = child.lastModified()
            val previous = old[childPath]
            if (previous != null && previous.sizeBytes == size && previous.lastModified == modified) continue
            batch.add(buildEntity(childPath, path, child.name, folder, size, modified,
                child.name.startsWith(".") || child.isHidden, "primary"))
            if (batch.size >= UPSERT_BATCH_SIZE) { dao.upsertAll(batch); batch.clear() }
        }
        if (batch.isNotEmpty()) dao.upsertAll(batch)
        // Re-check the path before removing records to avoid deleting rows for newly recreated entries.
        for (stale in old.keys.filter { it !in seen }) {
            currentCoroutineContext().ensureActive()
            if (!File(stale).exists()) dao.deleteSubtree(stale, "$stale${File.separator}%")
        }
    }

    suspend fun markCoveringRootsIncomplete(target: File) = withContext(Dispatchers.IO) {
        val targetPath = normalizePath(target.absolutePath)
        runCatching { dao.markAffectedRootsIncomplete(targetPath, File.separator) }
    }

    suspend fun syncDirectoryStampOrMarkIncomplete(dir: File, mtimeBeforeOp: Long?) =
        withContext(Dispatchers.IO) {
            val dirPath = normalizePath(dir.absolutePath)
            runCatching {
                val currentMtime = if (dir.exists()) dir.lastModified() else 0L
                if (mtimeBeforeOp == null || mtimeBeforeOp <= 0L || currentMtime <= 0L) {
                    dao.markAffectedRootsIncomplete(dirPath, File.separator)
                    return@runCatching
                }

                val exactRoot = dao.getRootState(dirPath)
                if (exactRoot != null && exactRoot.isComplete) {
                    if (exactRoot.rootLastModifiedMs == mtimeBeforeOp) {
                        dao.updateRootLastModified(dirPath, currentMtime)
                    } else {
                        dao.markAffectedRootsIncomplete(dirPath, File.separator)
                        return@runCatching
                    }
                }

                val covering = dao.findCoveringCompleteRoot(dirPath, File.separator)
                if (covering != null && covering.rootPath != dirPath) {
                    val recorded = dao.getLastModifiedForPath(dirPath)
                    if (recorded != null && recorded == mtimeBeforeOp) {
                        dao.updatePathLastModified(dirPath, currentMtime)
                    } else {
                        dao.markAffectedRootsIncomplete(dirPath, File.separator)
                    }
                }
            }
        }

    suspend fun removePath(path: String) = withContext(Dispatchers.IO) {
        val normalized = normalizePath(path)
        runCatching { dao.deleteByPath(normalized) }
    }

    suspend fun removeSubtree(path: String) = withContext(Dispatchers.IO) {
        val normalized = normalizePath(path)
        val prefix = "$normalized${File.separator}%"
        runCatching { dao.deleteSubtree(normalized, prefix) }
    }

    /** Fast indexed range deletion for completed filesystem deletes. Other mutation paths unchanged. */
    suspend fun removeDeletedSubtree(path: String) = withContext(Dispatchers.IO) {
        val normalized = normalizePath(path)
        // Android paths use '/'; '0' is the next code point in SQLite BINARY collation.
        if (normalized == File.separator || File.separator != "/") {
            removeSubtree(path)
        } else {
            runCatching { dao.deleteMutationSubtree(normalized, "$normalized/", "${normalized}0") }
        }
    }

    suspend fun markDeletionParentIncomplete(parent: File) = withContext(Dispatchers.IO) {
        runCatching { dao.markDeletedParentsIncomplete(normalizePath(parent.absolutePath), File.separator) }
    }

    private fun buildEntity(
        path: String,
        parentPath: String,
        name: String,
        isDirectory: Boolean,
        sizeBytes: Long,
        lastModified: Long,
        isHidden: Boolean,
        storageId: String
    ): IndexedFileEntity {
        val ext = if (isDirectory) "" else File(name).extension.lowercase(Locale.ROOT)
        val mime = FileIntents.resolveMimeType(isDirectory, ext)
        val category = FileCategory.fromFile(isDirectory, ext, mime).name
        return IndexedFileEntity(
            path = path,
            name = name,
            normalizedName = VietnameseTextNormalizer.normalize(name),
            parentPath = parentPath,
            normalizedPath = VietnameseTextNormalizer.normalize(path),
            isDirectory = isDirectory,
            sizeBytes = sizeBytes,
            lastModified = lastModified,
            extension = ext,
            mimeType = mime,
            category = category,
            isHidden = isHidden,
            storageId = storageId
        )
    }

    private fun toFileItem(entity: IndexedFileEntity): FileItem {
        val category = FileCategory.fromFile(entity.isDirectory, entity.extension, entity.mimeType)
        return FileItem(
            path = entity.path,
            name = entity.name,
            isDirectory = entity.isDirectory,
            sizeBytes = entity.sizeBytes,
            lastModified = entity.lastModified,
            childCount = if (entity.isDirectory) -1 else 0,
            extension = entity.extension,
            mimeType = entity.mimeType,
            category = category,
            isHidden = entity.isHidden,
            canRead = true,
            canWrite = true,
            permissionsLabel = if (entity.isDirectory) "drw" else "-rw"
        )
    }

    private fun isTrashDirectory(file: File): Boolean = isTrashDirectoryName(file.name)

    private fun isTrashDirectoryName(name: String): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        return lower == ".tepsach_trash" || lower == ".trash" || lower == ".trashes"
    }

    private fun normalizePath(raw: String): String {
        val trimmed = raw.trimEnd(File.separatorChar)
        return trimmed.ifEmpty { File.separator }
    }

    companion object {
        private const val DEFAULT_MAX_DIRS = 3_500
        private const val DEFAULT_INDEX_FRESHNESS_MS = 10L * 60_000L
        private const val UPSERT_BATCH_SIZE = 250
        private const val SQL_IN_CHUNK_SIZE = 400
    }
}
