package com.example.cloud

import android.content.Context
import org.json.JSONObject

/** Small durable private journal. Session URLs are never logged or exposed to UI. */
internal class DriveQueueStore(context: Context) {
    private val prefs = context.getSharedPreferences("drive_queue_v27", Context.MODE_PRIVATE)

    @Synchronized fun put(key: String, value: JSONObject) {
        check(prefs.edit().putString(key, value.toString()).commit()) { "Không thể lưu hàng đợi Drive." }
    }
    @Synchronized fun updateSession(key: String, session: String) {
        val value = prefs.getString(key, null) ?: return
        put(key, JSONObject(value).put("session", session))
    }
    @Synchronized fun remove(key: String) {
        check(prefs.edit().remove(key).commit()) { "Không thể cập nhật hàng đợi Drive." }
    }
    @Synchronized fun records(prefix: String): List<Pair<String, JSONObject>> =
        prefs.all.mapNotNull { (key, value) ->
            if (!key.startsWith(prefix) || value !is String) null
            else runCatching { key to JSONObject(value) }.getOrNull()
        }.sortedBy { it.second.optLong("created") }

    fun saveDownload(account: CloudAccount, item: CloudFileItem): String {
        val key = downloadKey(account.id, item.id)
        if (prefs.contains(key)) return key
        put(key, JSONObject().put("account", account.id).put("id", item.id)
            .put("name", item.name).put("size", item.sizeBytes).put("modified", item.lastModifiedMillis)
            .put("mime", item.mimeType).put("parent", item.parentId)
            .put("shortcutId", item.shortcutTargetId ?: "").put("shortcutMime", item.shortcutTargetMimeType ?: "")
            .put("created", System.currentTimeMillis()))
        return key
    }

    fun checkpoint(accountId: String, itemId: String, destination: java.io.File): DriveDownloadCheckpoint? {
        val key = downloadKey(accountId, itemId)
        if (!prefs.contains(key)) return null
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(key.toByteArray())
            .joinToString("") { "%02x".format(it.toInt() and 255) }
        val partial = java.io.File(destination, ".pro_download_v27_$digest.part")
        return DriveDownloadCheckpoint(partial,
            load = {
                val j = JSONObject(prefs.getString(key, "{}") ?: "{}")
                if (j.optString("partial") == partial.absolutePath)
                    j.optString("validator").takeIf { it.startsWith("\"") && it.endsWith("\"") } to j.optLong("total", -1L).takeIf { it >= 0 }
                else null to null
            },
            save = { validator, total ->
                prefs.getString(key, null)?.let { value ->
                    put(key, JSONObject(value).put("partial", partial.absolutePath)
                        .put("validator", validator ?: "").put("total", total ?: -1L))
                }
            })
    }

    fun discardDownload(key: String) {
        val j = prefs.getString(key, null)?.let(::JSONObject)
        val partial = j?.optString("partial")?.takeIf { it.isNotBlank() }?.let { java.io.File(it) }
        if (partial != null && partial.name.matches(Regex("\\.pro_download_v27_[0-9a-f]{64}\\.part"))) {
            partial.delete()
        }
        remove(key)
    }

    fun downloads(): List<PendingDriveDownload> = records("down_").mapNotNull { (key, j) ->
        runCatching {
            PendingDriveDownload(key, j.getString("account"), CloudFileItem(
                id = j.getString("id"), name = j.getString("name"), isFolder = false,
                sizeBytes = j.getLong("size"), lastModifiedMillis = j.getLong("modified"),
                mimeType = j.getString("mime"), parentId = j.getString("parent"),
                provider = CloudProvider.GOOGLE_DRIVE,
                shortcutTargetId = j.optString("shortcutId").takeIf { it.isNotBlank() },
                shortcutTargetMimeType = j.optString("shortcutMime").takeIf { it.isNotBlank() }
            ))
        }.getOrNull()
    }

    companion object {
        fun downloadKey(account: String, id: String) = "down_${account.length}_${account}_$id"
    }
}

data class PendingDriveDownload(val key: String, val accountId: String, val item: CloudFileItem)

internal class DriveDownloadCheckpoint(
    val partial: java.io.File,
    val load: () -> Pair<String?, Long?>,
    val save: (String?, Long?) -> Unit
)
