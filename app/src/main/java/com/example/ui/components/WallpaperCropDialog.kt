package com.example.ui.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.util.WallpaperImageOptimizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Interactive pinch-to-zoom and drag-to-pan editor allowing the user to pick the best framing
 * angle before saving a cropped, downscaled (≤ 1080×2400) JPEG wallpaper for smooth performance.
 */
@Composable
fun WallpaperCropDialog(
    sourceUri: Uri?,
    sourceFile: File?,
    initialBlurDp: Float,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onApply: (
        sourceBitmap: Bitmap,
        frameAspect: Float,
        zoom: Float,
        panXFraction: Float,
        panYFraction: Float
    ) -> Unit
) {
    val context = LocalContext.current
    var loadedBitmap by remember(sourceUri, sourceFile?.absolutePath) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(sourceUri, sourceFile?.absolutePath) { mutableStateOf(true) }
    var loadError by remember(sourceUri, sourceFile?.absolutePath) { mutableStateOf<String?>(null) }

    var zoom by remember(sourceUri, sourceFile?.absolutePath) { mutableFloatStateOf(1f) }
    var panXFraction by remember(sourceUri, sourceFile?.absolutePath) { mutableFloatStateOf(0f) }
    var panYFraction by remember(sourceUri, sourceFile?.absolutePath) { mutableFloatStateOf(0f) }
    var previewBlur by remember { mutableStateOf(false) }

    LaunchedEffect(sourceUri, sourceFile?.absolutePath) {
        isLoading = true
        loadError = null
        val decoded = withContext(Dispatchers.IO) {
            WallpaperImageOptimizer.decodeSourceBitmap(
                context = context,
                uri = sourceUri,
                file = sourceFile,
                maxDim = WallpaperImageOptimizer.SOURCE_MAX_DIMENSION
            )
        }
        if (decoded != null) {
            loadedBitmap = decoded
        } else {
            loadError = "Không thể đọc tệp ảnh này để chỉnh sửa."
        }
        isLoading = false
    }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF060A12))
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            val frameAspect = (maxWidth.value / maxHeight.value.coerceAtLeast(1f)).coerceIn(0.42f, 0.72f)
            val bmp = loadedBitmap

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        enabled = !isSaving,
                        modifier = Modifier.testTag("wallpaper_crop_cancel_icon")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.action_cancel),
                            tint = Color.White
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 6.dp)
                    ) {
                        Text(
                            text = "Chọn góc hình nền",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Kéo để di chuyển • Chụm tay để thu phóng",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    FilterChip(
                        selected = previewBlur,
                        onClick = { previewBlur = !previewBlur },
                        label = {
                            Text(
                                text = "Mờ",
                                maxLines = 1
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.BlurOn,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.testTag("wallpaper_crop_blur_chip")
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Interactive crop frame matching phone aspect ratio
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isLoading -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "Đang tối ưu ảnh nguồn...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.8f)
                                )
                            }
                        }

                        loadError != null || bmp == null -> {
                            Text(
                                text = loadError ?: "Không có dữ liệu ảnh.",
                                color = Color(0xFFF87171),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }

                        else -> {
                            BoxWithConstraints(
                                modifier = Modifier
                                    .aspectRatio(frameAspect)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(Color(0xFF0F172A))
                                    .pointerInput(bmp, frameAspect) {
                                        detectTransformGestures { _, pan, gestureZoom, _ ->
                                            val oldZoom = zoom
                                            val newZoom = (oldZoom * gestureZoom).coerceIn(1f, 5f)
                                            zoom = newZoom

                                            val srcAspect = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)
                                            val baseDisplayW: Float
                                            val baseDisplayH: Float
                                            if (srcAspect > frameAspect) {
                                                baseDisplayH = size.height.toFloat()
                                                baseDisplayW = baseDisplayH * srcAspect
                                            } else {
                                                baseDisplayW = size.width.toFloat()
                                                baseDisplayH = baseDisplayW / srcAspect
                                            }
                                            val scaledW = baseDisplayW * newZoom
                                            val scaledH = baseDisplayH * newZoom
                                            val maxShiftX = ((scaledW - size.width) / 2f).coerceAtLeast(0f)
                                            val maxShiftY = ((scaledH - size.height) / 2f).coerceAtLeast(0f)

                                            panXFraction = if (maxShiftX > 1f) {
                                                // Moving finger right pulls left side into view (decreases left offset)
                                                (panXFraction - pan.x / maxShiftX).coerceIn(-1f, 1f)
                                            } else {
                                                0f
                                            }
                                            panYFraction = if (maxShiftY > 1f) {
                                                (panYFraction - pan.y / maxShiftY).coerceIn(-1f, 1f)
                                            } else {
                                                0f
                                            }
                                        }
                                    }
                                    .testTag("wallpaper_crop_frame")
                            ) {
                                val frameW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                                val frameH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                                val srcAspect = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)

                                val baseDisplayW: Float
                                val baseDisplayH: Float
                                if (srcAspect > frameAspect) {
                                    baseDisplayH = frameH
                                    baseDisplayW = baseDisplayH * srcAspect
                                } else {
                                    baseDisplayW = frameW
                                    baseDisplayH = baseDisplayW / srcAspect
                                }

                                val maxShiftX = ((baseDisplayW * zoom - frameW) / 2f).coerceAtLeast(0f)
                                val maxShiftY = ((baseDisplayH * zoom - frameH) / 2f).coerceAtLeast(0f)

                                val tx = -panXFraction * maxShiftX
                                val ty = -panYFraction * maxShiftY

                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Khung cắt hình nền",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            compositingStrategy = CompositingStrategy.Offscreen
                                            scaleX = zoom
                                            scaleY = zoom
                                            translationX = tx
                                            translationY = ty
                                        }
                                        .then(
                                            if (previewBlur && initialBlurDp > 0.5f) {
                                                Modifier.blur(initialBlurDp.dp)
                                            } else {
                                                Modifier
                                            }
                                        )
                                )

                                // Rule-of-thirds overlay guides
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val guideColor = Color.White.copy(alpha = 0.28f)
                                    val stroke = 1.dp.toPx()
                                    drawLine(guideColor, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), stroke)
                                    drawLine(guideColor, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), stroke)
                                    drawLine(guideColor, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), stroke)
                                    drawLine(guideColor, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), stroke)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Zoom control + optimization readout
                if (bmp != null) {
                    val cropRect = WallpaperImageOptimizer.computeCropRect(
                        srcWidth = bmp.width,
                        srcHeight = bmp.height,
                        frameAspect = frameAspect,
                        zoom = zoom,
                        panXFraction = panXFraction,
                        panYFraction = panYFraction
                    )
                    val targetRes = WallpaperImageOptimizer.computeOptimizedResolution(
                        cropWidth = cropRect.width,
                        cropHeight = cropRect.height
                    )

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF111827),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = String.format(Locale.US, "Thu phóng: %.1fx", zoom),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White
                                )
                                Text(
                                    text = "Tối ưu: ${targetRes.width}×${targetRes.height} px",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFF38BDF8)
                                )
                            }
                            Slider(
                                value = zoom,
                                onValueChange = { zoom = it.coerceIn(1f, 5f) },
                                valueRange = 1f..5f,
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.24f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("wallpaper_crop_zoom_slider")
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Bottom action row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            zoom = 1f
                            panXFraction = 0f
                            panYFraction = 0f
                        },
                        enabled = bmp != null && !isSaving,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("wallpaper_crop_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Đặt lại", color = Color.White, maxLines = 1)
                    }
                    Button(
                        onClick = {
                            bmp?.let { source ->
                                onApply(source, frameAspect, zoom, panXFraction, panYFraction)
                            }
                        },
                        enabled = bmp != null && !isSaving,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("wallpaper_crop_apply_button")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Đang tối ưu...", maxLines = 1)
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Áp dụng nền", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
