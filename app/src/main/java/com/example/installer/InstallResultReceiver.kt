package com.example.installer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow

/** Explicit, non-exported callback. Never starts an activity from the background. */
class InstallResultReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != InstallJournal.ACTION) return
        val previous = InstallJournal.read(context) ?: return
        if (intent.data?.lastPathSegment != previous.token ||
            intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1) != previous.id) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val confirmation = if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            else intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        } else null
        val next = previous.copy(status = status, message = when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> "Android yêu cầu xác nhận cài đặt."
            PackageInstaller.STATUS_SUCCESS -> "Android báo cài đặt thành công."
            else -> "Android từ chối hoặc đã hủy: " + intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty().take(300)
        })
        runCatching { InstallJournal.save(context, next) }
        InstallJournal.confirmation.value = confirmation
        InstallJournal.updates.value = next
    }
}

internal object InstallJournal {
    const val ACTION = "com.example.profiles.ADVANCED_INSTALL_RESULT"
    const val PREPARING = -100
    const val WAITING = -101
    data class Record(val id: Int, val token: String, val packageName: String, val status: Int, val message: String) {
        val active get() = status == PREPARING || status == WAITING || status == PackageInstaller.STATUS_PENDING_USER_ACTION
    }
    val confirmation = MutableStateFlow<Intent?>(null)
    val updates = MutableStateFlow<Record?>(null)
    private fun prefs(context: Context) = context.getSharedPreferences("advanced_install_v28", Context.MODE_PRIVATE)
    fun read(context: Context): Record? {
        val p = prefs(context)
        val id = p.getInt("id", -1)
        if (id < 0) return null
        return Record(id, p.getString("token", "").orEmpty(), p.getString("package", "").orEmpty(),
            p.getInt("status", WAITING), p.getString("message", "").orEmpty())
    }
    fun save(context: Context, record: Record) {
        check(prefs(context).edit().putInt("id", record.id).putString("token", record.token)
            .putString("package", record.packageName).putInt("status", record.status)
            .putString("message", record.message).commit()) { "Không thể ghi trạng thái phiên cài đặt." }
    }
    fun clear(context: Context) {
        prefs(context).edit().clear().commit()
        confirmation.value = null
        updates.value = null
    }
}
