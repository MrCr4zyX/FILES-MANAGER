package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.drawable.Animatable
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.SubcomposeAsyncImage
import coil.drawable.MovieDrawable
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.repeatCount
import com.example.cloud.CloudMediaEngine
import com.example.cloud.CloudVideoStreamProxy
import com.example.util.ImageCacheManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
internal fun ZoomableCloudImage(
    mediaUrl: String,
    revisionKey: String?,
    thumbnailFallbackUrl: String?,
    accessToken: String,
    contentDescription: String,
    isGif: Boolean,
    isCurrentPage: Boolean,
    isAnimationPaused: Boolean,
    onAnimatableDetected: (Boolean) -> Unit,
    onZoomStateChanged: (Boolean) -> Unit,
    errorContent: @Composable () -> Unit
) {
    val context = LocalContext.current
    var scale by remember(mediaUrl) { mutableFloatStateOf(1f) }
    var offset by remember(mediaUrl) { mutableStateOf(Offset.Zero) }
    var cloudAnimatable by remember(mediaUrl) { mutableStateOf<Animatable?>(null) }

    LaunchedEffect(cloudAnimatable, isAnimationPaused) {
        val anim = cloudAnimatable ?: return@LaunchedEffect
        if (isAnimationPaused) {
            anim.stop()
        } else {
            anim.start()
        }
    }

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

    val request = remember(mediaUrl, accessToken, isGif, revisionKey) {
        ImageRequest.Builder(context)
            .data(mediaUrl)
            .addHeader("Authorization", "Bearer $accessToken")
            .apply {
                if (revisionKey != null) {
                    memoryCacheKey(revisionKey)
                    diskCacheKey(revisionKey)
                } else {
                    memoryCachePolicy(CachePolicy.DISABLED)
                    diskCachePolicy(CachePolicy.DISABLED)
                }
                if (isGif) {
                    size(if ((context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).isLowRamDevice) 1024 else 2048)
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                        allowHardware(false)
                    }
                } else {
                    size(2048, 2048)
                }
            }
            .repeatCount(MovieDrawable.REPEAT_INFINITE)
            .crossfade(!isGif)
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
            onSuccess = { success ->
                val anim = ImageCacheManager.extractAnimatable(success.result.drawable)
                cloudAnimatable = anim
                onAnimatableDetected(anim != null)
            },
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

internal tailrec fun Context.findPreviewHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findPreviewHostActivity()
    else -> null
}

