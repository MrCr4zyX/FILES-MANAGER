package com.example.ui.components

import android.Manifest
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.util.Rational
import android.view.WindowManager
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.BrightnessLow
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.SubtitlesOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.model.FileItem
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.util.Formatters
import com.example.util.SubtitleCue
import com.example.util.SubtitleParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class VideoAspectMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    RATIO_16_9("16:9");

    fun next(): VideoAspectMode = when (this) {
        FIT -> FILL
        FILL -> RATIO_16_9
        RATIO_16_9 -> FIT
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

@Composable
fun BuiltInVideoPlayerScreen(
    item: FileItem,
    playlist: List<FileItem>,
    savedPositionMs: Int,
    autoPlayNext: Boolean = false,
    onAutoPlayNextChange: (Boolean) -> Unit = {},
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    onDeleteFile: (FileItem) -> Unit = {},
    onRenameFile: (FileItem, String) -> Unit = { _, _ -> },
    onLockChanged: (Boolean) -> Unit = {},
    onSavePosition: (path: String, positionMs: Int) -> Unit,
    onPlayAsBackgroundAudio: (item: FileItem, positionMs: Int) -> Unit,
    onDismiss: () -> Unit,
    onSelectItem: (FileItem) -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit
) {
    if (item.extension.equals("webm", ignoreCase = true)) {
        WebmPlayerScreen(item, onDismiss, onOpenExternal, onShare)
        return
    }
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val activity = remember(context) { context.findHostActivity() }
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isInPip = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        activity?.isInPictureInPictureMode == true
    } else false
    val gestureScope = rememberCoroutineScope()

    val toggleOrientation: () -> Unit = {
        activity?.requestedOrientation = if (isLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    val currentIndex = remember(item.path, playlist) {
        playlist.indexOfFirst { it.path == item.path }.coerceAtLeast(0)
    }

    val speedOptions = remember { listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f) }
    var pendingBgAudioPos by remember { mutableStateOf<Int?>(null) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        val targetPos = pendingBgAudioPos
        pendingBgAudioPos = null
        if (targetPos != null) {
            onPlayAsBackgroundAudio(item, targetPos)
        }
    }

    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
    var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }
    var videoNaturalWidth by remember(item.path) { mutableIntStateOf(16) }
    var videoNaturalHeight by remember(item.path) { mutableIntStateOf(9) }
    var aspectMode by remember { mutableStateOf(VideoAspectMode.FIT) }
    var isPlaying by remember(item.path) { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var isLocked by remember { mutableStateOf(false) }
    var showUnlockPill by remember { mutableStateOf(false) }
    var unlockPillPulse by remember { mutableIntStateOf(0) }
    var unlockHoldProgress by remember { mutableFloatStateOf(0f) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }

    LaunchedEffect(isLocked) {
        onLockChanged(isLocked)
        if (!isLocked) unlockHoldProgress = 0f
    }

    // Intercept Back press while touch-locked so accidental back gestures cannot exit the video
    BackHandler(enabled = isLocked) {
        showUnlockPill = true
        unlockPillPulse++
    }
    var durationMs by remember(item.path) { mutableIntStateOf(0) }
    var positionMs by remember(item.path) { mutableIntStateOf(0) }
    var isSeeking by remember(item.path) { mutableStateOf(false) }
    var playbackError by remember(item.path) { mutableStateOf<String?>(null) }
    var showControls by remember { mutableStateOf(true) }
    var appliedResume by remember(item.path) { mutableStateOf(false) }
    var showBottomMoreMenu by remember { mutableStateOf(false) }
    var showDetailsDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameInput by remember(item.path) { mutableStateOf(item.name) }

    // Subtitle state (auto-loads .srt/.ass/.ssa matching video filename)
    var subtitleFileName by remember(item.path) { mutableStateOf<String?>(null) }
    var subtitleCues by remember(item.path) { mutableStateOf<List<SubtitleCue>>(emptyList()) }
    var subtitlesEnabled by remember(item.path) { mutableStateOf(true) }

    LaunchedEffect(item.path) {
        val loaded = withContext(Dispatchers.IO) {
            SubtitleParser.loadMatchingSubtitle(File(item.path))
        }
        subtitleFileName = loaded?.first
        subtitleCues = loaded?.second.orEmpty()
    }

    val activeSubtitleText = remember(subtitleCues, positionMs, subtitlesEnabled) {
        if (!subtitlesEnabled || subtitleCues.isEmpty()) null
        else SubtitleParser.findActiveCue(subtitleCues, positionMs)?.text
    }

    val latestIsMuted by rememberUpdatedState(isMuted)
    val latestPlaybackSpeed by rememberUpdatedState(playbackSpeed)
    val latestCurrentIndex by rememberUpdatedState(currentIndex)
    val latestPlaylist by rememberUpdatedState(playlist)
    val latestOnSelectItem by rememberUpdatedState(onSelectItem)
    val latestAutoPlayNext by rememberUpdatedState(autoPlayNext)
    val latestSavedPos by rememberUpdatedState(savedPositionMs)
    val latestOnSavePosition by rememberUpdatedState(onSavePosition)
    val latestPositionMs by rememberUpdatedState(positionMs)
    val latestDurationMs by rememberUpdatedState(durationMs)

    // Save resume position on exit/switch
    DisposableEffect(item.path) {
        onDispose {
            val pos = latestPositionMs
            val dur = latestDurationMs
            if (dur > 6000 && pos in 3000 until (dur - 3000)) {
                latestOnSavePosition(item.path, pos)
            } else if (dur > 0 && pos >= dur - 3000) {
                latestOnSavePosition(item.path, 0)
            }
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

    // Periodically persist resume position while playing
    LaunchedEffect(item.path, isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        while (true) {
            delay(5000L)
            val pos = latestPositionMs
            val dur = latestDurationMs
            if (dur > 6000 && pos in 3000 until (dur - 3000)) {
                latestOnSavePosition(item.path, pos)
            }
        }
    }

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

    var isScrubbingHorizontal by remember { mutableStateOf(false) }
    var scrubPreviewTargetMs by remember { mutableIntStateOf(0) }
    var scrubDeltaMs by remember { mutableIntStateOf(0) }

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
            delay(1200L)
            seekHudLabel = null
        }
    }
    LaunchedEffect(showUnlockPill, unlockPillPulse, isLocked, unlockHoldProgress) {
        if (showUnlockPill && isLocked && unlockHoldProgress == 0f) {
            delay(2600L)
            showUnlockPill = false
        }
    }

    LaunchedEffect(item.path, isPlaying, isSeeking, isScrubbingHorizontal) {
        while (true) {
            val view = videoViewRef
            if (view != null && view.tag == item.path && !isSeeking && !isScrubbingHorizontal) {
                runCatching {
                    if (view.duration > 0) durationMs = view.duration
                    positionMs = view.currentPosition
                    isPlaying = view.isPlaying
                }
            }
            delay(250L)
        }
    }

    val enterPipMode: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
            runCatching {
                val safeW = videoNaturalWidth.coerceAtLeast(1)
                val safeH = videoNaturalHeight.coerceAtLeast(1)
                val ratio = (safeW.toFloat() / safeH.toFloat()).coerceIn(0.45f, 2.3f)
                val rational = Rational((ratio * 100).roundToInt(), 100)
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(rational)
                    .build()
                activity.enterPictureInPictureMode(params)
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        val boxW = maxWidth.value.coerceAtLeast(1f)
        val boxH = maxHeight.value.coerceAtLeast(1f)
        val containerAspect = boxW / boxH
        val vidAspect = videoNaturalWidth.toFloat() / videoNaturalHeight.coerceAtLeast(1).toFloat()

        val (scaleX, scaleY) = remember(aspectMode, containerAspect, vidAspect) {
            when (aspectMode) {
                VideoAspectMode.FIT -> 1f to 1f
                VideoAspectMode.FILL -> {
                    if (vidAspect > containerAspect) {
                        val factor = (vidAspect / containerAspect).coerceIn(1f, 3f)
                        factor to factor
                    } else {
                        val factor = (containerAspect / vidAspect).coerceIn(1f, 3f)
                        factor to factor
                    }
                }
                VideoAspectMode.RATIO_16_9 -> {
                    val targetAspect = 16f / 9f
                    val stretchX = (targetAspect / vidAspect).coerceIn(0.5f, 2.2f)
                    stretchX to 1f
                }
            }
        }

        androidx.compose.runtime.key(item.path) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .align(Alignment.Center)
                    .graphicsLayer(
                        scaleX = scaleX,
                        scaleY = scaleY
                    ),
                factory = { ctx ->
                    VideoView(ctx).apply {
                        tag = item.path
                        videoViewRef = this
                        setOnPreparedListener { mp ->
                            if (videoViewRef !== this) return@setOnPreparedListener
                            mediaPlayerRef = mp
                            durationMs = mp.duration.coerceAtLeast(0)
                            if (mp.videoWidth > 0 && mp.videoHeight > 0) {
                                videoNaturalWidth = mp.videoWidth
                                videoNaturalHeight = mp.videoHeight
                            }
                            val vol = if (latestIsMuted) 0f else 1f
                            mp.setVolume(vol, vol)
                            runCatching {
                                if (latestPlaybackSpeed != 1.0f) {
                                    mp.playbackParams = mp.playbackParams.setSpeed(latestPlaybackSpeed)
                                }
                            }
                            // Resume playback if saved position exists
                            val resume = latestSavedPos
                            if (!appliedResume && durationMs > 6000 && resume in 3000 until (durationMs - 3000)) {
                                appliedResume = true
                                seekTo(resume)
                                positionMs = resume
                                seekHudLabel = "Tiếp tục từ ${formatVideoDuration(resume)}"
                                seekHudPulse++
                            }
                            playbackError = null
                            start()
                            isPlaying = true
                        }
                        setOnCompletionListener {
                            if (videoViewRef !== this) return@setOnCompletionListener
                            isPlaying = false
                            latestOnSavePosition(item.path, 0)
                            if (latestAutoPlayNext) {
                                val nextIdx = latestCurrentIndex + 1
                                if (nextIdx in latestPlaylist.indices) {
                                    latestOnSelectItem(latestPlaylist[nextIdx])
                                }
                            }
                        }
                        setOnErrorListener { _, _, _ ->
                            if (videoViewRef !== this) return@setOnErrorListener true
                            playbackError = "Định dạng video này chưa hỗ trợ phát trực tiếp. Bạn có thể mở bằng app ngoài."
                            isPlaying = false
                            true
                        }
                        setVideoURI(Uri.fromFile(File(item.path)))
                    }
                },
                update = { view ->
                    videoViewRef = view
                    view.keepScreenOn = isPlaying
                    if (view.tag != item.path) {
                        view.tag = item.path
                        playbackError = null
                        view.setVideoURI(Uri.fromFile(File(item.path)))
                    }
                },
                onRelease = { view ->
                    runCatching { view.stopPlayback() }
                    if (videoViewRef === view) {
                        videoViewRef = null
                        mediaPlayerRef = null
                    }
                }
            )
        }

        // Gesture layer: vertical left = brightness, vertical right = volume, horizontal = precise scrub
        var pendingSingleTapJob by remember(item.path) { mutableStateOf<Job?>(null) }
        var lastTapTimeMs by remember(item.path) { mutableLongStateOf(0L) }
        var lastTapPos by remember(item.path) { mutableStateOf(Offset.Zero) }

        if (!isInPip) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(item.path, audioManager, maxVolume, isLocked, durationMs) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val isRightEdgeZone = down.position.x >= size.width * 0.55f
                            val isLeftEdgeZone = down.position.x <= size.width * 0.45f
                            var totalDx = 0f
                            var totalDy = 0f
                            var draggingVolume = false
                            var draggingBrightness = false
                            var draggingSeek = false
                            var movedBeyondSlop = false
                            val touchSlop = viewConfiguration.touchSlop
                            val dragRangePx = (size.height * 0.55f).coerceAtLeast(220f)
                            val startVol = (audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0).toFloat()
                            val startBrightness = brightnessFraction
                            val startSeekMs = positionMs
                            var lastAppliedVol = startVol.roundToInt()

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()
                                        ?: break
                                    if (!change.pressed) break

                                    val delta = change.position - change.previousPosition
                                    totalDx += delta.x
                                    totalDy += delta.y

                                    if (!movedBeyondSlop && hypot(totalDx, totalDy) > touchSlop) {
                                        movedBeyondSlop = true
                                        if (!isLocked) {
                                            when {
                                                abs(totalDx) > abs(totalDy) * 1.15f && durationMs > 0 -> {
                                                    draggingSeek = true
                                                    isScrubbingHorizontal = true
                                                    scrubPreviewTargetMs = startSeekMs
                                                    scrubDeltaMs = 0
                                                }
                                                abs(totalDy) > abs(totalDx) * 1.15f && isRightEdgeZone -> {
                                                    draggingVolume = true
                                                    isAdjustingVolume = true
                                                    showVolumeHud = true
                                                }
                                                abs(totalDy) > abs(totalDx) * 1.15f && isLeftEdgeZone -> {
                                                    draggingBrightness = true
                                                    isAdjustingBrightness = true
                                                    showBrightnessHud = true
                                                }
                                            }
                                        }
                                    }

                                    if (draggingSeek) {
                                        change.consume()
                                        val maxScrubSpanMs = (durationMs.coerceAtMost(180_000)).coerceAtLeast(30_000)
                                        val deltaMs = ((totalDx / size.width.coerceAtLeast(1)) * maxScrubSpanMs).toInt()
                                        val target = (startSeekMs + deltaMs).coerceIn(0, durationMs)
                                        scrubDeltaMs = target - startSeekMs
                                        scrubPreviewTargetMs = target
                                    } else if (draggingVolume) {
                                        change.consume()
                                        val deltaVol = (-totalDy / dragRangePx) * maxVolume.toFloat()
                                        val targetFloat = (startVol + deltaVol).coerceIn(0f, maxVolume.toFloat())
                                        val targetInt = targetFloat.roundToInt().coerceIn(0, maxVolume)
                                        volumeFraction = (targetFloat / maxVolume.toFloat()).coerceIn(0f, 1f)
                                        if (targetInt != lastAppliedVol) {
                                            lastAppliedVol = targetInt
                                            runCatching {
                                                audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, targetInt, 0)
                                            }
                                            if (targetInt > 0 && isMuted) {
                                                isMuted = false
                                                runCatching { mediaPlayerRef?.setVolume(1f, 1f) }
                                            }
                                        }
                                    } else if (draggingBrightness) {
                                        change.consume()
                                        val deltaBright = -totalDy / dragRangePx
                                        val targetBright = (startBrightness + deltaBright).coerceIn(0.02f, 1f)
                                        brightnessFraction = targetBright
                                        activity?.window?.let { win ->
                                            val lp = win.attributes
                                            lp.screenBrightness = targetBright
                                            win.attributes = lp
                                        }
                                    } else if (isLocked) {
                                        change.consume()
                                    }
                                }

                                if (draggingSeek) {
                                    runCatching { videoViewRef?.seekTo(scrubPreviewTargetMs) }
                                    positionMs = scrubPreviewTargetMs
                                } else if (!movedBeyondSlop && !draggingVolume && !draggingBrightness) {
                                    if (isLocked) {
                                        showUnlockPill = !showUnlockPill
                                        if (showUnlockPill) unlockPillPulse++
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
                                if (draggingSeek) isScrubbingHorizontal = false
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
        }

        // Subtitle overlay (.srt / .ass)
        if (!isInPip && !activeSubtitleText.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        start = 20.dp,
                        end = 20.dp,
                        bottom = if (showControls && !isLocked) (if (isLandscape) 132.dp else 184.dp) else 28.dp
                    )
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Black.copy(alpha = 0.68f)
                ) {
                    Text(
                        text = activeSubtitleText,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Horizontal Scrubbing HUD preview
        AnimatedVisibility(
            visible = isScrubbingHorizontal && !isInPip,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            val sign = if (scrubDeltaMs >= 0) "+" else "-"
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xE00D111A),
                contentColor = Color.White,
                modifier = Modifier.testTag("video_scrub_hud")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "${formatVideoDuration(scrubPreviewTargetMs)} / ${formatVideoDuration(durationMs)}",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color.White
                    )
                    Text(
                        text = "$sign${formatVideoDuration(abs(scrubDeltaMs))}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                        color = Color(0xFF38BDF8)
                    )
                }
            }
        }

        // Volume HUD
        AnimatedVisibility(
            visible = showVolumeHud && !isInPip,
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
            VideoHudMetricCard(icon = volIcon, percent = volumePercent, fraction = volumeFraction, label = "Âm lượng")
        }

        // Brightness HUD
        AnimatedVisibility(
            visible = showBrightnessHud && !isInPip,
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
            VideoHudMetricCard(icon = brightIcon, percent = brightPercent, fraction = brightnessFraction, label = "Độ sáng")
        }

        // Seek / Resume HUD pill
        AnimatedVisibility(
            visible = seekHudLabel != null && !isScrubbingHorizontal && !isInPip,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xCC0D111A),
                contentColor = Color.White
            ) {
                Text(
                    text = seekHudLabel.orEmpty(),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                )
            }
        }

        // Safe anti-accidental-touch Unlock overlay when locked (Hold 0.55s or Double-tap to unlock)
        var lastUnlockTapMs by remember { mutableLongStateOf(0L) }
        AnimatedVisibility(
            visible = isLocked && showUnlockPill && !isInPip,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 28.dp)
        ) {
            val unlockAction = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                isLocked = false
                showUnlockPill = false
                unlockHoldProgress = 0f
                showControls = true
                seekHudLabel = "Đã mở khóa cảm ứng"
                seekHudPulse++
            }
            val accentCyan = Color(0xFF38BDF8)
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xE80F172A),
                contentColor = Color.White,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(999.dp))
                    .pointerInput(isLocked) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            unlockPillPulse++
                            var unlockedByHold = false
                            val holdJob = gestureScope.launch {
                                val steps = 22
                                val stepMs = 25L // 22 * 25ms = 550ms smooth hold-to-unlock
                                for (step in 1..steps) {
                                    delay(stepMs)
                                    unlockHoldProgress = step.toFloat() / steps.toFloat()
                                }
                                unlockedByHold = true
                                unlockAction()
                            }
                            val up = waitForUpOrCancellation()
                            holdJob.cancel()
                            unlockHoldProgress = 0f
                            if (!unlockedByHold && up != null) {
                                val now = System.currentTimeMillis()
                                if (now - lastUnlockTapMs <= 340L) {
                                    lastUnlockTapMs = 0L
                                    unlockAction()
                                } else {
                                    lastUnlockTapMs = now
                                    unlockPillPulse++
                                }
                            }
                        }
                    }
                    .testTag("video_unlock_button")
            ) {
                Row(
                    modifier = Modifier.padding(start = 10.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier.size(40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val stroke = 3.dp.toPx()
                            drawCircle(
                                color = Color.White.copy(alpha = 0.22f),
                                style = Stroke(width = stroke)
                            )
                            if (unlockHoldProgress > 0f) {
                                drawArc(
                                    color = accentCyan,
                                    startAngle = -90f,
                                    sweepAngle = 360f * unlockHoldProgress,
                                    useCenter = false,
                                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                                )
                            }
                        }
                        Icon(
                            imageVector = if (unlockHoldProgress > 0.75f) Icons.Filled.LockOpen else Icons.Filled.Lock,
                            contentDescription = "Nhấn giữ hoặc chạm 2 lần để mở khóa",
                            tint = accentCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = if (unlockHoldProgress > 0f) "Đang mở khóa..." else "Đã khóa cảm ứng",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                        Text(
                            text = "Nhấn giữ hoặc chạm 2 lần để mở",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.76f)
                        )
                    }
                }
            }
        }

        if (playbackError != null && !isInPip) {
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

        // Top controls bar
        AnimatedVisibility(
            visible = showControls && !isLocked && !isInPip,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(colors = listOf(Color(0xD9000000), Color.Transparent)))
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = if (isLandscape) 2.dp else 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close), tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subTag = if (subtitleFileName != null) " • CC" else ""
                    Text(
                        text = "${currentIndex + 1}/${playlist.size} • ${Formatters.formatFileSize(item.sizeBytes)}$subTag",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }
                if (subtitleFileName != null) {
                    IconButton(
                        onClick = { subtitlesEnabled = !subtitlesEnabled },
                        modifier = Modifier.testTag("video_subtitle_toggle")
                    ) {
                        Icon(
                            imageVector = if (subtitlesEnabled) Icons.Filled.Subtitles else Icons.Filled.SubtitlesOff,
                            contentDescription = "Bật/tắt phụ đề",
                            tint = if (subtitlesEnabled) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.65f)
                        )
                    }
                }
                IconButton(
                    onClick = {
                        val currentPos = runCatching { videoViewRef?.currentPosition }
                            .getOrNull()
                            ?.takeIf { it > 0 }
                            ?: positionMs
                        val needsNotifPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) != PackageManager.PERMISSION_GRANTED
                        if (needsNotifPermission) {
                            pendingBgAudioPos = currentPos
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onPlayAsBackgroundAudio(item, currentPos)
                        }
                    },
                    modifier = Modifier.testTag("video_bg_audio_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Headphones,
                        contentDescription = "Phát nền dạng âm thanh",
                        tint = Color.White
                    )
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    IconButton(
                        onClick = enterPipMode,
                        modifier = Modifier.testTag("video_pip_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PictureInPictureAlt,
                            contentDescription = "Hình trong hình (PiP)",
                            tint = Color.White
                        )
                    }
                }
                IconButton(onClick = onShare) {
                    Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.action_share), tint = Color.White)
                }
            }
        }

        // Bottom controls bar
        AnimatedVisibility(
            visible = showControls && !isLocked && playbackError == null && !isInPip,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            val toggleAutoPlay: () -> Unit = {
                val next = !autoPlayNext
                onAutoPlayNextChange(next)
                seekHudLabel = if (next) "Tự động chuyển video: Bật" else "Tự động chuyển video: Tắt"
                seekHudPulse++
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(colors = listOf(Color.Transparent, Color(0xE6000000))))
                    .navigationBarsPadding()
                    .padding(
                        horizontal = if (isLandscape) 14.dp else 16.dp,
                        vertical = if (isLandscape) 2.dp else 8.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(if (isLandscape) 0.dp else 2.dp)
            ) {
                if (!isLandscape) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompactAutoPlayPill(
                            checked = autoPlayNext,
                            compactLabel = false,
                            onToggle = toggleAutoPlay
                        )
                    }
                }

                VideoSeekBar(
                    positionMs = positionMs,
                    durationMs = durationMs,
                    isSeeking = isSeeking,
                    isLandscape = isLandscape,
                    onValueChange = {
                        isSeeking = true
                        positionMs = it.toInt()
                    },
                    onValueChangeFinished = {
                        runCatching { videoViewRef?.seekTo(positionMs) }
                        isSeeking = false
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatVideoDuration(positionMs),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = Color.White
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(if (isLandscape) 6.dp else 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isLandscape) {
                            CompactAutoPlayPill(
                                checked = autoPlayNext,
                                compactLabel = true,
                                onToggle = toggleAutoPlay
                            )
                        }
                        // Aspect ratio cycle pill: Fit / Fill / 16:9
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { aspectMode = aspectMode.next() }
                                .testTag("video_aspect_pill_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.White.copy(alpha = 0.16f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Filled.AspectRatio, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                    Text(
                                        text = aspectMode.label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White
                                    )
                                }
                            }
                        }
                        // Playback speed pill
                        Box(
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
                                .testTag("video_speed_pill_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.White.copy(alpha = 0.16f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Filled.Speed, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                    Text(
                                        text = "${playbackSpeed}x",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White
                                    )
                                }
                            }
                        }
                        // Orientation button
                        IconButton(
                            onClick = toggleOrientation,
                            modifier = Modifier.testTag("video_rotate_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ScreenRotation,
                                contentDescription = if (isLandscape) "Xoay dọc" else "Xoay ngang",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Text(
                        text = formatVideoDuration(durationMs),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }

                val transportIconSize = if (isLandscape) 24.dp else 28.dp
                val playButtonSize = if (isLandscape) 48.dp else 56.dp
                val playIconSize = if (isLandscape) 26.dp else 32.dp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Bottom-left Touch Lock button (ergonomic thumb reach, balances bottom-right "..." menu)
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            isLocked = true
                            showControls = false
                            showBottomMoreMenu = false
                            showUnlockPill = true
                            unlockPillPulse++
                        },
                        modifier = Modifier.testTag("video_lock_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LockOpen,
                            contentDescription = "Khóa cảm ứng màn hình",
                            tint = Color.White,
                            modifier = Modifier.size(if (isLandscape) 20.dp else 22.dp)
                        )
                    }
                    IconButton(
                        onClick = { if (currentIndex > 0) onSelectItem(playlist[currentIndex - 1]) },
                        enabled = currentIndex > 0
                    ) {
                        Icon(
                            Icons.Filled.SkipPrevious,
                            contentDescription = "Video trước",
                            tint = if (currentIndex > 0) Color.White else Color.White.copy(alpha = 0.35f),
                            modifier = Modifier.size(transportIconSize)
                        )
                    }
                    IconButton(
                        onClick = {
                            val target = (positionMs - 10_000).coerceAtLeast(0)
                            runCatching { videoViewRef?.seekTo(target) }
                            positionMs = target
                        }
                    ) {
                        Icon(Icons.Filled.Replay10, contentDescription = "Tua lùi 10 giây", tint = Color.White, modifier = Modifier.size(transportIconSize))
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(playButtonSize)
                            .clip(CircleShape)
                            .clickable {
                                val view = videoViewRef ?: return@clickable
                                if (view.isPlaying) {
                                    view.pause()
                                    isPlaying = false
                                    if (durationMs > 6000 && positionMs in 3000 until (durationMs - 3000)) {
                                        onSavePosition(item.path, positionMs)
                                    }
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
                                modifier = Modifier.size(playIconSize)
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
                        Icon(Icons.Filled.Forward10, contentDescription = "Tua tới 10 giây", tint = Color.White, modifier = Modifier.size(transportIconSize))
                    }
                    IconButton(
                        onClick = { if (currentIndex < playlist.lastIndex) onSelectItem(playlist[currentIndex + 1]) },
                        enabled = currentIndex < playlist.lastIndex
                    ) {
                        Icon(
                            Icons.Filled.SkipNext,
                            contentDescription = "Video tiếp",
                            tint = if (currentIndex < playlist.lastIndex) Color.White else Color.White.copy(alpha = 0.35f),
                            modifier = Modifier.size(transportIconSize)
                        )
                    }
                    // Bottom-right vertical "..." overflow menu (Thông tin, Yêu thích, Đổi tên, Mở ngoài, Xóa)
                    Box {
                        IconButton(
                            onClick = { showBottomMoreMenu = true },
                            modifier = Modifier.testTag("video_bottom_more_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.cd_more_options),
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showBottomMoreMenu,
                            onDismissRequest = { showBottomMoreMenu = false },
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.testTag("video_bottom_more_menu")
                        ) {
                            DropdownMenuItem(
                                text = { Text("Thông tin tệp", color = MaterialTheme.colorScheme.onSurface) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Info,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                onClick = {
                                    showBottomMoreMenu = false
                                    showDetailsDialog = true
                                },
                                modifier = Modifier.testTag("video_menu_details")
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (isFavorite) "Bỏ yêu thích" else "Thêm vào yêu thích",
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                        contentDescription = null,
                                        tint = if (isFavorite) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                onClick = {
                                    showBottomMoreMenu = false
                                    onToggleFavorite()
                                },
                                modifier = Modifier.testTag("video_menu_favorite")
                            )
                            DropdownMenuItem(
                                text = { Text("Đổi tên", color = MaterialTheme.colorScheme.onSurface) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Edit,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                onClick = {
                                    showBottomMoreMenu = false
                                    renameInput = item.name
                                    showRenameDialog = true
                                },
                                modifier = Modifier.testTag("video_menu_rename")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_open_external), color = MaterialTheme.colorScheme.onSurface) },
                                leadingIcon = {
                                    Icon(
                                        Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                onClick = {
                                    showBottomMoreMenu = false
                                    onOpenExternal()
                                },
                                modifier = Modifier.testTag("video_menu_open_external")
                            )
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            "Tự động phát tiếp",
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Switch(
                                            checked = autoPlayNext,
                                            onCheckedChange = { next ->
                                                onAutoPlayNextChange(next)
                                                seekHudLabel = if (next) "Tự động chuyển video: Bật" else "Tự động chuyển video: Tắt"
                                                seekHudPulse++
                                            }
                                        )
                                    }
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.SkipNext,
                                        contentDescription = null,
                                        tint = if (autoPlayNext) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                onClick = {
                                    val next = !autoPlayNext
                                    onAutoPlayNextChange(next)
                                    seekHudLabel = if (next) "Tự động chuyển video: Bật" else "Tự động chuyển video: Tắt"
                                    seekHudPulse++
                                },
                                modifier = Modifier.testTag("video_menu_autoplay_next")
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Xóa video", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    showBottomMoreMenu = false
                                    runCatching {
                                        videoViewRef?.let { v ->
                                            if (v.isPlaying) {
                                                v.pause()
                                                isPlaying = false
                                            }
                                        }
                                    }
                                    showDeleteConfirm = true
                                },
                                modifier = Modifier.testTag("video_menu_delete")
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDetailsDialog) {
        FileDetailsDialog(
            item = item,
            onDismiss = { showDetailsDialog = false }
        )
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            title = { Text("Đổi tên video") },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text("Tên tệp mới") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = renameInput.trim()
                        if (trimmed.isNotEmpty() && trimmed != item.name) {
                            onRenameFile(item, trimmed)
                        }
                        showRenameDialog = false
                    },
                    enabled = renameInput.trim().isNotEmpty() && renameInput.trim() != item.name
                ) {
                    Text("Lưu")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            title = { Text("Xóa video?") },
            text = { Text("Chuyển \"${item.name}\" vào Thùng rác?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteFile(item)
                    }
                ) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun VideoHudMetricCard(
    icon: ImageVector,
    percent: Int,
    fraction: Float,
    label: String
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xCC0D111A),
        contentColor = Color.White,
        modifier = Modifier.width(156.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(28.dp))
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoSeekBar(
    positionMs: Int,
    durationMs: Int,
    isSeeking: Boolean,
    isLandscape: Boolean,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit
) {
    val fraction = if (durationMs > 0) {
        (positionMs.coerceIn(0, durationMs).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val trackHeight = if (isLandscape) 3.dp else 3.5.dp
    val thumbSize by animateDpAsState(
        targetValue = when {
            isSeeking -> 15.dp
            isLandscape -> 11.dp
            else -> 12.dp
        },
        label = "seek_thumb_size"
    )
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = Color.White.copy(alpha = 0.28f)

    Slider(
        value = if (durationMs > 0) positionMs.coerceIn(0, durationMs).toFloat() else 0f,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        valueRange = 0f..(durationMs.coerceAtLeast(1).toFloat()),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("video_seek_bar"),
        thumb = {
            Box(
                modifier = Modifier.size(24.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isSeeking) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(activeColor.copy(alpha = 0.28f))
                    )
                }
                Box(
                    modifier = Modifier
                        .size(thumbSize)
                        .clip(CircleShape)
                        .background(activeColor)
                )
            }
        },
        track = {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(trackHeight)
            ) {
                val radius = CornerRadius(size.height / 2f, size.height / 2f)
                drawRoundRect(
                    color = inactiveColor,
                    cornerRadius = radius
                )
                val activeWidth = (size.width * fraction).coerceIn(0f, size.width)
                if (activeWidth > 0f) {
                    drawRoundRect(
                        color = activeColor,
                        size = Size(activeWidth, size.height),
                        cornerRadius = radius
                    )
                }
            }
        }
    )
}

@Composable
private fun CompactAutoPlayPill(
    checked: Boolean,
    compactLabel: Boolean,
    onToggle: () -> Unit
) {
    val trackColor by animateColorAsState(
        targetValue = if (checked) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.26f),
        label = "autoplay_track_color"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 14.dp else 2.dp,
        label = "autoplay_thumb_offset"
    )
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onToggle)
            .semantics {
                role = Role.Switch
                stateDescription = if (checked) "Đang bật" else "Đang tắt"
            }
            .testTag("video_autoplay_next_toggle"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color.White.copy(alpha = if (checked) 0.20f else 0.12f),
            border = BorderStroke(
                1.dp,
                if (checked) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                else Color.White.copy(alpha = 0.14f)
            )
        ) {
            Row(
                modifier = Modifier.padding(start = 9.dp, end = 5.dp, top = 3.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (compactLabel) "Tự động" else "Tự động phát tiếp",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (checked) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.85f),
                    maxLines = 1
                )
                Box(
                    modifier = Modifier
                        .size(width = 28.dp, height = 16.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(trackColor)
                        .testTag("video_autoplay_next_switch"),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Box(
                        modifier = Modifier
                            .offset(x = thumbOffset)
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                }
            }
        }
    }
}

private fun formatVideoDuration(ms: Int): String {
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
