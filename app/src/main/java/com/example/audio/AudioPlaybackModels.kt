package com.example.audio

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import androidx.core.graphics.createBitmap
import com.example.model.FileItem
import com.example.util.LrcLine
import kotlin.random.Random

const val PLAYLIST_ID_UNSAVED = "__unsaved__"
const val PLAYLIST_ID_ALL_SONGS = "__all_songs__"
const val PLAYLIST_LABEL_UNSAVED = "Unsaved list"
const val PLAYLIST_LABEL_ALL_SONGS = "Tất cả bài hát"

enum class RepeatMode(val labelVi: String) {
    OFF("Không lặp"),
    REPEAT_ALL("Lặp danh sách"),
    REPEAT_ONE("Lặp 1 bài");

    fun next(): RepeatMode = when (this) {
        OFF -> REPEAT_ALL
        REPEAT_ALL -> REPEAT_ONE
        REPEAT_ONE -> OFF
    }
}

data class SavedAudioPlaylist(
    val id: String,
    val name: String,
    val trackPaths: List<String>
)

data class AudioTrackMeta(
    val title: String,
    val artist: String,
    val durationMs: Int
)

data class AudioPlaybackState(
    val currentItem: FileItem? = null,
    val playlist: List<FileItem> = emptyList(),
    val unsavedQueue: List<FileItem> = emptyList(),
    val activePlaylistId: String = PLAYLIST_ID_UNSAVED,
    val activePlaylistLabel: String = PLAYLIST_LABEL_UNSAVED,
    val trackMetadataCache: Map<String, AudioTrackMeta> = emptyMap(),
    val lyricsLines: List<LrcLine> = emptyList(),
    val title: String = "",
    val artist: String = "",
    val albumArt: Bitmap? = null,
    val cdDiscBitmap: Bitmap? = null,
    val isPlaying: Boolean = false,
    val isPrepared: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val isLooping: Boolean = false,
    val isShuffle: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val sleepTimerRemainingSec: Int = 0,
    val sleepAfterCurrentTrack: Boolean = false,
    val autoAdvance: Boolean = false,
    val positionMs: Int = 0,
    val durationMs: Int = 0,
    val errorMessage: String? = null
) {
    val isActive: Boolean get() = currentItem != null

    val hasSleepTimer: Boolean get() = sleepTimerRemainingSec > 0 || sleepAfterCurrentTrack

    val currentIndex: Int
        get() {
            val target = currentItem ?: return 0
            return playlist.indexOfFirst { it.path == target.path }.coerceAtLeast(0)
        }

    val canGoPrevious: Boolean
        get() = playlist.size > 1 && (currentIndex > 0 || repeatMode != RepeatMode.OFF || isLooping || isShuffle)

    val canGoNext: Boolean
        get() = playlist.size > 1 && (currentIndex < playlist.lastIndex || repeatMode != RepeatMode.OFF || isLooping || isShuffle)

    companion object {
        /**
         * Determines the next track index after [currentIndex] when skipping or auto-advancing.
         * Returns `null` if playback should stop naturally at the end of the queue.
         */
        fun resolveNextIndex(
            currentIndex: Int,
            playlistSize: Int,
            isShuffle: Boolean,
            repeatMode: RepeatMode,
            isAutoCompletion: Boolean,
            autoAdvance: Boolean,
            random: Random = Random.Default
        ): Int? {
            if (playlistSize <= 0) return null
            if (isAutoCompletion && repeatMode == RepeatMode.REPEAT_ONE) return currentIndex.coerceIn(0, playlistSize - 1)
            if (isAutoCompletion && !autoAdvance) return null
            if (playlistSize == 1) {
                return if (repeatMode != RepeatMode.OFF) 0 else null
            }
            if (isShuffle) {
                var next = random.nextInt(playlistSize)
                if (next == currentIndex) {
                    next = (currentIndex + 1) % playlistSize
                }
                return next
            }
            return when {
                currentIndex < playlistSize - 1 -> currentIndex + 1
                repeatMode == RepeatMode.REPEAT_ALL -> 0
                !isAutoCompletion -> 0
                else -> null
            }
        }

        /**
         * Backward-compatible overload accepting boolean [isLooping].
         */
        fun resolveNextIndex(
            currentIndex: Int,
            playlistSize: Int,
            isShuffle: Boolean,
            isLooping: Boolean,
            isAutoCompletion: Boolean,
            autoAdvance: Boolean,
            random: Random = Random.Default
        ): Int? = resolveNextIndex(
            currentIndex = currentIndex,
            playlistSize = playlistSize,
            isShuffle = isShuffle,
            repeatMode = if (isLooping) RepeatMode.REPEAT_ALL else RepeatMode.OFF,
            isAutoCompletion = isAutoCompletion,
            autoAdvance = autoAdvance,
            random = random
        )

        fun resolvePreviousIndex(
            currentIndex: Int,
            playlistSize: Int,
            isShuffle: Boolean,
            isLooping: Boolean,
            random: Random = Random.Default
        ): Int {
            if (playlistSize <= 1) return 0
            if (isShuffle) {
                var prev = random.nextInt(playlistSize)
                if (prev == currentIndex) {
                    prev = (currentIndex - 1 + playlistSize) % playlistSize
                }
                return prev
            }
            return when {
                currentIndex > 0 -> currentIndex - 1
                isLooping || playlistSize > 1 -> playlistSize - 1
                else -> 0
            }
        }

        fun <T> moveItem(list: List<T>, fromIndex: Int, toIndex: Int): List<T> {
            if (fromIndex == toIndex || fromIndex !in list.indices || toIndex !in list.indices) return list
            val mutable = list.toMutableList()
            val item = mutable.removeAt(fromIndex)
            mutable.add(toIndex, item)
            return mutable
        }
    }
}

