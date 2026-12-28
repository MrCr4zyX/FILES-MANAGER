package com.example.cloud

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

data class GoogleExportSpec(
    val exportMimeType: String,
    val fileExtension: String
)

/**
 * Real Google Drive API v3 REST client built on OkHttp.
 */
class GoogleDriveClient(
    private val httpClient: OkHttpClient = CloudOAuthManager.defaultOkHttpClient()
) {
    suspend fun fetchAccountProfile(accessToken: String): Result<CloudAccount> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://www.googleapis.com/drive/v3/about".toHttpUrl().newBuilder()
                .addQueryParameter("fields", "user(displayName,emailAddress),storageQuota(limit,usage)")
                .build()
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) throwForHttpError(res.code, body, "Google Drive API lỗi")
                parseAboutJson(body)
            }
        }
    }

    suspend fun listFiles(
        accessToken: String,
        folderId: String,
        searchQuery: String = ""
    ): Result<List<CloudFileItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val q = buildDriveQuery(folderId, searchQuery)
            val url = "https://www.googleapis.com/drive/v3/files".toHttpUrl().newBuilder()
                .addQueryParameter("q", q)
                .addQueryParameter("pageSize", "150")
                .addQueryParameter("orderBy", "folder,modifiedTime desc,name")
                .addQueryParameter("supportsAllDrives", "true")
                .addQueryParameter("includeItemsFromAllDrives", "true")
                .addQueryParameter(
                    "fields",
                    "files(id,name,mimeType,size,modifiedTime,parents,webViewLink,thumbnailLink,shortcutDetails(targetId,targetMimeType))"
                )
                .build()
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) throwForHttpError(res.code, body, "Không thể tải danh sách Google Drive")
                parseFilesJson(body, fallbackParentId = folderId)
            }
        }
    }

    suspend fun createFolder(
        accessToken: String,
        parentId: String,
        folderName: String
    ): Result<CloudFileItem> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject()
                .put("name", folderName.trim())
                .put("mimeType", FOLDER_MIME_TYPE)
                .put("parents", org.json.JSONArray().put(parentId))
                .toString()
            val req = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files?fields=id,name,mimeType,modifiedTime,parents")
                .header("Authorization", "Bearer $accessToken")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()
            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) throwForHttpError(res.code, body, "Không thể tạo thư mục trên Google Drive")
                parseSingleFile(JSONObject(body), parentId)
            }
        }
    }

    suspend fun uploadFile(
        accessToken: String,
        parentId: String,
        localFile: File,
        mimeType: String
    ): Result<CloudFileItem> = withContext(Dispatchers.IO) {
        runCatching {
            require(localFile.exists() && localFile.isFile) { "Tệp tải lên không tồn tại." }
            val metadataJson = JSONObject()
                .put("name", localFile.name)
                .put("parents", org.json.JSONArray().put(parentId))
                .toString()

            val multipart = MultipartBody.Builder()
                .setType("multipart/related".toMediaType())
                .addPart(metadataJson.toRequestBody(JSON_MEDIA_TYPE))
                .addPart(localFile.asRequestBody(mimeType.ifBlank { "application/octet-stream" }.toMediaType()))
                .build()

            val req = Request.Builder()
                .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,mimeType,size,modifiedTime,parents")
                .header("Authorization", "Bearer $accessToken")
                .post(multipart)
                .build()

            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) throwForHttpError(res.code, body, "Tải lên Google Drive thất bại")
                parseSingleFile(JSONObject(body), parentId)
            }
        }
    }

    suspend fun downloadFile(
        accessToken: String,
        item: CloudFileItem,
        destinationDir: File,
        onProgress: ((Float) -> Unit)? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(destinationDir.exists() && destinationDir.isDirectory) { "Thư mục lưu không hợp lệ." }
            val effectiveId = item.effectiveId
            val effectiveMime = item.effectiveMimeType
            val exportSpec = resolveExportSpec(effectiveMime)
            val safeBaseName = sanitizeRemoteFileName(item.name)
            val targetName = if (exportSpec != null && !safeBaseName.lowercase(Locale.ROOT).endsWith(exportSpec.fileExtension)) {
                "$safeBaseName${exportSpec.fileExtension}"
            } else {
                safeBaseName
            }
            val targetFile = resolveUniqueLocalFile(destinationDir, targetName)

            val url = if (exportSpec != null) {
                "https://www.googleapis.com/drive/v3/files".toHttpUrl().newBuilder()
                    .addPathSegment(effectiveId)
                    .addPathSegment("export")
                    .addQueryParameter("mimeType", exportSpec.exportMimeType)
                    .build()
            } else {
                "https://www.googleapis.com/drive/v3/files".toHttpUrl().newBuilder()
                    .addPathSegment(effectiveId)
                    .addQueryParameter("alt", "media")
                    .addQueryParameter("supportsAllDrives", "true")
                    .build()
            }

            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) throwForHttpError(res.code, res.body?.string().orEmpty(), "Tải xuống Google Drive thất bại")
                val body = res.body ?: throw IllegalStateException("Không nhận được dữ liệu tệp.")
                val total = body.contentLength().takeIf { it > 0L } ?: item.sizeBytes
                var copied = 0L
                try {
                    body.byteStream().use { input ->
                        BufferedOutputStream(FileOutputStream(targetFile), 64 * 1024).use { out ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buf)
                                if (read <= 0) break
                                out.write(buf, 0, read)
                                copied += read
                                if (total > 0L) {
                                    onProgress?.invoke((copied.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                                }
                            }
                            out.flush()
                        }
                    }
                } catch (e: Throwable) {
                    targetFile.delete()
                    throw e
                }
            }
            onProgress?.invoke(1f)
            targetFile
        }
    }

    suspend fun renameFile(accessToken: String, fileId: String, newName: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = JSONObject().put("name", newName.trim()).toString()
                val url = "https://www.googleapis.com/drive/v3/files".toHttpUrl().newBuilder()
                    .addPathSegment(fileId)
                    .build()
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $accessToken")
                    .patch(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) throwForHttpError(res.code, res.body?.string().orEmpty(), "Đổi tên trên Google Drive thất bại")
                }
            }
        }

    suspend fun deleteFile(accessToken: String, fileId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "https://www.googleapis.com/drive/v3/files".toHttpUrl().newBuilder()
                    .addPathSegment(fileId)
                    .build()
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $accessToken")
                    .delete()
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful && res.code != 204) {
                        throwForHttpError(res.code, res.body?.string().orEmpty(), "Xóa tệp trên Google Drive thất bại")
                    }
                }
            }
        }

    /**
     * Fetches up to [maxBytes] of UTF-8 text for lightweight in-app online preview without saving
     * the file to device storage.
     */
    suspend fun fetchTextPreview(
        accessToken: String,
        item: CloudFileItem,
        maxBytes: Int = 256 * 1024
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val effectiveId = item.effectiveId
            val effectiveMime = item.effectiveMimeType
            val url = if (effectiveMime == "application/vnd.google-apps.document") {
                "https://www.googleapis.com/drive/v3/files".toHttpUrl().newBuilder()
                    .addPathSegment(effectiveId)
                    .addPathSegment("export")
                    .addQueryParameter("mimeType", "text/plain")
                    .build()
            } else {
                "https://www.googleapis.com/drive/v3/files".toHttpUrl().newBuilder()
                    .addPathSegment(effectiveId)
                    .addQueryParameter("alt", "media")
                    .addQueryParameter("supportsAllDrives", "true")
                    .build()
            }
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .header("Range", "bytes=0-${maxBytes - 1}")
                .get()
                .build()
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful && res.code != 206) {
                    throwForHttpError(res.code, res.body?.string().orEmpty(), "Không thể xem trước tệp")
                }
                val stream = res.body?.byteStream() ?: return@use ""
                val buffer = ByteArray(maxBytes)
                var totalRead = 0
                while (totalRead < maxBytes) {
                    val read = stream.read(buffer, totalRead, maxBytes - totalRead)
                    if (read <= 0) break
                    totalRead += read
                }
                val text = String(buffer, 0, totalRead, Charsets.UTF_8)
                if (totalRead == maxBytes) "$text\n\n...(Đã rút gọn bản xem trước trực tuyến)" else text
            }
        }
    }

    companion object {
        private fun throwForHttpError(code: Int, body: String, prefix: String): Nothing {
            val errorObj = runCatching { JSONObject(body).optJSONObject("error") }.getOrNull()
            val message = errorObj?.optString("message").orEmpty()
            val firstReason = errorObj?.optJSONArray("errors")
                ?.optJSONObject(0)?.optString("reason").orEmpty()
            when (code) {
                401 -> throw CloudApiUnauthorizedException(
                    "Phiên Google Drive đã hết hạn hoặc bị thu hồi. Đang thử làm mới..."
                )
                403 -> {
                    val isApiDisabled = firstReason.equals("accessNotConfigured", ignoreCase = true) ||
                        message.contains("has not been used in project", ignoreCase = true) ||
                        message.contains("is disabled", ignoreCase = true)
                    val detail = when {
                        isApiDisabled ->
                            "Google Drive API chưa được bật trong Google Cloud project. Hãy bật Google Drive API rồi thử lại."
                        firstReason.equals("insufficientPermissions", ignoreCase = true) ->
                            "Tài khoản chưa cấp đủ quyền truy cập Google Drive. Vui lòng đăng nhập lại và giữ tích chọn quyền Drive."
                        message.isNotBlank() -> "$prefix: $message"
                        else -> "$prefix (HTTP 403)"
                    }
                    throw CloudApiForbiddenException(detail, isApiDisabled = isApiDisabled)
                }
                else -> throw IllegalStateException("$prefix (HTTP $code)")
            }
        }
        const val FOLDER_MIME_TYPE = "application/vnd.google-apps.folder"
        const val SHORTCUT_MIME_TYPE = "application/vnd.google-apps.shortcut"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun buildMediaUrl(fileId: String): String =
            "https://www.googleapis.com/drive/v3/files/$fileId?alt=media&supportsAllDrives=true"

        fun buildDriveQuery(folderId: String, searchQuery: String): String {
            val escapedParent = folderId.replace("'", "\\'")
            val cleanSearch = searchQuery.trim().replace("\\", "\\\\").replace("'", "\\'")
            return if (cleanSearch.isBlank()) {
                "'$escapedParent' in parents and trashed = false"
            } else {
                "name contains '$cleanSearch' and trashed = false"
            }
        }

        fun resolveExportSpec(mimeType: String): GoogleExportSpec? = when (mimeType) {
            "application/vnd.google-apps.document" -> GoogleExportSpec(
                exportMimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                fileExtension = ".docx"
            )
            "application/vnd.google-apps.spreadsheet" -> GoogleExportSpec(
                exportMimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                fileExtension = ".xlsx"
            )
            "application/vnd.google-apps.presentation" -> GoogleExportSpec(
                exportMimeType = "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                fileExtension = ".pptx"
            )
            "application/vnd.google-apps.drawing" -> GoogleExportSpec(
                exportMimeType = "application/pdf",
                fileExtension = ".pdf"
            )
            else -> null
        }

        fun parseAboutJson(json: String): CloudAccount {
            val root = JSONObject(json)
            val user = root.optJSONObject("user")
            val quota = root.optJSONObject("storageQuota")
            val email = user?.optString("emailAddress").orEmpty()
            val displayName = user?.optString("displayName").orEmpty().ifBlank { email.ifBlank { "Google Drive" } }
            val used = quota?.optString("usage")?.toLongOrNull() ?: quota?.optLong("usage", 0L) ?: 0L
            val total = quota?.optString("limit")?.toLongOrNull() ?: quota?.optLong("limit", 0L) ?: 0L
            return CloudAccount(
                id = "google_${email.lowercase(Locale.ROOT).ifBlank { "account" }}",
                provider = CloudProvider.GOOGLE_DRIVE,
                email = email,
                displayName = displayName,
                usedBytes = used,
                totalBytes = total
            )
        }

        fun parseFilesJson(json: String, fallbackParentId: String): List<CloudFileItem> {
            val root = JSONObject(json)
            val files = root.optJSONArray("files") ?: return emptyList()
            return buildList {
                for (i in 0 until files.length()) {
                    val obj = files.optJSONObject(i) ?: continue
                    add(parseSingleFile(obj, fallbackParentId))
                }
            }
        }

        private fun parseSingleFile(obj: JSONObject, fallbackParentId: String): CloudFileItem {
            val mime = obj.optString("mimeType", "application/octet-stream")
            val isShortcut = mime == SHORTCUT_MIME_TYPE
            val shortcutObj = obj.optJSONObject("shortcutDetails")
            val targetId = shortcutObj?.optString("targetId")?.takeIf { it.isNotBlank() }
            val targetMime = shortcutObj?.optString("targetMimeType")?.takeIf { it.isNotBlank() }
            val effectiveMime = if (isShortcut && !targetMime.isNullOrBlank()) targetMime else mime
            val effectiveIsFolder = effectiveMime == FOLDER_MIME_TYPE
            val effectiveId = if (isShortcut && !targetId.isNullOrBlank()) targetId else obj.optString("id")

            val parents = obj.optJSONArray("parents")
            val parentId = if (parents != null && parents.length() > 0) parents.optString(0) else fallbackParentId
            val rawWebLink = obj.optString("webViewLink").takeIf { it.isNotBlank() }
            val resolvedWebUrl = rawWebLink ?: if (isShortcut && !targetId.isNullOrBlank()) {
                if (effectiveIsFolder) {
                    "https://drive.google.com/drive/folders/$effectiveId"
                } else {
                    "https://drive.google.com/file/d/$effectiveId/view"
                }
            } else null

            return CloudFileItem(
                id = obj.optString("id"),
                name = obj.optString("name", "Không tên"),
                isFolder = effectiveIsFolder,
                sizeBytes = obj.optString("size").toLongOrNull() ?: obj.optLong("size", 0L),
                lastModifiedMillis = parseIso8601Millis(obj.optString("modifiedTime")),
                mimeType = mime,
                parentId = parentId,
                provider = CloudProvider.GOOGLE_DRIVE,
                webUrl = resolvedWebUrl,
                thumbnailUrl = obj.optString("thumbnailLink").takeIf { it.isNotBlank() },
                isShortcut = isShortcut,
                shortcutTargetId = targetId,
                shortcutTargetMimeType = targetMime
            )
        }

        fun parseIso8601Millis(raw: String?): Long {
            if (raw.isNullOrBlank()) return 0L
            val patterns = listOf(
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd'T'HH:mm:ss'Z'"
            )
            for (pattern in patterns) {
                val parsed = runCatching {
                    SimpleDateFormat(pattern, Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                    }.parse(raw)?.time
                }.getOrNull()
                if (parsed != null) return parsed
            }
            return 0L
        }

        fun sanitizeRemoteFileName(rawName: String): String {
            val stripped = File(rawName.replace('\\', '/')).name
                .replace(Regex("[\\\\/:*?\"<>|\\u0000]"), "_")
                .trim()
            return if (stripped.isBlank() || stripped == "." || stripped == "..") "cloud_file" else stripped
        }

        fun resolveUniqueLocalFile(dir: File, desiredName: String): File {
            val base = File(dir, desiredName)
            if (!base.exists()) return base
            val dot = desiredName.lastIndexOf('.')
            val stem = if (dot > 0) desiredName.substring(0, dot) else desiredName
            val ext = if (dot > 0) desiredName.substring(dot) else ""
            var idx = 1
            while (idx < 10_000) {
                val candidate = File(dir, "$stem ($idx)$ext")
                if (!candidate.exists()) return candidate
                idx++
            }
            return File(dir, "${stem}_${System.currentTimeMillis()}$ext")
        }
    }
}
