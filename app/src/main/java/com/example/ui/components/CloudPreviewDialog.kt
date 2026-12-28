package com.example.ui.components

import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shortcut
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.cloud.CloudFileItem
import com.example.cloud.GoogleDriveClient
import com.example.util.Formatters
import kotlinx.coroutines.delay
import java.util.Locale

private enum class CloudPreviewKind {
    IMAGE,
    VIDEO,
    AUDIO,
    TEXT,
    WEB_OR_DOC
}

private fun classifyCloudPreview(item: CloudFileItem): CloudPreviewKind {
    val mime = item.effectiveMimeType.lowercase(Locale.ROOT)
    val ext = item.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return when {
        mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp") ->
            CloudPreviewKind.IMAGE
        mime.startsWith("video/") || ext in setOf("mp4", "mkv", "webm", "mov", "3gp") ->
            CloudPreviewKind.VIDEO
        mime.startsWith("audio/") || ext in setOf("mp3", "m4a", "wav", "ogg", "flac", "aac") ->
            CloudPreviewKind.AUDIO
        mime.startsWith("text/") ||
            mime == "application/json" ||
            mime == "application/xml" ||
            mime == "application/vnd.google-apps.document" ||
            ext in setOf("txt", "md", "json", "xml", "csv", "log", "kt", "java", "py", "js", "html", "css") ->
            CloudPreviewKind.TEXT
        else -> CloudPreviewKind.WEB_OR_DOC
    }
}

fun cloudFileFallbackIcon(item: CloudFileItem): ImageVector {
    if (item.effectiveIsFolder) return Icons.Filled.Folder
    val mime = item.effectiveMimeType.lowercase(Locale.ROOT)
    val ext = item.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return when {
        mime.startsWith("image/") -> Icons.Filled.Image
        mime.startsWith("video/") -> Icons.Filled.VideoFile
        mime.startsWith("audio/") -> Icons.Filled.AudioFile
        mime == "application/pdf" || ext == "pdf" -> Icons.Filled.PictureAsPdf
        mime.contains("zip") || mime.contains("rar") || mime.contains("7z") ||
            ext in setOf("zip", "rar", "7z", "tar", "gz") -> Icons.Filled.FolderZip
        mime.startsWith("text/") || mime.contains("google-apps.document") ||
            mime.contains("word") || mime.contains("sheet") || mime.contains("presentation") ->
            Icons.Filled.Description
        else -> Icons.AutoMirrored.Filled.InsertDriveFile
    }
}

