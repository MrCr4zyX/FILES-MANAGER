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
     * upright using its EXIF orientation tag. Content URIs are copied to a local cache file
     * in a single pass so slow gallery/cloud providers are never opened three times.
     */
    fun decodeSourceBitmap(
        context: Context,
        uri: Uri? = null,
        file: File? = null,
        maxDim: Int = SOURCE_MAX_DIMENSION
    ): Bitmap? {
        var tempCopy: File? = null
        return try {
            val targetFile: File = when {
                file != null && file.exists() -> file
                uri != null -> {
                    val tmp = File.createTempFile("wp_src_", ".tmp", context.cacheDir)
                    tempCopy = tmp
                    val copied = context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(tmp).use { out ->
                            input.copyTo(out, bufferSize = 64 * 1024)
                        }
                        true
                    } ?: false
                    if (!copied || tmp.length() == 0L) return null
                    tmp
                }
                else -> return null
            }

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(targetFile.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val raw = decodeFileWithOomFallback(targetFile, bounds.outWidth, bounds.outHeight, maxDim)
                ?: return null

            val capped = scaleDownIfNeeded(raw, maxDim, maxDim)
            if (capped !== raw) raw.recycle()

            val orientation = readExifOrientation(context, uri = null, file = targetFile)
            applyExifOrientation(capped, orientation)
        } catch (_: Throwable) {
            null
        } finally {
            tempCopy?.delete()
        }
    }

    private fun decodeFileWithOomFallback(
        file: File,
        srcWidth: Int,
        srcHeight: Int,
        maxDim: Int
    ): Bitmap? {
        val attempts = listOf(
            maxDim to Bitmap.Config.ARGB_8888,
            minOf(maxDim, 1280) to Bitmap.Config.RGB_565
        )
        for ((targetDim, config) in attempts) {
            try {
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = calculateInSampleSize(srcWidth, srcHeight, targetDim)
                    inPreferredConfig = config
                }
                val bmp = BitmapFactory.decodeFile(file.absolutePath, opts)
                if (bmp != null) return bmp
            } catch (_: OutOfMemoryError) {
                // Retry with smaller sample size and lower-memory config
            }
        }
        return null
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

    /** Blur strength for levels 0..10, as a Gaussian sigma on a 1080 px long edge. Gentle at low levels. */
    fun backdropSigma(level: Float): Float {
        val l = level.coerceIn(0f, 10f)
        return 0.25f * l * l + 0.75f * l
    }

    /**
     * Loads a lightweight wallpaper bitmap for full-screen backdrops.
     * When [blurDp] > 0.5f, the image is downscaled and blurred once on CPU so Compose never has
     * to run an expensive real-time full-screen GPU blur shader while scrolling or opening folders.
     */
    fun loadBackdropBitmap(file: File, blurDp: Float): Bitmap? {
        val perfStart = com.example.util.PerfTrace.now()
        try {
        if (!file.exists() || !file.canRead()) return null
        val shouldBlur = blurDp > 0.5f
        // Downscale gradually: only strong blur can hide a small source bitmap.
        val maxDim = when {
            blurDp <= 3f -> 1080
            blurDp <= 6f -> 720
            else -> 360
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val decoded = decodeFileWithOomFallback(
            file = file,
            srcWidth = bounds.outWidth,
            srcHeight = bounds.outHeight,
            maxDim = maxDim
        ) ?: return null

        val scaled = scaleDownIfNeeded(decoded, maxDim, maxDim)
        if (scaled !== decoded) decoded.recycle()

        if (!shouldBlur) return scaled

        // Radius of a two-pass box blur giving the target sigma at this bitmap's real size.
        val sigma = backdropSigma(blurDp) * maxOf(scaled.width, scaled.height) / 1080f
        val radius = kotlin.math.round((kotlin.math.sqrt(1f + 6f * sigma * sigma) - 1f) / 2f).toInt().coerceAtLeast(1)
        val blurred = fastSeparableBoxBlur(scaled, radius, passes = 2)
        if (blurred !== scaled) scaled.recycle()
        return blurred
        } finally {
            com.example.util.PerfTrace.record("wallpaper_blur", perfStart)
        }
    }

    /**
     * Downscales and blurs an in-memory [Bitmap] (such as album artwork) on a background thread
     * so full-screen backdrops avoid expensive real-time GPU blur shaders.
     */
    fun blurBitmapInMemory(source: Bitmap, blurDp: Float, maxDim: Int = 180): Bitmap? {
        if (source.isRecycled || source.width <= 2 || source.height <= 2) return null
        val target = computeOptimizedResolution(source.width, source.height, maxDim, maxDim)
        val scaled = if (target.width < source.width || target.height < source.height) {
            runCatching { Bitmap.createScaledBitmap(source, target.width, target.height, true) }.getOrNull()
                ?: return null
        } else {
            source
        }
        val radius = ((blurDp / 2.6f).toInt()).coerceIn(2, 12)
        val blurred = runCatching { fastSeparableBoxBlur(scaled, radius, passes = 2) }.getOrNull()
        if (scaled !== source && scaled !== blurred) scaled.recycle()
        return blurred
    }

    private fun fastSeparableBoxBlur(source: Bitmap, radius: Int, passes: Int): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= 2 || h <= 2 || radius <= 0) return source
        val safeRadius = radius.coerceAtMost(minOf(w, h) / 2 - 1)
        if (safeRadius <= 0) return source

        val work = IntArray(w * h)
        val temp = IntArray(w * h)
        val argbSource = if (source.config == Bitmap.Config.ARGB_8888) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false)
        }
        argbSource.getPixels(work, 0, w, 0, 0, w, h)
        if (argbSource !== source) argbSource.recycle()

        val div = safeRadius * 2 + 1
        repeat(passes) {
            // Horizontal pass: work -> temp
            for (y in 0 until h) {
                val rowOffset = y * w
                var sumA = 0
                var sumR = 0
                var sumG = 0
                var sumB = 0
                for (i in -safeRadius..safeRadius) {
                    val c = work[rowOffset + i.coerceIn(0, w - 1)]
                    sumA += (c ushr 24) and 0xFF
                    sumR += (c ushr 16) and 0xFF
                    sumG += (c ushr 8) and 0xFF
                    sumB += c and 0xFF
                }
                for (x in 0 until w) {
                    temp[rowOffset + x] =
                        ((sumA / div) shl 24) or
                            ((sumR / div) shl 16) or
                            ((sumG / div) shl 8) or
                            (sumB / div)
                    val outIdx = (x - safeRadius).coerceIn(0, w - 1)
                    val inIdx = (x + safeRadius + 1).coerceIn(0, w - 1)
                    val outC = work[rowOffset + outIdx]
                    val inC = work[rowOffset + inIdx]
                    sumA += ((inC ushr 24) and 0xFF) - ((outC ushr 24) and 0xFF)
                    sumR += ((inC ushr 16) and 0xFF) - ((outC ushr 16) and 0xFF)
                    sumG += ((inC ushr 8) and 0xFF) - ((outC ushr 8) and 0xFF)
                    sumB += (inC and 0xFF) - (outC and 0xFF)
                }
            }
            // Vertical pass: temp -> work
            for (x in 0 until w) {
                var sumA = 0
                var sumR = 0
                var sumG = 0
                var sumB = 0
                for (i in -safeRadius..safeRadius) {
                    val c = temp[i.coerceIn(0, h - 1) * w + x]
                    sumA += (c ushr 24) and 0xFF
                    sumR += (c ushr 16) and 0xFF
                    sumG += (c ushr 8) and 0xFF
                    sumB += c and 0xFF
                }
                for (y in 0 until h) {
                    work[y * w + x] =
                        ((sumA / div) shl 24) or
                            ((sumR / div) shl 16) or
                            ((sumG / div) shl 8) or
                            (sumB / div)
                    val outY = (y - safeRadius).coerceIn(0, h - 1)
                    val inY = (y + safeRadius + 1).coerceIn(0, h - 1)
                    val outC = temp[outY * w + x]
                    val inC = temp[inY * w + x]
                    sumA += ((inC ushr 24) and 0xFF) - ((outC ushr 24) and 0xFF)
                    sumR += ((inC ushr 16) and 0xFF) - ((outC ushr 16) and 0xFF)
                    sumG += ((inC ushr 8) and 0xFF) - ((outC ushr 8) and 0xFF)
                    sumB += (inC and 0xFF) - (outC and 0xFF)
                }
            }
        }
        return Bitmap.createBitmap(work, w, h, Bitmap.Config.ARGB_8888)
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
