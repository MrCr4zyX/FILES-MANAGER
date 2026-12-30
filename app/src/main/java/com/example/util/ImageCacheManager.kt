package com.example.util

import android.content.Context
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.graphics.drawable.DrawableWrapper
import android.os.Build
import coil.Coil
import coil.ImageLoader
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.disk.DiskCache
import coil.drawable.ScaleDrawable
import coil.memory.MemoryCache
import java.io.File

/**
 * Manages Coil image/thumbnail cache limits (default 50 MB), animated GIF/WebP decoders, and cleanup.
 * Uses a tiny SharedPreferences mirror alongside DataStore so Application startup can apply the
 * persisted disk cache cap synchronously before any screen loads images.
 */
object ImageCacheManager {
    const val DEFAULT_LIMIT_MB = 50
    const val MIN_LIMIT_MB = 10
    const val MAX_LIMIT_MB = 500
    val PRESET_LIMITS_MB = listOf(20, 50, 100, 200)

    private const val PREFS_NAME = "image_cache_prefs"
    private const val KEY_LIMIT_MB = "disk_cache_limit_mb"
    private const val DISK_CACHE_DIR = "image_cache"
    private const val BYTES_PER_MB = 1024L * 1024L

    fun normalizeLimitMb(limitMb: Int): Int = limitMb.coerceIn(MIN_LIMIT_MB, MAX_LIMIT_MB)

    fun readSavedLimitMb(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getInt(KEY_LIMIT_MB, DEFAULT_LIMIT_MB)
        return normalizeLimitMb(raw)
    }

    fun saveLimitMb(context: Context, limitMb: Int): Int {
        val normalized = normalizeLimitMb(limitMb)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_LIMIT_MB, normalized)
            .apply()
        return normalized
    }

    fun buildImageLoader(context: Context, limitMb: Int = readSavedLimitMb(context)): ImageLoader =
        buildImageLoaderForSdk(context = context, limitMb = limitMb, sdkInt = Build.VERSION.SDK_INT)

    internal fun buildImageLoaderForSdk(
        context: Context,
        limitMb: Int = readSavedLimitMb(context),
        sdkInt: Int = Build.VERSION.SDK_INT
    ): ImageLoader {
        val normalizedMb = normalizeLimitMb(limitMb)
        val cacheDir = File(context.cacheDir, DISK_CACHE_DIR)
        return ImageLoader.Builder(context.applicationContext)
            .components {
                if (sdkInt >= Build.VERSION_CODES.P && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .memoryCache {
                MemoryCache.Builder(context.applicationContext)
                    .maxSizePercent(
                        if ((context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager)?.isLowRamDevice == true) 0.10 else 0.15
                    )
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir)
                    .maxSizeBytes(normalizedMb.toLong() * BYTES_PER_MB)
                    .build()
            }
            .respectCacheHeaders(false)
            .build()
    }

    /**
     * Unwraps Coil container drawables ([ScaleDrawable], [DrawableWrapper])
     * to locate an underlying [Animatable] instance for GIF playback control.
     */
    fun extractAnimatable(drawable: Drawable?, depth: Int = 0): Animatable? {
        if (drawable == null || depth > 4) return null
        return when (drawable) {
            is ScaleDrawable -> extractAnimatable(drawable.child, depth + 1)
            is DrawableWrapper -> extractAnimatable(drawable.drawable, depth + 1)
            is Animatable -> drawable
            else -> null
        }
    }

    fun applyLimitMb(context: Context, limitMb: Int): Int {
        val normalized = saveLimitMb(context, limitMb)
        runCatching {
            val loader = buildImageLoader(context, normalized)
            Coil.setImageLoader(loader)
            // Also trim existing disk cache files if the current cache exceeds the new lower limit.
            val maxBytes = normalized.toLong() * BYTES_PER_MB
            val cacheDir = File(context.cacheDir, DISK_CACHE_DIR)
            if (computeDirectorySizeBytes(cacheDir) > maxBytes) {
                loader.diskCache?.clear()
                deleteDirectoryContents(cacheDir)
            }
        }
        return normalized
    }

    fun getDiskCacheSizeBytes(context: Context): Long {
        val cacheDir = File(context.cacheDir, DISK_CACHE_DIR)
        return computeDirectorySizeBytes(cacheDir)
    }

    fun clearCache(context: Context) {
        runCatching {
            val loader = Coil.imageLoader(context)
            loader.memoryCache?.clear()
            loader.diskCache?.clear()
        }
        deleteDirectoryContents(File(context.cacheDir, DISK_CACHE_DIR))
    }

    internal fun computeDirectorySizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return runCatching {
            dir.walkTopDown()
                .filter { it.isFile }
                .sumOf { it.length() }
        }.getOrDefault(0L)
    }

    private fun deleteDirectoryContents(dir: File) {
        if (!dir.exists() || !dir.isDirectory) return
        runCatching {
            dir.listFiles()?.forEach { child ->
                if (child.isDirectory) child.deleteRecursively() else child.delete()
            }
        }
    }
}