internal fun formatCloudMediaDuration(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun OnlineCloudVideoPlayer(
    mediaUrl: String,
    revisionKey: String?,
    accessToken: String,
    webUrl: String?,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onOpenInBrowser: () -> Unit,
    onDownload: () -> Unit
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    var retry by remember(mediaUrl, accessToken) { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val requestId = remember(mediaUrl, accessToken, revisionKey, retry) { Any() }
    val preparedSource by produceState<Pair<Any, DataSource.Factory>?>(null, requestId) {
        value = null
        val source = withContext(Dispatchers.IO) {
            CloudMediaEngine.dataSource(context, accessToken, revisionKey != null)
        }
        value = requestId to source
    }
    val dataSource = preparedSource?.takeIf { it.first === requestId }?.second
    var isBuffering by remember(mediaUrl) { mutableStateOf(true) }
    var isPrepared by remember(mediaUrl) { mutableStateOf(false) }
    var isPlaying by remember(mediaUrl) { mutableStateOf(false) }
    var isMuted by remember(mediaUrl) { mutableStateOf(false) }
    var durationMs by remember(mediaUrl) { mutableIntStateOf(0) }
    var positionMs by remember(mediaUrl) { mutableIntStateOf(0) }
    var bufferedMs by remember(mediaUrl) { mutableIntStateOf(0) }
    var retryPositionMs by remember(mediaUrl, revisionKey) {
        mutableIntStateOf(CloudMediaEngine.savedPosition(context, revisionKey).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
    }
    var isScrubbing by remember(mediaUrl) { mutableStateOf(false) }
    var scrubMs by remember(mediaUrl) { mutableIntStateOf(0) }
    var controlsVisible by remember(mediaUrl) { mutableStateOf(true) }
    var streamError by remember(mediaUrl) { mutableStateOf<String?>(null) }

    var playerRef by remember(mediaUrl, accessToken, retry) { mutableStateOf<ExoPlayer?>(null) }
    DisposableEffect(dataSource, mediaUrl, accessToken, retry, lifecycle) {
        val source = dataSource
        isPrepared = false
        isBuffering = true
        isPlaying = false
        streamError = null
        val player = source?.let {
            runCatching { CloudMediaEngine.player(context, it, mediaUrl, revisionKey) }
                .onFailure { streamError = "Không thể khởi tạo trình phát video." }.getOrNull()
        }
        val startedAt = SystemClock.elapsedRealtime()
        var firstFrame = false
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_IDLE
                isPrepared = playbackState == Player.STATE_READY || playbackState == Player.STATE_ENDED
                if (playbackState == Player.STATE_ENDED) controlsVisible = true
                durationMs = player?.duration?.coerceIn(0L, Int.MAX_VALUE.toLong())?.toInt() ?: 0
            }

            override fun onIsPlayingChanged(value: Boolean) {
                isPlaying = value
            }

            override fun onRenderedFirstFrame() {
                if (!firstFrame) {
                    firstFrame = true
                    Log.d("CloudMedia25", "First frame ms=" + (SystemClock.elapsedRealtime() - startedAt))
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                isPrepared = false
                streamError = "Không phát được video (" + error.errorCodeName + "). Kiểm tra mạng hoặc mở trên Drive."
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) player?.pause()
        }
        lifecycle.addObserver(observer)
        playerRef = player
        player?.apply {
            addListener(listener)
            volume = if (isMuted) 0f else 1f
            playWhenReady = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            if (retryPositionMs > 0) seekTo(retryPositionMs.toLong())
            prepare()
        }
        onDispose {
            lifecycle.removeObserver(observer)
            if (player != null && player.duration > 0) CloudMediaEngine.savePosition(context, revisionKey, player.currentPosition, player.duration)
            player?.removeListener(listener)
            player?.release()
            if (playerRef === player) playerRef = null
        }
    }
    LaunchedEffect(isMuted, playerRef) {
        playerRef?.volume = if (isMuted) 0f else 1f
    }
    LaunchedEffect(playerRef, isScrubbing) {
        val player = playerRef ?: return@LaunchedEffect
        while (true) {
            if (!isScrubbing) {
                durationMs = player.duration.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
                positionMs = player.currentPosition.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
                bufferedMs = player.bufferedPosition.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
            }
            delay(if (player.isPlaying) 250L else 500L)
        }
    }

    LaunchedEffect(controlsVisible, isPlaying, isScrubbing, isBuffering) {
        if (controlsVisible && isPlaying && !isScrubbing && !isBuffering) {
            delay(3500L)
            controlsVisible = false
        }
    }

    if (streamError != null) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(streamError.orEmpty(), color = Color.White, modifier = Modifier.padding(16.dp))
            Button(onClick = { retryPositionMs = positionMs; retry++ }) { Text("Thử lại") }
            Button(onClick = onOpenInBrowser) { Text("Mở trên Drive") }
            OutlinedButton(onClick = onDownload) { Text("Tải xuống") }
        }
        return
    }
    val togglePlayPause = {
        playerRef?.let { player ->
            if (player.isPlaying || player.playWhenReady) player.pause()
            else {
                if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
                player.play()
            }
            controlsVisible = true
        }
        Unit
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                controlsVisible = !controlsVisible
            },
        contentAlignment = Alignment.Center
    ) {
        if (playerRef != null) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx -> PlayerView(ctx).apply { useController = false } },
                update = { view -> view.player = playerRef },
                onRelease = { view -> view.player = null }
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { controlsVisible = !controlsVisible }
            )
        }

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopEnd)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)
                        )
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        val activity = context.findPreviewHostActivity()
                        if (activity != null) {
                            activity.requestedOrientation = if (isLandscape) {
                                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                            } else {
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            }
                        }
                        controlsVisible = true
                    },
                    modifier = Modifier.testTag("cloud_video_rotate_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ScreenRotation,
                        contentDescription = if (isLandscape) "Xoay dọc" else "Xoay ngang",
                        tint = Color.White
                    )
                }
            }
        }

        if (isBuffering) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.Black.copy(alpha = 0.68f)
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
                        text = if (durationMs > 0) "Đang đệm · ${(bufferedMs.toLong() * 100 / durationMs).coerceIn(0, 100)}%" else "Đang đệm video...",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                }
            }
        } else {
            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.56f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
                ) {
                    IconButton(
                        onClick = togglePlayPause,
                        modifier = Modifier
                            .size(62.dp)
                            .testTag("cloud_video_center_play_pause")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Tạm dừng" else "Phát",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))
                        )
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                val displayPosMs = if (isScrubbing) scrubMs else positionMs
                val sliderMax = durationMs.coerceAtLeast(1).toFloat()
                Slider(
                    value = displayPosMs.coerceIn(0, durationMs.coerceAtLeast(1)).toFloat(),
                    onValueChange = { raw ->
                        isScrubbing = true
                        scrubMs = raw.toInt().coerceIn(0, durationMs.coerceAtLeast(0))
                        controlsVisible = true
                    },
                    onValueChangeFinished = {
                        val target = scrubMs.coerceIn(0, durationMs.coerceAtLeast(0))
                        positionMs = target
                        runCatching { playerRef?.seekTo(target.toLong()) }
                        isScrubbing = false
                    },
                    valueRange = 0f..sliderMax,
                    enabled = isPrepared && durationMs > 0,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp)
                        .testTag("cloud_video_seekbar")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = togglePlayPause,
                        enabled = isPrepared,
                        modifier = Modifier.testTag("cloud_video_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Tạm dừng" else "Tiếp tục phát",
                            tint = Color.White
                        )
                    }
                    Text(
                        text = "${formatCloudMediaDuration(displayPosMs)} / ${if (durationMs > 0) formatCloudMediaDuration(durationMs) else "--:--"}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                        color = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cloud_video_time_text")
                    )
                    IconButton(
                        onClick = {
                            isMuted = !isMuted
                            controlsVisible = true
                        },
                        modifier = Modifier.testTag("cloud_video_mute_button")
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (isMuted) "Bật tiếng" else "Tắt tiếng",
                            tint = if (isMuted) Color(0xFFFF8A80) else Color.White
                        )
                    }
                    IconButton(
                        onClick = {
                            onToggleFullscreen()
                            controlsVisible = true
                        },
                        modifier = Modifier.testTag("cloud_video_bottom_fullscreen_button")
                    ) {
                        Icon(
                            imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                            contentDescription = if (isFullscreen) "Thu nhỏ màn hình" else "Mở rộng toàn màn hình",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun OnlineCloudAudioPlayer(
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
                var isScrubbingAudio by remember(mediaUrl) { mutableStateOf(false) }
                var audioScrubMs by remember(mediaUrl) { mutableIntStateOf(0) }
                val displayPosMs = if (isScrubbingAudio) audioScrubMs else positionMs
                val sliderMax = durationMs.coerceAtLeast(1).toFloat()
                Slider(
                    value = displayPosMs.coerceIn(0, durationMs.coerceAtLeast(1)).toFloat(),
                    onValueChange = { raw ->
                        isScrubbingAudio = true
                        audioScrubMs = raw.toInt().coerceIn(0, durationMs.coerceAtLeast(0))
                    },
                    onValueChangeFinished = {
                        val target = audioScrubMs.coerceIn(0, durationMs.coerceAtLeast(0))
                        positionMs = target
                        runCatching { playerRef?.seekTo(target) }
                        isScrubbingAudio = false
                    },
                    valueRange = 0f..sliderMax,
                    enabled = isPrepared && durationMs > 0,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatCloudMediaDuration(displayPosMs),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = Color.White.copy(alpha = 0.8f)
                    )
                    Text(
                        text = if (durationMs > 0) formatCloudMediaDuration(durationMs) else "--:--",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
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
internal fun PreviewErrorState(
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
