package com.example.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.util.Locale

object FileIntents {

    fun getFileProviderUri(context: Context, file: File): Uri {
        val authority = "${context.packageName}.fileprovider"
        return FileProvider.getUriForFile(context, authority, file)
    }

    fun resolveMimeType(file: File): String {
        if (file.isDirectory) return "resource/folder"
        val ext = file.extension.lowercase(Locale.ROOT)
        if (ext.isBlank()) return "*/*"
        return when (ext) {
            "md", "kt", "kts", "java", "gradle", "sh", "log", "yml", "yaml", "ini", "conf" -> "text/plain"
            "json" -> "application/json"
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
        }
    }

    fun openFileExternally(context: Context, file: File): Result<Unit> {
        return runCatching {
            val uri = getFileProviderUri(context, file)
            val mimeType = resolveMimeType(file)
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(viewIntent, "Mở tệp bằng...").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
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
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = resolveMimeType(file)
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(
                    Intent.createChooser(sendIntent, "Chia sẻ tệp").apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            } else {
                val uris = ArrayList(shareableFiles.map { getFileProviderUri(context, it) })
                val sendIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "*/*"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(
                    Intent.createChooser(sendIntent, "Chia sẻ ${shareableFiles.size} tệp").apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
        }
    }

    fun buildManageAllFilesIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}")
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
