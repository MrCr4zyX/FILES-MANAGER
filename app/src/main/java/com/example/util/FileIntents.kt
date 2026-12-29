package com.example.util

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale

data class PreparedShareItem(
    val uri: Uri,
    val displayName: String,
    val mimeType: String
)

object FileIntents {

    private const val SHARED_MEDIA_CACHE_DIR = "shared_media"
    private const val MAX_STAGE_IMAGE_BYTES = 35L * 1024L * 1024L
    private const val STALE_CACHE_AGE_MS = 2L * 60L * 60L * 1000L

    fun getFileProviderUri(context: Context, file: File): Uri {
        val authority = "${context.packageName}.fileprovider"
        val resolved = runCatching { file.canonicalFile }.getOrDefault(file)
        return FileProvider.getUriForFile(context, authority, resolved)
    }

    fun resolveMimeType(file: File): String {
        val isDir = file.isDirectory
        val ext = if (isDir) "" else file.extension.lowercase(Locale.ROOT)
        return resolveMimeType(isDir, ext)
    }

    fun resolveMimeType(isDirectory: Boolean, extensionLower: String): String {
        if (isDirectory) return "resource/folder"
        if (extensionLower.isBlank()) return "*/*"
        return when (extensionLower) {
            "jpg", "jpeg", "jfif" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "bmp" -> "image/bmp"
            "heic", "heif" -> "image/heic"
            "avif" -> "image/avif"
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "avi" -> "video/x-msvideo"
            "3gp" -> "video/3gpp"
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "flac" -> "audio/flac"
            "aac" -> "audio/aac"
            "m4a" -> "audio/mp4"
            "ogg", "opus" -> "audio/ogg"
            "md", "kt", "kts", "java", "gradle", "sh", "log", "yml", "yaml", "ini", "conf" -> "text/plain"
            "json" -> "application/json"
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(extensionLower) ?: "*/*"
        }
    }

