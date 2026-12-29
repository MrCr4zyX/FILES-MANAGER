package com.example.util

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import java.io.File
import java.util.Locale

object FileIntents {

    fun getFileProviderUri(context: Context, file: File): Uri {
        val authority = "${context.packageName}.fileprovider"
        return FileProvider.getUriForFile(context, authority, file)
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
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "bmp" -> "image/bmp"
            "heic", "heif" -> "image/heic"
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
            val mimeType = resolveMimeType(file)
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

    fun shareFiles(context: Context, files: List<File>): Result<Unit> {
        return runCatching {
            val shareableFiles = files.filter { it.exists() && it.isFile }
            require(shareableFiles.isNotEmpty()) {
                "Chỉ có thể chia sẻ tệp tin (không hỗ trợ chia sẻ trực tiếp thư mục)."
            }
            if (shareableFiles.size == 1) {
                val file = shareableFiles.first()
                val uri = getFileProviderUri(context, file)
                val mimeType = resolveMimeType(file)
                val previewClip = ClipData.newUri(context.contentResolver, file.name, uri)
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = mimeType
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TITLE, file.name)
                    clipData = previewClip
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(sendIntent, file.name).apply {
                    clipData = previewClip
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
            } else {
                val uris = ArrayList(shareableFiles.map { getFileProviderUri(context, it) })
                val mimeTypes = shareableFiles.map { resolveMimeType(it) }
                val commonPrefix = mimeTypes.map { it.substringBefore('/') }.distinct().singleOrNull()
                val aggregateMime = if (commonPrefix != null && commonPrefix != "*") "$commonPrefix/*" else "*/*"
                val clip = ClipData.newUri(context.contentResolver, shareableFiles.first().name, uris.first()).apply {
                    for (i in 1 until uris.size) {
                        addItem(ClipData.Item(uris[i]))
                    }
                }
                val sendIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = aggregateMime
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                    putExtra(Intent.EXTRA_TITLE, "Chia sẻ ${shareableFiles.size} tệp")
                    clipData = clip
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(sendIntent, "Chia sẻ ${shareableFiles.size} tệp").apply {
                    clipData = clip
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
            }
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
