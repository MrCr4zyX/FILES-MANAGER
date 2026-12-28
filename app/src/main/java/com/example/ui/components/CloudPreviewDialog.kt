package com.example.ui.components

import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shortcut
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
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
import com.example.cloud.CloudVideoStreamProxy
import com.example.cloud.GoogleDriveClient
import com.example.util.Formatters
import kotlinx.coroutines.delay
import java.util.Locale

enum class CloudViewMode(val label: String) {
    LIST("Danh sách"),
    GRID("Lưới ảnh"),
    WATERFALL("Thác nước")
}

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

fun upgradeDriveThumbUrl(url: String?, targetSizePx: Int): String? {
    val raw = url?.takeIf { it.isNotBlank() } ?: return null
    return raw.replace(Regex("=s\\d+$"), "=s$targetSizePx")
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
            ShortcutMiniBadge(modifier = Modifier.align(Alignment.BottomEnd))
        }
    }
}

@Composable
private fun ShortcutMiniBadge(modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier.size(16.dp)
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

@Composable
fun CloudMediaCard(
    item: CloudFileItem,
    accessToken: String?,
    waterfall: Boolean,
    onClick: () -> Unit,
    onPreview: () -> Unit,
    onOpenInBrowser: () -> Unit,
    onDownload: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }
    val fallbackIcon = remember(item.id, item.effectiveMimeType, item.effectiveIsFolder) {
        cloudFileFallbackIcon(item)
    }
    val thumbUrl = remember(item.thumbnailUrl, item.effectiveIsFolder, waterfall) {
        if (item.effectiveIsFolder) null
        else upgradeDriveThumbUrl(item.thumbnailUrl, if (waterfall) 560 else 420)
    }
    val isVideo = item.effectiveMimeType.startsWith("video/", ignoreCase = true)
    // Deterministic gentle height variation for waterfall cards without thumbnails or before load
    val waterfallRatio = remember(item.id, item.effectiveIsFolder, isVideo) {
        when {
            item.effectiveIsFolder -> 1.8f
            isVideo -> 1.35f
            else -> {
                val bucket = (item.id.hashCode() and 0x7FFFFFFF) % 4
                when (bucket) {
                    0 -> 0.72f
                    1 -> 0.90f
                    2 -> 1.15f
                    else -> 0.80f
                }
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (item.effectiveIsFolder) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("cloud_media_card_${item.id}")
    ) {
        if (item.effectiveIsFolder) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Folder,
                        contentDescription = "Thư mục",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                    if (item.isShortcut) {
                        ShortcutMiniBadge(modifier = Modifier.align(Alignment.BottomEnd))
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (waterfall && thumbUrl != null) {
                            Modifier.aspectRatio(waterfallRatio)
                        } else {
                            Modifier.aspectRatio(1f)
                        }
                    )
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            ) {
                if (thumbUrl != null) {
                    val request = remember(thumbUrl, accessToken, waterfall) {
                        ImageRequest.Builder(context)
                            .data(thumbUrl)
                            .apply {
                                if (!accessToken.isNullOrBlank() && thumbUrl.contains("googleapis.com", ignoreCase = true)) {
                                    addHeader("Authorization", "Bearer $accessToken")
                                }
                            }
                            .size(if (waterfall) 560 else 420)
                            .crossfade(true)
                            .build()
                    }
                    SubcomposeAsyncImage(
                        model = request,
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loading = {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    fallbackIcon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        },
                        error = {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    fallbackIcon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            fallbackIcon,
                            contentDescription = item.name,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                if (isVideo) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.58f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Video",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                if (item.isShortcut) {
                    ShortcutMiniBadge(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                    )
                }

                Box(modifier = Modifier.align(Alignment.TopEnd)) {
                    IconButton(onClick = { menuExpanded = true }) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.45f),
                            modifier = Modifier.size(26.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = "Tùy chọn tệp Cloud",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Xem trực tuyến") },
                            leadingIcon = { Icon(Icons.Filled.Visibility, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onPreview()
                            }
                        )
                        if (!item.webUrl.isNullOrBlank()) {
                            DropdownMenuItem(
                                text = { Text("Mở trên Google Drive") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenInBrowser()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Tải xuống điện thoại") },
                            leadingIcon = { Icon(Icons.Filled.CloudDownload, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onDownload()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Đổi tên") },
                            leadingIcon = { Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onRename()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Xóa") },
                            leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                            )
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun CloudOnlinePreviewDialog(
    items: List<CloudFileItem>,
    initialIndex: Int,
    accessToken: String?,
    onLoadTextPreview: suspend (CloudFileItem) -> Result<String>,
    onDownload: (CloudFileItem) -> Unit,
    onDismiss: () -> Unit
) {
    if (items.isEmpty()) return
    val safeInitial = initialIndex.coerceIn(0, items.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeInitial) { items.size }
    val currentItem = items[pagerState.currentPage]
    var isCurrentImageZoomed by remember(pagerState.currentPage) { mutableStateOf(false) }
    val context = LocalContext.current

    val openInBrowser: (CloudFileItem) -> Unit = { target ->
        val url = target.webUrl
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
                            text = currentItem.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = buildList {
                            add("${pagerState.currentPage + 1} / ${items.size}")
                            if (currentItem.isShortcut) add("Lối tắt")
                            add("Xem trực tuyến")
                            if (currentItem.sizeBytes > 0L) add(Formatters.formatFileSize(currentItem.sizeBytes))
                        }.joinToString(" • ")
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1
                        )
                    }
                    if (!currentItem.webUrl.isNullOrBlank()) {
                        IconButton(onClick = { openInBrowser(currentItem) }) {
                            Icon(
                                Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = "Mở trên Google Drive",
                                tint = Color.White
                            )
                        }
                    }
                }

                // Swipeable body (disables page swipe while active image is zoomed so panning works cleanly)
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 0,
                    userScrollEnabled = !isCurrentImageZoomed,
                    key = { index -> items[index].id },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("cloud_preview_pager")
                ) { pageIndex ->
                    val pageItem = items[pageIndex]
                    val isCurrentPage = pagerState.currentPage == pageIndex
                    val kind = remember(pageItem.id, pageItem.effectiveMimeType, pageItem.name) {
                        classifyCloudPreview(pageItem)
                    }
                    val mediaUrl = remember(pageItem.effectiveId) {
                        GoogleDriveClient.buildMediaUrl(pageItem.effectiveId)
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        when (kind) {
                            CloudPreviewKind.IMAGE -> {
                                if (accessToken.isNullOrBlank()) {
                                    PreviewErrorState(
                                        "Thiếu phiên đăng nhập để tải ảnh trực tuyến.",
                                        pageItem.webUrl,
                                        { openInBrowser(pageItem) },
                                        { onDownload(pageItem) }
                                    )
                                } else {
                                    ZoomableCloudImage(
                                        mediaUrl = mediaUrl,
                                        thumbnailFallbackUrl = remember(pageItem.thumbnailUrl) {
                                            upgradeDriveThumbUrl(pageItem.thumbnailUrl, 800)
                                        },
                                        accessToken = accessToken,
                                        contentDescription = pageItem.name,
                                        isCurrentPage = isCurrentPage,
                                        onZoomStateChanged = { zoomed ->
                                            if (isCurrentPage) isCurrentImageZoomed = zoomed
                                        },
                                        errorContent = {
                                            PreviewErrorState(
                                                "Không thể xem ảnh trực tuyến. Bạn có thể mở trên Drive hoặc tải về.",
                                                pageItem.webUrl,
                                                { openInBrowser(pageItem) },
                                                { onDownload(pageItem) }
                                            )
                                        }
                                    )
                                }
                            }

                            CloudPreviewKind.VIDEO -> {
                                if (!isCurrentPage) {
                                    // Lightweight poster for offscreen video page (zero decoder/audio overhead)
                                    val poster = remember(pageItem.thumbnailUrl) {
                                        upgradeDriveThumbUrl(pageItem.thumbnailUrl, 800)
                                    }
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        if (poster != null) {
                                            SubcomposeAsyncImage(
                                                model = ImageRequest.Builder(context).data(poster).size(800, 800).build(),
                                                contentDescription = pageItem.name,
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                        Icon(
                                            Icons.Filled.PlayArrow,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(56.dp)
                                        )
                                    }
                                } else if (accessToken.isNullOrBlank()) {
                                    PreviewErrorState(
                                        "Thiếu phiên đăng nhập để phát video trực tuyến.",
                                        pageItem.webUrl,
                                        { openInBrowser(pageItem) },
                                        { onDownload(pageItem) }
                                    )
                                } else {
                                    OnlineCloudVideoPlayer(
                                        mediaUrl = mediaUrl,
                                        mimeType = pageItem.effectiveMimeType.ifBlank { "video/mp4" },
                                        accessToken = accessToken,
                                        webUrl = pageItem.webUrl,
                                        onOpenInBrowser = { openInBrowser(pageItem) },
                                        onDownload = { onDownload(pageItem) }
                                    )
                                }
                            }

                            CloudPreviewKind.AUDIO -> {
                                if (!isCurrentPage) {
                                    Icon(
                                        Icons.Filled.AudioFile,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(64.dp)
                                    )
                                } else if (accessToken.isNullOrBlank()) {
                                    PreviewErrorState(
                                        "Thiếu phiên đăng nhập để phát âm thanh trực tuyến.",
                                        pageItem.webUrl,
                                        { openInBrowser(pageItem) },
                                        { onDownload(pageItem) }
                                    )
                                } else {
                                    OnlineCloudAudioPlayer(
                                        title = pageItem.name,
                                        mediaUrl = mediaUrl,
                                        mimeType = pageItem.effectiveMimeType.ifBlank { "audio/mpeg" },
                                        accessToken = accessToken
                                    )
                                }
                            }

                            CloudPreviewKind.TEXT -> {
                                var loading by remember(pageItem.effectiveId) { mutableStateOf(true) }
                                var textContent by remember(pageItem.effectiveId) { mutableStateOf<String?>(null) }
                                var error by remember(pageItem.effectiveId) { mutableStateOf<String?>(null) }

                                LaunchedEffect(pageItem.effectiveId, isCurrentPage) {
                                    if (!isCurrentPage) return@LaunchedEffect
                                    loading = true
                                    error = null
                                    onLoadTextPreview(pageItem).fold(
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
                                    error != null -> PreviewErrorState(
                                        error.orEmpty(),
                                        pageItem.webUrl,
                                        { openInBrowser(pageItem) },
                                        { onDownload(pageItem) }
                                    )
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
                                    val hiResThumb = remember(pageItem.thumbnailUrl) {
                                        upgradeDriveThumbUrl(pageItem.thumbnailUrl, 1000)
                                    }
                                    if (!hiResThumb.isNullOrBlank()) {
                                        SubcomposeAsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(hiResThumb)
                                                .size(1000, 1000)
                                                .crossfade(true)
                                                .build(),
                                            contentDescription = pageItem.name,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f, fill = false)
                                                .clip(RoundedCornerShape(12.dp)),
                                            loading = {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(220.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(38.dp),
                                                        strokeWidth = 3.dp,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            },
                                            error = {
                                                Icon(
                                                    imageVector = cloudFileFallbackIcon(pageItem),
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(64.dp)
                                                )
                                            }
                                        )
                                    } else {
                                        Icon(
                                            imageVector = cloudFileFallbackIcon(pageItem),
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
                }

                // Footer actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!currentItem.webUrl.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = { openInBrowser(currentItem) },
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
                        onClick = { onDownload(currentItem) },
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
private fun ZoomableCloudImage(
    mediaUrl: String,
    thumbnailFallbackUrl: String?,
    accessToken: String,
    contentDescription: String,
    isCurrentPage: Boolean,
    onZoomStateChanged: (Boolean) -> Unit,
    errorContent: @Composable () -> Unit
) {
    val context = LocalContext.current
    var scale by remember(mediaUrl) { mutableFloatStateOf(1f) }
    var offset by remember(mediaUrl) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage && (scale != 1f || offset != Offset.Zero)) {
            scale = 1f
            offset = Offset.Zero
            onZoomStateChanged(false)
        }
    }

    LaunchedEffect(scale) {
        onZoomStateChanged(scale > 1.02f)
    }

    val request = remember(mediaUrl, accessToken) {
        ImageRequest.Builder(context)
            .data(mediaUrl)
            .addHeader("Authorization", "Bearer $accessToken")
            .size(2048, 2048)
            .crossfade(true)
            .build()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(mediaUrl) {
                detectTapGestures(
                    onDoubleTap = { tapOffset ->
                        if (scale > 1.05f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            val newScale = 2.5f
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val target = (center - tapOffset) * (newScale - 1f)
                            val maxX = (size.width * (newScale - 1f)) / 2f
                            val maxY = (size.height * (newScale - 1f)) / 2f
                            scale = newScale
                            offset = Offset(
                                x = target.x.coerceIn(-maxX, maxX),
                                y = target.y.coerceIn(-maxY, maxY)
                            )
                        }
                    }
                )
            }
            .pointerInput(mediaUrl) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pointerCount = event.changes.count { it.pressed }
                        val shouldHandleTransform = pointerCount >= 2 || scale > 1.02f
                        if (shouldHandleTransform) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val newScale = (scale * zoomChange).coerceIn(1f, 5f)
                            if (newScale <= 1.01f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                val maxX = (size.width * (newScale - 1f)) / 2f
                                val maxY = (size.height * (newScale - 1f)) / 2f
                                scale = newScale
                                offset = Offset(
                                    x = (offset.x + panChange.x).coerceIn(-maxX, maxX),
                                    y = (offset.y + panChange.y).coerceIn(-maxY, maxY)
                                )
                            }
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .testTag("cloud_zoomable_image"),
        contentAlignment = Alignment.Center
    ) {
        SubcomposeAsyncImage(
            model = request,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
            loading = {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    if (!thumbnailFallbackUrl.isNullOrBlank()) {
                        SubcomposeAsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(thumbnailFallbackUrl)
                                .size(800, 800)
                                .build(),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.55f),
                        modifier = Modifier.size(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(30.dp),
                                strokeWidth = 3.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            },
            error = {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    errorContent()
                }
            }
        )
    }
}

@Composable
private fun OnlineCloudVideoPlayer(
    mediaUrl: String,
    mimeType: String,
    accessToken: String,
    webUrl: String?,
    onOpenInBrowser: () -> Unit,
    onDownload: () -> Unit
) {
    var localProxyUrl by remember(mediaUrl, accessToken) { mutableStateOf<String?>(null) }
    var isBuffering by remember(mediaUrl) { mutableStateOf(true) }
    var streamError by remember(mediaUrl) { mutableStateOf<String?>(null) }

    // Start a loopback HTTP Range proxy so large Drive videos stream progressively chunk-by-chunk
    DisposableEffect(mediaUrl, accessToken, mimeType) {
        val proxy = CloudVideoStreamProxy(
            targetUrl = mediaUrl,
            accessToken = accessToken,
            fallbackContentType = mimeType
        )
        var started = false
        val url = runCatching {
            proxy.start().also { started = true }
        }.onFailure {
            streamError = "Không thể khởi tạo luồng phát video trực tuyến. Hãy mở trên Google Drive."
        }.getOrNull()
        localProxyUrl = if (started) url else null
        onDispose {
            proxy.stop()
        }
    }

    if (streamError != null) {
        PreviewErrorState(streamError.orEmpty(), webUrl, onOpenInBrowser, onDownload)
        return
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val streamUrl = localProxyUrl
        if (streamUrl != null) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    VideoView(ctx).apply {
                        val controller = MediaController(ctx)
                        controller.setAnchorView(this)
                        setMediaController(controller)
                        setOnPreparedListener { mp ->
                            isBuffering = false
                            mp.setOnInfoListener { _, what, _ ->
                                when (what) {
                                    MediaPlayer.MEDIA_INFO_BUFFERING_START -> isBuffering = true
                                    MediaPlayer.MEDIA_INFO_BUFFERING_END,
                                    MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START -> isBuffering = false
                                }
                                false
                            }
                            start()
                        }
                        setOnErrorListener { _, _, _ ->
                            isBuffering = false
                            streamError = "Định dạng video này chưa phát trực tuyến được. Hãy bấm \"Mở trên Drive\" để xem bản chuyển mã mượt hơn."
                            true
                        }
                        setVideoURI(Uri.parse(streamUrl))
                    }
                },
                onRelease = { view ->
                    runCatching { view.stopPlayback() }
                }
            )
        }
        if (isBuffering) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.Black.copy(alpha = 0.65f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Đang đệm video...",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun OnlineCloudAudioPlayer(
    title: String,
    mediaUrl: String,
    mimeType: String,
    accessToken: String
) {
    var isPrepared by remember(mediaUrl) { mutableStateOf(false) }
    var isPlaying by remember(mediaUrl) { mutableStateOf(false) }
    var durationMs by remember(mediaUrl) { mutableIntStateOf(0) }
    var positionMs by remember(mediaUrl) { mutableIntStateOf(0) }
    var errorMsg by remember(mediaUrl) { mutableStateOf<String?>(null) }
    var playerRef by remember(mediaUrl) { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(mediaUrl, accessToken, mimeType) {
        val proxy = CloudVideoStreamProxy(
            targetUrl = mediaUrl,
            accessToken = accessToken,
            fallbackContentType = mimeType
        )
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
            val streamUrl = proxy.start()
            mp.setDataSource(streamUrl)
            mp.prepareAsync()
        }.onFailure {
            errorMsg = it.message ?: "Không thể phát âm thanh trực tuyến."
        }
        onDispose {
            runCatching { mp.release() }
            proxy.stop()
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
            !isPrepared -> CircularProgressIndicator(
                modifier = Modifier.size(34.dp),
                strokeWidth = 3.dp,
                color = MaterialTheme.colorScheme.primary
            )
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
