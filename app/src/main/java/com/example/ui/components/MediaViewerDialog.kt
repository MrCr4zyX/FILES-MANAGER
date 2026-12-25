package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.view.WindowManager
import android.widget.VideoView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.BrightnessLow
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.model.FileItem
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun InAppMediaViewerDialog(
    item: FileItem,
    playlist: List<FileItem>,
    textContent: String?,
    isLoading: Boolean,
    folderTint: Color,
    onDismiss: () -> Unit,
    onSelectItem: (FileItem) -> Unit,
    onOpenExternal: (FileItem) -> Unit,
    onShare: (FileItem) -> Unit,
    onSaveText: (String) -> Unit,
    onExtractZip: (FileItem, Boolean) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        when {
            item.isImagePreviewable -> {
                ImageGalleryViewer(
                    item = item,
                    playlist = playlist,
                    onDismiss = onDismiss,
                    onSelectItem = onSelectItem,
                    onOpenExternal = onOpenExternal,
                    onShare = onShare
                )
            }

            item.isVideoPreviewable -> {
                BuiltInVideoPlayer(
                    item = item,
                    playlist = playlist,
                    onDismiss = onDismiss,
                    onSelectItem = onSelectItem,
                    onOpenExternal = { onOpenExternal(item) },
                    onShare = { onShare(item) }
                )
            }

            item.isAudioPreviewable -> {
                BuiltInAudioPlayer(
                    item = item,
                    playlist = playlist,
                    onDismiss = onDismiss,
                    onSelectItem = onSelectItem,
                    onOpenExternal = { onOpenExternal(item) },
                    onShare = { onShare(item) }
                )
            }

            item.isPdfPreviewable -> {
                BuiltInPdfViewer(
                    item = item,
                    onDismiss = onDismiss,
                    onOpenExternal = { onOpenExternal(item) },
                    onShare = { onShare(item) }
                )
            }

            item.isWordPreviewable -> {
                BuiltInWordViewer(
                    item = item,
                    onDismiss = onDismiss,
                    onOpenExternal = { onOpenExternal(item) },
                    onShare = { onShare(item) }
                )
            }

            item.isExcelPreviewable -> {
                BuiltInExcelViewer(
                    item = item,
                    onDismiss = onDismiss,
                    onOpenExternal = { onOpenExternal(item) },
                    onShare = { onShare(item) }
                )
            }

            item.isPptPreviewable -> {
                BuiltInPptViewer(
                    item = item,
                    onDismiss = onDismiss,
                    onOpenExternal = { onOpenExternal(item) },
                    onShare = { onShare(item) }
                )
            }

            item.isEpubPreviewable -> {
                BuiltInEpubViewer(
                    item = item,
                    onDismiss = onDismiss,
                    onOpenExternal = { onOpenExternal(item) },
                    onShare = { onShare(item) }
                )
            }

            item.isZipPreviewable -> {
                BuiltInZipViewer(
                    item = item,
                    folderTint = folderTint,
                    onDismiss = onDismiss,
                    onExtractHere = { zipItem, createSubfolder ->
                        onExtractZip(zipItem, createSubfolder)
                    },
                    onOpenExternal = { onOpenExternal(item) },
                    onShare = { onShare(item) }
                )
            }

            else -> {
                BuiltInTextViewer(
                    item = item,
                    textContent = textContent,
                    isLoading = isLoading,
                    onDismiss = onDismiss,
                    onOpenExternal = { onOpenExternal(item) },
                    onShare = { onShare(item) },
                    onSaveText = onSaveText
                )
            }
        }
    }
}

