package com.example.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.util.WallpaperImageOptimizer
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A blurred copy of the wallpaper that panels draw behind themselves (works on every API level). */
class FrostedGlass(val image: ImageBitmap, val strongImage: ImageBitmap, val noticeImage: ImageBitmap, val scrim: Color) {
    var bounds by mutableStateOf(Rect.Zero)
}

val LocalFrostedGlass = compositionLocalOf<FrostedGlass?> { null }

// Notice background: total opacity 90%, i.e. transparency 10% (level 1/10).
// Android < 12 wallpaper-only fallback: split opacity across the tint and wallpaper so the
// underlying live content remains visible instead of being covered by an opaque bitmap.
internal const val NOTICE_BACKGROUND_ALPHA = 0.90f
internal const val NOTICE_BLUR_LEVEL = 8f
private const val NOTICE_WHITE_TINT_ALPHA = 0.85f
private const val NOTICE_WALLPAPER_ALPHA =
    (NOTICE_BACKGROUND_ALPHA - NOTICE_WHITE_TINT_ALPHA) / (1f - NOTICE_WHITE_TINT_ALPHA)

/** Returns null when there is no custom wallpaper or the glass blur is off. */
@Composable
fun rememberFrostedGlass(path: String?, isDark: Boolean, backgroundBlur: Float, glassBlur: Float): FrostedGlass? {
    // Panels get a medium blur; buttons sitting on them get a stronger one.
    val images by produceState<Triple<ImageBitmap, ImageBitmap, ImageBitmap>?>(null, path, backgroundBlur, glassBlur) {
        value = if (path == null) null else withContext(Dispatchers.IO) {
            val file = File(path)
            fun load(level: Float) =
                WallpaperImageOptimizer.loadBackdropBitmap(file, level.coerceAtMost(10f))?.asImageBitmap()
            val panel = backgroundBlur + glassBlur * 0.7f
            val normal = if (file.exists()) load(panel) else null
            normal?.let { Triple(it, load(panel + 4f) ?: it, load(NOTICE_BLUR_LEVEL) ?: it) }
        }
    }
    // Same scrim as AtmosphericBackdrop, so a panel matches its surroundings.
    val scrim = if (isDark) {
        Color(0xFF0A2038).copy(alpha = (0.48f + (backgroundBlur / 10f) * 0.12f).coerceIn(0.48f, 0.60f))
    } else {
        Color(0xFFF1F5F9).copy(alpha = (0.80f + (backgroundBlur / 10f) * 0.06f).coerceIn(0.80f, 0.86f))
    }
    val loaded = images ?: return null
    return remember(loaded, scrim) { FrostedGlass(loaded.first, loaded.second, loaded.third, scrim) }
}

/** Invisible full-size probe: records where the wallpaper is drawn so panels can line up with it. */
@Composable
fun FrostedGlassBounds(glass: FrostedGlass?) {
    if (glass != null) {
        Box(Modifier.fillMaxSize().onGloballyPositioned { glass.bounds = it.boundsInRoot() })
    }
}

@Composable
fun Modifier.frostedGlass(shape: Shape, strong: Boolean = false, notice: Boolean = false): Modifier {
    val glass = LocalFrostedGlass.current ?: return this
    var position by remember { mutableStateOf(Offset.Zero) }
    return this
        .onGloballyPositioned { position = it.positionInRoot() }
        .clip(shape)
        .drawBehind {
            val area = glass.bounds
            if (area.width <= 0f || area.height <= 0f) {
                if (notice) drawRect(Color.White.copy(alpha = NOTICE_BACKGROUND_ALPHA))
                return@drawBehind
            }
            val image = when {
                notice -> glass.noticeImage
                strong -> glass.strongImage
                else -> glass.image
            }
            // Same center-crop mapping as the wallpaper itself.
            val scale = maxOf(area.width / image.width, area.height / image.height)
            val width = image.width * scale
            val height = image.height * scale
            drawImage(
                image = image,
                dstOffset = IntOffset(
                    (area.left + (area.width - width) / 2f - position.x).roundToInt(),
                    (area.top + (area.height - height) / 2f - position.y).roundToInt()
                ),
                dstSize = IntSize(width.roundToInt(), height.roundToInt()),
                alpha = if (notice) NOTICE_WALLPAPER_ALPHA else 1f
            )
            // Notices are white frosted glass; panels keep the wallpaper scrim.
            drawRect(if (notice) Color.White.copy(alpha = NOTICE_WHITE_TINT_ALPHA) else glass.scrim)
        }
}
