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
import com.example.network.LocalFtpServer
import com.example.network.LocalHttpFileServer
import com.example.network.PcTransferHistoryEntry
import com.example.network.ViewOnPcSettings
import com.example.network.WifiNetworkUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File

data class ViewOnPcRuntimeState(
    val isRunning: Boolean = false,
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

    @Volatile
    private var ftpServer: LocalFtpServer? = null

    @Volatile
    private var httpServer: LocalHttpFileServer? = null

    fun startServer(context: Context, settings: ViewOnPcSettings, fallbackRootDir: File): Result<ViewOnPcRuntimeState> {
        stopServerInternal()
        val net = WifiNetworkUtils.detectNetworkStatus(context)
        val ip = net.ipAddress ?: "127.0.0.1"
        val resolvedRoot = settings.rootPath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() && it.isDirectory }
            ?: fallbackRootDir

        val ftp = LocalFtpServer(
            settings = settings,
            rootDir = resolvedRoot,
            bindIpForPasv = ip,
            onEvent = ::appendHistory
        )
        val ftpPort = ftp.start().getOrElse { err ->
            _state.update { it.copy(isRunning = false, errorMessage = err.message ?: "Không thể bật máy chủ FTP.") }
            return Result.failure(err)
        }
        ftpServer = ftp

        var webUrl: String? = null
        if (settings.enableWebBrowserAccess) {
            val http = LocalHttpFileServer(
                settings = settings,
                rootDir = resolvedRoot,
                onEvent = ::appendHistory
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
            ftpAddress = ftpUrl,
            webAddress = webUrl,
            activePort = ftpPort,
            activeRootPath = resolvedRoot.absolutePath,
            errorMessage = null,
            history = _state.value.history
        )
        _state.value = next
        ViewOnPcServerService.startForeground(context, ftpUrl, webUrl)
        return Result.success(next)
    }

    fun stopServer(context: Context) {
        stopServerInternal()
        ViewOnPcServerService.stopForeground(context)
    }

    fun clearHistory() {
        _state.update { it.copy(history = emptyList()) }
    }

    private fun stopServerInternal() {
        runCatching { ftpServer?.stop() }
        ftpServer = null
        runCatching { httpServer?.stop() }
        httpServer = null
        _state.update {
            it.copy(
                isRunning = false,
                ftpAddress = null,
                webAddress = null,
                errorMessage = null
            )
        }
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
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val ftpUrl = intent.getStringExtra(EXTRA_FTP_URL).orEmpty()
                val webUrl = intent.getStringExtra(EXTRA_WEB_URL)
                ensureChannel()
                val notification = buildNotification(ftpUrl, webUrl)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
            }
        }
        return START_NOT_STICKY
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
