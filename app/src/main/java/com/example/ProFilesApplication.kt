package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.example.audio.AudioPlaybackController
import com.example.data.DirectoryCache
import com.example.data.FileHashCache
import com.example.ui.components.ApkIconCache
import com.example.ui.components.PdfThumbnailCache
import com.example.ui.components.VideoThumbnailCache
import com.example.util.ImageCacheManager

/**
 * Application entry point that configures the bounded Coil image cache (default 50 MB) and
 * responds to system memory pressure by trimming thumbnail, artwork, metadata, and Coil caches.
 */
class ProFilesApplication : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager
        DirectoryCache.configure(manager.memoryClass, manager.isLowRamDevice)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageCacheManager.buildImageLoader(
            context = this,
            limitMb = ImageCacheManager.readSavedLimitMb(this)
        )
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        val aggressive = level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        if (aggressive || level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            DirectoryCache.trimMemory(aggressive)
            FileHashCache.trimMemory(aggressive)
            VideoThumbnailCache.trimMemory(aggressive)
            ApkIconCache.trimMemory(aggressive)
            PdfThumbnailCache.trimMemory(aggressive)
            AudioPlaybackController.trimMemory(aggressive)
            runCatching {
                Coil.imageLoader(this).memoryCache?.trimMemory(level)
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onLowMemory() {
        @Suppress("DEPRECATION")
        super.onLowMemory()
        DirectoryCache.trimMemory(aggressive = true)
        FileHashCache.trimMemory(aggressive = true)
        VideoThumbnailCache.trimMemory(aggressive = true)
        ApkIconCache.trimMemory(aggressive = true)
        PdfThumbnailCache.trimMemory(aggressive = true)
        AudioPlaybackController.trimMemory(aggressive = true)
        runCatching {
            Coil.imageLoader(this).memoryCache?.clear()
        }
    }
}
