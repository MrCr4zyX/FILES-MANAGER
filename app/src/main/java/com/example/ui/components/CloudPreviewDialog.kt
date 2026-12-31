@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.ui.components

import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.example.cloud.CloudFileItem
import com.example.cloud.CloudMediaKey
import com.example.cloud.GoogleDriveClient
import com.example.util.Formatters
import kotlinx.coroutines.delay

@Composable
fun CloudOnlinePreviewDialog(
    items: List<CloudFileItem>,
    initialIndex: Int,
    accessToken: String?,
    hasMorePages: Boolean = false,
    isLoadingMore: Boolean = false,
    operationMessage: String? = null,
    downloadingItemId: String? = null,
    downloadProgress: Float? = null,
    errorMessage: String? = null,
    onRequestMoreItems: () -> Unit = {},
    onLoadTextPreview: suspend (CloudFileItem) -> Result<String>,
    onDownload: (CloudFileItem) -> Unit,
    onDismiss: () -> Unit
) {
    if (items.isEmpty()) return
    val safeInitial = initialIndex.coerceIn(0, items.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeInitial) { items.size }
    val currentItem = items[pagerState.currentPage.coerceIn(0, items.lastIndex)]
    val currentKind = remember(currentItem.id, currentItem.effectiveMimeType, currentItem.name) {
        classifyCloudPreview(currentItem)
    }
    var isCurrentImageZoomed by remember(pagerState.currentPage) { mutableStateOf(false) }
    var isVideoFullscreen by remember { mutableStateOf(false) }
    val activeVideoFullscreen = isVideoFullscreen && currentKind == CloudPreviewKind.VIDEO
    val context = LocalContext.current
    var wasDownloadingItemName by remember { mutableStateOf<String?>(null) }
    var inlineFeedback by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    LaunchedEffect(downloadingItemId, errorMessage) {
        if (downloadingItemId != null) {
            val activeName = items.firstOrNull { it.id == downloadingItemId }?.name ?: currentItem.name
            wasDownloadingItemName = activeName
            inlineFeedback = null
        } else if (wasDownloadingItemName != null) {
            val finishedName = wasDownloadingItemName.orEmpty()
            wasDownloadingItemName = null
            val message = errorMessage?.takeIf { it.isNotBlank() }
                ?: "Đã tải xuống: $finishedName"
            val isError = !errorMessage.isNullOrBlank()
            inlineFeedback = message to isError
        }
    }

    LaunchedEffect(inlineFeedback) {
        val currentFeedback = inlineFeedback ?: return@LaunchedEffect
        if (!currentFeedback.second) {
            delay(2800L)
            if (inlineFeedback == currentFeedback) inlineFeedback = null
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            context.findPreviewHostActivity()?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    LaunchedEffect(currentKind) {
        if (currentKind != CloudPreviewKind.VIDEO && isVideoFullscreen) {
            isVideoFullscreen = false
            context.findPreviewHostActivity()?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    LaunchedEffect(pagerState.currentPage, items.size, accessToken, hasMorePages, isLoadingMore) {
        if (hasMorePages && !isLoadingMore && pagerState.currentPage >= items.lastIndex - 4) onRequestMoreItems()
        if (accessToken.isNullOrBlank()) return@LaunchedEffect
        val loader = context.imageLoader
        for (idx in listOf(pagerState.currentPage + 1, pagerState.currentPage - 1)) {
            val neighbor = items.getOrNull(idx) ?: continue
            if (classifyCloudPreview(neighbor) != CloudPreviewKind.IMAGE) continue
            val thumb = upgradeDriveThumbUrl(neighbor.thumbnailUrl, 800) ?: continue
            loader.execute(ImageRequest.Builder(context).data(thumb).size(800, 800).build())
        }
    }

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
        onDismissRequest = {
            if (activeVideoFullscreen) {
                isVideoFullscreen = false
                context.findPreviewHostActivity()?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            } else {
                onDismiss()
            }
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = if (activeVideoFullscreen) Color.Black else Color(0xFF0B0F17),
            contentColor = Color.White,
            modifier = Modifier
                .fillMaxSize()
                .testTag("cloud_online_preview_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (activeVideoFullscreen) {
                            Modifier.navigationBarsPadding()
                        } else {
                            Modifier.statusBarsPadding().navigationBarsPadding()
                        }
                    )
            ) {
                if (!activeVideoFullscreen) {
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
                                add("${pagerState.currentPage + 1} / ${items.size}${if (hasMorePages) "+" else ""}")
                                if (currentItem.isGifImage) add("GIF")
                                if (currentItem.isShortcut) add("Lối tắt")
                                add("Xem trực tuyến")
                                if (currentItem.sizeBytes > 0L) add(Formatters.formatFileSize(currentItem.sizeBytes))
                            }.joinToString(" • ")
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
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
                }

                var pausedCloudGifIds by remember { mutableStateOf(emptySet<String>()) }
                var detectedCloudAnimatedIds by remember { mutableStateOf(emptySet<String>()) }

                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 0,
                    userScrollEnabled = !isCurrentImageZoomed && !activeVideoFullscreen,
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
                            .padding(horizontal = if (activeVideoFullscreen) 0.dp else 8.dp),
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
                                        revisionKey = if (!pageItem.isShortcut && pageItem.lastModifiedMillis > 0)
                                            CloudMediaKey.content(CloudMediaKey.session(accessToken), mediaUrl, pageItem.lastModifiedMillis, pageItem.sizeBytes)
                                        else null,
                                        thumbnailFallbackUrl = remember(pageItem.thumbnailUrl) {
                                            upgradeDriveThumbUrl(pageItem.thumbnailUrl, 800)
                                        },
                                        accessToken = accessToken,
                                        contentDescription = pageItem.name,
                                        isGif = pageItem.isGifImage,
                                        isCurrentPage = isCurrentPage,
                                        isAnimationPaused = (pageItem.id in pausedCloudGifIds) || !isCurrentPage,
                                        onAnimatableDetected = { isAnimatable ->
                                            if (isAnimatable) {
                                                detectedCloudAnimatedIds = detectedCloudAnimatedIds + pageItem.id
                                            }
                                        },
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
                                        revisionKey = if (!pageItem.isShortcut && pageItem.lastModifiedMillis > 0)
                                            CloudMediaKey.content(CloudMediaKey.session(accessToken), mediaUrl, pageItem.lastModifiedMillis, pageItem.sizeBytes)
                                        else null,
                                        accessToken = accessToken,
                                        webUrl = pageItem.webUrl,
                                        isFullscreen = activeVideoFullscreen,
                                        onToggleFullscreen = {
                                            val next = !isVideoFullscreen
                                            isVideoFullscreen = next
                                            if (!next) {
                                                context.findPreviewHostActivity()?.requestedOrientation =
                                                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                            }
                                        },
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

                val showDownloadBanner = downloadingItemId != null || inlineFeedback != null
                if (!activeVideoFullscreen && showDownloadBanner) {
                    val feedback = inlineFeedback
                    val isErrorBanner = downloadingItemId == null && feedback?.second == true
                    val bannerColor = when {
                        isErrorBanner -> MaterialTheme.colorScheme.errorContainer
                        downloadingItemId != null -> Color(0xFF17365A)
                        else -> Color(0xFF163022)
                    }
                    val contentTint = when {
                        isErrorBanner -> MaterialTheme.colorScheme.onErrorContainer
                        else -> Color.White
                    }
                    Surface(
                        color = bannerColor,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .testTag("cloud_preview_download_status")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (downloadingItemId != null) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = if (downloadingItemId != null) {
                                        operationMessage?.takeIf { it.isNotBlank() } ?: "Đang tải xuống..."
                                    } else {
                                        feedback?.first.orEmpty()
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = contentTint,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (downloadingItemId != null && downloadProgress != null) {
                                    Text(
                                        text = "${(downloadProgress.coerceIn(0f, 1f) * 100f).toInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            if (downloadingItemId != null) {
                                if (downloadProgress != null) {
                                    LinearProgressIndicator(
                                        progress = { downloadProgress.coerceIn(0f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("cloud_preview_download_progress")
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("cloud_preview_download_progress")
                                    )
                                }
                            }
                        }
                    }
                }

                val isCurrentCloudGifOrAnimated =
                    currentItem.isGifImage || currentItem.id in detectedCloudAnimatedIds
                if (!activeVideoFullscreen && isCurrentCloudGifOrAnimated) {
                    val isCloudGifPaused = currentItem.id in pausedCloudGifIds
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isCloudGifPaused) Color(0xCC1E293B) else Color(0xCC0EA5E9),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    pausedCloudGifIds = if (isCloudGifPaused) {
                                        pausedCloudGifIds - currentItem.id
                                    } else {
                                        pausedCloudGifIds + currentItem.id
                                    }
                                }
                                .testTag("cloud_gif_play_pause_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isCloudGifPaused) {
                                        Icons.Filled.PlayArrow
                                    } else {
                                        Icons.Filled.Pause
                                    },
                                    contentDescription = if (isCloudGifPaused) "Phát ảnh động" else "Tạm dừng ảnh động",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (isCloudGifPaused) "GIF • Tạm dừng" else "GIF • Đang phát",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                if (!activeVideoFullscreen) {
                    val isDownloadingCurrent = downloadingItemId == currentItem.id
                    val downloadBtnLabel = when {
                        isDownloadingCurrent && downloadProgress != null ->
                            "Tải ${(downloadProgress.coerceIn(0f, 1f) * 100f).toInt()}%"
                        isDownloadingCurrent -> "Đang tải..."
                        else -> "Tải xuống"
                    }
                    ResponsiveActionGroup(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), minItemWidth = 116.dp) {
                        if (!currentItem.webUrl.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = { openInBrowser(currentItem) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cloud_preview_open_web_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Drive", softWrap = true)
                            }
                        }
                        Button(
                            onClick = { onDownload(currentItem) },
                            enabled = !isDownloadingCurrent,
                            colors = ButtonDefaults.buttonColors(
                                disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                                disabledContentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cloud_preview_download_button")
                        ) {
                            if (isDownloadingCurrent) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(downloadBtnLabel, softWrap = true)
                        }
                    }
                }
            }
        }
    }
}
