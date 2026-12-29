package com.example.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.Build
import java.io.File
import java.io.FileOutputStream

data class ImageExifInfo(
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val aperture: String? = null,
    val iso: String? = null,
    val exposureTime: String? = null,
    val cameraModel: String? = null,
    val dateTaken: String? = null
) {
    val resolutionLabel: String?
        get() = if (widthPx > 0 && heightPx > 0) "${widthPx} × ${heightPx} px" else null
}

object ImageExifUtils {

    /**
     * Reads image resolution and key EXIF camera metadata without decoding the full bitmap into RAM.
     */
    fun readExifInfo(file: File): ImageExifInfo {
        if (!file.exists() || !file.isFile) return ImageExifInfo()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeFile(file.absolutePath, bounds) }

        var width = bounds.outWidth.coerceAtLeast(0)
        var height = bounds.outHeight.coerceAtLeast(0)
        var aperture: String? = null
        var iso: String? = null
        var exposure: String? = null
        var model: String? = null
        var dateTaken: String? = null

        runCatching {
            val exif = ExifInterface(file.absolutePath)
            val orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
            if (orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
                orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
                orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
                orientation == ExifInterface.ORIENTATION_TRANSVERSE
            ) {
                val tmp = width
                width = height
                height = tmp
            }

            exif.getAttribute(ExifInterface.TAG_F_NUMBER)?.toFloatOrNull()?.let { fNum ->
                if (fNum > 0f) aperture = "f/${if (fNum % 1f == 0f) fNum.toInt() else fNum}"
            }
            exif.getAttribute("PhotographicSensitivity")?.takeIf { it.isNotBlank() }?.let {
                iso = "ISO $it"
            } ?: exif.getAttribute("ISOSpeedRatings")?.takeIf { it.isNotBlank() }?.let {
                iso = "ISO $it"
            }
            exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)?.toDoubleOrNull()?.let { sec ->
                exposure = if (sec in 0.00001..0.5) {
                    "1/${Math.round(1.0 / sec)}s"
                } else {
                    "${sec}s"
                }
            }
            val make = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim().orEmpty()
            val mod = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim().orEmpty()
            model = when {
                mod.isNotBlank() && make.isNotBlank() && !mod.startsWith(make, ignoreCase = true) -> "$make $mod"
                mod.isNotBlank() -> mod
                make.isNotBlank() -> make
                else -> null
            }
            dateTaken = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                ?.takeIf { it.isNotBlank() }
                ?: exif.getAttribute(ExifInterface.TAG_DATETIME)?.takeIf { it.isNotBlank() }
        }

        return ImageExifInfo(
            widthPx = width,
            heightPx = height,
            aperture = aperture,
            iso = iso,
            exposureTime = exposure,
            cameraModel = model,
            dateTaken = dateTaken
        )
    }

    /**
     * Pure clockwise EXIF orientation rotation step helper (90 / 180 / 270 degrees).
     */
    fun rotateExifOrientation(currentOrientation: Int, deltaDegrees: Int): Int {
        val steps = (((deltaDegrees % 360) + 360) % 360) / 90
        if (steps == 0) return currentOrientation
        val baseAngle = when (currentOrientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
        return when ((baseAngle + steps * 90) % 360) {
            90 -> ExifInterface.ORIENTATION_ROTATE_90
            180 -> ExifInterface.ORIENTATION_ROTATE_180
            270 -> ExifInterface.ORIENTATION_ROTATE_270
            else -> ExifInterface.ORIENTATION_NORMAL
        }
    }

    /**
     * Persists a 90/180/270-degree rotation: losslessly updates EXIF for JPEG files,
     * and rotates pixels safely for PNG/WebP images.
     */
    fun saveRotatedImage(file: File, deltaDegrees: Int): Result<Unit> = runCatching {
        val normalized = ((deltaDegrees % 360) + 360) % 360
        if (normalized == 0) return@runCatching
        require(file.exists() && file.canWrite()) { "Không thể ghi vào tệp ảnh này." }

        val ext = file.extension.lowercase()
        if (ext == "gif") {
            throw UnsupportedOperationException(
                "Không hỗ trợ lưu xoay trực tiếp ảnh GIF để giữ nguyên chuyển động."
            )
        }
        if (ext == "jpg" || ext == "jpeg") {
            val exif = ExifInterface(file.absolutePath)
            val current = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
            val next = rotateExifOrientation(current, normalized)
            exif.setAttribute(ExifInterface.TAG_ORIENTATION, next.toString())
            exif.saveAttributes()
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val sampleSize = WallpaperImageOptimizer.calculateInSampleSize(
                bounds.outWidth,
                bounds.outHeight,
                maxTargetDimension = 4096
            )
            val decoded = try {
                BitmapFactory.decodeFile(
                    file.absolutePath,
                    BitmapFactory.Options().apply { inSampleSize = sampleSize }
                )
            } catch (_: OutOfMemoryError) {
                BitmapFactory.decodeFile(
                    file.absolutePath,
                    BitmapFactory.Options().apply {
                        inSampleSize = (sampleSize * 2).coerceAtLeast(2)
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                )
            } ?: throw IllegalStateException("Không thể giải mã tệp ảnh.")
            val matrix = Matrix().apply { postRotate(normalized.toFloat()) }
            val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (rotated !== decoded) decoded.recycle()
            try {
                val format = when (ext) {
                    "png" -> Bitmap.CompressFormat.PNG
                    "webp" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSY
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                    else -> Bitmap.CompressFormat.JPEG
                }
                val quality = if (format == Bitmap.CompressFormat.PNG) 100 else 92
                FileOutputStream(file).use { out ->
                    rotated.compress(format, quality, out)
                    out.flush()
                }
            } finally {
                if (!rotated.isRecycled) rotated.recycle()
            }
        }
    }
}
