package com.example.installer

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.StatFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/** Stages only an explicitly confirmed plan; Android checks signatures and installs atomically. */
internal object AndroidInstallBridge {
    private val gate = Mutex()

    suspend fun commit(context: Context, plan: AdvancedPackageEngine.Plan) = gate.withLock {
        withContext(Dispatchers.IO) {
            require(Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()) { "Hãy cho phép cài ứng dụng từ nguồn này." }
            require(InstallJournal.read(context)?.active != true) { "Có phiên cài đặt đang chờ. Hoàn tất hoặc hủy trước." }
            require(plan.selected.all { it.file.isFile && it.file.length() > 0L }) { "Bộ APK tạm không còn đầy đủ." }
            require(StatFs(context.cacheDir.path).availableBytes >= plan.totalBytes) { "Thiếu bộ nhớ để Android chuẩn bị cài đặt." }
            val installer = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            params.setAppPackageName(plan.base.info.packageName)
            params.setSize(plan.totalBytes)
            if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
            val id = installer.createSession(params)
            val record = InstallJournal.Record(id, UUID.randomUUID().toString(), plan.base.info.packageName,
                InstallJournal.PREPARING, "Đang chuyển APK cho Android.")
            var committed = false
            var callback: PendingIntent? = null
            try {
                InstallJournal.save(context, record)
                InstallJournal.updates.value = record
                installer.openSession(id).use { session ->
                    val buffer = ByteArray(128 * 1024)
                    for ((index, part) in plan.selected.withIndex()) {
                        currentCoroutineContext().ensureActive()
                        val expected = part.file.length()
                        val name = if (part.info.split.isEmpty()) "base.apk" else "split_$index.apk"
                        session.openWrite(name, 0, expected).use { out ->
                            var written = 0L
                            part.file.inputStream().use { input ->
                                while (true) {
                                    currentCoroutineContext().ensureActive()
                                    val count = input.read(buffer)
                                    if (count < 0) break
                                    written += count
                                    check(written <= expected) { "APK tạm đã thay đổi." }
                                    out.write(buffer, 0, count)
                                }
                            }
                            check(written == expected) { "APK tạm không đầy đủ." }
                            session.fsync(out)
                        }
                    }
                    currentCoroutineContext().ensureActive()
                    val callbackIntent = Intent(context, InstallResultReceiver::class.java)
                        .setAction(InstallJournal.ACTION)
                        .setData(Uri.parse("profiles-install://result/${record.token}"))
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                        (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                    val pi = PendingIntent.getBroadcast(context, id, callbackIntent, flags)
                    callback = pi
                    // Write before commit so an immediate callback cannot be overwritten.
                    val waiting = record.copy(status = InstallJournal.WAITING, message = "Đang chờ phản hồi Android.")
                    InstallJournal.confirmation.value = null
                    InstallJournal.save(context, waiting)
                    InstallJournal.updates.value = waiting
                    session.commit(pi.intentSender)
                    committed = true
                }
            } finally {
                if (!committed) {
                    runCatching { installer.abandonSession(id) }
                    callback?.cancel()
                    if (InstallJournal.read(context)?.id == id) InstallJournal.clear(context)
                }
            }
        }
    }

    suspend fun cancel(context: Context) = gate.withLock {
        withContext(Dispatchers.IO) {
            val record = InstallJournal.read(context) ?: return@withContext
            if (record.active) {
                val installer = context.packageManager.packageInstaller
                // Abandon only the session created by this app. A completed install is never uninstalled.
                val info = installer.getSessionInfo(record.id)
                if (info != null) installer.abandonSession(record.id)
            }
            InstallJournal.clear(context)
        }
    }
}