    fun openFileExternally(context: Context, file: File): Result<Unit> {
        return runCatching {
            val uri = getFileProviderUri(context, file)
            val mimeType = MediaStoreSync.resolveRealMimeType(file)
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(viewIntent, "Mở tệp bằng...").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(chooser)
            } catch (_: ActivityNotFoundException) {
                throw IllegalStateException("Không tìm thấy ứng dụng hỗ trợ mở loại tệp này.")
            }
        }
    }

    /**
     * Resolves real MIME types and stages image files with problematic names/extensions
     * (e.g., uppercase `.JPG`, missing extensions, Vietnamese/space characters, or mismatched format)
     * into `cacheDir/shared_media/` so FileProvider.getType() and receivers like Facebook Messenger
     * receive a consistent, readable image URI.
     *
     * Call on a background dispatcher (IO) when sharing from UI.
     */
    fun prepareSharePayload(context: Context, files: List<File>): Result<List<PreparedShareItem>> {
        return runCatching {
            val shareableFiles = files.filter { it.exists() && it.isFile }
            require(shareableFiles.isNotEmpty()) {
                "Chỉ có thể chia sẻ tệp tin (không hỗ trợ chia sẻ trực tiếp thư mục)."
            }
            pruneStaleShareCache(context)
            shareableFiles.map { file ->
                val mimeType = MediaStoreSync.resolveRealMimeType(file)
                val preferredFile = if (
                    mimeType.startsWith("image/") &&
                    file.length() in 1L..MAX_STAGE_IMAGE_BYTES &&
                    !MediaStoreSync.isCleanAsciiFileName(file.name, mimeType)
                ) {
                    stageCleanImageCopy(context, file, mimeType) ?: file
                } else {
                    file
                }
                val (targetFile, uri) = try {
                    preferredFile to getFileProviderUri(context, preferredFile)
                } catch (_: IllegalArgumentException) {
                    val staged = stageCleanImageCopy(context, file, mimeType)
                        ?: throw IllegalArgumentException("Không thể tạo liên kết chia sẻ cho tệp này.")
                    staged to getFileProviderUri(context, staged)
                }
                PreparedShareItem(
                    uri = uri,
                    displayName = targetFile.name,
                    mimeType = mimeType
                )
            }
        }
    }

    private fun stageCleanImageCopy(context: Context, source: File, mimeType: String): File? {
        return runCatching {
            val cacheDir = File(context.cacheDir, SHARED_MEDIA_CACHE_DIR).apply { mkdirs() }
            val cleanName = MediaStoreSync.buildCleanShareFileName(source, mimeType)
            val hash = ((source.absolutePath.hashCode() * 31) xor source.lastModified().hashCode())
                .let { if (it == Int.MIN_VALUE) 0 else kotlin.math.abs(it) }
            val staged = File(cacheDir, "${hash}_$cleanName")
            if (!staged.exists() || staged.length() != source.length()) {
                FileInputStream(source).use { input ->
                    FileOutputStream(staged).use { output ->
                        input.copyTo(output, 64 * 1024)
                    }
                }
            }
            staged
        }.getOrNull()
    }

    private fun pruneStaleShareCache(context: Context) {
        runCatching {
            val dir = File(context.cacheDir, SHARED_MEDIA_CACHE_DIR)
            if (!dir.exists()) return
            val cutoff = System.currentTimeMillis() - STALE_CACHE_AGE_MS
            dir.listFiles()?.forEach { child ->
                if (child.isFile && child.lastModified() < cutoff) {
                    child.delete()
                }
            }
        }
    }

    fun buildShareChooserIntent(context: Context, items: List<PreparedShareItem>): Intent {
        require(items.isNotEmpty()) {
            "Chỉ có thể chia sẻ tệp tin (không hỗ trợ chia sẻ trực tiếp thư mục)."
        }
        return if (items.size == 1) {
            val item = items.first()
            val clip = ClipData(
                ClipDescription(item.displayName, arrayOf(item.mimeType)),
                ClipData.Item(item.uri)
            )
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = item.mimeType
                putExtra(Intent.EXTRA_STREAM, item.uri)
                clipData = clip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            Intent.createChooser(sendIntent, item.displayName).apply {
                putExtra(Intent.EXTRA_TITLE, item.displayName)
                clipData = clip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            val uris = ArrayList(items.map { it.uri })
            val distinctMimes = items.map { it.mimeType }.distinct()
            val aggregateMime = when {
                distinctMimes.size == 1 -> distinctMimes.first()
                else -> {
                    val commonPrefix = distinctMimes.map { it.substringBefore('/') }.distinct().singleOrNull()
                    if (commonPrefix != null && commonPrefix != "*") "$commonPrefix/*" else "*/*"
                }
            }
            val clip = ClipData(
                ClipDescription("Chia sẻ ${items.size} tệp", distinctMimes.toTypedArray()),
                ClipData.Item(uris.first())
            ).apply {
                for (i in 1 until uris.size) {
                    addItem(ClipData.Item(uris[i]))
                }
            }
            val sendIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = aggregateMime
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                clipData = clip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            Intent.createChooser(sendIntent, "Chia sẻ ${items.size} tệp").apply {
                putExtra(Intent.EXTRA_TITLE, "Chia sẻ ${items.size} tệp")
                clipData = clip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    fun launchPreparedShare(context: Context, items: List<PreparedShareItem>): Result<Unit> {
        return runCatching {
            val chooser = buildShareChooserIntent(context, items)
            context.startActivity(chooser)
        }
    }

    fun shareFiles(context: Context, files: List<File>): Result<Unit> {
        return prepareSharePayload(context, files).mapCatching { items ->
            launchPreparedShare(context, items).getOrThrow()
        }
    }

    fun buildManageAllFilesIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                "package:${context.packageName}".toUri()
            )
        } else {
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                "package:${context.packageName}".toUri()
            )
        }
    }

    fun buildFallbackManageAllFilesIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
        } else {
            Intent(Settings.ACTION_SETTINGS)
        }
    }
}
