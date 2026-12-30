package com.example.cloud

import android.content.Context
import android.app.ActivityManager
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import java.io.File
import java.security.MessageDigest

/** Cache keys are scoped to the current authenticated session and content revision, never raw credentials. */
object CloudMediaKey {
    fun session(token: String): String = digest(token)
    fun content(sessionKey: String, url: String, modified: Long, bytes: Long): String =
        "drive-v25-" + digest("$sessionKey|$url|$modified|$bytes")
    private fun digest(raw: String) = MessageDigest.getInstance("SHA-256")
        .digest(raw.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it.toInt() and 255) }
}

@androidx.annotation.OptIn(UnstableApi::class)
object CloudMediaEngine {
    private const val CACHE_BYTES = 256L * 1024L * 1024L
    @Volatile private var cache: SimpleCache? = null

    @Synchronized
    private fun cache(context: Context): SimpleCache {
        return cache ?: SimpleCache(
            File(context.applicationContext.cacheDir, "drive_video_v25"),
            LeastRecentlyUsedCacheEvictor(CACHE_BYTES),
            StandaloneDatabaseProvider(context.applicationContext)
        ).also { cache = it }
    }

    @Synchronized
    fun clearCache(context: Context) {
        // Never release a cache which a live player may still reference.
        runCatching {
            val existing = cache
            if (existing != null) existing.keys.toList().forEach { existing.removeResource(it) }
            else File(context.applicationContext.cacheDir, "drive_video_v25").deleteRecursively()
        }
    }

    /** Build on IO; fall back to uncached direct HTTP when cache storage is unavailable. */
    fun dataSource(context: Context, token: String, cacheEnabled: Boolean): DataSource.Factory {
        // OkHttp removes Authorization when a redirect changes origin. Disallow HTTPS to HTTP redirects.
        val client = CloudOAuthManager.defaultOkHttpClient().newBuilder()
            .followSslRedirects(false)
            .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(25, java.util.concurrent.TimeUnit.SECONDS)
            .build()
        val http = OkHttpDataSource.Factory(client)
            .setDefaultRequestProperties(mapOf("Authorization" to "Bearer $token", "Accept-Encoding" to "identity"))
        if (!cacheEnabled) return http
        return runCatching<DataSource.Factory> {
            CacheDataSource.Factory().setCache(cache(context))
                .setUpstreamDataSourceFactory(http)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        }.getOrElse { http }
    }

    /** Must run on the main looper. */
    fun player(context: Context, source: DataSource.Factory, url: String, cacheKey: String?): ExoPlayer {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val control = DefaultLoadControl.Builder()
            .setBufferDurationsMs(12_000, 30_000, 1_000, 2_500)
            .setTargetBufferBytes((if (manager.isLowRamDevice) 12 else 32) * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()
        return ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(source))
            .setLoadControl(control)
            .build().apply {
                val media = MediaItem.Builder().setUri(url).apply {
                    if (cacheKey != null) setCustomCacheKey(cacheKey)
                }.build()
                setMediaItem(media)
            }
    }
}
