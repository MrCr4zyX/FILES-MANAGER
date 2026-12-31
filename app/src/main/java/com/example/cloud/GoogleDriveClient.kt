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
import java.io.InputStream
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
    ): Result<List<CloudFileItem>> = listFilesPage(accessToken, folderId, searchQuery, pageToken = null)
        .map { it.items }

    suspend fun listFilesPage(
        accessToken: String,
        folderId: String,
        searchQuery: String = "",
        pageToken: String? = null,
        pageSize: Int = 100
    ): Result<CloudDrivePage> = withContext(Dispatchers.IO) {
        runCatching {
            val q = buildDriveQuery(folderId, searchQuery)
            val urlBuilder = "https://www.googleapis.com/drive/v3/files".toHttpUrl().newBuilder()
                .addQueryParameter("q", q)
                .addQueryParameter("pageSize", pageSize.coerceIn(20, 200).toString())
                .addQueryParameter("orderBy", "folder,modifiedTime desc,name")
                .addQueryParameter("supportsAllDrives", "true")
                .addQueryParameter("includeItemsFromAllDrives", "true")
                .addQueryParameter(
                    "fields",
                    "nextPageToken,files(id,name,mimeType,size,modifiedTime,parents,webViewLink,thumbnailLink,shortcutDetails(targetId,targetMimeType))"
                )
            if (!pageToken.isNullOrBlank()) {
                urlBuilder.addQueryParameter("pageToken", pageToken)
            }
            val req = Request.Builder()
                .url(urlBuilder.build())
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) throwForHttpError(res.code, body, "Không thể tải danh sách Google Drive")
                parseFilesPageJson(body, fallbackParentId = folderId)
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
        mimeType: String,
        onProgress: ((uploadedBytes: Long, totalBytes: Long) -> Unit)? = null
    ): Result<CloudFileItem> = withContext(Dispatchers.IO) {
        runCatching {
            require(localFile.exists() && localFile.isFile) { "Tệp tải lên không tồn tại." }
            localFile.inputStream().use { stream ->
                uploadStreamResumable(
                    accessToken = accessToken,
                    parentId = parentId,
                    fileName = localFile.name,
                    mimeType = mimeType,
                    totalBytes = localFile.length(),
                    inputStream = stream,
                    onProgress = onProgress
                ).getOrThrow()
            }
        }
    }

    /**
     * Uploads a stream directly to Google Drive in aligned 1 MB chunks using the Resumable Upload API.
     * Supports resuming an existing [existingSessionUrl] from its committed byte offset on Drive.
     */
    suspend fun uploadStreamResumable(
        accessToken: String,
        parentId: String,
        fileName: String,
        mimeType: String,
        totalBytes: Long,
        inputStream: InputStream,
        existingSessionUrl: String? = null,
        onSessionCreated: ((String) -> Unit)? = null,
        onProgress: ((uploadedBytes: Long, totalBytes: Long) -> Unit)? = null
    ): Result<CloudFileItem> = withContext(Dispatchers.IO) {
        runCatching {
            val resolvedMime = mimeType.ifBlank { "application/octet-stream" }
            val safeName = sanitizeRemoteFileName(fileName)

            var sessionUrl = existingSessionUrl
            var startOffset = 0L

            if (!sessionUrl.isNullOrBlank()) {
                require(totalBytes >= 0L) { "Không thể tiếp tục nguồn không rõ kích thước. Hãy kiểm tra Drive trước khi tải lại." }
                val queried = queryResumableOffset(sessionUrl, totalBytes)
                when {
                    queried.completedItem != null -> {
                        onProgress?.invoke(totalBytes, totalBytes)
                        return@runCatching queried.completedItem
                    }
                    queried.nextOffset >= 0L -> {
                        startOffset = queried.nextOffset
                    }
                    else -> {
                        // Do not create duplicates after an ambiguous completion or expired session.
                        error("Phiên tải lên đã hết hạn. Kiểm tra Drive rồi bỏ tác vụ và chọn lại tệp nếu cần.")
                    }
                }
            }

            if (sessionUrl.isNullOrBlank()) {
                val metadataJson = JSONObject()
                    .put("name", safeName)
                    .put("parents", org.json.JSONArray().put(parentId))
                    .toString()

                val initReqBuilder = Request.Builder()
                    .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable&supportsAllDrives=true&fields=id,name,mimeType,size,modifiedTime,parents,webViewLink,thumbnailLink")
                    .header("Authorization", "Bearer $accessToken")
                    .header("X-Upload-Content-Type", resolvedMime)
                    .post(metadataJson.toRequestBody(JSON_MEDIA_TYPE))
                if (totalBytes >= 0L) {
                    initReqBuilder.header("X-Upload-Content-Length", totalBytes.toString())
                }

                sessionUrl = httpClient.newCall(initReqBuilder.build()).execute().use { initRes ->
                    val initBody = initRes.body?.string().orEmpty()
                    if (!initRes.isSuccessful) {
                        throwForHttpError(initRes.code, initBody, "Không thể khởi tạo phiên tải lên Google Drive")
                    }
                    initRes.header("Location")
                        ?: throw IllegalStateException("Google Drive không trả về URL phiên tải lên.")
                }
                startOffset = 0L
            }
            require(checkNotNull(sessionUrl).toHttpUrl().let { it.isHttps && it.host in setOf("www.googleapis.com", "upload.googleapis.com") }) {
                "URL phiên tải lên không hợp lệ."
            }
            onSessionCreated?.invoke(sessionUrl)

            // Empty 0-byte file fast path
            if (totalBytes == 0L) {
                val emptyReq = Request.Builder()
                    .url(sessionUrl)
                    .header("Content-Range", "bytes */0")
                    .put(ByteArray(0).toRequestBody(resolvedMime.toMediaType()))
                    .build()
                return@runCatching httpClient.newCall(emptyReq).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) throwForHttpError(res.code, body, "Tải lên Google Drive thất bại")
                    onProgress?.invoke(0L, 0L)
                    parseSingleFile(JSONObject(body), parentId)
                }
            }

            // Skip already-uploaded bytes when resuming a paused session
            if (startOffset > 0L) {
                skipFully(inputStream, startOffset)
                onProgress?.invoke(startOffset, totalBytes.coerceAtLeast(startOffset))
            }

            // Chunk size must be a multiple of 256 KiB per Google Drive Resumable Upload spec
            val chunkSize = 1024 * 1024 // 1 MiB
            val buffer = ByteArray(chunkSize)
            var offset = startOffset
            val knownTotal = totalBytes.takeIf { it > 0L } ?: -1L

            while (true) {
                currentCoroutineContext().ensureActive()
                var bytesInChunk = 0
                while (bytesInChunk < chunkSize) {
                    val read = inputStream.read(buffer, bytesInChunk, chunkSize - bytesInChunk)
                    if (read <= 0) break
                    bytesInChunk += read
                }

                if (bytesInChunk == 0) {
                    check(knownTotal < 0 || offset == knownTotal) { "Tệp nguồn bị cắt ngắn." }
                    val finalTotal = knownTotal.takeIf { it >= 0L } ?: offset
                    val finalizeReq = Request.Builder()
                        .url(sessionUrl)
                        .header("Content-Range", "bytes */$finalTotal")
                        .put(ByteArray(0).toRequestBody(resolvedMime.toMediaType()))
                        .build()
                    return@runCatching httpClient.newCall(finalizeReq).execute().use { finalRes ->
                        val finalBody = finalRes.body?.string().orEmpty()
                        if (!finalRes.isSuccessful) {
                            throwForHttpError(finalRes.code, finalBody, "Hoàn tất tải lên Google Drive thất bại")
                        }
                        onProgress?.invoke(offset, finalTotal)
                        parseSingleFile(JSONObject(finalBody), parentId)
                    }
                }

                val isStreamEof = bytesInChunk < chunkSize ||
                    (knownTotal > 0L && (offset + bytesInChunk) >= knownTotal)
                require(knownTotal < 0 || offset + bytesInChunk <= knownTotal) { "Kích thước tệp nguồn đã thay đổi." }
                val endByte = offset + bytesInChunk - 1L
                val totalMarker = if (knownTotal > 0L) {
                    knownTotal.toString()
                } else if (isStreamEof) {
                    (offset + bytesInChunk).toString()
                } else {
                    "*"
                }
                val contentRange = "bytes $offset-$endByte/$totalMarker"

                val chunkReq = Request.Builder()
                    .url(sessionUrl)
                    .header("Content-Range", contentRange)
                    .put(buffer.toRequestBody(resolvedMime.toMediaType(), 0, bytesInChunk))
                    .build()

                val uploadedItem: CloudFileItem? = httpClient.newCall(chunkReq).execute().use { chunkRes ->
                    val code = chunkRes.code
                    val respBody = chunkRes.body?.string().orEmpty()
                    when {
                        code == 308 -> {
                            val ack = chunkRes.header("Range")
                            require(ack == "bytes=0-$endByte") { "Máy chủ chưa xác nhận đủ dữ liệu. Hãy tiếp tục lại phiên." }
                            null
                        }
                        chunkRes.isSuccessful -> parseSingleFile(JSONObject(respBody), parentId)
                        else -> throwForHttpError(code, respBody, "Tải lên Google Drive thất bại")
                    }
                }

                offset += bytesInChunk
                onProgress?.invoke(offset, knownTotal.coerceAtLeast(offset))
                if (uploadedItem != null) {
                    return@runCatching uploadedItem
                }
            }
            throw IllegalStateException("Phiên tải lên kết thúc không hợp lệ.")
        }
    }

    private data class ResumableOffsetQuery(
        val nextOffset: Long,
        val completedItem: CloudFileItem? = null
    )

    private fun queryResumableOffset(sessionUrl: String, totalBytes: Long): ResumableOffsetQuery {
        require(sessionUrl.toHttpUrl().let { it.isHttps && it.host in setOf("www.googleapis.com", "upload.googleapis.com") })
        val probeReq = Request.Builder()
            .url(sessionUrl)
            .header("Content-Range", "bytes */$totalBytes")
            .put(ByteArray(0).toRequestBody(null, 0, 0))
            .build()
        return httpClient.newCall(probeReq).execute().use { res ->
                val body = res.body?.string().orEmpty()
                when {
                    res.isSuccessful -> ResumableOffsetQuery(
                        nextOffset = totalBytes,
                        completedItem = parseSingleFile(JSONObject(body), "root")
                    )
                    res.code == 308 -> {
                        val range = res.header("Range").orEmpty()
                        val lastByte = range.substringAfter("-", "").toLongOrNull()
                        val next = if (range.isBlank()) 0L else {
                            require(range.startsWith("bytes=0-") && lastByte != null && lastByte >= 0 && lastByte < totalBytes)
                            lastByte + 1L
                        }
                        ResumableOffsetQuery(nextOffset = next)
                    }
                    res.code == 404 || res.code == 410 -> ResumableOffsetQuery(nextOffset = -1L)
                    else -> throwForHttpError(res.code, body, "Không thể kiểm tra phiên tải lên")
                }
        }
    }

    private fun skipFully(input: InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        val discard = ByteArray(16 * 1024)
        while (remaining > 0L) {
            val skipped = input.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val read = input.read(discard, 0, minOf(discard.size.toLong(), remaining).toInt())
                if (read <= 0) break
                remaining -= read
            }
        }
        check(remaining == 0L) { "Tệp nguồn đã thay đổi hoặc không đầy đủ." }
    }

    suspend fun downloadFile(accessToken: String, item: CloudFileItem, destinationDir: File,
                             onProgress: ((Float) -> Unit)? = null): Result<File> =
        downloadFile(accessToken, item, destinationDir, onProgress, null)

    private suspend fun digestFile(file: File): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val bytes = ByteArray(128 * 1024)
            while (true) {
                currentCoroutineContext().ensureActive()
                val n = input.read(bytes)
                if (n < 0) break
                digest.update(bytes, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
    }

    internal suspend fun downloadFile(
        accessToken: String,
        item: CloudFileItem,
        destinationDir: File,
        onProgress: ((Float) -> Unit)?,
        checkpoint: DriveDownloadCheckpoint?
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(destinationDir.exists() && destinationDir.isDirectory) { "Thư mục lưu không hợp lệ." }
            val effectiveId = item.effectiveId
            val effectiveMime = item.effectiveMimeType
            val exportSpec = resolveExportSpec(effectiveMime)
            val safeBaseName = sanitizeRemoteFileName(item.name)
            val targetName = when {
                exportSpec != null && !safeBaseName.lowercase(Locale.ROOT).endsWith(exportSpec.fileExtension) ->
                    "$safeBaseName${exportSpec.fileExtension}"
                exportSpec == null ->
                    com.example.util.MediaStoreSync.ensureFileNameHasExtension(safeBaseName, effectiveMime)
                else -> safeBaseName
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

            val partialFile = checkpoint?.partial ?: File(destinationDir, ".pro_download_${java.util.UUID.randomUUID()}.part")
            var responseMime: String? = null
            check(partialFile.canonicalFile == File(destinationDir.canonicalFile, partialFile.name)) { "Đường dẫn tệp tạm không an toàn." }
            // A completed publication is journaled BEFORE rename. On restart, prove the
            // existing file (or complete stage) matches; never allocate a duplicate name.
            checkpoint?.loadPublication?.invoke()?.let { saved ->
                check(saved.file.parentFile?.canonicalFile == destinationDir.canonicalFile &&
                    saved.file.canonicalFile == File(destinationDir.canonicalFile, saved.file.name)) {
                    "Đích tải cũ không còn khả dụng. Hãy kiểm tra hàng đợi."
                }
                val candidate = if (saved.file.exists()) saved.file else partialFile
                check(candidate.isFile && candidate.length() == saved.size && digestFile(candidate) == saved.sha256) {
                    "Không thể xác minh bản tải trước. Hãy kiểm tra tệp, rồi bỏ hàng đợi nếu muốn tải lại."
                }
                if (candidate == partialFile) {
                    check(!saved.file.exists() && partialFile.renameTo(saved.file)) { "Không thể hoàn tất bản tải trước." }
                }
                onProgress?.invoke(1f)
                return@runCatching saved.file
            }
            val retained = checkpoint?.load?.invoke()
            var validator: String? = retained?.first
            var expectedTotal: Long? = retained?.second
            if (exportSpec != null || validator == null || (expectedTotal != null && partialFile.length() >= checkNotNull(expectedTotal))) {
                partialFile.delete()
                validator = null
                expectedTotal = null
            }
            var published = false
            var preparedPublication = false
            var finalFile = targetFile
            try {
                var attempt = 0
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val offset = if (exportSpec == null && validator != null) partialFile.length() else 0L
                    val request = Request.Builder().url(url)
                        .header("Authorization", "Bearer $accessToken")
                        .header("Accept-Encoding", "identity")
                        .apply {
                            if (offset > 0) {
                                header("Range", "bytes=$offset-")
                                header("If-Range", checkNotNull(validator))
                            }
                        }.get().build()
                    try {
                        httpClient.newCall(request).execute().use { res ->
                            if (res.code == 416 && offset > 0L) {
                                validator = null; expectedTotal = null; partialFile.delete()
                                throw java.net.ProtocolException("Range không còn hợp lệ.")
                            }
                            if (!res.isSuccessful) throwForHttpError(res.code, res.body?.string().orEmpty(), "Tải xuống Google Drive thất bại")
                            val responseTag = res.header("ETag")?.takeIf { it.startsWith("\"") && it.endsWith("\"") }
                            val body = res.body ?: error("Không nhận được dữ liệu tệp.")
                            val append = offset > 0 && res.code == 206
                            val encoding = res.header("Content-Encoding")
                            if (encoding != null && !encoding.equals("identity", true)) {
                                validator = null
                                expectedTotal = null
                                partialFile.delete()
                                throw java.net.ProtocolException("Máy chủ gửi dữ liệu nén không tương thích.")
                            }
                            if (append) {
                                val range = DownloadRangePolicy.parse(res.header("Content-Range"))
                                if (range == null || range.start != offset || range.end != range.total - 1 ||
                                    responseTag != validator || (expectedTotal != null && range.total != expectedTotal) ||
                                    (body.contentLength() >= 0 && body.contentLength() != range.end - range.start + 1)) {
                                    validator = null
                                    expectedTotal = null
                                    partialFile.delete()
                                    throw java.net.ProtocolException("Phản hồi Range không khớp; tải lại từ đầu.")
                                }
                                expectedTotal = range.total
                            } else {
                                check(res.code == 200) { "Phản hồi tải tệp không hợp lệ." }
                                // Old bytes must be gone before persisting a new validator.
                                if (partialFile.exists()) check(partialFile.delete()) { "Không thể làm mới tệp tạm." }
                                validator = if (exportSpec == null) responseTag else null
                                expectedTotal = body.contentLength().takeIf { it >= 0L }
                            }
                            checkpoint?.save?.invoke(validator, expectedTotal)
                            responseMime = com.example.util.MediaStoreSync.normalizeMimeType(res.header("Content-Type"))
                            if (effectiveMime.startsWith("image/") || effectiveMime.startsWith("video/") || effectiveMime.startsWith("audio/")) {
                                check(responseMime != "text/html" && responseMime != "application/json") { "Google Drive trả về dữ liệu không phải media." }
                            }
                            val total = expectedTotal ?: item.sizeBytes
                            var copied = if (append) offset else 0L
                            var lastProgress = 0L
                            body.byteStream().use { input ->
                                val fileOut = FileOutputStream(partialFile, append)
                                BufferedOutputStream(fileOut, 64 * 1024).use { out ->
                                    val buf = ByteArray(64 * 1024)
                                    while (true) {
                                        currentCoroutineContext().ensureActive()
                                        val read = input.read(buf)
                                        if (read <= 0) break
                                        copied += read
                                        if (expectedTotal != null && copied > checkNotNull(expectedTotal))
                                            throw java.net.ProtocolException("Dữ liệu tải xuống vượt kích thước dự kiến.")
                                        out.write(buf, 0, read)
                                        if (total > 0L && System.nanoTime() - lastProgress >= 150_000_000L) {
                                            lastProgress = System.nanoTime()
                                            onProgress?.invoke((copied.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                                        }
                                    }
                                    out.flush()
                                    fileOut.fd.sync()
                                }
                            }
                            if (expectedTotal != null && copied != expectedTotal)
                                throw java.io.EOFException("Dữ liệu tải xuống chưa hoàn chỉnh.")
                        }
                        break
                    } catch (e: java.io.IOException) {
                        currentCoroutineContext().ensureActive()
                        if (e !is java.net.SocketTimeoutException && e !is java.net.SocketException &&
                            e !is java.io.EOFException && e !is java.net.ProtocolException) throw e
                        if (++attempt > 2) throw e
                        if (validator == null || (expectedTotal != null && partialFile.length() >= checkNotNull(expectedTotal))) {
                            partialFile.delete()
                            validator = null
                            expectedTotal = null
                            onProgress?.invoke(0f)
                        }
                        kotlinx.coroutines.delay(750L * attempt)
                    }
                }
                currentCoroutineContext().ensureActive()
                if (exportSpec == null) {
                    val realMime = com.example.util.MediaStoreSync.resolveRealMimeType(
                        partialFile, hintMimeType = responseMime ?: effectiveMime)
                    val finalName = com.example.util.MediaStoreSync.ensureFileNameHasExtension(targetFile.name, realMime)
                    if (finalName != targetFile.name) finalFile = resolveUniqueLocalFile(destinationDir, finalName)
                }
                checkpoint?.let {
                    it.savePublication(DrivePublication(finalFile, partialFile.length(), digestFile(partialFile)))
                    preparedPublication = true
                }
                check(!finalFile.exists() && partialFile.renameTo(finalFile)) { "Không thể hoàn tất tệp tải xuống." }
                published = true
            } finally {
                if (published || (!preparedPublication && (checkpoint == null || validator == null || !partialFile.isFile))) {
                    partialFile.delete()
                    checkpoint?.save?.invoke(null, null)
                }
            }
            onProgress?.invoke(1f)
            finalFile
        }
    }

    /** Public media is written directly to MediaStore, without an intermediate download file. */
    internal suspend fun downloadPublicMedia(
        context: android.content.Context,
        accessToken: String,
        item: CloudFileItem,
        onProgress: ((Float) -> Unit)? = null,
        checkpoint: DriveMediaCheckpoint? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(android.os.Build.VERSION.SDK_INT >= 29)
            val hint = com.example.util.MediaStoreSync.normalizeMimeType(item.effectiveMimeType)
                ?: error("Không xác định được định dạng media.")
            val url = "https://www.googleapis.com/drive/v3/files".toHttpUrl().newBuilder()
                .addPathSegment(item.effectiveId)
                .addQueryParameter("alt", "media")
                .addQueryParameter("supportsAllDrives", "true").build()
            val request = Request.Builder().url(url)
                .header("Authorization", "Bearer $accessToken").get().build()
            val resolver = context.contentResolver
            @Suppress("DEPRECATION")
            fun mediaPath(uri: android.net.Uri): File? =
                resolver.query(uri, arrayOf(android.provider.MediaStore.MediaColumns.DATA), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getString(0)?.let(::File) else null }
            checkpoint?.load?.invoke()?.let { previous ->
                val pending = resolver.query(previous.uri, arrayOf(android.provider.MediaStore.MediaColumns.IS_PENDING),
                    null, null, null)?.use { if (it.moveToFirst()) it.getInt(0) else null }
                if (previous.size >= 0L) {
                    // A ready/published MediaStore row is already the download.
                    check(pending != null) { "Không tìm thấy media đã tải trước; kiểm tra hàng đợi." }
                    if (pending == 1) {
                        val candidate = checkNotNull(mediaPath(previous.uri))
                        check(candidate.isFile && candidate.length() == previous.size) { "Media tạm chưa hoàn chỉnh." }
                        check(resolver.update(previous.uri, android.content.ContentValues().apply {
                            put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
                        }, null, null) > 0)
                    }
                    val existing = checkNotNull(mediaPath(previous.uri))
                    check(existing.isFile && existing.length() == previous.size) { "Media đã tải không còn khớp." }
                    onProgress?.invoke(1f)
                    return@runCatching existing
                }
                // A known incomplete, still-pending row can be restarted; never delete a published row.
                check(pending == null || pending == 1) { "Media đã xuất bản nhưng chưa xác minh; kiểm tra thủ công." }
                if (pending == 1) check(resolver.delete(previous.uri, null, null) > 0)
                checkpoint?.save?.invoke(null)
            }
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throwForHttpError(response.code, response.body?.string().orEmpty(), "Tải media thất bại")
                val body = response.body ?: error("Không nhận được dữ liệu.")
                val responseMime = com.example.util.MediaStoreSync.normalizeMimeType(response.header("Content-Type"))
                require(responseMime == null || responseMime.substringBefore('/') == hint.substringBefore('/')) {
                    "Dữ liệu trả về không khớp định dạng media."
                }
                body.byteStream().buffered(128 * 1024).use { input ->
                    input.mark(32)
                    val head = ByteArray(16)
                    var len = 0
                    while (len < head.size) {
                        val read = input.read(head, len, head.size - len)
                        if (read < 0) break
                        len += read
                    }
                    input.reset()
                    require(len > 0) { "Tệp media trống." }
                    val mime = com.example.util.MediaStoreSync.detectImageMimeFromHeader(head, len)
                        ?: responseMime ?: hint
                    val (collection, folder) = when {
                        mime.startsWith("image/") -> android.provider.MediaStore.Images.Media.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY) to "Pictures"
                        mime.startsWith("video/") -> android.provider.MediaStore.Video.Media.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY) to "Movies"
                        mime.startsWith("audio/") -> android.provider.MediaStore.Audio.Media.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY) to "Music"
                        else -> error("Không hỗ trợ định dạng media này.")
                    }
                    val name = com.example.util.MediaStoreSync.ensureFileNameHasExtension(sanitizeRemoteFileName(item.name), mime)
                    val values = android.content.ContentValues().apply {
                        put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name)
                        put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime)
                        put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "$folder/PRO_Files_Cloud/")
                        put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                    val uri = resolver.insert(collection, values) ?: error("Không tạo được mục MediaStore.")
                    var ready = false
                    var published = false
                    try {
                        checkpoint?.save?.invoke(DriveMediaPublication(uri, -1L))
                        val size = body.contentLength()
                        val buffer = ByteArray(128 * 1024)
                        var copied = 0L
                        resolver.openOutputStream(uri)?.buffered(buffer.size)?.use { out ->
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val n = input.read(buffer)
                                if (n < 0) break
                                out.write(buffer, 0, n)
                                copied += n
                                if (size > 0) onProgress?.invoke((copied.toDouble() / size).toFloat().coerceIn(0f, 0.99f))
                            }
                        } ?: error("Không mở được luồng ghi MediaStore.")
                        check(copied > 0 && (size < 0 || copied == size)) { "Dữ liệu tải không đầy đủ." }
                        currentCoroutineContext().ensureActive()
                        checkpoint?.save?.invoke(DriveMediaPublication(uri, copied))
                        ready = checkpoint != null
                        check(resolver.update(uri, android.content.ContentValues().apply {
                            put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
                        }, null, null) > 0) { "Không thể hoàn tất MediaStore." }
                        published = true
                        // The existing file manager uses paths; obtain the real path instead of
                        // guessing the name, since MediaStore may suffix duplicates.
                        @Suppress("DEPRECATION")
                        val path = resolver.query(uri, arrayOf(android.provider.MediaStore.MediaColumns.DATA), null, null, null)
                            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                            ?: error("Không xác định được đường dẫn media.")
                        val result = File(path)
                        check(result.isFile && result.length() == copied) { "Không xác minh được tệp đã lưu." }
                        onProgress?.invoke(1f)
                        result
                    } catch (t: Throwable) {
                        if (!ready && !published) {
                            val removed = runCatching { resolver.delete(uri, null, null) > 0 }.getOrDefault(false)
                            if (removed) runCatching { checkpoint?.save?.invoke(null) }
                        }
                        throw t
                    }
                }
            }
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

        fun parseFilesJson(json: String, fallbackParentId: String): List<CloudFileItem> =
            parseFilesPageJson(json, fallbackParentId).items

        fun parseFilesPageJson(json: String, fallbackParentId: String): CloudDrivePage {
            val root = JSONObject(json)
            val nextToken = root.optString("nextPageToken").takeIf { it.isNotBlank() }
            val files = root.optJSONArray("files") ?: return CloudDrivePage(emptyList(), nextToken)
            val list = buildList {
                for (i in 0 until files.length()) {
                    val obj = files.optJSONObject(i) ?: continue
                    add(parseSingleFile(obj, fallbackParentId))
                }
            }
            return CloudDrivePage(items = list, nextPageToken = nextToken)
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
