package com.example.viewmodel

import android.content.Context
import android.os.SystemClock
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.data.ApkBackup
import com.example.data.InstalledAppRecord
import com.example.data.InstalledAppRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** State lives with the workspace tab, not with an offscreen pager composition. */
internal class InstalledAppsTabState(val tabId: String, context: Context, private val scope: CoroutineScope) {
    val repository = InstalledAppRepository(context.applicationContext)
    val listState = LazyListState()
    data class BackupHistoryEntry(val name: String, val location: String, val time: Long)
    private val historyPrefs = context.applicationContext.getSharedPreferences("app_backup_history_v26", Context.MODE_PRIVATE)
    var backupHistory by mutableStateOf<List<BackupHistoryEntry>>(runCatching {
        val entries = JSONArray(historyPrefs.getString("entries", "[]") ?: "[]")
        (0 until entries.length()).mapNotNull { i ->
            entries.optJSONObject(i)?.let { BackupHistoryEntry(it.optString("name"), it.optString("location"), it.optLong("time")) }
        }.take(100)
    }.getOrDefault(emptyList()))
        private set
    private fun recordBackup(backup: ApkBackup) {
        backupHistory = (listOf(BackupHistoryEntry(backup.name, backup.location, System.currentTimeMillis())) + backupHistory).take(100)
        val json = JSONArray()
        backupHistory.forEach { json.put(JSONObject().put("name", it.name).put("location", it.location).put("time", it.time)) }
        historyPrefs.edit().putString("entries", json.toString()).apply()
    }
    var apps by mutableStateOf<List<InstalledAppRecord>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var revision by mutableIntStateOf(0)
        private set
    var query by mutableStateOf("")
    var filter by mutableStateOf("Người dùng")
    var sort by mutableStateOf("Tên")
        private set
    var selected by mutableStateOf<Set<String>>(emptySet())
    var status by mutableStateOf("")
    var busy by mutableStateOf(false)
        private set
    var usage by mutableStateOf<Map<String, Long>>(emptyMap())
        private set
    var usageEnabled by mutableStateOf(false)
        private set
    var pendingShare by mutableStateOf<ApkBackup?>(null)
        private set

    private var lastRefreshAt: Long? = null
    private var loadJob: Job? = null
    private var usageJob: Job? = null
    private var backupJob: Job? = null

    fun refreshIfStale() {
        val last = lastRefreshAt
        if (last == null || SystemClock.elapsedRealtime() - last >= 30_000L) refresh()
    }

    fun refresh() {
        if (loadJob?.isActive == true) return
        loading = true
        loadJob = scope.launch {
            try {
                val list = repository.list()
                apps = list
                selected = selected.intersect(list.mapTo(hashSetOf()) { it.pkg })
                usageEnabled = repository.hasUsageAccess()
                lastRefreshAt = SystemClock.elapsedRealtime()
                revision++
                refreshUsage()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!busy) status = e.message ?: "Không thể tải danh sách."
            } finally {
                loading = false
            }
        }
    }

    fun changeSort(value: String) {
        sort = value
        refreshUsage()
    }

    private fun refreshUsage() {
        usageJob?.cancel()
        if (sort != "Sử dụng gần đây" || !usageEnabled) {
            usage = emptyMap()
            return
        }
        usageJob = scope.launch {
            try {
                usage = repository.usage()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                usage = emptyMap()
            }
        }
    }

    /** Backup can continue when the user switches workspace tabs, without retaining an Activity. */
    fun backup(records: List<InstalledAppRecord>, shareSingle: Boolean = false) {
        if (busy || records.isEmpty()) return
        busy = true
        pendingShare = null
        backupJob = scope.launch {
            var done = 0
            var failed = 0
            var last: ApkBackup? = null
            try {
                for ((index, record) in records.withIndex()) {
                    status = "Đang sao lưu ${index + 1}/${records.size}: ${record.label}"
                    try {
                        val saved = repository.backup(record)
                        last = saved
                        done++
                        runCatching { recordBackup(saved) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        failed++
                    }
                }
                status = "Đã lưu $done ứng dụng; lỗi $failed. ${last?.location.orEmpty()}"
                if (shareSingle && done == 1) pendingShare = last
            } catch (e: CancellationException) {
                status = "Đã dừng; $done bản sao đã hoàn tất."
                throw e
            } finally {
                busy = false
            }
        }
    }

    fun cancelBackup() {
        backupJob?.cancel()
    }

    fun takePendingShare(expected: ApkBackup): Boolean {
        if (pendingShare != expected) return false
        pendingShare = null
        return true
    }

    fun dispose() {
        loadJob?.cancel()
        usageJob?.cancel()
        backupJob?.cancel()
        pendingShare = null
    }
}
