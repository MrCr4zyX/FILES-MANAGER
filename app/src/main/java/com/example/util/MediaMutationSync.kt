package com.example.util

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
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

    fun notify(context: Context, paths: Collection<String>) = notify(context, paths, null)

    internal fun notify(context: Context, paths: Collection<String>, trace: MediaDeleteDiagnostics.Trace?) {
        val eligible = paths.asSequence().distinct().filter { isPublicCatalogPath(context, File(it), includePackages = true) }.take(LIMIT).toList()
        if (eligible.isEmpty()) MediaDeleteDiagnostics.mark(context, trace, MediaDeleteDiagnostics.Stage.MEDIA_NO_ELIGIBLE)
        eligible.chunked(128).forEach { batch ->
            MediaDeleteDiagnostics.mark(context, trace, MediaDeleteDiagnostics.Stage.SCAN_BEGIN, batch.size)
            runCatching { MediaScannerConnection.scanFile(context.applicationContext, batch.toTypedArray(), null, null) }
                .onSuccess { MediaDeleteDiagnostics.mark(context, trace, MediaDeleteDiagnostics.Stage.SCAN_SUBMITTED, batch.size) }
                .onFailure { MediaDeleteDiagnostics.mark(context, trace, MediaDeleteDiagnostics.Stage.SCAN_FAILED, batch.size) }
        }
    }

    fun changed(context: Context, file: File) = notify(context, capture(context, file))
}
