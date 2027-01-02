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

    private fun isPublicCatalogPath(
        context: Context,
        file: File,
        includePackages: Boolean,
        directories: MutableMap<String, Boolean> = HashMap()
    ): Boolean = runCatching {
        if (file.name.startsWith(".")) return false
        val mime = FileIntents.resolveMimeType(false, file.extension.lowercase(java.util.Locale.ROOT))
        val wanted = mime.startsWith("image/") || mime.startsWith("video/") || mime.startsWith("audio/") ||
            (includePackages && com.example.data.LivePackageCatalog.isPackagePath(file.path))
        val parent = file.absoluteFile.parentFile ?: return false
        // The folder checks touch storage many times, so a batch does them once per folder.
        wanted && directories.getOrPut(parent.path) { isPublicCatalogDirectory(context, parent) }
    }.getOrDefault(false)

    private fun isPublicCatalogDirectory(context: Context, directory: File): Boolean = runCatching {
        val path = directory.canonicalFile
        if (MediaStoreSync.isInAppPrivateStorage(context, path)) return false
        val primary = Environment.getExternalStorageDirectory().canonicalPath
        val text = path.path + File.separator
        if (!text.startsWith(primary + File.separator) && !text.startsWith("/storage/")) return false
        if (path.path.split('/').any { it.startsWith('.') } ||
            text.contains("/Android/data/") || text.contains("/Android/obb/")) return false
        var current: File? = path
        while (current != null && current.path.startsWith("/storage/")) {
            if (File(current, ".nomedia").exists()) return false
            current = current.parentFile
        }
        true
    }.getOrDefault(false)

    /** Call on IO before a destructive mutation; never scan private/hidden files. */
    fun capture(context: Context, root: File): List<String> {
        val result = ArrayList<String>()
        val queue = ArrayDeque<File>()
        queue.add(root)
        var visited = 0
        val directories = HashMap<String, Boolean>()
        while (queue.isNotEmpty() && result.size < LIMIT && visited++ < VISIT_LIMIT) {
            val file = queue.removeFirst()
            if (file.name.startsWith(".")) continue
            if (file.isDirectory) {
                if (MediaStoreSync.isInAppPrivateStorage(context, file) || File(file, ".nomedia").exists() ||
                    runCatching { file.canonicalFile != file.absoluteFile }.getOrDefault(true)) continue
                file.listFiles()?.take((VISIT_LIMIT - visited - queue.size).coerceAtLeast(0))?.forEach(queue::add)
            } else if (isPublicCatalogPath(context, file, includePackages = true, directories)) result += file.absolutePath
        }
        return result
    }

    fun notify(context: Context, paths: Collection<String>) = notify(context, paths, null)

    internal fun notify(context: Context, paths: Collection<String>, trace: MediaDeleteDiagnostics.Trace?) {
        val directories = HashMap<String, Boolean>()
        val eligible = paths.asSequence().distinct()
            .filter { isPublicCatalogPath(context, File(it), includePackages = true, directories) }.take(LIMIT).toList()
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
