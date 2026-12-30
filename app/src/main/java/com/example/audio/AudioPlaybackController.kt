package com.example.audio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import com.example.R
import com.example.model.FileItem
import com.example.service.AudioPlaybackService
import com.example.util.LrcLine
import com.example.util.LrcParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Single process-wide owner of [MediaPlayer] and audio focus so playback continues seamlessly
 * when minimized, supporting 3-state repeat, shuffle, playback speed, sleep timer, .lrc lyrics,
 * single-track auto-stop, and playlist reordering.
 */
object AudioPlaybackController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(AudioPlaybackState())
    val state: StateFlow<AudioPlaybackState> = _state.asStateFlow()

    fun currentStateSnapshot(): AudioPlaybackState = _state.value

    private var appContext: Context? = null
    @Volatile
    private var cachedDefaultNoteArt: Bitmap? = null
    private var mediaPlayer: MediaPlayer? = null
    private var positionJob: Job? = null
    private var metadataJob: Job? = null
    private var playlistMetaJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var playSessionToken: Long = 0L
    private var wasPlayingBeforeTransientLoss = false
    private var audioFocusRequest: AudioFocusRequest? = null

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                wasPlayingBeforeTransientLoss = false
                pauseInternal(notifyService = true)
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                wasPlayingBeforeTransientLoss = _state.value.isPlaying
                pauseInternal(notifyService = true)
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                runCatching { mediaPlayer?.setVolume(0.28f, 0.28f) }
            }

            AudioManager.AUDIOFOCUS_GAIN -> {
                runCatching { mediaPlayer?.setVolume(1f, 1f) }
                if (wasPlayingBeforeTransientLoss) {
                    wasPlayingBeforeTransientLoss = false
                    resumeInternal(notifyService = true)
                }
            }
        }
    }

    fun playTrack(
        context: Context,
        item: FileItem,
        playlist: List<FileItem>,
        forceRestart: Boolean = false,
        autoAdvance: Boolean = playlist.size > 1,
        playlistId: String? = null,
        playlistLabel: String? = null,
        startPositionMs: Int = 0
    ) {
        val ctx = context.applicationContext
        appContext = ctx
        val normalizedPlaylist = playlist.ifEmpty { listOf(item) }
        val existing = _state.value
        val resolvedId = playlistId ?: existing.activePlaylistId.ifBlank { PLAYLIST_ID_UNSAVED }
        val resolvedLabel = playlistLabel ?: existing.activePlaylistLabel.ifBlank { PLAYLIST_LABEL_UNSAVED }
        val nextUnsaved = if (resolvedId == PLAYLIST_ID_UNSAVED) normalizedPlaylist else existing.unsavedQueue

        if (!forceRestart && existing.currentItem?.path == item.path && mediaPlayer != null) {
            _state.update {
                it.copy(
                    playlist = normalizedPlaylist,
                    unsavedQueue = nextUnsaved,
                    activePlaylistId = resolvedId,
                    activePlaylistLabel = resolvedLabel,
                    autoAdvance = autoAdvance
                )
            }
            if (startPositionMs > 0) {
                seekTo(startPositionMs)
            }
            if (existing.isPlaying) {
                AudioPlaybackService.startOrUpdate(ctx)
            }
            preloadPlaylistMetadata(normalizedPlaylist)
            return
        }

        releaseMediaPlayer()
        metadataJob?.cancel()
        val sessionToken = ++playSessionToken
        val expectedPath = item.path

        val cachedMeta = existing.trackMetadataCache[item.path]
        val fallbackTitle = cachedMeta?.title ?: item.name.substringBeforeLast('.').ifBlank { item.name }
        val defaultSourceLabel = if (item.isVideoPreviewable) "Video chạy nền" else "Tệp âm thanh cục bộ"
        val fallbackArtist = cachedMeta?.artist ?: defaultSourceLabel
        val fallbackDisc = CdArtworkRenderer.createCdBitmap(loadDefaultNoteArt(ctx), sizePx = 192)
        _state.update { prev ->
            AudioPlaybackState(
                currentItem = item,
                playlist = normalizedPlaylist,
                unsavedQueue = nextUnsaved,
                activePlaylistId = resolvedId,
                activePlaylistLabel = resolvedLabel,
                trackMetadataCache = prev.trackMetadataCache,
                lyricsLines = emptyList(),
                title = fallbackTitle,
                artist = fallbackArtist,
                albumArt = null,
                cdDiscBitmap = fallbackDisc,
                isPlaying = false,
                isPrepared = false,
                repeatMode = prev.repeatMode,
                isLooping = prev.repeatMode == RepeatMode.REPEAT_ONE,
                isShuffle = prev.isShuffle,
                playbackSpeed = prev.playbackSpeed,
                sleepTimerRemainingSec = prev.sleepTimerRemainingSec,
                sleepAfterCurrentTrack = prev.sleepAfterCurrentTrack,
                autoAdvance = autoAdvance,
                positionMs = startPositionMs.coerceAtLeast(0),
                durationMs = cachedMeta?.durationMs ?: 0,
                errorMessage = null
            )
        }

        preloadPlaylistMetadata(normalizedPlaylist)

        metadataJob = scope.launch {
            val loaded = withContext(Dispatchers.IO) { extractTrackMetadata(item) }
            if (sessionToken == playSessionToken && _state.value.currentItem?.path == expectedPath) {
                _state.update {
                    it.copy(
                        title = loaded.title,
                        artist = loaded.artist,
                        durationMs = if (loaded.durationMs > 0 && it.durationMs == 0) loaded.durationMs else it.durationMs,
                        albumArt = loaded.albumArt,
                        cdDiscBitmap = loaded.cdDiscBitmap,
                        lyricsLines = loaded.lyrics,
                        trackMetadataCache = mergeBoundedMetadata(
                            it.trackMetadataCache,
                            item.path,
                            AudioTrackMeta(
                                title = loaded.title,
                                artist = loaded.artist,
                                durationMs = loaded.durationMs
                            )
                        )
                    )
                }
                AudioPlaybackService.startOrUpdate(ctx)
            }
        }

        val player = MediaPlayer()
        mediaPlayer = player
        runCatching {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            runCatching {
                player.setWakeMode(ctx, PowerManager.PARTIAL_WAKE_LOCK)
            }
            player.setDataSource(ctx, Uri.fromFile(File(item.path)))
            player.isLooping = _state.value.repeatMode == RepeatMode.REPEAT_ONE
            player.setOnPreparedListener { mp ->
                if (mediaPlayer !== mp || sessionToken != playSessionToken || _state.value.currentItem?.path != expectedPath) {
                    return@setOnPreparedListener
                }
                val granted = requestAudioFocus(ctx)
                val duration = mp.duration.coerceAtLeast(0)
                if (startPositionMs in 1 until duration) {
                    runCatching { mp.seekTo(startPositionMs) }
                }
                val speed = _state.value.playbackSpeed
                if (speed != 1.0f) {
                    runCatching { mp.playbackParams = mp.playbackParams.setSpeed(speed) }
                }
                if (granted) {
                    runCatching { mp.start() }
                }
                _state.update {
                    it.copy(
                        durationMs = duration,
                        isPrepared = true,
                        isPlaying = granted && runCatching { mp.isPlaying }.getOrDefault(false),
                        errorMessage = null
                    )
                }
                if (_state.value.isPlaying) {
                    startPositionUpdates()
                }
                AudioPlaybackService.startOrUpdate(ctx)
            }
            player.setOnCompletionListener { mp ->
                if (mediaPlayer !== mp || sessionToken != playSessionToken || _state.value.currentItem?.path != expectedPath) {
                    return@setOnCompletionListener
                }
                val current = _state.value
                if (current.sleepAfterCurrentTrack) {
                    _state.update {
                        it.copy(
                            sleepAfterCurrentTrack = false,
                            sleepTimerRemainingSec = 0,
                            isPlaying = false,
                            positionMs = 0
                        )
                    }
                    runCatching { mp.seekTo(0) }
                    stopPositionUpdates()
                    abandonAudioFocus(ctx)
                    AudioPlaybackService.startOrUpdate(ctx)
                    return@setOnCompletionListener
                }
                if (current.repeatMode == RepeatMode.REPEAT_ONE) return@setOnCompletionListener

                val nextIdx = AudioPlaybackState.resolveNextIndex(
                    currentIndex = current.currentIndex,
                    playlistSize = current.playlist.size,
                    isShuffle = current.isShuffle,
                    repeatMode = current.repeatMode,
                    isAutoCompletion = true,
                    autoAdvance = current.autoAdvance
                )
                if (nextIdx != null && nextIdx in current.playlist.indices) {
                    playTrack(
                        context = ctx,
                        item = current.playlist[nextIdx],
                        playlist = current.playlist,
                        forceRestart = true,
                        autoAdvance = current.autoAdvance,
                        playlistId = current.activePlaylistId,
                        playlistLabel = current.activePlaylistLabel
                    )
                } else {
                    _state.update {
                        it.copy(
                            isPlaying = false,
                            positionMs = 0
                        )
                    }
                    runCatching { mp.seekTo(0) }
                    stopPositionUpdates()
                    abandonAudioFocus(ctx)
                    AudioPlaybackService.startOrUpdate(ctx)
                }
            }
            player.setOnErrorListener { mp, _, _ ->
                if (mediaPlayer !== mp || sessionToken != playSessionToken || _state.value.currentItem?.path != expectedPath) {
                    return@setOnErrorListener true
                }
                stopPositionUpdates()
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isPrepared = false,
                        errorMessage = "Không thể phát tệp âm thanh này trực tiếp."
                    )
                }
                AudioPlaybackService.startOrUpdate(ctx)
                true
            }
            player.prepareAsync()
            AudioPlaybackService.startOrUpdate(ctx)
        }.onFailure {
            _state.update {
                it.copy(
                    isPlaying = false,
                    isPrepared = false,
                    errorMessage = "Không thể mở tệp âm thanh này."
                )
            }
        }
    }

    fun switchPlaylist(
        context: Context,
        playlistId: String,
        playlistLabel: String,
        items: List<FileItem>,
        startPlayingFirst: Boolean = false
    ) {
        val ctx = context.applicationContext
        appContext = ctx
        _state.update { prev ->
            prev.copy(
                playlist = items,
                unsavedQueue = if (playlistId == PLAYLIST_ID_UNSAVED) items else prev.unsavedQueue,
                activePlaylistId = playlistId,
                activePlaylistLabel = playlistLabel
            )
        }
        preloadPlaylistMetadata(items)
        if (startPlayingFirst && items.isNotEmpty()) {
            playTrack(
                context = ctx,
                item = items.first(),
                playlist = items,
                forceRestart = true,
                autoAdvance = true,
                playlistId = playlistId,
                playlistLabel = playlistLabel
            )
        }
    }

    fun moveTrack(fromIndex: Int, toIndex: Int): List<FileItem> {
        val current = _state.value
        val updated = AudioPlaybackState.moveItem(current.playlist, fromIndex, toIndex)
        if (updated === current.playlist) return current.playlist
        val updatedUnsaved = if (current.activePlaylistId == PLAYLIST_ID_UNSAVED) {
            updated
        } else {
            current.unsavedQueue
        }
        _state.update {
            it.copy(
                playlist = updated,
                unsavedQueue = updatedUnsaved
            )
        }
        return updated
    }

    fun appendToQueue(context: Context, newItems: List<FileItem>): Int {
        val ctx = context.applicationContext
        appContext = ctx
        val audioItems = newItems.filter { it.isAudioPreviewable }
        if (audioItems.isEmpty()) return 0

        val current = _state.value
        if (!current.isActive) {
            playTrack(
                context = ctx,
                item = audioItems.first(),
                playlist = audioItems,
                forceRestart = true,
                autoAdvance = audioItems.size > 1,
                playlistId = PLAYLIST_ID_UNSAVED,
                playlistLabel = PLAYLIST_LABEL_UNSAVED
            )
            return audioItems.size
        }

        val existingPaths = current.playlist.map { it.path }.toHashSet()
        val toAdd = audioItems.filter { it.path !in existingPaths }
        if (toAdd.isEmpty()) return 0

        val updated = current.playlist + toAdd
        val updatedUnsaved = if (current.activePlaylistId == PLAYLIST_ID_UNSAVED) updated else {
            val unsavedPaths = current.unsavedQueue.map { it.path }.toHashSet()
            current.unsavedQueue + audioItems.filter { it.path !in unsavedPaths }
        }
        _state.update {
            it.copy(
                playlist = updated,
                unsavedQueue = updatedUnsaved,
                autoAdvance = true
            )
        }
        preloadPlaylistMetadata(toAdd)
        return toAdd.size
    }

    fun removeFromCurrentPlaylist(context: Context, path: String) {
        val ctx = context.applicationContext
        appContext = ctx
        val current = _state.value
        val updated = current.playlist.filterNot { it.path == path }
        val updatedUnsaved = if (current.activePlaylistId == PLAYLIST_ID_UNSAVED) {
            updated
        } else {
            current.unsavedQueue.filterNot { it.path == path }
        }
        if (current.currentItem?.path == path) {
            if (updated.isEmpty()) {
                _state.update {
                    it.copy(
                        playlist = emptyList(),
                        unsavedQueue = updatedUnsaved
                    )
                }
                stopAndClear(ctx)
            } else {
                val nextIndex = current.currentIndex.coerceIn(0, updated.lastIndex)
                playTrack(
                    context = ctx,
                    item = updated[nextIndex],
                    playlist = updated,
                    forceRestart = true,
                    autoAdvance = current.autoAdvance,
                    playlistId = current.activePlaylistId,
                    playlistLabel = current.activePlaylistLabel
                )
                _state.update { it.copy(unsavedQueue = updatedUnsaved) }
            }
        } else {
            _state.update {
                it.copy(
                    playlist = updated,
                    unsavedQueue = updatedUnsaved
                )
            }
        }
    }

    fun togglePlayPause(context: Context? = null) {
        val ctx = (context ?: appContext)?.applicationContext ?: return
        appContext = ctx
        val current = _state.value
        val item = current.currentItem ?: return
        if (mediaPlayer == null || !current.isPrepared) {
            playTrack(
                context = ctx,
                item = item,
                playlist = current.playlist,
                forceRestart = true,
                autoAdvance = current.autoAdvance,
                playlistId = current.activePlaylistId,
                playlistLabel = current.activePlaylistLabel
            )
            return
        }
        if (current.isPlaying) {
            pauseInternal(notifyService = true)
        } else {
            resumeInternal(notifyService = true)
        }
    }

    fun pause(context: Context? = null) {
        if (context != null) appContext = context.applicationContext
        pauseInternal(notifyService = true)
    }

    fun playNext(context: Context? = null) {
        val ctx = (context ?: appContext)?.applicationContext ?: return
        val current = _state.value
        if (current.playlist.isEmpty()) return
        val nextIndex = AudioPlaybackState.resolveNextIndex(
            currentIndex = current.currentIndex,
            playlistSize = current.playlist.size,
            isShuffle = current.isShuffle,
            repeatMode = current.repeatMode,
            isAutoCompletion = false,
            autoAdvance = true
        ) ?: return
        playTrack(
            context = ctx,
            item = current.playlist[nextIndex],
            playlist = current.playlist,
            forceRestart = true,
            autoAdvance = current.autoAdvance || current.playlist.size > 1,
            playlistId = current.activePlaylistId,
            playlistLabel = current.activePlaylistLabel
        )
    }

    fun playPrevious(context: Context? = null) {
        val ctx = (context ?: appContext)?.applicationContext ?: return
        val current = _state.value
        if (current.playlist.isEmpty()) return
        if (current.positionMs > 3000 && current.isPrepared) {
            seekTo(0)
            return
        }
        val prevIndex = AudioPlaybackState.resolvePreviousIndex(
            currentIndex = current.currentIndex,
            playlistSize = current.playlist.size,
            isShuffle = current.isShuffle,
            isLooping = current.repeatMode != RepeatMode.OFF
        )
        playTrack(
            context = ctx,
            item = current.playlist[prevIndex],
            playlist = current.playlist,
            forceRestart = true,
            autoAdvance = current.autoAdvance || current.playlist.size > 1,
            playlistId = current.activePlaylistId,
            playlistLabel = current.activePlaylistLabel
        )
    }

    fun seekTo(targetMs: Int) {
        val mp = mediaPlayer ?: return
        val clamped = targetMs.coerceIn(0, _state.value.durationMs.coerceAtLeast(0))
        runCatching { mp.seekTo(clamped) }
        _state.update { it.copy(positionMs = clamped) }
    }

    fun setPlaybackMode(mode: PlaybackMode) {
        val (nextShuffle, nextRepeat) = when (mode) {
            PlaybackMode.SHUFFLE -> true to RepeatMode.OFF
            PlaybackMode.LOOP_ALL -> false to RepeatMode.REPEAT_ALL
            PlaybackMode.REPEAT_ONE -> false to RepeatMode.REPEAT_ONE
            PlaybackMode.NO_LOOP -> false to RepeatMode.OFF
        }
        runCatching { mediaPlayer?.isLooping = (nextRepeat == RepeatMode.REPEAT_ONE) }
        _state.update { prev ->
            prev.copy(
                isShuffle = nextShuffle,
                repeatMode = nextRepeat,
                isLooping = nextRepeat == RepeatMode.REPEAT_ONE,
                autoAdvance = if (mode == PlaybackMode.LOOP_ALL || mode == PlaybackMode.SHUFFLE) {
                    true
                } else {
                    prev.autoAdvance
                }
            )
        }
    }

    fun cyclePlaybackMode() {
        setPlaybackMode(_state.value.playbackMode.next())
    }

    fun cycleRepeatMode() {
        val next = _state.value.repeatMode.next()
        runCatching { mediaPlayer?.isLooping = (next == RepeatMode.REPEAT_ONE) }
        _state.update {
            it.copy(
                isShuffle = false,
                repeatMode = next,
                isLooping = next == RepeatMode.REPEAT_ONE
            )
        }
    }

    fun toggleLooping() = cycleRepeatMode()

    fun toggleShuffle() {
        _state.update { it.copy(isShuffle = !it.isShuffle) }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.75f, 1.5f)
        _state.update { it.copy(playbackSpeed = clamped) }
        val mp = mediaPlayer ?: return
        runCatching {
            val wasPlaying = mp.isPlaying
            mp.playbackParams = mp.playbackParams.setSpeed(clamped)
            if (!wasPlaying && mp.isPlaying) mp.pause()
        }
    }

    /**
     * Configures the sleep timer:
     * - `0`: turn off sleep timer
     * - `-1`: pause at end of current track
     * - `> 0`: pause after [minutes] countdown
     */
    fun setSleepTimerMinutes(minutes: Int) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        when {
            minutes == 0 -> {
                _state.update { it.copy(sleepTimerRemainingSec = 0, sleepAfterCurrentTrack = false) }
            }
            minutes < 0 -> {
                _state.update { it.copy(sleepTimerRemainingSec = 0, sleepAfterCurrentTrack = true) }
            }
            else -> {
                val totalSec = minutes * 60
                _state.update { it.copy(sleepTimerRemainingSec = totalSec, sleepAfterCurrentTrack = false) }
                sleepTimerJob = scope.launch {
                    var remaining = totalSec
                    while (isActive && remaining > 0) {
                        delay(1000L)
                        remaining--
                        _state.update { it.copy(sleepTimerRemainingSec = remaining) }
                    }
                    if (isActive && remaining <= 0) {
                        pauseInternal(notifyService = true)
                        _state.update { it.copy(sleepTimerRemainingSec = 0) }
                    }
                }
            }
        }
    }

    fun stopAndClear(context: Context? = null) {
        val ctx = (context ?: appContext)?.applicationContext
        playSessionToken++
        wasPlayingBeforeTransientLoss = false
        metadataJob?.cancel()
        playlistMetaJob?.cancel()
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        stopPositionUpdates()
        releaseMediaPlayer()
        if (ctx != null) {
            abandonAudioFocus(ctx)
            AudioPlaybackService.stopService(ctx)
        }
        _state.value = AudioPlaybackState()
    }

    private fun preloadPlaylistMetadata(items: List<FileItem>) {
        val missing = items.filter { it.path !in _state.value.trackMetadataCache }.take(120)
        if (missing.isEmpty()) return
        playlistMetaJob?.cancel()
        playlistMetaJob = scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                buildMap {
                    for (item in missing) {
                        if (!isActive) break
                        put(item.path, extractLightweightMeta(item))
                    }
                }
            }
            if (loaded.isNotEmpty()) {
                _state.update { it.copy(trackMetadataCache = mergeBoundedMetadata(it.trackMetadataCache, loaded)) }
            }
        }
    }

    private fun mergeBoundedMetadata(
        existing: Map<String, AudioTrackMeta>,
        key: String,
        value: AudioTrackMeta
    ): Map<String, AudioTrackMeta> {
        val next = LinkedHashMap<String, AudioTrackMeta>(existing.size + 1)
        next.putAll(existing)
        next.remove(key)
        next[key] = value
        return trimMetadataMap(next)
    }

    private fun mergeBoundedMetadata(
        existing: Map<String, AudioTrackMeta>,
        updates: Map<String, AudioTrackMeta>
    ): Map<String, AudioTrackMeta> {
        val next = LinkedHashMap<String, AudioTrackMeta>(existing.size + updates.size)
        next.putAll(existing)
        for ((k, v) in updates) {
            next.remove(k)
            next[k] = v
        }
        return trimMetadataMap(next)
    }

    private fun trimMetadataMap(map: LinkedHashMap<String, AudioTrackMeta>): Map<String, AudioTrackMeta> {
        while (map.size > MAX_METADATA_CACHE_ENTRIES) {
            val iterator = map.entries.iterator()
            if (iterator.hasNext()) {
                iterator.next()
                iterator.remove()
            } else {
                break
            }
        }
        return map
    }

    /**
     * Releases cached artwork/metadata when Android reports memory pressure.
     */
    fun trimMemory(aggressive: Boolean) {
        if (aggressive) {
            // Only drop cached reference; do not recycle directly in case Compose still holds a draw reference.
            cachedDefaultNoteArt = null
            _state.update { state ->
                val keepCurrent = state.currentItem?.path?.let { path ->
                    state.trackMetadataCache[path]?.let { mapOf(path to it) }
                }.orEmpty()
                state.copy(trackMetadataCache = keepCurrent)
            }
        } else if (_state.value.trackMetadataCache.size > MAX_METADATA_CACHE_ENTRIES / 2) {
            _state.update { state ->
                val trimmed = LinkedHashMap(state.trackMetadataCache)
                while (trimmed.size > MAX_METADATA_CACHE_ENTRIES / 2) {
                    val it = trimmed.entries.iterator()
                    if (it.hasNext()) {
                        it.next()
                        it.remove()
                    } else break
                }
                state.copy(trackMetadataCache = trimmed)
            }
        }
    }

    private const val MAX_METADATA_CACHE_ENTRIES = 250

    private fun pauseInternal(notifyService: Boolean) {
        val mp = mediaPlayer
        if (mp != null) {
            runCatching {
                if (mp.isPlaying) mp.pause()
            }
        }
        stopPositionUpdates()
        _state.update { it.copy(isPlaying = false) }
        if (notifyService) {
            appContext?.let { AudioPlaybackService.startOrUpdate(it) }
        }
    }

    private fun resumeInternal(notifyService: Boolean) {
        val ctx = appContext ?: return
        val mp = mediaPlayer ?: return
        if (!requestAudioFocus(ctx)) return
        runCatching {
            mp.start()
            _state.update { it.copy(isPlaying = true) }
            startPositionUpdates()
        }
        if (notifyService) {
            AudioPlaybackService.startOrUpdate(ctx)
        }
    }

    private fun startPositionUpdates() {
        positionJob?.cancel()
        positionJob = scope.launch {
            while (isActive) {
                val mp = mediaPlayer
                if (mp != null && _state.value.isPrepared) {
                    runCatching {
                        val pos = mp.currentPosition.coerceAtLeast(0)
                        val dur = mp.duration.coerceAtLeast(0)
                        val playing = mp.isPlaying
                        _state.update {
                            it.copy(
                                positionMs = pos,
                                durationMs = if (dur > 0) dur else it.durationMs,
                                isPlaying = playing
                            )
                        }
                    }
                }
                delay(250L)
            }
        }
    }

    private fun stopPositionUpdates() {
        positionJob?.cancel()
        positionJob = null
    }

    private fun releaseMediaPlayer() {
        stopPositionUpdates()
        val old = mediaPlayer
        mediaPlayer = null
        if (old != null) {
            runCatching {
                if (old.isPlaying) old.stop()
            }
            runCatching { old.release() }
        }
    }

    private fun requestAudioFocus(context: Context): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = audioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setOnAudioFocusChangeListener(focusChangeListener)
                .setAcceptsDelayedFocusGain(false)
                .build()
                .also { audioFocusRequest = it }
            am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(
                focusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    private fun abandonAudioFocus(context: Context) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(focusChangeListener)
        }
    }

    private data class LoadedMeta(
        val title: String,
        val artist: String,
        val durationMs: Int,
        val albumArt: Bitmap?,
        val cdDiscBitmap: Bitmap,
        val lyrics: List<LrcLine>
    )

    private fun extractLightweightMeta(item: FileItem): AudioTrackMeta {
        val fallbackTitle = item.name.substringBeforeLast('.').ifBlank { item.name }
        val defaultArtist = if (item.isVideoPreviewable) "Video chạy nền" else "Nghệ sĩ không rõ"
        val defaultFallbackArtist = if (item.isVideoPreviewable) "Video chạy nền" else "Tệp âm thanh cục bộ"
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(item.path)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() } ?: fallbackTitle
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() } ?: defaultArtist
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toIntOrNull()?.coerceAtLeast(0) ?: 0
            AudioTrackMeta(title = title, artist = artist, durationMs = duration)
        } catch (_: Exception) {
            AudioTrackMeta(title = fallbackTitle, artist = defaultFallbackArtist, durationMs = 0)
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun extractTrackMetadata(item: FileItem): LoadedMeta {
        val fallbackTitle = item.name.substringBeforeLast('.').ifBlank { item.name }
        val defaultArtist = if (item.isVideoPreviewable) "Video chạy nền" else "Nghệ sĩ không rõ"
        val defaultFallbackArtist = if (item.isVideoPreviewable) "Video chạy nền" else "Tệp âm thanh cục bộ"
        val lyrics = if (item.isVideoPreviewable) {
            emptyList()
        } else {
            runCatching { LrcParser.loadMatchingLrc(File(item.path)) }.getOrDefault(emptyList())
        }
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(item.path)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() }
                ?: fallbackTitle
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() }
                ?: defaultArtist
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toIntOrNull()?.coerceAtLeast(0) ?: 0
            val artBytes = retriever.embeddedPicture
            val art = artBytes?.let { decodeSampledBitmap(it, maxDimPx = 1024) }
                ?: if (item.isVideoPreviewable) extractVideoFrameBitmap(retriever, maxDimPx = 512) else null
            val discSource = art ?: appContext?.let { loadDefaultNoteArt(it) }
            val cd = CdArtworkRenderer.createCdBitmap(discSource, sizePx = 192)
            LoadedMeta(title = title, artist = artist, durationMs = duration, albumArt = art, cdDiscBitmap = cd, lyrics = lyrics)
        } catch (_: Exception) {
            val discSource = appContext?.let { loadDefaultNoteArt(it) }
            LoadedMeta(
                title = fallbackTitle,
                artist = defaultFallbackArtist,
                durationMs = 0,
                albumArt = null,
                cdDiscBitmap = CdArtworkRenderer.createCdBitmap(discSource, sizePx = 192),
                lyrics = lyrics
            )
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun extractVideoFrameBitmap(retriever: MediaMetadataRetriever, maxDimPx: Int): Bitmap? {
        return runCatching {
            val raw = retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
                ?: return null
            val maxSide = maxOf(raw.width, raw.height)
            if (maxSide <= maxDimPx || maxSide <= 0) return raw
            val scale = maxDimPx.toFloat() / maxSide.toFloat()
            val targetW = (raw.width * scale).toInt().coerceAtLeast(1)
            val targetH = (raw.height * scale).toInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(raw, targetW, targetH, true)
            if (scaled !== raw) raw.recycle()
            scaled
        }.getOrNull()
    }

    private fun loadDefaultNoteArt(context: Context): Bitmap? {
        cachedDefaultNoteArt?.takeIf { !it.isRecycled }?.let { return it }
        return runCatching {
            val opts = BitmapFactory.Options().apply {
                inSampleSize = 4
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeResource(context.resources, R.drawable.img_music_note_3d, opts)
        }.getOrNull()?.also { cachedDefaultNoteArt = it }
    }

    private fun decodeSampledBitmap(bytes: ByteArray, maxDimPx: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
            while (maxSide / (sample * 2) >= maxDimPx) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        }.getOrNull()
    }
}
