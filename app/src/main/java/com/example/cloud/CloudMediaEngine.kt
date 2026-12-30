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
        context.getSharedPreferences("cloud_video_positions_v26", Context.MODE_PRIVATE).edit().clear().apply()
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

    // Only hashed, revision-scoped keys are persisted. Unknown revisions are never remembered.
    fun savedPosition(context: Context, key: String?): Long {
        if (key == null) return 0L
        return context.getSharedPreferences("cloud_video_positions_v26", Context.MODE_PRIVATE)
            .getLong(key, 0L).coerceAtLeast(0L)
    }

    @Synchronized fun savePosition(context: Context, key: String?, position: Long, duration: Long) {
        if (key == null || duration <= 0L) return
        val prefs = context.getSharedPreferences("cloud_video_positions_v26", Context.MODE_PRIVATE)
        val edit = prefs.edit()
        if (position < 1_000L || position >= duration - 2_000L) {
            edit.remove(key).remove("t:$key")
        } else {
            edit.putLong(key, position).putLong("t:$key", System.currentTimeMillis())
            val timestamps = prefs.all.filterKeys { it.startsWith("t:") }
            val overflow = (timestamps.size + (if (timestamps.containsKey("t:$key")) 0 else 1) - 100).coerceAtLeast(0)
            timestamps.entries.filter { it.key != "t:$key" }.sortedBy { it.value as? Long ?: 0L }
                .take(overflow).forEach { edit.remove(it.key).remove(it.key.removePrefix("t:")) }
        }
        edit.apply()
    }

    /** Must run on the main looper. */
    fun player(context: Context, source: DataSource.Factory, url: String, cacheKey: String?): ExoPlayer {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val control = DefaultLoadControl.Builder()
            .setBufferDurationsMs(if (manager.isLowRamDevice) 8_000 else 12_000,
                if (manager.isLowRamDevice) 20_000 else 40_000, 750, 2_500)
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
