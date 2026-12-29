package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.DirectoryCache
import com.example.data.index.FileIndexRepository
import com.example.network.LocalFtpServer
import com.example.network.LocalHttpFileServer
import com.example.network.PcTransferHistoryEntry
import com.example.network.ViewOnPcSettings
import com.example.network.WifiNetworkUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

data class ViewOnPcRuntimeState(
    val isRunning: Boolean = false,
    val isTransitioning: Boolean = false,
    val ftpAddress: String? = null,
    val webAddress: String? = null,
    val activePort: Int = 8304,
    val activeRootPath: String = "",
    val errorMessage: String? = null,
    val history: List<PcTransferHistoryEntry> = emptyList()
)

object ViewOnPcServerController {
    private val _state = MutableStateFlow(ViewOnPcRuntimeState())
    val state: StateFlow<ViewOnPcRuntimeState> = _state.asStateFlow()
    private val lifecycleMutex = Mutex()
    private val indexInvalidationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var ftpServer: LocalFtpServer? = null

    @Volatile
    private var httpServer: LocalHttpFileServer? = null

    suspend fun startServer(
        context: Context,
        settings: ViewOnPcSettings,
        fallbackRootDir: File
    ): Result<ViewOnPcRuntimeState> = lifecycleMutex.withLock {
        val appContext = context.applicationContext
        _state.update { it.copy(isTransitioning = true, errorMessage = null) }
        try {
            val result = withContext(Dispatchers.IO) {
                stopSocketsOnly()
                val net = WifiNetworkUtils.detectNetworkStatus(appContext)
                val ip = net.ipAddress ?: "127.0.0.1"
                val resolvedRoot = settings.rootPath.takeIf { it.isNotBlank() }
                    ?.let(::File)
                    ?.takeIf { it.exists() && it.isDirectory }
                    ?: fallbackRootDir

                val fileIndexRepository = FileIndexRepository(appContext)
                val notifyFsChanged: (File) -> Unit = { changedDir ->
                    DirectoryCache.invalidateSubtree(changedDir.absolutePath)
                    indexInvalidationScope.launch {
                        fileIndexRepository.markCoveringRootsIncomplete(changedDir)
                    }
                }
                val ftp = LocalFtpServer(
                    settings = settings,
                    rootDir = resolvedRoot,
                    bindIpForPasv = ip,
                    onEvent = ::appendHistory,
                    onFilesystemChanged = notifyFsChanged
                )
                val ftpPort = ftp.start().getOrElse { err ->
                    val message = when (err) {
                        is java.net.BindException ->
                            "Cổng ${settings.sanitizedPort} đang bận. Vui lòng thử lại sau vài giây hoặc đổi cổng khác."
                        else -> err.message ?: "Không thể bật máy chủ FTP."
                    }
                    return@withContext Result.failure<ViewOnPcRuntimeState>(IllegalStateException(message, err))
                }
                ftpServer = ftp

                var webUrl: String? = null
                if (settings.enableWebBrowserAccess) {
                    val http = LocalHttpFileServer(
                        settings = settings,
                        rootDir = resolvedRoot,
                        onEvent = ::appendHistory,
                        onFilesystemChanged = notifyFsChanged
                    )
                    val webPort = http.start().getOrNull()
                    if (webPort != null) {
                        httpServer = http
                        webUrl = "http://$ip:$webPort/"
                    }
                }

                val ftpUrl = "ftp://$ip:$ftpPort/"
                val next = ViewOnPcRuntimeState(
                    isRunning = true,
                    isTransitioning = false,
                    ftpAddress = ftpUrl,
                    webAddress = webUrl,
                    activePort = ftpPort,
                    activeRootPath = resolvedRoot.absolutePath,
                    errorMessage = null,
                    history = _state.value.history
                )
                Result.success(next)
            }

            result.fold(
                onSuccess = { next ->
                    _state.value = next
                    ViewOnPcServerService.startForeground(appContext, next.ftpAddress.orEmpty(), next.webAddress)
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            isRunning = false,
                            isTransitioning = false,
                            ftpAddress = null,
                            webAddress = null,
                            errorMessage = err.message ?: "Không thể bật máy chủ FTP."
                        )
                    }
                }
            )
            result
        } catch (t: Throwable) {
            stopSocketsOnly()
            _state.update {
                it.copy(
                    isRunning = false,
                    isTransitioning = false,
                    ftpAddress = null,
                    webAddress = null,
                    errorMessage = t.message ?: "Không thể khởi chạy máy chủ Wi-Fi."
                )
            }
            Result.failure(t)
        }
    }

    suspend fun stopServerAsync(context: Context) = lifecycleMutex.withLock {
        val appContext = context.applicationContext
        _state.update { it.copy(isTransitioning = true) }
        withContext(Dispatchers.IO) {
            stopSocketsOnly()
        }
        _state.update {
            it.copy(
                isRunning = false,
                isTransitioning = false,
                ftpAddress = null,
                webAddress = null,
                errorMessage = null
            )
        }
        ViewOnPcServerService.stopForeground(appContext)
    }

    /**
     * Non-blocking stop for Activity.onDestroy() / Service ACTION_STOP.
     */
    fun stopServer(context: Context) {
        val appContext = context.applicationContext
        val oldFtp = ftpServer
        val oldHttp = httpServer
        ftpServer = null
        httpServer = null
        _state.update {
            it.copy(
                isRunning = false,
                isTransitioning = false,
                ftpAddress = null,
                webAddress = null,
                errorMessage = null
            )
        }
        if (oldFtp != null || oldHttp != null) {
            Thread {
                runCatching { oldFtp?.stop() }
                runCatching { oldHttp?.stop() }
            }.apply {
                name = "pro_files_pc_server_stop"
                isDaemon = true
                start()
            }
        }
        ViewOnPcServerService.stopForeground(appContext)
    }

    fun clearHistory() {
        _state.update { it.copy(history = emptyList()) }
    }

    private fun stopSocketsOnly() {
        val oldFtp = ftpServer
        val oldHttp = httpServer
        ftpServer = null
        httpServer = null
        runCatching { oldFtp?.stop() }
        runCatching { oldHttp?.stop() }
    }

    private fun appendHistory(entry: PcTransferHistoryEntry) {
        _state.update { current ->
            current.copy(history = (listOf(entry) + current.history).take(60))
        }
    }
}

