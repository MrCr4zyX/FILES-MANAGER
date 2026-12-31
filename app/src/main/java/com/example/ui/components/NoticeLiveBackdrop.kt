package com.example.ui.components

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

/**
 * Records only the wallpaper and Scaffold BODY, never the snackbar host itself.
 * The notice replays those layers into a small, padded hardware layer; the text
 * inside the notice stays sharp. No full-screen bitmap readback or screenshots.
 */
internal class NoticeBackdropSource(val layer: GraphicsLayer) {
    var position by mutableStateOf(Offset.Unspecified)
        private set

    fun updatePosition(value: Offset) {
        position = value
    }

    // Draw-thread flag, not snapshot state: do not create a perpetual redraw loop.
    var hasRecordedFrame: Boolean = false

    val isReady: Boolean
        get() = hasRecordedFrame && position != Offset.Unspecified &&
            layer.size.width > 0 && layer.size.height > 0
}

internal class NoticeLiveBackdrop(
    val wallpaper: NoticeBackdropSource,
    val workspace: NoticeBackdropSource
) {
    private var visibleNotices by mutableIntStateOf(0)
    val isActive: Boolean get() = visibleNotices > 0

    fun attachNotice() { visibleNotices++ }
    fun detachNotice() { visibleNotices = (visibleNotices - 1).coerceAtLeast(0) }
}

internal val LocalNoticeLiveBackdrop = compositionLocalOf<NoticeLiveBackdrop?> { null }

/** Android RenderEffect is available only on Android 12+. Older devices keep the wallpaper fallback. */
@Composable
internal fun rememberNoticeLiveBackdrop(): NoticeLiveBackdrop? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val wallpaperLayer = rememberGraphicsLayer()
    val workspaceLayer = rememberGraphicsLayer()
    return remember(wallpaperLayer, workspaceLayer) {
        NoticeLiveBackdrop(NoticeBackdropSource(wallpaperLayer), NoticeBackdropSource(workspaceLayer))
    }
}

/**
 * No capture in normal browsing. Record only while at least one notice is composed,
 * and draw the source normally on software canvases.
 */
internal fun Modifier.captureNoticeSource(
    backdrop: NoticeLiveBackdrop?,
    source: NoticeBackdropSource?
): Modifier {
    if (backdrop == null || source == null) return this
    return onGloballyPositioned { source.updatePosition(it.positionInRoot()) }
        .drawWithContent {
            if (backdrop.isActive && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                source.layer.record {
                    this@drawWithContent.drawContent()
                }
                source.hasRecordedFrame = true
                drawLayer(source.layer)
            } else {
                // Retire the old display list after the last notice disappears, so
                // scrolling normally does not retain stale file rows or thumbnails.
                if (source.hasRecordedFrame && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                    source.layer.record(size = IntSize(1, 1)) { }
                    source.hasRecordedFrame = false
                }
                drawContent()
            }
        }
}

/** CSS preview uses 1.75px per level; use the corresponding dp scale on Android. */
internal fun noticeLiveBlurDp(level: Float): Float = level.coerceIn(0f, 10f) * 2.5f

/** Draw a locally blurred copy of the actual wallpaper + visible file text, then the white tint. */
@Composable
internal fun Modifier.liveNoticeGlass(shape: Shape, backdrop: NoticeLiveBackdrop): Modifier {
    val blurredLayer = rememberGraphicsLayer()
    val radius = with(LocalDensity.current) { noticeLiveBlurDp(NOTICE_BLUR_LEVEL).dp.toPx() }
    val effect = remember(radius) {
        if (radius > 0f) BlurEffect(radius, radius, TileMode.Clamp) else null
    }
    val baseColor = MaterialTheme.colorScheme.background.copy(alpha = 1f)
    var position by remember { mutableStateOf(Offset.Unspecified) }

    DisposableEffect(backdrop) {
        backdrop.attachNotice()
        onDispose { backdrop.detachNotice() }
    }

    return onGloballyPositioned { position = it.positionInRoot() }
        .clip(shape)
        .drawWithContent {
            val wall = backdrop.wallpaper
            val workspace = backdrop.workspace
            if (drawContext.canvas.nativeCanvas.isHardwareAccelerated &&
                position != Offset.Unspecified && wall.isReady && workspace.isReady &&
                size.width > 0f && size.height > 0f
            ) {
                // Include surrounding pixels so blur at rounded edges is not truncated.
                // The offscreen effect is proportional to the NOTICE size, not the screen.
                val pad = ceil(radius * 3f).toInt()
                val padOffset = Offset(pad.toFloat(), pad.toFloat())
                val origin = position - padOffset
                val captureSize = IntSize(
                    ceil(size.width).toInt() + 2 * pad,
                    ceil(size.height).toInt() + 2 * pad
                )
                blurredLayer.record(size = captureSize) {
                    // An opaque base prevents sharp original text leaking through any
                    // transparent portions of the captured workspace.
                    drawRect(baseColor)
                    val wallOffset = wall.position - origin
                    translate(wallOffset.x, wallOffset.y) { drawLayer(wall.layer) }
                    val workspaceOffset = workspace.position - origin
                    translate(workspaceOffset.x, workspaceOffset.y) { drawLayer(workspace.layer) }
                }
                blurredLayer.renderEffect = effect
                translate(-padOffset.x, -padOffset.y) { drawLayer(blurredLayer) }
            } else {
                // No valid captured frame: mask sharp text until live blur is ready.
                drawRect(Color.White)
            }
            // Apply tint over an opaque blurred source, never over sharp text.
            drawRect(Color.White.copy(alpha = NOTICE_BACKGROUND_ALPHA))
            drawContent()
        }
}
