package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.audio.AudioPlaybackController
import com.example.audio.AudioPlaybackState
import com.example.audio.CdArtworkRenderer
import com.example.audio.PlaybackMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground service keeping audio playback alive in the background and displaying a custom
 * notification with a spinning CD thumbnail, track title, Prev | Play/Pause | Next, and Close (X).
 */
class AudioPlaybackService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var cdRotationJob: Job? = null
    private var cdAngleDegrees: Float = 0f
    private var mediaSession: MediaSession? = null
    private var isNoisyReceiverRegistered = false
    private var isForegroundStarted = false

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                AudioPlaybackController.pause(this@AudioPlaybackService)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        initMediaSession()
        registerNoisyReceiver()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PREV -> AudioPlaybackController.playPrevious(this)
            ACTION_TOGGLE_PLAY_PAUSE -> AudioPlaybackController.togglePlayPause(this)
            ACTION_NEXT -> AudioPlaybackController.playNext(this)
            ACTION_CYCLE_MODE -> AudioPlaybackController.cyclePlaybackMode()
            ACTION_STOP -> {
                stopCdSpinLoop()
                AudioPlaybackController.stopAndClear(this)
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val state = AudioPlaybackController.state.value
        if (!state.isActive) {
            stopCdSpinLoop()
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        updateMediaSession(state)
        promoteOrNotify(state)
        syncCdSpinLoop(state.isPlaying)
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep playing if actively playing in background; clean up if paused/inactive
        if (!AudioPlaybackController.state.value.isPlaying) {
            AudioPlaybackController.stopAndClear(this)
            stopForegroundCompat()
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        stopCdSpinLoop()
        unregisterNoisyReceiver()
        runCatching {
            mediaSession?.isActive = false
            mediaSession?.release()
        }
        mediaSession = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun initMediaSession() {
        mediaSession = MediaSession(this, "ProFilesAudioSession").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = AudioPlaybackController.togglePlayPause(this@AudioPlaybackService)
                override fun onPause() = AudioPlaybackController.pause(this@AudioPlaybackService)
                override fun onSkipToNext() = AudioPlaybackController.playNext(this@AudioPlaybackService)
                override fun onSkipToPrevious() = AudioPlaybackController.playPrevious(this@AudioPlaybackService)
                override fun onStop() {
                    AudioPlaybackController.stopAndClear(this@AudioPlaybackService)
                    stopForegroundCompat()
                    stopSelf()
                }
            })
            isActive = true
        }
    }

    private fun updateMediaSession(state: AudioPlaybackState) {
        val session = mediaSession ?: return
        val actions = PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_PLAY or
            PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_SKIP_TO_NEXT or
            PlaybackState.ACTION_SKIP_TO_PREVIOUS or
            PlaybackState.ACTION_STOP

        val playbackState = PlaybackState.Builder()
            .setActions(actions)
            .setState(
                if (state.isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                state.positionMs.toLong(),
                if (state.isPlaying) 1f else 0f
            )
            .build()
        session.setPlaybackState(playbackState)

        val metaBuilder = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, state.title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, state.artist)
            .putLong(MediaMetadata.METADATA_KEY_DURATION, state.durationMs.toLong())
        state.albumArt?.let { art ->
            if (!art.isRecycled) {
                metaBuilder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art)
            }
        }
        session.setMetadata(metaBuilder.build())
    }

    private fun syncCdSpinLoop(isPlaying: Boolean) {
        if (!isPlaying) {
            stopCdSpinLoop()
            return
        }
        if (cdRotationJob?.isActive == true) return
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        cdRotationJob = serviceScope.launch {
            while (isActive) {
                delay(CD_FRAME_INTERVAL_MS)
                val state = AudioPlaybackController.state.value
                if (!state.isActive || !state.isPlaying) break
                // Pause binder updates while screen is turned off to save battery
                if (powerManager?.isInteractive == false) continue
                cdAngleDegrees = (cdAngleDegrees + CD_ANGLE_STEP_DEGREES) % 360f
                val rotatedDisc = withContext(Dispatchers.Default) {
                    val baseDisc = state.cdDiscBitmap ?: CdArtworkRenderer.createCdBitmap(state.albumArt, 192)
                    CdArtworkRenderer.rotateBitmap(baseDisc, cdAngleDegrees)
                }
                val notification = buildNotification(state, cdAngleDegrees, preRotatedDisc = rotatedDisc)
                runCatching {
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(NOTIFICATION_ID, notification)
                }
            }
        }
    }

    private fun stopCdSpinLoop() {
        cdRotationJob?.cancel()
        cdRotationJob = null
    }

    private fun promoteOrNotify(state: AudioPlaybackState) {
        val notification = buildNotification(state, cdAngleDegrees)
        if (!isForegroundStarted) {
            val started = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
            }.isSuccess
            if (started) {
                isForegroundStarted = true
            } else {
                // Fallback plain notification if FGS promotion is rejected on restricted OS state
                runCatching {
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(NOTIFICATION_ID, notification)
                }
            }
        } else {
            runCatching {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(NOTIFICATION_ID, notification)
            }
        }
    }

    private fun buildNotification(
        state: AudioPlaybackState,
        rotationDegrees: Float,
        preRotatedDisc: Bitmap? = null
    ): Notification {
        val contentIntent = PendingIntent.getActivity(
            this,
            REQ_OPEN_PLAYER,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_AUDIO_PLAYER, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val rotatedDisc: Bitmap = preRotatedDisc ?: run {
            val baseDisc = state.cdDiscBitmap ?: CdArtworkRenderer.createCdBitmap(state.albumArt, 192)
            if (rotationDegrees != 0f) {
                CdArtworkRenderer.rotateBitmap(baseDisc, rotationDegrees)
            } else {
                baseDisc
            }
        }
        val titleText = state.title.ifBlank { "Đang phát nhạc" }
        val playPauseRes = if (state.isPlaying) R.drawable.ic_notif_pause else R.drawable.ic_notif_play
        val modeRes = when (state.playbackMode) {
            PlaybackMode.SHUFFLE -> R.drawable.ic_notif_shuffle
            PlaybackMode.LOOP_ALL -> R.drawable.ic_notif_repeat
            PlaybackMode.REPEAT_ONE -> R.drawable.ic_notif_repeat_one
            PlaybackMode.NO_LOOP -> R.drawable.ic_notif_no_loop
        }

        val prevIntent = buildActionIntent(ACTION_PREV, REQ_PREV)
        val playPauseIntent = buildActionIntent(ACTION_TOGGLE_PLAY_PAUSE, REQ_PLAY_PAUSE)
        val nextIntent = buildActionIntent(ACTION_NEXT, REQ_NEXT)
        val modeIntent = buildActionIntent(ACTION_CYCLE_MODE, REQ_CYCLE_MODE)
        val closeIntent = buildActionIntent(ACTION_STOP, REQ_STOP)

        // Compact 48dp layout: guarantees full playback bar fits cleanly even when collapsed
        val compactViews = RemoteViews(packageName, R.layout.notification_audio_player_compact).apply {
            setImageViewBitmap(R.id.notif_cd_art, rotatedDisc)
            setTextViewText(R.id.notif_title, titleText)
            setImageViewResource(R.id.notif_btn_play_pause, playPauseRes)
            setOnClickPendingIntent(R.id.notif_btn_prev, prevIntent)
            setOnClickPendingIntent(R.id.notif_btn_play_pause, playPauseIntent)
            setOnClickPendingIntent(R.id.notif_btn_next, nextIntent)
            setOnClickPendingIntent(R.id.notif_btn_close, closeIntent)
        }

        // Expanded full-width 2-row layout: large spinning disc + full-width title & 4-button toolbar
        val expandedViews = RemoteViews(packageName, R.layout.notification_audio_player).apply {
            setImageViewBitmap(R.id.notif_cd_art, rotatedDisc)
            setTextViewText(R.id.notif_title, titleText)
            setImageViewResource(R.id.notif_btn_mode, modeRes)
            setImageViewResource(R.id.notif_btn_play_pause, playPauseRes)
            setOnClickPendingIntent(R.id.notif_btn_mode, modeIntent)
            setOnClickPendingIntent(R.id.notif_btn_prev, prevIntent)
            setOnClickPendingIntent(R.id.notif_btn_play_pause, playPauseIntent)
            setOnClickPendingIntent(R.id.notif_btn_next, nextIntent)
            setOnClickPendingIntent(R.id.notif_btn_close, closeIntent)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_music)
            .setContentTitle(titleText)
            .setContentText(state.artist)
            .setContentIntent(contentIntent)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(compactViews)
            .setCustomBigContentView(expandedViews)
            .setOngoing(state.isPlaying)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .build()
    }

    private fun buildActionIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, AudioPlaybackService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.audio_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.audio_channel_desc)
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun stopForegroundCompat() {
        isForegroundStarted = false
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(NOTIFICATION_ID)
        }
    }

    private fun registerNoisyReceiver() {
        if (isNoisyReceiverRegistered) return
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(becomingNoisyReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(becomingNoisyReceiver, filter)
            }
            isNoisyReceiverRegistered = true
        }
    }

    private fun unregisterNoisyReceiver() {
        if (!isNoisyReceiverRegistered) return
        runCatching { unregisterReceiver(becomingNoisyReceiver) }
        isNoisyReceiverRegistered = false
    }

    companion object {
        const val CHANNEL_ID = "pro_files_audio_playback"
        const val NOTIFICATION_ID = 4102
        const val EXTRA_OPEN_AUDIO_PLAYER = "extra_open_audio_player"

        const val ACTION_START_OR_UPDATE = "com.example.action.AUDIO_START_OR_UPDATE"
        const val ACTION_PREV = "com.example.action.AUDIO_PREV"
        const val ACTION_TOGGLE_PLAY_PAUSE = "com.example.action.AUDIO_TOGGLE_PLAY_PAUSE"
        const val ACTION_NEXT = "com.example.action.AUDIO_NEXT"
        const val ACTION_CYCLE_MODE = "com.example.action.AUDIO_CYCLE_MODE"
        const val ACTION_STOP = "com.example.action.AUDIO_STOP"

        private const val REQ_OPEN_PLAYER = 100
        private const val REQ_PREV = 101
        private const val REQ_PLAY_PAUSE = 102
        private const val REQ_NEXT = 103
        private const val REQ_STOP = 104
        private const val REQ_CYCLE_MODE = 105

        private const val CD_FRAME_INTERVAL_MS = 180L
        private const val CD_ANGLE_STEP_DEGREES = 6f

        fun startOrUpdate(context: Context) {
            val appCtx = context.applicationContext
            if (!AudioPlaybackController.state.value.isActive) return
            val intent = Intent(appCtx, AudioPlaybackService::class.java).apply {
                action = ACTION_START_OR_UPDATE
            }
            runCatching {
                ContextCompat.startForegroundService(appCtx, intent)
            }.onFailure {
                runCatching { appCtx.startService(intent) }
            }
        }

        fun stopService(context: Context) {
            val appCtx = context.applicationContext
            runCatching {
                appCtx.stopService(Intent(appCtx, AudioPlaybackService::class.java))
            }
            runCatching {
                val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.cancel(NOTIFICATION_ID)
            }
        }
    }
}