@Composable
private fun ImageGalleryViewer(
    item: FileItem,
    playlist: List<FileItem>,
    onDismiss: () -> Unit,
    onSelectItem: (FileItem) -> Unit,
    onOpenExternal: (FileItem) -> Unit,
    onShare: (FileItem) -> Unit
) {
    val gallery = remember(playlist, item.path) {
        if (playlist.isNotEmpty()) playlist else listOf(item)
    }
    val initialIndex = remember(gallery) {
        gallery.indexOfFirst { it.path == item.path }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(
        initialPage = initialIndex,
        pageCount = { gallery.size }
    )
    val scope = rememberCoroutineScope()
    var showChrome by remember { mutableStateOf(true) }
    var activePageScale by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(pagerState, gallery) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page ->
                activePageScale = 1f
                gallery.getOrNull(page)?.let { target ->
                    if (target.path != item.path) {
                        onSelectItem(target)
                    }
                }
            }
    }

    LaunchedEffect(item.path, gallery) {
        val targetIndex = gallery.indexOfFirst { it.path == item.path }
        if (targetIndex >= 0 && targetIndex != pagerState.currentPage) {
            pagerState.animateScrollToPage(targetIndex)
        }
    }

    val currentIndex = pagerState.currentPage.coerceIn(0, (gallery.size - 1).coerceAtLeast(0))
    val displayedItem = gallery.getOrElse(currentIndex) { item }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF06080D))
    ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = activePageScale <= 1.02f,
            modifier = Modifier
                .fillMaxSize()
                .testTag("image_gallery_pager")
        ) { pageIndex ->
            val pageItem = gallery[pageIndex]
            ZoomableGalleryImagePage(
                item = pageItem,
                isActivePage = pageIndex == pagerState.currentPage,
                onToggleChrome = { showChrome = !showChrome },
                onScaleChange = { newScale ->
                    if (pageIndex == pagerState.currentPage) {
                        activePageScale = newScale
                    }
                }
            )
        }

        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xCC000000), Color.Transparent)
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = Color.White
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayedItem.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${currentIndex + 1} / ${gallery.size} • ${Formatters.formatFileSize(displayedItem.sizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }
                IconButton(
                    onClick = { onShare(displayedItem) },
                    modifier = Modifier.testTag("preview_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = stringResource(R.string.action_share),
                        tint = Color.White
                    )
                }
                IconButton(
                    onClick = { onOpenExternal(displayedItem) },
                    modifier = Modifier.testTag("preview_open_external_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = stringResource(R.string.action_open_external),
                        tint = Color.White
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = showChrome && gallery.size > 1,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xCC000000))
                        )
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        if (currentIndex > 0) {
                            scope.launch { pagerState.animateScrollToPage(currentIndex - 1) }
                        }
                    },
                    enabled = currentIndex > 0
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipPrevious,
                        contentDescription = "Ảnh trước",
                        tint = if (currentIndex > 0) Color.White else Color.White.copy(alpha = 0.35f),
                        modifier = Modifier.size(30.dp)
                    )
                }

                Text(
                    text = if (activePageScale > 1.05f) {
                        "${String.format(Locale.US, "%.1fx", activePageScale)} (chạm đúp thu nhỏ)"
                    } else {
                        "Vuốt trái/phải đổi ảnh • Chạm đúp phóng to"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = {
                        if (currentIndex < gallery.lastIndex) {
                            scope.launch { pagerState.animateScrollToPage(currentIndex + 1) }
                        }
                    },
                    enabled = currentIndex < gallery.lastIndex
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = "Ảnh tiếp",
                        tint = if (currentIndex < gallery.lastIndex) Color.White else Color.White.copy(alpha = 0.35f),
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ZoomableGalleryImagePage(
    item: FileItem,
    isActivePage: Boolean,
    onToggleChrome: () -> Unit,
    onScaleChange: (Float) -> Unit
) {
    var scale by remember(item.path) { mutableFloatStateOf(1f) }
    var offset by remember(item.path) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(isActivePage) {
        if (!isActivePage && scale != 1f) {
            scale = 1f
            offset = Offset.Zero
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(item.path) {
                detectTapGestures(
                    onTap = { onToggleChrome() },
                    onDoubleTap = {
                        if (scale > 1.15f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                        onScaleChange(scale)
                    }
                )
            }
            .pointerInput(item.path) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()

                        if (pressedCount >= 2 || scale > 1.02f) {
                            val newScale = (scale * zoomChange).coerceIn(1f, 5f)
                            scale = newScale
                            if (newScale > 1.02f) {
                                offset += panChange
                            } else {
                                offset = Offset.Zero
                            }
                            onScaleChange(scale)
                            event.changes.forEach { change ->
                                if (change.pressed) change.consume()
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = File(item.path),
            contentDescription = item.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                )
        )
    }
}

@Composable
private fun BuiltInVideoPlayer(
    item: FileItem,
    playlist: List<FileItem>,
    onDismiss: () -> Unit,
    onSelectItem: (FileItem) -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val gestureScope = rememberCoroutineScope()

    val toggleOrientation: () -> Unit = {
        activity?.requestedOrientation = if (isLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.window?.let { win ->
                val lp = win.attributes
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                win.attributes = lp
            }
        }
    }

    val currentIndex = remember(item.path, playlist) {
        playlist.indexOfFirst { it.path == item.path }.coerceAtLeast(0)
    }

    val speedOptions = remember { listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f) }
    var videoViewRef by remember(item.path) { mutableStateOf<VideoView?>(null) }
    var mediaPlayerRef by remember(item.path) { mutableStateOf<MediaPlayer?>(null) }
    var isPlaying by remember(item.path) { mutableStateOf(true) }
    var isMuted by remember(item.path) { mutableStateOf(false) }
    var isLocked by remember(item.path) { mutableStateOf(false) }
    var showUnlockPill by remember(item.path) { mutableStateOf(false) }
    var playbackSpeed by remember(item.path) { mutableFloatStateOf(1.0f) }
    var durationMs by remember(item.path) { mutableIntStateOf(0) }
    var positionMs by remember(item.path) { mutableIntStateOf(0) }
    var isSeeking by remember(item.path) { mutableStateOf(false) }
    var playbackError by remember(item.path) { mutableStateOf<String?>(null) }
    var showControls by remember { mutableStateOf(true) }

    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    val maxVolume = remember(audioManager) {
        audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
    }
    var volumeFraction by remember {
        val current = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: (maxVolume / 2)
        mutableFloatStateOf((current.toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f))
    }
    var isAdjustingVolume by remember { mutableStateOf(false) }
    var showVolumeHud by remember { mutableStateOf(false) }
    var volumeHudPulse by remember { mutableIntStateOf(0) }

    var brightnessFraction by remember {
        val current = activity?.window?.attributes?.screenBrightness?.takeIf { it in 0f..1f } ?: 0.5f
        mutableFloatStateOf(current)
    }
    var isAdjustingBrightness by remember { mutableStateOf(false) }
    var showBrightnessHud by remember { mutableStateOf(false) }
    var brightnessHudPulse by remember { mutableIntStateOf(0) }

    var seekHudLabel by remember { mutableStateOf<String?>(null) }
    var seekHudPulse by remember { mutableIntStateOf(0) }

    LaunchedEffect(volumeHudPulse, isAdjustingVolume) {
        if (showVolumeHud && !isAdjustingVolume) {
            delay(900L)
            showVolumeHud = false
        }
    }

    LaunchedEffect(brightnessHudPulse, isAdjustingBrightness) {
        if (showBrightnessHud && !isAdjustingBrightness) {
            delay(900L)
            showBrightnessHud = false
        }
    }

    LaunchedEffect(seekHudPulse) {
        if (seekHudLabel != null) {
            delay(800L)
            seekHudLabel = null
        }
    }

    LaunchedEffect(showUnlockPill, isLocked) {
        if (showUnlockPill && isLocked) {
            delay(2200L)
            showUnlockPill = false
        }
    }

    LaunchedEffect(item.path, isPlaying, isSeeking) {
        while (true) {
            val view = videoViewRef
            if (view != null && !isSeeking) {
                runCatching {
                    if (view.duration > 0) durationMs = view.duration
                    positionMs = view.currentPosition
                    isPlaying = view.isPlaying
                }
            }
            delay(250L)
        }
    }

    DisposableEffect(item.path) {
        onDispose {
            runCatching { videoViewRef?.stopPlayback() }
            mediaPlayerRef = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .align(Alignment.Center),
            factory = { ctx ->
                VideoView(ctx).apply {
                    videoViewRef = this
                    setOnPreparedListener { mp ->
                        mediaPlayerRef = mp
                        durationMs = mp.duration.coerceAtLeast(0)
                        mp.setVolume(if (isMuted) 0f else 1f, if (isMuted) 0f else 1f)
                        runCatching {
                            if (playbackSpeed != 1.0f) {
                                mp.playbackParams = mp.playbackParams.setSpeed(playbackSpeed)
                            }
                        }
                        playbackError = null
                        start()
                        isPlaying = true
                    }
                    setOnCompletionListener {
                        isPlaying = false
                        if (currentIndex < playlist.lastIndex) {
                            onSelectItem(playlist[currentIndex + 1])
                        }
                    }
                    setOnErrorListener { _, _, _ ->
                        playbackError = "Định dạng video này chưa hỗ trợ phát trực tiếp. Bạn có thể mở bằng app ngoài."
                        isPlaying = false
                        true
                    }
                    setVideoURI(Uri.fromFile(File(item.path)))
                }
            },
            update = { view ->
                videoViewRef = view
                val targetUri = Uri.fromFile(File(item.path))
                if (view.tag != item.path) {
                    view.tag = item.path
                    playbackError = null
                    view.setVideoURI(targetUri)
                }
            }
        )

        // Left-edge swipe: brightness; Right-edge swipe: volume; Double-tap: seek ±10s or play/pause; Tap: toggle controls
        var pendingSingleTapJob by remember(item.path) { mutableStateOf<Job?>(null) }
        var lastTapTimeMs by remember(item.path) { mutableStateOf(0L) }
        var lastTapPos by remember(item.path) { mutableStateOf(Offset.Zero) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(item.path, audioManager, maxVolume, isLocked) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val isRightEdgeZone = down.position.x >= size.width * 0.55f
                        val isLeftEdgeZone = down.position.x <= size.width * 0.45f
                        var totalDx = 0f
                        var totalDy = 0f
                        var draggingVolume = false
                        var draggingBrightness = false
                        var movedBeyondSlop = false
                        val touchSlop = viewConfiguration.touchSlop
                        val dragRangePx = (size.height * 0.55f).coerceAtLeast(220f)
                        val startVol = (audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0).toFloat()
                        val startBrightness = brightnessFraction
                        var lastAppliedVol = startVol.roundToInt()

                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                    ?: break

                                if (!change.pressed) {
                                    break
                                }

                                val delta = change.position - change.previousPosition
                                totalDx += delta.x
                                totalDy += delta.y

                                if (!movedBeyondSlop && hypot(totalDx, totalDy) > touchSlop) {
                                    movedBeyondSlop = true
                                    if (!isLocked && abs(totalDy) > abs(totalDx) * 1.15f) {
                                        if (isRightEdgeZone) {
                                            draggingVolume = true
                                            isAdjustingVolume = true
                                            showVolumeHud = true
                                        } else if (isLeftEdgeZone) {
                                            draggingBrightness = true
                                            isAdjustingBrightness = true
                                            showBrightnessHud = true
                                        }
                                    }
                                }

                                if (draggingVolume) {
                                    change.consume()
                                    val deltaVol = (-totalDy / dragRangePx) * maxVolume.toFloat()
                                    val targetFloat = (startVol + deltaVol).coerceIn(0f, maxVolume.toFloat())
                                    val targetInt = targetFloat.roundToInt().coerceIn(0, maxVolume)
                                    volumeFraction = (targetFloat / maxVolume.toFloat()).coerceIn(0f, 1f)

                                    if (targetInt != lastAppliedVol) {
                                        lastAppliedVol = targetInt
                                        runCatching {
                                            audioManager?.setStreamVolume(
                                                AudioManager.STREAM_MUSIC,
                                                targetInt,
                                                0
                                            )
                                        }
                                        if (targetInt > 0 && isMuted) {
                                            isMuted = false
                                            runCatching { mediaPlayerRef?.setVolume(1f, 1f) }
                                        }
                                    }
                                } else if (draggingBrightness) {
                                    change.consume()
                                    val deltaBright = (-totalDy / dragRangePx)
                                    val targetBright = (startBrightness + deltaBright).coerceIn(0.02f, 1f)
                                    brightnessFraction = targetBright
                                    activity?.window?.let { win ->
                                        val lp = win.attributes
                                        lp.screenBrightness = targetBright
                                        win.attributes = lp
                                    }
                                }
                            }

                            if (!movedBeyondSlop && !draggingVolume && !draggingBrightness) {
                                if (isLocked) {
                                    showUnlockPill = !showUnlockPill
                                } else {
                                    val now = System.currentTimeMillis()
                                    val isDoubleTap = (now - lastTapTimeMs) <= 270L &&
                                        hypot(down.position.x - lastTapPos.x, down.position.y - lastTapPos.y) <= 160f

                                    if (isDoubleTap) {
                                        pendingSingleTapJob?.cancel()
                                        lastTapTimeMs = 0L
                                        val width = size.width.toFloat().coerceAtLeast(1f)
                                        when {
                                            down.position.x < width * 0.36f -> {
                                                val target = (positionMs - 10_000).coerceAtLeast(0)
                                                runCatching { videoViewRef?.seekTo(target) }
                                                positionMs = target
                                                seekHudLabel = "-10 giây"
                                                seekHudPulse++
                                            }
                                            down.position.x > width * 0.64f -> {
                                                val target = (positionMs + 10_000).coerceAtMost(durationMs.coerceAtLeast(positionMs + 10_000))
                                                runCatching { videoViewRef?.seekTo(target) }
                                                positionMs = target
                                                seekHudLabel = "+10 giây"
                                                seekHudPulse++
                                            }
                                            else -> {
                                                val view = videoViewRef
                                                if (view != null) {
                                                    if (view.isPlaying) {
                                                        view.pause()
                                                        isPlaying = false
                                                        seekHudLabel = "Tạm dừng"
                                                    } else {
                                                        view.start()
                                                        isPlaying = true
                                                        seekHudLabel = "Tiếp tục"
                                                    }
                                                    seekHudPulse++
                                                }
                                            }
                                        }
                                    } else {
                                        lastTapTimeMs = now
                                        lastTapPos = down.position
                                        pendingSingleTapJob?.cancel()
                                        pendingSingleTapJob = gestureScope.launch {
                                            delay(275L)
                                            showControls = !showControls
                                        }
                                    }
                                }
                            }
                        } finally {
                            if (draggingVolume) {
                                isAdjustingVolume = false
                                volumeHudPulse += 1
                            }
                            if (draggingBrightness) {
                                isAdjustingBrightness = false
                                brightnessHudPulse += 1
                            }
                        }
                    }
                }
                .testTag("video_gesture_layer")
        )

        // Volume HUD
        AnimatedVisibility(
            visible = showVolumeHud,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            val volumePercent = (volumeFraction * 100f).roundToInt().coerceIn(0, 100)
            val volIcon = when {
                volumePercent == 0 -> Icons.AutoMirrored.Filled.VolumeOff
                volumePercent < 50 -> Icons.AutoMirrored.Filled.VolumeDown
                else -> Icons.AutoMirrored.Filled.VolumeUp
            }
            VideoMetricHudCard(
                icon = volIcon,
                percent = volumePercent,
                fraction = volumeFraction,
                label = "Âm lượng",
                modifier = Modifier.testTag("video_volume_hud")
            )
        }

        // Brightness HUD
        AnimatedVisibility(
            visible = showBrightnessHud,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            val brightPercent = (brightnessFraction * 100f).roundToInt().coerceIn(2, 100)
            val brightIcon = when {
                brightPercent < 30 -> Icons.Filled.BrightnessLow
                brightPercent < 70 -> Icons.Filled.BrightnessMedium
                else -> Icons.Filled.BrightnessHigh
            }
            VideoMetricHudCard(
                icon = brightIcon,
                percent = brightPercent,
                fraction = brightnessFraction,
                label = "Độ sáng",
                modifier = Modifier.testTag("video_brightness_hud")
            )
        }

        // Double-tap Seek HUD
        AnimatedVisibility(
            visible = seekHudLabel != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xCC0D111A),
                contentColor = Color.White,
                modifier = Modifier.testTag("video_seek_hud")
            ) {
                Text(
                    text = seekHudLabel.orEmpty(),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                )
            }
        }

        // Screen Unlock Floating Pill when Locked
        AnimatedVisibility(
            visible = isLocked && showUnlockPill,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 32.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xE0141B29),
                contentColor = Color.White,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(999.dp))
                    .clickable {
                        isLocked = false
                        showUnlockPill = false
                        showControls = true
                    }
                    .testTag("video_unlock_pill_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text("Đã khóa màn hình • Chạm để mở", style = MaterialTheme.typography.labelLarge, color = Color.White)
                }
            }
        }

        if (playbackError != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = playbackError.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Button(onClick = onOpenExternal) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.action_open_external))
                }
            }
        }

        AnimatedVisibility(
            visible = showControls && !isLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xD9000000), Color.Transparent)
                        )
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close), tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${currentIndex + 1} / ${playlist.size} • ${Formatters.formatFileSize(item.sizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }
                IconButton(
                    onClick = {
                        isLocked = true
                        showControls = false
                        showUnlockPill = true
                    },
                    modifier = Modifier.testTag("video_lock_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.LockOpen,
                        contentDescription = "Khóa cảm ứng màn hình",
                        tint = Color.White
                    )
                }
                IconButton(
                    onClick = toggleOrientation,
                    modifier = Modifier.testTag("video_rotate_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ScreenRotation,
                        contentDescription = if (isLandscape) "Xoay dọc" else "Xoay ngang",
                        tint = Color.White
                    )
                }
                IconButton(
                    onClick = {
                        isMuted = !isMuted
                        val v = if (isMuted) 0f else 1f
                        runCatching { mediaPlayerRef?.setVolume(v, v) }
                    }
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = if (isMuted) "Bật tiếng" else "Tắt tiếng",
                        tint = Color.White
                    )
                }
                IconButton(onClick = onShare) {
                    Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.action_share), tint = Color.White)
                }
                IconButton(onClick = onOpenExternal) {
                    Icon(
                        Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = stringResource(R.string.action_open_external),
                        tint = Color.White
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = showControls && !isLocked && playbackError == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xE6000000))
                        )
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Slider(
                    value = if (durationMs > 0) positionMs.coerceIn(0, durationMs).toFloat() else 0f,
                    onValueChange = {
                        isSeeking = true
                        positionMs = it.toInt()
                    },
                    onValueChangeFinished = {
                        runCatching { videoViewRef?.seekTo(positionMs) }
                        isSeeking = false
                    },
                    valueRange = 0f..(durationMs.coerceAtLeast(1).toFloat()),
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatMediaDuration(positionMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.16f),
                            contentColor = Color.White,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    val nextSpeed = speedOptions[(speedOptions.indexOf(playbackSpeed) + 1) % speedOptions.size]
                                    playbackSpeed = nextSpeed
                                    runCatching {
                                        mediaPlayerRef?.let { mp ->
                                            mp.playbackParams = mp.playbackParams.setSpeed(nextSpeed)
                                        }
                                    }
                                }
                                .testTag("video_speed_pill_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Filled.Speed, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                Text(
                                    text = "${playbackSpeed}x",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.16f),
                            contentColor = Color.White,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = toggleOrientation)
                                .testTag("video_rotate_pill_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ScreenRotation,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (isLandscape) "Xoay dọc" else "Xoay ngang",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                    }
                    Text(
                        text = formatMediaDuration(durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { if (currentIndex > 0) onSelectItem(playlist[currentIndex - 1]) },
                        enabled = currentIndex > 0
                    ) {
                        Icon(
                            Icons.Filled.SkipPrevious,
                            contentDescription = "Video trước",
                            tint = if (currentIndex > 0) Color.White else Color.White.copy(alpha = 0.35f),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            val target = (positionMs - 10_000).coerceAtLeast(0)
                            runCatching { videoViewRef?.seekTo(target) }
                            positionMs = target
                        }
                    ) {
                        Icon(Icons.Filled.Replay10, contentDescription = "Tua lùi 10 giây", tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .clickable {
                                val view = videoViewRef ?: return@clickable
                                if (view.isPlaying) {
                                    view.pause()
                                    isPlaying = false
                                } else {
                                    view.start()
                                    isPlaying = true
                                }
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (isPlaying) "Tạm dừng" else "Phát",
                                tint = Color.Black,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            val target = (positionMs + 10_000).coerceAtMost(durationMs)
                            runCatching { videoViewRef?.seekTo(target) }
                            positionMs = target
                        }
                    ) {
                        Icon(Icons.Filled.Forward10, contentDescription = "Tua tới 10 giây", tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                    IconButton(
                        onClick = { if (currentIndex < playlist.lastIndex) onSelectItem(playlist[currentIndex + 1]) },
                        enabled = currentIndex < playlist.lastIndex
                    ) {
                        Icon(
                            Icons.Filled.SkipNext,
                            contentDescription = "Video tiếp",
                            tint = if (currentIndex < playlist.lastIndex) Color.White else Color.White.copy(alpha = 0.35f),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }
    }
}

private data class AudioTrackMeta(
    val title: String,
    val artist: String,
    val albumArt: Bitmap?
)

@Composable
private fun BuiltInAudioPlayer(
    item: FileItem,
    playlist: List<FileItem>,
    onDismiss: () -> Unit,
    onSelectItem: (FileItem) -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit
) {
    val context = LocalContext.current
    val currentIndex = remember(item.path, playlist) {
        playlist.indexOfFirst { it.path == item.path }.coerceAtLeast(0)
    }

    var meta by remember(item.path) {
        mutableStateOf(AudioTrackMeta(title = item.name.substringBeforeLast('.'), artist = "Tệp âm thanh cục bộ", albumArt = null))
    }
    var mediaPlayer by remember(item.path) { mutableStateOf<MediaPlayer?>(null) }
    var isPlaying by remember(item.path) { mutableStateOf(false) }
    var isLooping by remember { mutableStateOf(false) }
    var durationMs by remember(item.path) { mutableIntStateOf(0) }
    var positionMs by remember(item.path) { mutableIntStateOf(0) }
    var isSeeking by remember(item.path) { mutableStateOf(false) }
    var errorMessage by remember(item.path) { mutableStateOf<String?>(null) }

    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    val maxVolume = remember(audioManager) {
        audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
    }
    var volumeFraction by remember {
        val current = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: (maxVolume / 2)
        mutableFloatStateOf((current.toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f))
    }
    var lastNonZeroVolume by remember {
        mutableFloatStateOf(if (volumeFraction > 0.01f) volumeFraction else 0.5f)
    }
    var showVolumePanel by remember { mutableStateOf(false) }

    fun applyStreamVolume(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        volumeFraction = clamped
        if (clamped > 0.01f) lastNonZeroVolume = clamped
        val targetIndex = (clamped * maxVolume).toInt().coerceIn(0, maxVolume)
        runCatching {
            audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, targetIndex, 0)
        }
    }

    LaunchedEffect(item.path) {
        val loaded = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(item.path)
                val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    ?.takeIf { it.isNotBlank() }
                    ?: item.name.substringBeforeLast('.')
                val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?.takeIf { it.isNotBlank() }
                    ?: "Nghệ sĩ không rõ"
                val artBytes = retriever.embeddedPicture
                val bmp = artBytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                AudioTrackMeta(title = title, artist = artist, albumArt = bmp)
            } catch (_: Exception) {
                AudioTrackMeta(title = item.name.substringBeforeLast('.'), artist = "Tệp âm thanh cục bộ", albumArt = null)
            } finally {
                runCatching { retriever.release() }
            }
        }
        meta = loaded
    }

    DisposableEffect(item.path) {
        val player = MediaPlayer()
        mediaPlayer = player
        runCatching {
            player.setDataSource(context, Uri.fromFile(File(item.path)))
            player.isLooping = isLooping
            player.setOnPreparedListener { mp ->
                durationMs = mp.duration.coerceAtLeast(0)
                mp.start()
                isPlaying = true
            }
            player.setOnCompletionListener {
                if (!isLooping) {
                    isPlaying = false
                    if (currentIndex < playlist.lastIndex) {
                        onSelectItem(playlist[currentIndex + 1])
                    }
                }
            }
            player.setOnErrorListener { _, _, _ ->
                errorMessage = "Không thể phát tệp âm thanh này trực tiếp."
                isPlaying = false
                true
            }
            player.prepareAsync()
        }.onFailure {
            errorMessage = "Không thể mở tệp âm thanh này."
        }

        onDispose {
            runCatching {
                if (player.isPlaying) player.stop()
                player.release()
            }
            mediaPlayer = null
        }
    }

    LaunchedEffect(isLooping, mediaPlayer) {
        runCatching { mediaPlayer?.isLooping = isLooping }
    }

    LaunchedEffect(item.path, isPlaying, isSeeking) {
        while (true) {
            val mp = mediaPlayer
            if (mp != null && !isSeeking) {
                runCatching {
                    if (mp.duration > 0) durationMs = mp.duration
                    positionMs = mp.currentPosition
                    isPlaying = mp.isPlaying
                }
            }
            delay(250L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0E1728), Color(0xFF090D16), Color(0xFF06080E))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close), tint = Color.White)
                }
                Text(
                    text = "Trình phát nhạc (${currentIndex + 1}/${playlist.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center
                )
                IconButton(onClick = onShare) {
                    Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.action_share), tint = Color.White)
                }
                IconButton(onClick = onOpenExternal) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = stringResource(R.string.action_open_external), tint = Color.White)
                }
            }

            Spacer(modifier = Modifier.weight(0.6f))

            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .aspectRatio(1f),
                shape = RoundedCornerShape(28.dp),
                color = Color(0xFF172238),
                tonalElevation = 8.dp
            ) {
                val bmp = meta.albumArt
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = meta.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(Color(0xFF1D4ED8), Color(0xFF121C33))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MusicNote,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.size(92.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            Text(
                text = meta.title,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${meta.artist} • ${Formatters.formatFileSize(item.sizeBytes)}",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (errorMessage != null) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(text = errorMessage.orEmpty(), color = Color(0xFFF87171), style = MaterialTheme.typography.bodySmall)
            }

            Spacer(modifier = Modifier.height(24.dp))

            Slider(
                value = if (durationMs > 0) positionMs.coerceIn(0, durationMs).toFloat() else 0f,
                onValueChange = {
                    isSeeking = true
                    positionMs = it.toInt()
                },
                onValueChangeFinished = {
                    runCatching { mediaPlayer?.seekTo(positionMs) }
                    isSeeking = false
                },
                valueRange = 0f..(durationMs.coerceAtLeast(1).toFloat()),
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatMediaDuration(positionMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.85f)
                )
                Text(
                    text = formatMediaDuration(durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.65f)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { isLooping = !isLooping }) {
                    Icon(
                        imageVector = if (isLooping) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                        contentDescription = if (isLooping) "Lặp 1 bài" else "Không lặp",
                        tint = if (isLooping) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.65f)
                    )
                }
                IconButton(
                    onClick = { if (currentIndex > 0) onSelectItem(playlist[currentIndex - 1]) },
                    enabled = currentIndex > 0
                ) {
                    Icon(
                        Icons.Filled.SkipPrevious,
                        contentDescription = "Bài trước",
                        tint = if (currentIndex > 0) Color.White else Color.White.copy(alpha = 0.3f),
                        modifier = Modifier.size(32.dp)
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(66.dp)
                        .clip(CircleShape)
                        .clickable {
                            val mp = mediaPlayer ?: return@clickable
                            runCatching {
                                if (mp.isPlaying) {
                                    mp.pause()
                                    isPlaying = false
                                } else {
                                    mp.start()
                                    isPlaying = true
                                }
                            }
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Tạm dừng" else "Phát",
                            tint = Color.Black,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
                IconButton(
                    onClick = { if (currentIndex < playlist.lastIndex) onSelectItem(playlist[currentIndex + 1]) },
                    enabled = currentIndex < playlist.lastIndex
                ) {
                    Icon(
                        Icons.Filled.SkipNext,
                        contentDescription = "Bài tiếp",
                        tint = if (currentIndex < playlist.lastIndex) Color.White else Color.White.copy(alpha = 0.3f),
                        modifier = Modifier.size(32.dp)
                    )
                }
                val speakerIcon = when {
                    volumeFraction <= 0.01f -> Icons.AutoMirrored.Filled.VolumeOff
                    volumeFraction < 0.5f -> Icons.AutoMirrored.Filled.VolumeDown
                    else -> Icons.AutoMirrored.Filled.VolumeUp
                }
                IconButton(
                    onClick = {
                        if (!showVolumePanel) {
                            val current = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC)
                            if (current != null) {
                                volumeFraction = (current.toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f)
                            }
                        }
                        showVolumePanel = !showVolumePanel
                    },
                    modifier = Modifier.testTag("audio_volume_button")
                ) {
                    Icon(
                        imageVector = speakerIcon,
                        contentDescription = "Chỉnh âm lượng",
                        tint = if (showVolumePanel) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.88f)
                    )
                }
            }

            AnimatedVisibility(visible = showVolumePanel) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = 0.10f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp)
                        .testTag("audio_volume_panel")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (volumeFraction <= 0.01f) {
                                    applyStreamVolume(lastNonZeroVolume.coerceAtLeast(0.35f))
                                } else {
                                    applyStreamVolume(0f)
                                }
                            },
                            modifier = Modifier.testTag("audio_mute_toggle_button")
                        ) {
                            Icon(
                                imageVector = when {
                                    volumeFraction <= 0.01f -> Icons.AutoMirrored.Filled.VolumeOff
                                    volumeFraction < 0.5f -> Icons.AutoMirrored.Filled.VolumeDown
                                    else -> Icons.AutoMirrored.Filled.VolumeUp
                                },
                                contentDescription = if (volumeFraction <= 0.01f) "Bật âm thanh" else "Tắt âm thanh",
                                tint = Color.White
                            )
                        }
                        Slider(
                            value = volumeFraction,
                            onValueChange = { applyStreamVolume(it) },
                            valueRange = 0f..1f,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("audio_volume_slider")
                        )
                        Text(
                            text = "${(volumeFraction * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.width(42.dp),
                            textAlign = TextAlign.End
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(0.8f))
        }
    }
}

