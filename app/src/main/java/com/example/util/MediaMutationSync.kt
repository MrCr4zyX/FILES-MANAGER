package com.example.util

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.util.ArrayDeque

/** Best-effort, bounded scanner notifications for explicitly mutated public media. */
object MediaMutationSync {
    private const val LIMIT = 2048
    private const val VISIT_LIMIT = 8192

    fun isPublicMediaPath(context: Context, file: File): Boolean = isPublicCatalogPath(context, file, includePackages = false)

    private fun isPublicCatalogPath(context: Context, file: File, includePackages: Boolean): Boolean = runCatching {
        val path = file.canonicalFile
        if (MediaStoreSync.isInAppPrivateStorage(context, path)) return false
        val primary = Environment.getExternalStorageDirectory().canonicalPath
        if (!path.path.startsWith(primary + File.separator) &&
            !path.path.startsWith("/storage/")) return false
        val parts = path.path.split('/')
        if (parts.any { it.startsWith('.') } ||
            path.path.contains("/Android/data/") || path.path.contains("/Android/obb/")) return false
        var parent = path.parentFile
        while (parent != null && parent.path.startsWith("/storage/")) {
            if (File(parent, ".nomedia").exists()) return false
            parent = parent.parentFile
        }
        val mime = FileIntents.resolveMimeType(false, path.extension.lowercase(java.util.Locale.ROOT))
        mime.startsWith("image/") || mime.startsWith("video/") || mime.startsWith("audio/") ||
            (includePackages && com.example.data.LivePackageCatalog.isPackagePath(path.path))
    }.getOrDefault(false)

    /** Call on IO before a destructive mutation; never scan private/hidden files. */
    fun capture(context: Context, root: File): List<String> {
        val result = ArrayList<String>()
        val queue = ArrayDeque<File>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && result.size < LIMIT && visited++ < VISIT_LIMIT) {
            val file = queue.removeFirst()
            if (file.name.startsWith(".") || MediaStoreSync.isInAppPrivateStorage(context, file)) continue
            if (file.isDirectory) {
                if (File(file, ".nomedia").exists() ||
                    runCatching { file.canonicalFile != file.absoluteFile }.getOrDefault(true)) continue
                file.listFiles()?.take((VISIT_LIMIT - visited - queue.size).coerceAtLeast(0))?.forEach(queue::add)
            } else if (isPublicCatalogPath(context, file, includePackages = true)) result += file.absolutePath
        }
        return result
    }

    fun notify(context: Context, paths: Collection<String>) {
        val eligible = paths.asSequence().distinct().filter { isPublicCatalogPath(context, File(it), includePackages = true) }.take(LIMIT).toList()
        eligible.chunked(128).forEach { batch ->
            runCatching { MediaScannerConnection.scanFile(context.applicationContext, batch.toTypedArray(), null, null) }
        }
    }

    /**
     * Reconcile completed deletes/moves to the private trash without automatically asking
     * MediaScanner to process a missing picture twice. Android 11+ may already have
     * removed its MediaStore row during the filesystem operation.
     *
     * Query only: never delete a MediaStore row or bypass the system's confirmation.
     * If storage visibility or the query is uncertain, retain the existing scanner behavior.
     */
    fun notifyRemoval(context: Context, paths: Collection<String>) {
        val eligible = paths.asSequence().distinct()
            .filter { isPublicCatalogPath(context, File(it), includePackages = true) }
            .take(LIMIT).toList()
        if (eligible.isEmpty()) return
        val canCheck = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
        if (!canCheck) {
            notify(context, eligible)
            return
        }
        val needsScan = removalScanPaths(
            eligible,
            isMissingVisual = { path ->
                val file = File(path)
                val mime = FileIntents.resolveMimeType(false, file.extension.lowercase(java.util.Locale.ROOT))
                !file.exists() && (mime.startsWith("image/") || mime.startsWith("video/"))
            },
            aliases = { path ->
                val file = File(path)
                listOf(file.absolutePath, file.canonicalPath).distinct()
            },
            existingRows = { exactPaths -> queryExistingPaths(context, exactPaths) }
        )
        MediaStoreSync.logD("[MUTATION] removal candidates=${eligible.size}, scan=${needsScan.size}, already reconciled=${eligible.size - needsScan.size}")
        notify(context, needsScan)
    }

    @Suppress("DEPRECATION")
    private fun queryExistingPaths(context: Context, exactPaths: List<String>): Set<String>? =
        runCatching {
            val column = MediaStore.MediaColumns.DATA
            val placeholders = exactPaths.joinToString(",") { "?" }
            context.applicationContext.contentResolver.query(
                MediaStore.Files.getContentUri("external"),
                arrayOf(column),
                "$column IN ($placeholders)",
                exactPaths.toTypedArray(),
                null
            )?.use { cursor ->
                val index = cursor.getColumnIndexOrThrow(column)
                val rows = HashSet<String>()
                while (cursor.moveToNext()) cursor.getString(index)?.let(rows::add)
                rows
            }
        }.getOrNull()

    /** Pure selection policy; null/failed lookup is not proof that a row was removed. */
    internal fun removalScanPaths(
        paths: List<String>,
        isMissingVisual: (String) -> Boolean,
        aliases: (String) -> List<String>,
        existingRows: (List<String>) -> Set<String>?
    ): List<String> {
        val scan = LinkedHashSet<String>()
        for (batch in paths.distinct().chunked(128)) {
            val candidates = LinkedHashMap<String, List<String>>()
            for (path in batch) {
                if (!isMissingVisual(path)) {
                    scan.add(path)
                    continue
                }
                val names = runCatching { aliases(path) }.getOrNull()
                if (names.isNullOrEmpty()) scan.add(path) else candidates[path] = names
            }
            if (candidates.isEmpty()) continue
            val rows = runCatching {
                existingRows(candidates.values.flatten().distinct())
            }.getOrNull()
            for ((path, names) in candidates) {
                // A file recreated during lookup still needs the original scan behavior.
                if (rows == null || names.any { it in rows } || !isMissingVisual(path)) {
                    scan.add(path)
                }
            }
        }
        return paths.distinct().filter { it in scan }
    }

    fun changed(context: Context, file: File) = notify(context, capture(context, file))
}