object CdArtworkRenderer {

    /**
     * Renders a circular CD / vinyl disc thumbnail with subtle grooves, radial sheen,
     * and center spindle hole so the rotation effect reads clearly even on solid artwork.
     */
    fun createCdBitmap(albumArt: Bitmap?, sizePx: Int = 112): Bitmap {
        val safeSize = sizePx.coerceIn(64, 256)
        val out = createBitmap(safeSize, safeSize)
        val canvas = Canvas(out)
        val center = safeSize / 2f
        val radius = center - safeSize * 0.03f

        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(110, 15, 23, 42)
        }
        canvas.drawCircle(center, center, radius + safeSize * 0.02f, rimPaint)

        if (albumArt != null && !albumArt.isRecycled) {
            val shader = BitmapShader(albumArt, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val matrix = Matrix()
            val scale = maxOf(
                (radius * 2f) / albumArt.width.coerceAtLeast(1),
                (radius * 2f) / albumArt.height.coerceAtLeast(1)
            )
            val dx = center - (albumArt.width * scale) / 2f
            val dy = center - (albumArt.height * scale) / 2f
            matrix.setScale(scale, scale)
            matrix.postTranslate(dx, dy)
            shader.setLocalMatrix(matrix)

            val artPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.shader = shader
                isFilterBitmap = true
            }
            canvas.drawCircle(center, center, radius, artPaint)
        } else {
            val discPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    center, center, radius,
                    intArrayOf(
                        Color.rgb(56, 189, 248),
                        Color.rgb(29, 78, 216),
                        Color.rgb(15, 23, 42)
                    ),
                    floatArrayOf(0.18f, 0.58f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(center, center, radius, discPaint)

            val sweepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = SweepGradient(
                    center, center,
                    intArrayOf(
                        Color.argb(95, 255, 255, 255),
                        Color.TRANSPARENT,
                        Color.argb(35, 148, 163, 184),
                        Color.argb(90, 255, 255, 255),
                        Color.TRANSPARENT,
                        Color.argb(95, 255, 255, 255)
                    ),
                    null
                )
            }
            canvas.drawCircle(center, center, radius, sweepPaint)
        }

        val groovePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (safeSize * 0.01f).coerceAtLeast(1f)
            color = Color.argb(46, 255, 255, 255)
        }
        canvas.drawCircle(center, center, radius * 0.94f, groovePaint)
        canvas.drawCircle(center, center, radius * 0.72f, groovePaint)
        canvas.drawCircle(center, center, radius * 0.50f, groovePaint)

        val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                center - radius, center - radius,
                center + radius, center + radius,
                intArrayOf(
                    Color.argb(65, 255, 255, 255),
                    Color.TRANSPARENT,
                    Color.argb(40, 255, 255, 255)
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(center, center, radius, sheenPaint)

        val innerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(180, 226, 232, 240)
        }
        canvas.drawCircle(center, center, radius * 0.24f, innerRingPaint)

        val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
        }
        canvas.drawCircle(center, center, radius * 0.13f, holePaint)

        val holeEdgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (safeSize * 0.014f).coerceAtLeast(1f)
            color = Color.argb(170, 255, 255, 255)
        }
        canvas.drawCircle(center, center, radius * 0.13f, holeEdgePaint)

        return out
    }

    fun rotateBitmap(source: Bitmap, degrees: Float): Bitmap {
        val size = source.width
        val out = createBitmap(size, size)
        val canvas = Canvas(out)
        val center = size / 2f
        val matrix = Matrix().apply {
            postRotate(degrees % 360f, center, center)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, matrix, paint)
        return out
    }
}