@Composable
private fun BuiltInTextViewer(
    item: FileItem,
    textContent: String?,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit,
    onSaveText: (String) -> Unit
) {
    var isEditing by remember(item.path) { mutableStateOf(false) }
    var editableText by remember(item.path, textContent) { mutableStateOf(textContent.orEmpty()) }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(10.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 4.dp
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = Formatters.formatFileSize(item.sizeBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (item.isTextPreviewable && item.canWrite && !isLoading) {
                    IconButton(
                        onClick = {
                            if (isEditing) {
                                onSaveText(editableText)
                                isEditing = false
                            } else {
                                isEditing = true
                            }
                        },
                        modifier = Modifier.testTag("preview_edit_save_button")
                    ) {
                        Icon(
                            imageVector = if (isEditing) Icons.Filled.Save else Icons.Filled.Edit,
                            contentDescription = if (isEditing) "Lưu" else "Chỉnh sửa",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                IconButton(onClick = onShare) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = stringResource(R.string.action_share),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = onOpenExternal,
                    modifier = Modifier.testTag("preview_open_external_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = stringResource(R.string.action_open_external),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            HorizontalDivider()

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isLoading -> CircularProgressIndicator()
                    item.isTextPreviewable -> {
                        if (isEditing) {
                            OutlinedTextField(
                                value = editableText,
                                onValueChange = { editableText = it },
                                textStyle = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                            ) {
                                Text(
                                    text = textContent.orEmpty().ifEmpty { "(Tệp trống)" },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFamily
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    else -> {
                        OutlinedButton(onClick = onOpenExternal) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.action_open_external))
                        }
                    }
                }
            }
        }
    }
}

private fun formatMediaDuration(ms: Int): String {
    val totalSeconds = (ms.coerceAtLeast(0)) / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

@Composable
private fun VideoMetricHudCard(
    icon: ImageVector,
    percent: Int,
    fraction: Float,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xCC0D111A),
        contentColor = Color.White,
        modifier = modifier.width(156.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = "$label $percent%",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White
            )
            LinearProgressIndicator(
                progress = { fraction.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = Color.White.copy(alpha = 0.25f)
            )
        }
    }
}

