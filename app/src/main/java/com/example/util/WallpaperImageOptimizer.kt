package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

data class CropPixelRect(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int
)

data class OutputResolution(
    val width: Int,
    val height: Int
)

data class WallpaperSaveResult(
    val savedPath: String,
    val width: Int,
    val height: Int,
    val fileSizeBytes: Long
)

/**
 * Pure math + Android bitmap helpers for framing custom wallpapers with zoom/pan
 * and downscaling huge (4K/8K) photos to a crisp, lag-free mobile resolution.
 */
object WallpaperImageOptimizer {

    const val SOURCE_MAX_DIMENSION = 2048
    const val DEFAULT_MAX_WIDTH = 1080
    const val DEFAULT_MAX_HEIGHT = 2400
    const val DEFAULT_JPEG_QUALITY = 86

    /**
     * Power-of-two sample factor so decoding 4K/48MP images never spikes RAM or causes OOM.
     */
    fun calculateInSampleSize(srcWidth: Int, srcHeight: Int, maxTargetDimension: Int): Int {
        if (srcWidth <= 0 || srcHeight <= 0 || maxTargetDimension <= 0) return 1
        var sample = 1
        val largest = maxOf(srcWidth, srcHeight)
        while (largest / (sample * 2) >= maxTargetDimension) {
            sample *= 2
        }
        return sample
    }

    /**
     * Computes the exact source-pixel crop rectangle corresponding to a viewport with
     * [frameAspect] (`width / height`), [zoom] (`>= 1f`), and normalized pan offsets
     * (`-1f..1f` where `0f` is centered, `-1f` is left/top edge, `+1f` is right/bottom edge).
     */
    fun computeCropRect(
        srcWidth: Int,
        srcHeight: Int,
        frameAspect: Float,
        zoom: Float,
        panXFraction: Float,
        panYFraction: Float
    ): CropPixelRect {
        val safeW = srcWidth.coerceAtLeast(1)
        val safeH = srcHeight.coerceAtLeast(1)
        val safeAspect = frameAspect.coerceIn(0.25f, 4.0f)
        val safeZoom = zoom.coerceIn(1f, 5f)
        val safePanX = panXFraction.coerceIn(-1f, 1f)
        val safePanY = panYFraction.coerceIn(-1f, 1f)

        val srcAspect = safeW.toFloat() / safeH.toFloat()
        val baseCropW: Float
        val baseCropH: Float
        if (srcAspect > safeAspect) {
            // Source is wider than target frame -> constrained by height
            baseCropH = safeH.toFloat()
            baseCropW = baseCropH * safeAspect
        } else {
            // Source is taller than target frame -> constrained by width
            baseCropW = safeW.toFloat()
            baseCropH = baseCropW / safeAspect
        }

        val cropW = (baseCropW / safeZoom).coerceIn(1f, safeW.toFloat())
        val cropH = (baseCropH / safeZoom).coerceIn(1f, safeH.toFloat())

        val maxLeft = (safeW - cropW).coerceAtLeast(0f)
        val maxTop = (safeH - cropH).coerceAtLeast(0f)

        // panXFraction = -1 -> show left side (left = 0), +1 -> show right side (left = maxLeft)
        val left = ((safePanX + 1f) * 0.5f * maxLeft).roundToInt().coerceIn(0, (safeW - 1).coerceAtLeast(0))
        val top = ((safePanY + 1f) * 0.5f * maxTop).roundToInt().coerceIn(0, (safeH - 1).coerceAtLeast(0))

        val finalW = cropW.roundToInt().coerceIn(1, safeW - left)
        val finalH = cropH.roundToInt().coerceIn(1, safeH - top)
        return CropPixelRect(left = left, top = top, width = finalW, height = finalH)
    }

    /**
     * Fits a cropped bitmap into `[maxWidth] x [maxHeight]` without upscaling small images.
     */
    fun computeOptimizedResolution(
        cropWidth: Int,
        cropHeight: Int,
        maxWidth: Int = DEFAULT_MAX_WIDTH,
        maxHeight: Int = DEFAULT_MAX_HEIGHT
    ): OutputResolution {
        val safeW = cropWidth.coerceAtLeast(1)
        val safeH = cropHeight.coerceAtLeast(1)
        val scale = minOf(
            1f,
            maxWidth.toFloat() / safeW.toFloat(),
            maxHeight.toFloat() / safeH.toFloat()
        )
        return OutputResolution(
            width = (safeW * scale).roundToInt().coerceAtLeast(1),
            height = (safeH * scale).roundToInt().coerceAtLeast(1)
        )
    }

    /**
     * Decodes a wallpaper source (Uri or File) safely downsampled to [maxDim] and rotated
     * upright using its EXIF orientation tag.
     */
    fun decodeSourceBitmap(
        context: Context,
        uri: Uri? = null,
        file: File? = null,
        maxDim: Int = SOURCE_MAX_DIMENSION
    ): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            when {
                uri != null -> context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                file != null && file.exists() -> BitmapFactory.decodeFile(file.absolutePath, bounds)
                else -> return null
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val opts = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = when {
                uri != null -> context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
                file != null -> BitmapFactory.decodeFile(file.absolutePath, opts)
                else -> null
            } ?: return null

            // Cap strictly if sample step left dimensions slightly above maxDim
            val capped = scaleDownIfNeeded(raw, maxDim, maxDim)
            if (capped !== raw) raw.recycle()

            val orientation = readExifOrientation(context, uri, file)
            applyExifOrientation(capped, orientation)
        }.getOrNull()
    }

    fun cropAndOptimizeBitmap(
        source: Bitmap,
        frameAspect: Float,
        zoom: Float,
        panXFraction: Float,
        panYFraction: Float,
        maxWidth: Int = DEFAULT_MAX_WIDTH,
        maxHeight: Int = DEFAULT_MAX_HEIGHT
    ): Bitmap {
        val rect = computeCropRect(
            srcWidth = source.width,
            srcHeight = source.height,
            frameAspect = frameAspect,
            zoom = zoom,
            panXFraction = panXFraction,
            panYFraction = panYFraction
        )
        val cropped = Bitmap.createBitmap(source, rect.left, rect.top, rect.width, rect.height)
        val target = computeOptimizedResolution(rect.width, rect.height, maxWidth, maxHeight)
        return if (target.width < cropped.width || target.height < cropped.height) {
            val scaled = Bitmap.createScaledBitmap(cropped, target.width, target.height, true)
            if (scaled !== cropped && cropped !== source) {
                cropped.recycle()
            }
            scaled
        } else {
            cropped
        }
    }

    fun writeJpeg(bitmap: Bitmap, destFile: File, quality: Int = DEFAULT_JPEG_QUALITY) {
        destFile.parentFile?.mkdirs()
        FileOutputStream(destFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(60, 95), out)
            out.flush()
        }
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxW: Int, maxH: Int): Bitmap {
        val target = computeOptimizedResolution(bitmap.width, bitmap.height, maxW, maxH)
        if (target.width >= bitmap.width && target.height >= bitmap.height) return bitmap
        return Bitmap.createScaledBitmap(bitmap, target.width, target.height, true)
    }

    private fun readExifOrientation(context: Context, uri: Uri?, file: File?): Int {
        return runCatching {
            val exif = when {
                uri != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N -> {
                    context.contentResolver.openInputStream(uri)?.use { ExifInterface(it) }
                }
                file != null && file.exists() -> ExifInterface(file.absolutePath)
                else -> null
            }
            exif?.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            ) ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }
        return runCatching {
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated !== bitmap) bitmap.recycle()
            rotated
        }.getOrDefault(bitmap)
    }
}