class ViewOnPcServerService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                ViewOnPcServerController.stopServer(applicationContext)
                stopSelfResult(startId)
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val ftpUrl = intent.getStringExtra(EXTRA_FTP_URL).orEmpty()
                val webUrl = intent.getStringExtra(EXTRA_WEB_URL)
                ensureChannel()
                val notification = buildNotification(ftpUrl, webUrl)
                val started = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(
                            NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                }.isSuccess
                if (!started) {
                    // Android 12+ may throw ForegroundServiceStartNotAllowedException / SecurityException
                    // when restarting rapidly; keep sockets running cleanly without crashing the process.
                    stopSelfResult(startId)
                }
            }
            else -> {
                stopSelfResult(startId)
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.pc_server_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.pc_server_channel_desc)
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(ftpUrl: String, webUrl: String?): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_VIEW_ON_PC, true)
        }
        val openPending = PendingIntent.getActivity(
            this,
            101,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, ViewOnPcServerService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            102,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = if (!webUrl.isNullOrBlank()) {
            "$ftpUrl • Web: $webUrl"
        } else {
            ftpUrl.ifBlank { "Đang chờ kết nối từ PC..." }
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Xem trên PC đang bật")
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.pc_server_stop),
                stopPending
            )
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "pro_files_view_on_pc_channel"
        private const val NOTIFICATION_ID = 4202
        const val ACTION_START = "com.example.service.VIEW_ON_PC_START"
        const val ACTION_STOP = "com.example.service.VIEW_ON_PC_STOP"
        const val EXTRA_FTP_URL = "extra_ftp_url"
        const val EXTRA_WEB_URL = "extra_web_url"
        const val EXTRA_OPEN_VIEW_ON_PC = "extra_open_view_on_pc"

        fun startForeground(context: Context, ftpUrl: String, webUrl: String?) {
            val intent = Intent(context, ViewOnPcServerService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_FTP_URL, ftpUrl)
                putExtra(EXTRA_WEB_URL, webUrl)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stopForeground(context: Context) {
            runCatching {
                context.stopService(Intent(context, ViewOnPcServerService::class.java))
            }
        }
    }
}
