package com.example.cloud

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.Locale

/**
 * Real Microsoft Graph OneDrive API v1.0 REST client built on OkHttp.
 */
class OneDriveClient(
    private val httpClient: OkHttpClient = CloudOAuthManager.defaultOkHttpClient()
) {
    suspend fun fetchAccountProfile(accessToken: String): Result<CloudAccount> = withContext(Dispatchers.IO) {
        runCatching {
            val meReq = Request.Builder()
                .url("https://graph.microsoft.com/v1.0/me?\$select=displayName,mail,userPrincipalName")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            val meJson = httpClient.newCall(meReq).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) throwForHttpError(res.code, "OneDrive API lỗi")
                body
            }

            val driveReq = Request.Builder()
                .url("https://graph.microsoft.com/v1.0/me/drive?\$select=quota")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            val driveJson = httpClient.newCall(driveReq).execute().use { res ->
                if (res.isSuccessful) res.body?.string().orEmpty() else "{}"
            }

            parseProfileAndQuotaJson(meJson, driveJson)
        }
    }

    suspend fun listFiles(
        accessToken: String,
        folderId: String,
        searchQuery: String = ""
    ): Result<List<CloudFileItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanQuery = searchQuery.trim()
            val url = when {
                cleanQuery.isNotBlank() -> {
                    val encoded = URLEncoder.encode(cleanQuery.replace("'", "''"), "UTF-8").replace("+", "%20")
                    "https://graph.microsoft.com/v1.0/me/drive/root/search(q='$encoded')?\$top=150"
                }
                folderId == "root" -> {
                    "https://graph.microsoft.com/v1.0/me/drive/root/children?\$top=150"
                }
                else -> {
                    val encodedId = encodePathSegment(folderId)
                    "https://graph.microsoft.com/v1.0/me/drive/items/$encodedId/children?\$top=150"
                }
            }
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) throwForHttpError(res.code, "Không thể tải danh sách OneDrive")
                parseItemsJson(body, fallbackParentId = folderId)
            }
        }
    }

    suspend fun createFolder(
        accessToken: String,
        parentId: String,
        folderName: String
    ): Result<CloudFileItem> = withContext(Dispatchers.IO) {
        runCatching {
            val url = if (parentId == "root") {
                "https://graph.microsoft.com/v1.0/me/drive/root/children"
            } else {
                "https://graph.microsoft.com/v1.0/me/drive/items/${encodePathSegment(parentId)}/children"
            }
            val payload = JSONObject()
                .put("name", folderName.trim())
                .put("folder", JSONObject())
                .put("@microsoft.graph.conflictBehavior", "rename")
                .toString()

            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) throwForHttpError(res.code, "Không thể tạo thư mục trên OneDrive")
                parseSingleItem(JSONObject(body), parentId)
            }
        }
    }

    suspend fun uploadFile(
        accessToken: String,
        parentId: String,
        localFile: File
    ): Result<CloudFileItem> = withContext(Dispatchers.IO) {
        runCatching {
            require(localFile.exists() && localFile.isFile) { "Tệp tải lên không tồn tại." }
            val encodedName = URLEncoder.encode(localFile.name, "UTF-8").replace("+", "%20")
            if (localFile.length() <= SIMPLE_UPLOAD_LIMIT_BYTES) {
                val url = if (parentId == "root") {
                    "https://graph.microsoft.com/v1.0/me/drive/root:/$encodedName:/content"
                } else {
                    "https://graph.microsoft.com/v1.0/me/drive/items/${encodePathSegment(parentId)}:/$encodedName:/content"
                }
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $accessToken")
                    .put(localFile.asRequestBody("application/octet-stream".toMediaType()))
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) throwForHttpError(res.code, "Tải lên OneDrive thất bại")
                    parseSingleItem(JSONObject(body), parentId)
                }
            } else {
                uploadLargeFileResumable(accessToken, parentId, encodedName, localFile)
            }
        }
    }

    private suspend fun uploadLargeFileResumable(
        accessToken: String,
        parentId: String,
        encodedName: String,
        localFile: File
    ): CloudFileItem {
        val sessionEndpoint = if (parentId == "root") {
            "https://graph.microsoft.com/v1.0/me/drive/root:/$encodedName:/createUploadSession"
        } else {
            "https://graph.microsoft.com/v1.0/me/drive/items/${encodePathSegment(parentId)}:/$encodedName:/createUploadSession"
        }
        val sessionBody = JSONObject()
            .put("item", JSONObject().put("@microsoft.graph.conflictBehavior", "rename"))
            .toString()

        val createReq = Request.Builder()
            .url(sessionEndpoint)
            .header("Authorization", "Bearer $accessToken")
            .post(sessionBody.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val uploadUrl = httpClient.newCall(createReq).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) throwForHttpError(res.code, "Không thể tạo phiên tải lên OneDrive")
            JSONObject(body).optString("uploadUrl").takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Thiếu uploadUrl từ OneDrive.")
        }

        val totalSize = localFile.length()
        val chunkBuffer = ByteArray(UPLOAD_CHUNK_BYTES)
        var offset = 0L
        var finalItem: CloudFileItem? = null

        BufferedInputStream(localFile.inputStream(), 64 * 1024).use { input ->
            while (offset < totalSize) {
                currentCoroutineContext().ensureActive()
                val toRead = minOf(chunkBuffer.size.toLong(), totalSize - offset).toInt()
                var readTotal = 0
                while (readTotal < toRead) {
                    val r = input.read(chunkBuffer, readTotal, toRead - readTotal)
                    if (r <= 0) break
                    readTotal += r
                }
                if (readTotal <= 0) break

                val endByte = offset + readTotal - 1L
                val chunkReq = Request.Builder()
                    .url(uploadUrl)
                    .header("Content-Range", "bytes $offset-$endByte/$totalSize")
                    .put(chunkBuffer.toRequestBody("application/octet-stream".toMediaType(), 0, readTotal))
                    .build()

                httpClient.newCall(chunkReq).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        throw IllegalStateException("Tải phân đoạn OneDrive thất bại (HTTP ${res.code})")
                    }
                    if (res.code == 200 || res.code == 201) {
                        finalItem = parseSingleItem(JSONObject(body), parentId)
                    }
                }
                offset += readTotal
            }
        }
        return finalItem ?: throw IllegalStateException("Hoàn tất tải lên OneDrive không trả về thông tin tệp.")
    }

    suspend fun downloadFile(
        accessToken: String,
        item: CloudFileItem,
        destinationDir: File,
        onProgress: ((Float) -> Unit)? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(destinationDir.exists() && destinationDir.isDirectory) { "Thư mục lưu không hợp lệ." }
            val safeName = GoogleDriveClient.sanitizeRemoteFileName(item.name)
            val targetFile = GoogleDriveClient.resolveUniqueLocalFile(destinationDir, safeName)

            val req = Request.Builder()
                .url("https://graph.microsoft.com/v1.0/me/drive/items/${encodePathSegment(item.id)}/content")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) throwForHttpError(res.code, "Tải xuống OneDrive thất bại")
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
                val req = Request.Builder()
                    .url("https://graph.microsoft.com/v1.0/me/drive/items/${encodePathSegment(fileId)}")
                    .header("Authorization", "Bearer $accessToken")
                    .patch(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) throwForHttpError(res.code, "Đổi tên trên OneDrive thất bại")
                }
            }
        }

    suspend fun deleteFile(accessToken: String, fileId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("https://graph.microsoft.com/v1.0/me/drive/items/${encodePathSegment(fileId)}")
                    .header("Authorization", "Bearer $accessToken")
                    .delete()
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful && res.code != 204) {
                        throwForHttpError(res.code, "Xóa tệp trên OneDrive thất bại")
                    }
                }
            }
        }

    companion object {
        private fun encodePathSegment(raw: String): String =
            URLEncoder.encode(raw, "UTF-8").replace("+", "%20")

        private fun throwForHttpError(code: Int, prefix: String): Nothing {
            when (code) {
                401 -> throw CloudApiUnauthorizedException(
                    "Phiên OneDrive đã hết hạn hoặc bị thu hồi. Vui lòng đăng nhập lại."
                )
                403 -> throw CloudApiForbiddenException(
                    "Tài khoản chưa đủ quyền truy cập OneDrive ($prefix - HTTP 403)."
                )
                else -> throw IllegalStateException("$prefix (HTTP $code)")
            }
        }

        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val SIMPLE_UPLOAD_LIMIT_BYTES = 4L * 1024L * 1024L
        private const val UPLOAD_CHUNK_BYTES = 3_276_800 // 3.2 MB (multiple of 320 KiB as required by Graph)

        fun parseProfileAndQuotaJson(meJson: String, driveJson: String): CloudAccount {
            val me = JSONObject(meJson)
            val drive = runCatching { JSONObject(driveJson) }.getOrDefault(JSONObject())
            val quota = drive.optJSONObject("quota")
            val email = me.optString("mail").ifBlank { me.optString("userPrincipalName") }
            val displayName = me.optString("displayName").ifBlank { email.ifBlank { "OneDrive" } }
            val used = quota?.optLong("used", 0L) ?: 0L
            val total = quota?.optLong("total", 0L) ?: 0L
            return CloudAccount(
                id = "onedrive_${email.lowercase(Locale.ROOT).ifBlank { "account" }}",
                provider = CloudProvider.ONEDRIVE,
                email = email,
                displayName = displayName,
                usedBytes = used,
                totalBytes = total
            )
        }

        fun parseItemsJson(json: String, fallbackParentId: String): List<CloudFileItem> {
            val root = JSONObject(json)
            val arr = root.optJSONArray("value") ?: return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(parseSingleItem(obj, fallbackParentId))
                }
            }.sortedWith(compareBy<CloudFileItem> { !it.isFolder }.thenBy { it.name.lowercase(Locale.ROOT) })
        }

        private fun parseSingleItem(obj: JSONObject, fallbackParentId: String): CloudFileItem {
            val isFolder = obj.has("folder") && !obj.isNull("folder")
            val fileObj = obj.optJSONObject("file")
            val mimeType = if (isFolder) {
                "inode/directory"
            } else {
                fileObj?.optString("mimeType").orEmpty().ifBlank { "application/octet-stream" }
            }
            val parentRef = obj.optJSONObject("parentReference")
            val parentId = parentRef?.optString("id").orEmpty().ifBlank { fallbackParentId }
            return CloudFileItem(
                id = obj.optString("id"),
                name = obj.optString("name", "Không tên"),
                isFolder = isFolder,
                sizeBytes = obj.optLong("size", 0L),
                lastModifiedMillis = GoogleDriveClient.parseIso8601Millis(obj.optString("lastModifiedDateTime")),
                mimeType = mimeType,
                parentId = parentId,
                provider = CloudProvider.ONEDRIVE,
                webUrl = obj.optString("webUrl").takeIf { it.isNotBlank() }
            )
        }
    }
}
