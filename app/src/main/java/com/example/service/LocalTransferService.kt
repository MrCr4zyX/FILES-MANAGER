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
import com.example.data.DirectoryCache
import com.example.data.FileRepository
import com.example.model.FileOperationProgress
import com.example.nextgen.LocalCopyRecovery
import com.example.nextgen.TransferJournal
import com.example.util.MediaMutationSync
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.util.UUID

/** Process-local status only. The on-disk TransferJournal remains the recovery authority. */
object LocalTransferController {
    data class State(val runId: String? = null, val running: Boolean = false,
        val paused: Boolean = false, val stopRequested: Boolean = false,
        val completed: Int = 0, val failed: Int = 0, val progress: FileOperationProgress? = null,
        val message: String? = null)

    internal val mutable = MutableStateFlow(State())
    val state = mutable.asStateFlow()

    @Synchronized fun start(context: Context, ids: List<String>? = null): String? {
        if (mutable.value.running || (ids != null && (ids.isEmpty() || ids.size > 500))) return null
        val runId = UUID.randomUUID().toString()
        mutable.value = State(runId = runId, running = true,
            progress = FileOperationProgress("Đang chuẩn bị hàng đợi", isIndeterminate = true))
        return try {
            val intent = Intent(context, LocalTransferService::class.java).apply {
                putExtra("runId", runId)
                if (ids != null) putStringArrayListExtra("ids", ArrayList(ids))
            }
            ContextCompat.startForegroundService(context, intent)
            runId
        } catch (_: Exception) {
            mutable.value = State(runId = runId, message = "Không thể chạy nền, dùng hàng đợi trong ứng dụng.")
            null
        }
    }
    fun togglePause() { mutable.update { if (it.running) it.copy(paused = !it.paused,
        progress = it.progress?.copy(isPaused = !it.paused)) else it } }
    fun stop() { mutable.update { if (it.running) it.copy(stopRequested = true, paused = false) else it } }
}

class LocalTransferService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var work: Job? = null
    private var runId: String? = null
    private val manager get() = getSystemService(NotificationManager::class.java)
    private val journal by lazy { TransferJournal(File(filesDir, "copy_queue_v21")) }
    private val recovery by lazy { LocalCopyRecovery(journal) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            LocalTransferController.stop()
            if (work?.isActive == true) work?.cancel() else stopSelf(startId)
            return START_NOT_STICKY
        }
        if (work?.isActive == true) return START_NOT_STICKY
        val id = intent?.getStringExtra("runId")
        if (id == null || LocalTransferController.state.value.runId != id) {
            stopSelf(startId); return START_NOT_STICKY
        }
        runId = id
        if (Build.VERSION.SDK_INT >= 26) manager?.createNotificationChannel(
            NotificationChannel(CHANNEL, "Truyền tệp Pro Files", NotificationManager.IMPORTANCE_LOW))
        try {
            val notification = notification("Đang chuẩn bị", 0, true)
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else startForeground(NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            finishState(id, 0, 0, "Không thể chạy nền. Hãy tiếp tục trong ứng dụng.")
            stopSelf(startId)
            return START_NOT_STICKY
        }
        val ids = intent?.getStringArrayListExtra("ids")?.toHashSet()
        work = scope.launch {
            var completed = 0
            var failed = 0
            var message = ""
            try {
                val tasks = withContext(Dispatchers.IO) {
                    journal.list().filter { it.state != "COMPLETED" && (ids == null || it.id in ids) }
                }
                val repo = FileRepository(applicationContext)
                var lastNotification = 0L
                suspend fun checkpoint() {
                    while (LocalTransferController.state.value.paused) {
                        if (LocalTransferController.state.value.stopRequested) throw CancellationException()
                        delay(150)
                    }
                    if (LocalTransferController.state.value.stopRequested) throw CancellationException()
                }
                for ((index, task) in tasks.withIndex()) {
                    checkpoint()
                    fun report(done: Long, total: Long) {
                        val p = FileOperationProgress("Sao chép nền", File(task.source).name,
                            processedItems = index, totalItems = tasks.size, bytesProcessed = done,
                            totalBytes = total, canPause = true)
                        LocalTransferController.mutable.update { state ->
                            if (state.runId == id) state.copy(progress = p.copy(isPaused = state.paused)) else state
                        }
                        val now = android.os.SystemClock.elapsedRealtime()
                        if (now - lastNotification >= 600) {
                            lastNotification = now
                            runCatching { manager?.notify(NOTIFICATION_ID, notification(
                                "Đang sao chép ${index + 1}/${tasks.size}", (p.progressFraction * 100).toInt(), total <= 0)) }
                        }
                    }
                    try {
                        report(task.bytes, task.size)
                        repo.withFileMutationLock {
                            val target = recovery.execute(task.id, checkpoint = { checkpoint() }, progress = ::report)
                            withContext(Dispatchers.IO + NonCancellable) {
                                target.parentFile?.let { folder ->
                                    DirectoryCache.invalidateDirectory(folder.absolutePath)
                                    repo.markIndexIncompleteFor(folder)
                                }
                                repo.fileIndexRepository.upsertFile(target)
                                MediaMutationSync.changed(applicationContext, target)
                                journal.remove(task.id)
                            }
                        }
                        completed++
                    } catch (ce: CancellationException) { throw ce }
                    catch (_: Exception) { failed++ }
                }
                message = "Đã sao chép $completed tệp; $failed tác vụ cần kiểm tra."
            } catch (_: CancellationException) {
                message = "Đã dừng; $completed tệp hoàn tất. Tác vụ còn lại nằm trong hàng đợi."
            } catch (_: Exception) { message = "Hàng đợi bị gián đoạn. Mở Cài đặt để tiếp tục." }
            finally {
                finishState(id, completed, failed, message)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    private fun finishState(id: String, complete: Int, failed: Int, message: String) {
        LocalTransferController.mutable.update {
            if (it.runId == id) it.copy(running = false, paused = false, progress = null,
                completed = complete, failed = failed, message = message) else it
        }
    }

    private fun notification(text: String, percent: Int, indeterminate: Boolean): Notification {
        val open = PendingIntent.getActivity(this, 955, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getService(this, 956, Intent(this, LocalTransferService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("Pro Files – Transfer Queue").setContentText(text)
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
            .setProgress(100, percent.coerceIn(0, 100), indeterminate)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Dừng", stop).build()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        LocalTransferController.stop()
        work?.cancel()
        stopSelf(startId)
    }
    override fun onDestroy() {
        scope.cancel()
        val id = runId
        if (id != null && LocalTransferController.state.value.running && LocalTransferController.state.value.runId == id) {
            finishState(id, 0, 0, "Tác vụ bị hệ thống dừng. Tiếp tục từ hàng đợi.")
        }
        super.onDestroy()
    }
    private companion object {
        const val CHANNEL = "pro_transfer_v25"
        const val NOTIFICATION_ID = 9551
        const val ACTION_STOP = "com.example.profiles.STOP_LOCAL_COPY"
    }
}