@Composable
fun CloudItemThumbnail(
    item: CloudFileItem,
    accessToken: String?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val fallbackIcon = remember(item.id, item.effectiveMimeType, item.effectiveIsFolder) {
        cloudFileFallbackIcon(item)
    }
    val containerColor = if (item.effectiveIsFolder) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val iconTint = if (item.effectiveIsFolder) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(modifier = modifier.size(44.dp)) {
        val thumbUrl = item.thumbnailUrl?.takeIf { it.isNotBlank() && !item.effectiveIsFolder }
        if (thumbUrl != null) {
            val request = remember(thumbUrl, accessToken) {
                ImageRequest.Builder(context)
                    .data(thumbUrl)
                    .apply {
                        if (!accessToken.isNullOrBlank() && thumbUrl.contains("googleapis.com", ignoreCase = true)) {
                            addHeader("Authorization", "Bearer $accessToken")
                        }
                    }
                    .size(132, 132)
                    .crossfade(true)
                    .build()
            }
            SubcomposeAsyncImage(
                model = request,
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(10.dp))
                    .background(containerColor),
                loading = {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(fallbackIcon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
                    }
                },
                error = {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(fallbackIcon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
                    }
                }
            )
            if (item.effectiveMimeType.startsWith("video/", ignoreCase = true)) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = containerColor,
                modifier = Modifier.fillMaxSize()
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = fallbackIcon,
                        contentDescription = if (item.effectiveIsFolder) "Thư mục" else "Tệp",
                        tint = iconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        if (item.isShortcut) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(16.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Shortcut,
                        contentDescription = "Lối tắt",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun CloudOnlinePreviewDialog(
    item: CloudFileItem,
    accessToken: String?,
    onLoadTextPreview: suspend (CloudFileItem) -> Result<String>,
    onDownload: (CloudFileItem) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val kind = remember(item.id, item.effectiveMimeType, item.name) { classifyCloudPreview(item) }
    val mediaUrl = remember(item.effectiveId) { GoogleDriveClient.buildMediaUrl(item.effectiveId) }

    val openInBrowser: () -> Unit = {
        val url = item.webUrl
        if (!url.isNullOrBlank()) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }.onFailure {
                Toast.makeText(context, "Không tìm thấy ứng dụng để mở liên kết.", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(context, "Tệp này chưa có liên kết xem trực tuyến.", Toast.LENGTH_SHORT).show()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color(0xFF0B0F17),
            contentColor = Color.White,
            modifier = Modifier
                .fillMaxSize()
                .testTag("cloud_online_preview_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("cloud_preview_close_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Đóng", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = buildList {
                            add(if (item.isShortcut) "Lối tắt • Xem trực tuyến" else "Xem trực tuyến")
                            if (item.sizeBytes > 0L) add(Formatters.formatFileSize(item.sizeBytes))
                        }.joinToString(" • ")
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1
                        )
                    }
                    if (!item.webUrl.isNullOrBlank()) {
                        IconButton(onClick = openInBrowser) {
                            Icon(
                                Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = "Mở trên Google Drive",
                                tint = Color.White
                            )
                        }
                    }
                }

                // Body
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when (kind) {
                        CloudPreviewKind.IMAGE -> {
                            if (accessToken.isNullOrBlank()) {
                                PreviewErrorState("Thiếu phiên đăng nhập để tải ảnh trực tuyến.", item.webUrl, openInBrowser) {
                                    onDownload(item)
                                }
                            } else {
                                val request = remember(mediaUrl, accessToken) {
                                    ImageRequest.Builder(context)
                                        .data(mediaUrl)
                                        .addHeader("Authorization", "Bearer $accessToken")
                                        .size(1600, 1600)
                                        .crossfade(true)
                                        .build()
                                }
                                SubcomposeAsyncImage(
                                    model = request,
                                    contentDescription = item.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize(),
                                    loading = { CircularProgressIndicator(color = MaterialTheme.colorScheme.primary) },
                                    error = {
                                        PreviewErrorState(
                                            "Không thể xem ảnh trực tuyến. Bạn có thể mở trên Drive hoặc tải về.",
                                            item.webUrl,
                                            openInBrowser
                                        ) { onDownload(item) }
                                    }
                                )
                            }
                        }

                        CloudPreviewKind.VIDEO -> {
                            if (accessToken.isNullOrBlank()) {
                                PreviewErrorState("Thiếu phiên đăng nhập để phát video trực tuyến.", item.webUrl, openInBrowser) {
                                    onDownload(item)
                                }
                            } else {
                                OnlineCloudVideoPlayer(
                                    mediaUrl = mediaUrl,
                                    accessToken = accessToken,
                                    webUrl = item.webUrl,
                                    onOpenInBrowser = openInBrowser,
                                    onDownload = { onDownload(item) }
                                )
                            }
                        }

                        CloudPreviewKind.AUDIO -> {
                            if (accessToken.isNullOrBlank()) {
                                PreviewErrorState("Thiếu phiên đăng nhập để phát âm thanh trực tuyến.", item.webUrl, openInBrowser) {
                                    onDownload(item)
                                }
                            } else {
                                OnlineCloudAudioPlayer(
                                    title = item.name,
                                    mediaUrl = mediaUrl,
                                    accessToken = accessToken
                                )
                            }
                        }

                        CloudPreviewKind.TEXT -> {
                            var loading by remember(item.effectiveId) { mutableStateOf(true) }
                            var textContent by remember(item.effectiveId) { mutableStateOf<String?>(null) }
                            var error by remember(item.effectiveId) { mutableStateOf<String?>(null) }

                            LaunchedEffect(item.effectiveId) {
                                loading = true
                                error = null
                                onLoadTextPreview(item).fold(
                                    onSuccess = {
                                        textContent = it
                                        loading = false
                                    },
                                    onFailure = {
                                        error = it.message ?: "Không thể tải bản xem trước."
                                        loading = false
                                    }
                                )
                            }

                            when {
                                loading -> CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                error != null -> PreviewErrorState(error.orEmpty(), item.webUrl, openInBrowser) {
                                    onDownload(item)
                                }
                                else -> Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFF141B26),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Text(
                                        text = textContent.orEmpty().ifBlank { "(Tệp trống)" },
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                        color = Color.White.copy(alpha = 0.92f),
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .verticalScroll(rememberScrollState())
                                            .padding(14.dp)
                                    )
                                }
                            }
                        }

                        CloudPreviewKind.WEB_OR_DOC -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                val hiResThumb = remember(item.thumbnailUrl) {
                                    item.thumbnailUrl?.replace(Regex("=s\\d+$"), "=s1000")
                                }
                                if (!hiResThumb.isNullOrBlank()) {
                                    SubcomposeAsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(hiResThumb)
                                            .size(1000, 1000)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = item.name,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f, fill = false)
                                            .clip(RoundedCornerShape(12.dp)),
                                        loading = { CircularProgressIndicator(color = MaterialTheme.colorScheme.primary) },
                                        error = {
                                            Icon(
                                                imageVector = cloudFileFallbackIcon(item),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(64.dp)
                                            )
                                        }
                                    )
                                } else {
                                    Icon(
                                        imageVector = cloudFileFallbackIcon(item),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(64.dp)
                                    )
                                }
                                Text(
                                    text = "Mở tệp trực tuyến bằng Google Drive / trình duyệt để xem đầy đủ mà không cần tải về máy.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.78f),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                // Footer actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!item.webUrl.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = openInBrowser,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cloud_preview_open_web_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Mở trên Drive", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Button(
                        onClick = { onDownload(item) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cloud_preview_download_button")
                    ) {
                        Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Tải xuống", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun OnlineCloudVideoPlayer(
    mediaUrl: String,
    accessToken: String,
    webUrl: String?,
    onOpenInBrowser: () -> Unit,
    onDownload: () -> Unit
) {
    var loading by remember(mediaUrl) { mutableStateOf(true) }
    var streamError by remember(mediaUrl) { mutableStateOf<String?>(null) }

    if (streamError != null) {
        PreviewErrorState(streamError.orEmpty(), webUrl, onOpenInBrowser, onDownload)
        return
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                VideoView(ctx).apply {
                    val controller = MediaController(ctx)
                    controller.setAnchorView(this)
                    setMediaController(controller)
                    setOnPreparedListener {
                        loading = false
                        start()
                    }
                    setOnErrorListener { _, _, _ ->
                        loading = false
                        streamError = "Định dạng video này chưa phát trực tuyến được. Hãy mở trên Google Drive hoặc tải xuống."
                        true
                    }
                    setVideoURI(
                        Uri.parse(mediaUrl),
                        mapOf("Authorization" to "Bearer $accessToken")
                    )
                }
            },
            onRelease = { view ->
                runCatching { view.stopPlayback() }
            }
        )
        if (loading) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun OnlineCloudAudioPlayer(
    title: String,
    mediaUrl: String,
    accessToken: String
) {
    val context = LocalContext.current
    var isPrepared by remember(mediaUrl) { mutableStateOf(false) }
    var isPlaying by remember(mediaUrl) { mutableStateOf(false) }
    var durationMs by remember(mediaUrl) { mutableIntStateOf(0) }
    var positionMs by remember(mediaUrl) { mutableIntStateOf(0) }
    var errorMsg by remember(mediaUrl) { mutableStateOf<String?>(null) }
    var playerRef by remember(mediaUrl) { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(mediaUrl, accessToken) {
        val mp = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            setOnPreparedListener {
                isPrepared = true
                durationMs = it.duration.coerceAtLeast(0)
                it.start()
                isPlaying = true
            }
            setOnCompletionListener { isPlaying = false }
            setOnErrorListener { _, _, _ ->
                errorMsg = "Không thể phát âm thanh trực tuyến."
                isPlaying = false
                true
            }
        }
        playerRef = mp
        runCatching {
            mp.setDataSource(context, Uri.parse(mediaUrl), mapOf("Authorization" to "Bearer $accessToken"))
            mp.prepareAsync()
        }.onFailure {
            errorMsg = it.message ?: "Không thể phát âm thanh trực tuyến."
        }
        onDispose {
            runCatching { mp.release() }
            playerRef = null
        }
    }

    LaunchedEffect(isPlaying, playerRef) {
        while (isPlaying) {
            runCatching { positionMs = playerRef?.currentPosition ?: positionMs }
            delay(300L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
            modifier = Modifier.size(88.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.AudioFile, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(44.dp))
            }
        }
        Text(text = title, style = MaterialTheme.typography.titleMedium, color = Color.White, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        when {
            errorMsg != null -> Text(errorMsg.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            !isPrepared -> CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            else -> {
                LinearProgressIndicator(
                    progress = { if (durationMs > 0) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
                IconButton(
                    onClick = {
                        val p = playerRef ?: return@IconButton
                        if (p.isPlaying) {
                            p.pause()
                            isPlaying = false
                        } else {
                            p.start()
                            isPlaying = true
                        }
                    },
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Tạm dừng" else "Phát",
                        tint = Color.Black,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewErrorState(
    message: String,
    webUrl: String?,
    onOpenInBrowser: () -> Unit,
    onDownload: () -> Unit
) {
    Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.85f),
            textAlign = TextAlign.Center
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!webUrl.isNullOrBlank()) {
                OutlinedButton(onClick = onOpenInBrowser) {
                    Text("Mở trên Drive")
                }
            }
            Button(onClick = onDownload) {
                Text("Tải xuống")
            }
        }
    }
}
