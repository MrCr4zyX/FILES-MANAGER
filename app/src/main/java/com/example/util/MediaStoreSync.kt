package com.example.util

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.io.FileInputStream
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Helpers to detect real MIME types, sync downloaded Cloud files with Android MediaStore
 * (so Gallery / Messenger pickers see them immediately), resolve MediaStore URIs for sharing,
 * and sanitize filenames for sharing.
 */
object MediaStoreSync {

    const val LOG_TAG = "PROFilesMedia"
    const val DEFAULT_SCAN_TIMEOUT_MS = 3_000L

    private val NON_ASCII_MARKS = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val UNSAFE_FILE_CHARS = Regex("[^A-Za-z0-9_-]+")

    private val KNOWN_IMAGE_EXTENSIONS = setOf(
        "jpg", "jpeg", "jfif", "png", "webp", "gif", "bmp", "heic", "heif", "avif", "tif", "tiff"
    )
    private val KNOWN_VIDEO_EXTENSIONS = setOf(
        "mp4", "m4v", "mkv", "webm", "mov", "avi", "3gp", "3gpp", "flv", "wmv"
    )
    private val KNOWN_AUDIO_EXTENSIONS = setOf(
        "mp3", "wav", "flac", "aac", "m4a", "ogg", "opus", "wma", "amr"
    )

    internal var logSink: (level: String, tag: String, message: String) -> Unit = { level, tag, message ->
        when (level) {
            "W" -> Log.w(tag, message)
            "E" -> Log.e(tag, message)
            else -> Log.d(tag, message)
        }
    }

    internal var mediaStoreQueryOverride: ((Context, File, String) -> Uri?)? = null
    internal var mediaScannerOverride: ((Context, String, String?, Long) -> Uri?)? = null

    internal fun logD(message: String) {
        runCatching { logSink("D", LOG_TAG, message) }
    }

    internal fun logW(message: String) {
        runCatching { logSink("W", LOG_TAG, message) }
    }

    internal fun logE(message: String, error: Throwable? = null) {
        val full = if (error != null) "$message | error=${error::class.java.simpleName}: ${error.message}" else message
        runCatching { logSink("E", LOG_TAG, full) }
    }

    fun resetTestHooks() {
        logSink = { level, tag, message ->
            when (level) {
                "W" -> Log.w(tag, message)
                "E" -> Log.e(tag, message)
                else -> Log.d(tag, message)
            }
        }
        mediaStoreQueryOverride = null
        mediaScannerOverride = null
    }

    fun normalizeMimeType(rawMime: String?): String? {
        val cleaned = rawMime?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
        if (cleaned.isNullOrBlank() || cleaned == "*/*" || cleaned == "application/octet-stream") {
            return null
        }
        return when (cleaned) {
            "image/jpg", "image/pjpeg" -> "image/jpeg"
            "image/x-png" -> "image/png"
            "image/x-ms-bmp" -> "image/bmp"
            "image/x-webp" -> "image/webp"
            "image/heif" -> "image/heic"
            "audio/mp3", "audio/x-mp3", "audio/mpeg3" -> "audio/mpeg"
            "audio/x-wav" -> "audio/wav"
            "audio/x-m4a" -> "audio/mp4"
            "video/x-m4v" -> "video/mp4"
            else -> cleaned
        }
    }

    fun extensionForMimeType(mimeType: String?): String? {
        return when (normalizeMimeType(mimeType)) {
            "image/jpeg" -> ".jpg"
            "image/png" -> ".png"
            "image/webp" -> ".webp"
            "image/gif" -> ".gif"
            "image/bmp" -> ".bmp"
            "image/heic" -> ".heic"
            "image/avif" -> ".avif"
            "video/mp4" -> ".mp4"
            "video/x-matroska" -> ".mkv"
            "video/webm" -> ".webm"
            "video/quicktime" -> ".mov"
            "video/3gpp" -> ".3gp"
            "audio/mpeg" -> ".mp3"
            "audio/wav" -> ".wav"
            "audio/flac" -> ".flac"
            "audio/aac" -> ".aac"
            "audio/mp4" -> ".m4a"
            "audio/ogg" -> ".ogg"
            "application/pdf" -> ".pdf"
            else -> null
        }
    }

    /**
     * Sniffs the actual image MIME type from file header bytes (falling back to BitmapFactory bounds decode).
     * Returns null when the file does not look like a known image format.
     */
    fun detectImageMimeFromFile(file: File): String? {
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null
        val magicMime = runCatching {
            val header = ByteArray(16)
            val read = FileInputStream(file).use { it.read(header) }
            detectImageMimeFromHeader(header, read)
        }.getOrNull()
        if (magicMime != null) return magicMime

        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            normalizeMimeType(opts.outMimeType)?.takeIf { it.startsWith("image/") }
        }.getOrNull()
    }

    internal fun detectImageMimeFromHeader(header: ByteArray, length: Int): String? {
        if (length < 2) return null
        // JPEG: FF D8 FF
        if (length >= 3 &&
            (header[0].toInt() and 0xFF) == 0xFF &&
            (header[1].toInt() and 0xFF) == 0xD8 &&
            (header[2].toInt() and 0xFF) == 0xFF
        ) {
            return "image/jpeg"
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (length >= 8 &&
            (header[0].toInt() and 0xFF) == 0x89 &&
            header[1] == 'P'.code.toByte() &&
            header[2] == 'N'.code.toByte() &&
            header[3] == 'G'.code.toByte() &&
            header[4] == 0x0D.toByte() &&
            header[5] == 0x0A.toByte() &&
            header[6] == 0x1A.toByte() &&
            header[7] == 0x0A.toByte()
        ) {
            return "image/png"
        }
        // GIF: GIF87a / GIF89a
        if (length >= 6 &&
            header[0] == 'G'.code.toByte() &&
            header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() &&
            header[3] == '8'.code.toByte() &&
            (header[4] == '7'.code.toByte() || header[4] == '9'.code.toByte()) &&
            header[5] == 'a'.code.toByte()
        ) {
            return "image/gif"
        }
        // WebP: RIFF....WEBP
        if (length >= 12 &&
            header[0] == 'R'.code.toByte() &&
            header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() &&
            header[3] == 'F'.code.toByte() &&
            header[8] == 'W'.code.toByte() &&
            header[9] == 'E'.code.toByte() &&
            header[10] == 'B'.code.toByte() &&
            header[11] == 'P'.code.toByte()
        ) {
            return "image/webp"
        }
        // BMP: BM
        if (header[0] == 'B'.code.toByte() && header[1] == 'M'.code.toByte()) {
            return "image/bmp"
        }
        // ISO BMFF (HEIC / HEIF / AVIF): ....ftyp<brand>
        if (length >= 12 &&
            header[4] == 'f'.code.toByte() &&
            header[5] == 't'.code.toByte() &&
            header[6] == 'y'.code.toByte() &&
            header[7] == 'p'.code.toByte()
        ) {
            val brand = String(header, 8, 4, Charsets.US_ASCII).lowercase(Locale.ROOT)
            return when (brand) {
                "heic", "heix", "hevc", "hevx", "heim", "heis", "hevm", "hevs", "mif1", "msf1" -> "image/heic"
                "avif", "avis" -> "image/avif"
                else -> null
            }
        }
        return null
    }

    /**
     * Resolves the most accurate normalized MIME type for [file], preferring sniffed image magic bytes
     * so mislabeled or extensionless images are shared and scanned with their real format.
     */
    fun resolveRealMimeType(file: File, hintMimeType: String? = null): String {
        if (file.isDirectory) return "resource/folder"
        val extMime = normalizeMimeType(FileIntents.resolveMimeType(file))
        val hintMime = normalizeMimeType(hintMimeType)
        val shouldSniffImage = extMime == null ||
            extMime.startsWith("image/") ||
            hintMime?.startsWith("image/") == true
        if (shouldSniffImage) {
            val sniffed = detectImageMimeFromFile(file)
            if (sniffed != null) return sniffed
        }
        return extMime ?: hintMime ?: "*/*"
    }

    /**
     * Builds an ASCII-safe filename with a lowercase extension matching [mimeType] so third-party
     * share receivers (e.g., Facebook Messenger) and FileProvider.getType() never trip on uppercase
     * extensions, spaces, diacritics, or special URI characters.
     */
    fun buildCleanShareFileName(file: File, mimeType: String): String {
        val rawBase = file.nameWithoutExtension.ifBlank { "shared_file" }
        val normalized = Normalizer.normalize(rawBase, Normalizer.Form.NFD)
            .replace(NON_ASCII_MARKS, "")
            .replace('đ', 'd')
            .replace('Đ', 'D')
        val asciiBase = normalized
            .replace(UNSAFE_FILE_CHARS, "_")
            .trim('_')
            .take(48)
            .ifBlank { "shared_media" }
        val ext = extensionForMimeType(mimeType)
            ?: file.extension.lowercase(Locale.ROOT)
                .replace(Regex("[^a-z0-9]"), "")
                .takeIf { it.isNotBlank() }
                ?.let { ".$it" }
            ?: ""
        return "$asciiBase$ext"
    }

    fun isCleanAsciiFileName(fileName: String, expectedMimeType: String): Boolean {
        val dotIdx = fileName.lastIndexOf('.')
        if (dotIdx <= 0 || dotIdx == fileName.lastIndex) return false
        val base = fileName.substring(0, dotIdx)
        val ext = fileName.substring(dotIdx).lowercase(Locale.ROOT)
        // Must be strictly lowercase ASCII extension matching expected MIME type
        if (fileName.substring(dotIdx) != ext) return false
        val expectedExt = extensionForMimeType(expectedMimeType)
        if (expectedExt != null && expectedExt != ext) {
            val compatibleJpeg = expectedExt == ".jpg" && ext == ".jpeg"
            if (!compatibleJpeg) return false
        }
        return base.matches(Regex("[A-Za-z0-9._-]+"))
    }

    fun isInAppPrivateStorage(context: Context, file: File): Boolean {
        return runCatching {
            val canonical = file.canonicalPath
            val filesRoot = context.filesDir.canonicalPath
            val cacheRoot = context.cacheDir.canonicalPath
            context.getExternalFilesDirs(null).filterNotNull().any { external ->
                canonical == external.canonicalPath || canonical.startsWith(external.canonicalPath + File.separator)
            } ||
            canonical.startsWith("$filesRoot${File.separator}") ||
                canonical == filesRoot ||
                canonical.startsWith("$cacheRoot${File.separator}") ||
                canonical == cacheRoot
        }.getOrDefault(false)
    }

    /**
     * Checks whether [fileName] already ends with a recognized extension compatible with [mimeType].
     * Correctly returns false for filenames containing dots that are NOT extensions (e.g., `trip.2026`).
     */
    fun hasValidExtensionForMime(fileName: String, mimeType: String?): Boolean {
        val normalizedMime = normalizeMimeType(mimeType) ?: return fileName.lastIndexOf('.') in 1 until fileName.lastIndex
        val expectedExt = extensionForMimeType(normalizedMime)
        val dotIdx = fileName.lastIndexOf('.')
        if (dotIdx <= 0 || dotIdx == fileName.lastIndex) return false
        val currentExt = fileName.substring(dotIdx + 1).lowercase(Locale.ROOT)
        if (currentExt.isBlank()) return false
        return when {
            normalizedMime == "image/jpeg" -> currentExt in setOf("jpg", "jpeg", "jfif")
            normalizedMime == "image/heic" -> currentExt in setOf("heic", "heif")
            normalizedMime == "video/mp4" -> currentExt in setOf("mp4", "m4v")
            normalizedMime == "audio/ogg" -> currentExt in setOf("ogg", "opus")
            expectedExt != null -> ".$currentExt" == expectedExt
            else -> true
        }
    }

    /**
     * Appends the extension inferred from [mimeType] when [rawName] has no extension or its trailing
     * dot-segment is not a valid extension for [mimeType] (e.g. `trip.2026` + `image/jpeg` -> `trip.2026.jpg`).
     */
    fun ensureFileNameHasExtension(rawName: String, mimeType: String?): String {
        val expectedExt = extensionForMimeType(mimeType) ?: return rawName
        return if (hasValidExtensionForMime(rawName, mimeType)) {
            rawName
        } else {
            val ext = rawName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            if (ext in KNOWN_IMAGE_EXTENSIONS || ext in KNOWN_VIDEO_EXTENSIONS || ext in KNOWN_AUDIO_EXTENSIONS) {
                rawName.substringBeforeLast('.') + expectedExt
            } else "$rawName$expectedExt"
        }
    }

    internal fun findNoMediaFile(file: File): File? {
        var dir = file.parentFile
        var depth = 0
        while (dir != null && depth < 4) {
            val noMedia = File(dir, ".nomedia")
            if (noMedia.exists()) return noMedia
            if (dir.name.equals("0", ignoreCase = true) || dir.name.equals("emulated", ignoreCase = true)) break
            dir = dir.parentFile
            depth++
        }
        return null
    }

    private fun resolveUniqueRenamedFile(dir: File, desiredName: String): File {
        val candidate = File(dir, desiredName)
        if (!candidate.exists()) return candidate
        val dot = desiredName.lastIndexOf('.')
        val stem = if (dot > 0) desiredName.substring(0, dot) else desiredName
        val ext = if (dot > 0) desiredName.substring(dot) else ""
        var idx = 1
        while (idx < 10_000) {
            val next = File(dir, "$stem ($idx)$ext")
            if (!next.exists()) return next
            idx++
        }
        return File(dir, "${stem}_${System.currentTimeMillis()}$ext")
    }

    private fun ensureLocalFileHasExtension(file: File, mimeType: String, logPrefix: String): File {
        if (!file.exists() || !file.isFile) return file
        val desiredName = ensureFileNameHasExtension(file.name, mimeType)
        if (desiredName == file.name) return file
        val parent = file.parentFile ?: return file
        val renamedTarget = resolveUniqueRenamedFile(parent, desiredName)
        return if (file.renameTo(renamedTarget)) {
            logD("$logPrefix Appended missing extension: ${file.absolutePath} -> ${renamedTarget.absolutePath} mime=$mimeType")
            renamedTarget
        } else {
            logW("$logPrefix Failed to rename file to append extension: ${file.absolutePath} -> ${renamedTarget.absolutePath} mime=$mimeType")
            file
        }
    }

    /**
     * Looks up an existing Android MediaStore `content://` URI for an image or video file.
     * Checks both `canonicalPath` and `absolutePath` to handle `/sdcard` vs `/storage/emulated/0` symlinks.
     */
    fun findMediaStoreUri(context: Context, file: File, mimeType: String): Uri? {
        val normalizedMime = normalizeMimeType(mimeType) ?: return null
        val isImage = normalizedMime.startsWith("image/")
        val isVideo = normalizedMime.startsWith("video/")
        val isAudio = normalizedMime.startsWith("audio/")
        if (!isImage && !isVideo && !isAudio) return null

        mediaStoreQueryOverride?.let { override ->
            val found = override(context, file, normalizedMime)
            logD("[SHARE] MediaStore lookup (override) path=${file.absolutePath} mime=$normalizedMime uri=${found ?: "null"}")
            return found
        }

        val collection = when {
            isImage -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            isVideo -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            else -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val candidates = listOfNotNull(
            runCatching { file.canonicalPath }.getOrNull(),
            file.absolutePath
        ).distinct()

        val resolver = context.applicationContext.contentResolver
        for (path in candidates) {
            val foundUri = runCatching {
                val projection = arrayOf(MediaStore.MediaColumns._ID)
                val selection = "${MediaStore.MediaColumns.DATA} = ?"
                resolver.query(collection, projection, selection, arrayOf(path), null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val id = cursor.getLong(0)
                        if (id > 0L) ContentUris.withAppendedId(collection, id) else null
                    } else {
                        null
                    }
                }
            }.onFailure { err ->
                logE("[SHARE] MediaStore query failed path=$path mime=$normalizedMime", err)
            }.getOrNull()
            if (foundUri != null) {
                logD("[SHARE] MediaStore lookup HIT path=$path mime=$normalizedMime uri=$foundUri")
                return foundUri
            }
        }
        logD("[SHARE] MediaStore lookup MISS path=${file.absolutePath} mime=$normalizedMime")
        return null
    }

    /**
     * Triggers `MediaScannerConnection.scanFile` and waits up to [timeoutMs] (when off the main thread)
     * for the resulting MediaStore `content://` URI. Always logs path, MIME type, and returned URI (`null` = failed).
     */
    fun scanFileAndAwaitUri(
        context: Context,
        file: File,
        mimeType: String? = null,
        timeoutMs: Long = DEFAULT_SCAN_TIMEOUT_MS,
        logPrefix: String = "[DRIVE_SYNC]"
    ): Uri? {
        if (!file.exists() || !file.isFile) {
            logW("$logPrefix MediaScanner skipped missing file path=${file.absolutePath}")
            return null
        }
        val appContext = context.applicationContext
        val scanPath = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
        val normalizedMime = normalizeMimeType(mimeType)

        mediaScannerOverride?.let { override ->
            val result = override(appContext, scanPath, normalizedMime, timeoutMs)
            if (result == null) {
                val noMedia = findNoMediaFile(file)
                logW("$logPrefix MediaScanner returned null (FAILED) path=$scanPath mime=${normalizedMime ?: "*/*"} noMedia=${noMedia?.absolutePath ?: "none"}")
            } else {
                logD("$logPrefix MediaScanner returned path=$scanPath mime=${normalizedMime ?: "*/*"} uri=$result")
            }
            return result
        }

        val mimeArray = normalizedMime?.let { arrayOf(it) }
        val isMainThread = runCatching { Looper.myLooper() == Looper.getMainLooper() }.getOrDefault(false)
        if (isMainThread) {
            logW("$logPrefix MediaScanner called on main thread; running asynchronously path=$scanPath")
            runCatching {
                MediaScannerConnection.scanFile(appContext, arrayOf(scanPath), mimeArray) { scannedPath, uri ->
                    if (uri == null) {
                        val noMedia = findNoMediaFile(file)
                        logW("$logPrefix MediaScanner returned null (FAILED) path=${scannedPath ?: scanPath} mime=${normalizedMime ?: "*/*"} noMedia=${noMedia?.absolutePath ?: "none"}")
                    } else {
                        logD("$logPrefix MediaScanner returned path=${scannedPath ?: scanPath} mime=${normalizedMime ?: "*/*"} uri=$uri")
                    }
                }
            }.onFailure { err ->
                logE("$logPrefix MediaScanner invocation failed path=$scanPath mime=${normalizedMime ?: "*/*"}", err)
            }
            return null
        }

        val latch = CountDownLatch(1)
        val resultRef = AtomicReference<Uri?>(null)
        val started = runCatching {
            MediaScannerConnection.scanFile(appContext, arrayOf(scanPath), mimeArray) { scannedPath, uri ->
                resultRef.set(uri)
                if (uri == null) {
                    val noMedia = findNoMediaFile(file)
                    logW("$logPrefix MediaScanner returned null (FAILED) path=${scannedPath ?: scanPath} mime=${normalizedMime ?: "*/*"} noMedia=${noMedia?.absolutePath ?: "none"}")
                } else {
                    logD("$logPrefix MediaScanner returned path=${scannedPath ?: scanPath} mime=${normalizedMime ?: "*/*"} uri=$uri")
                }
                latch.countDown()
            }
        }.onFailure { err ->
            logE("$logPrefix MediaScanner invocation failed path=$scanPath mime=${normalizedMime ?: "*/*"}", err)
        }.isSuccess
        if (!started) return null

        val completed = runCatching { latch.await(timeoutMs, TimeUnit.MILLISECONDS) }.getOrDefault(false)
        if (!completed) {
            logW("$logPrefix MediaScanner TIMED_OUT after ${timeoutMs}ms path=$scanPath mime=${normalizedMime ?: "*/*"}")
            return null
        }
        return resultRef.get()
    }

    /**
     * Immediately indexes a downloaded Cloud file into Android MediaStore so Gallery and
     * messaging apps (Facebook Messenger, Zalo, etc.) see it right away.
     *
     * Appends missing extensions from MIME/magic bytes when needed, invokes MediaScannerConnection,
     * and logs the scanned path and returned URI (`null` = failed).
     *
     * Returns the resulting MediaStore [Uri] when available (or `null` if scanning/copying failed).
     */
    fun syncDownloadedFileToMediaStore(
        context: Context,
        file: File,
        hintMimeType: String? = null,
        allowPublicCopyFallback: Boolean = true
    ): Uri? {
        if (!file.exists() || !file.isFile || file.length() <= 0L) {
            logW("[DRIVE_SYNC] Skipped invalid downloaded file path=${file.absolutePath} exists=${file.exists()} size=${file.length()}")
            return null
        }
        val appContext = context.applicationContext
        val mimeType = resolveRealMimeType(file, hintMimeType)
        val isMedia = mimeType.startsWith("image/") ||
            mimeType.startsWith("video/") ||
            mimeType.startsWith("audio/")

        if (isInAppPrivateStorage(appContext, file)) {
            if (allowPublicCopyFallback && isMedia && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val copied = insertMediaStoreCopy(appContext, file, mimeType)
                if (copied == null) {
                    logW("[DRIVE_SYNC] Private storage MediaStore copy FAILED source=${file.absolutePath} mime=$mimeType uri=null")
                } else {
                    logD("[DRIVE_SYNC] Private storage copiedToMediaStore source=${file.absolutePath} mime=$mimeType uri=$copied")
                }
                return copied
            }
            logD("[DRIVE_SYNC] Skipped private storage non-media path=${file.absolutePath} mime=$mimeType")
            return null
        }

        val targetFile = if (isMedia) {
            ensureLocalFileHasExtension(file, mimeType, "[DRIVE_SYNC]")
        } else {
            file
        }
        if (!allowPublicCopyFallback && isMedia) {
            val existing = findMediaStoreUri(appContext, targetFile, mimeType)
            if (existing != null) return existing
        }
        val scannedUri = scanFileAndAwaitUri(
            context = appContext,
            file = targetFile,
            mimeType = mimeType,
            timeoutMs = 5_000L,
            logPrefix = "[DRIVE_SYNC]"
        )
        if (scannedUri != null) return scannedUri

        if (allowPublicCopyFallback && isMedia && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val insertedUri = insertMediaStoreCopy(appContext, targetFile, mimeType)
            if (insertedUri == null) {
                logW("[DRIVE_SYNC] Fallback insertMediaStoreCopy FAILED path=${targetFile.absolutePath} mime=$mimeType uri=null")
            } else {
                logD("[DRIVE_SYNC] Fallback insertMediaStoreCopy success path=${targetFile.absolutePath} mime=$mimeType uri=$insertedUri")
            }
            return insertedUri
        }
        return null
    }

    private fun insertMediaStoreCopy(context: Context, source: File, mimeType: String): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val (collection, relativePath) = when {
                mimeType.startsWith("image/") ->
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                        "${Environment.DIRECTORY_PICTURES}/PRO_Files_Cloud"
                mimeType.startsWith("video/") ->
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                        "${Environment.DIRECTORY_MOVIES}/PRO_Files_Cloud"
                mimeType.startsWith("audio/") ->
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                        "${Environment.DIRECTORY_MUSIC}/PRO_Files_Cloud"
                else -> return null
            }
            val displayName = ensureFileNameHasExtension(source.name, mimeType)
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val inserted = resolver.insert(collection, values) ?: return null
            try {
                resolver.openOutputStream(inserted)?.use { out ->
                    FileInputStream(source).use { input ->
                        input.copyTo(out, 64 * 1024)
                    }
                } ?: throw IllegalStateException("Cannot open MediaStore output stream")
                val finalizeValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                check(resolver.update(inserted, finalizeValues, null, null) > 0) {
                    "Không thể công bố tệp MediaStore"
                }
                inserted
            } catch (t: Throwable) {
                resolver.delete(inserted, null, null)
                throw t
            }
        }.onFailure { err ->
            logE("[DRIVE_SYNC] insertMediaStoreCopy threw exception source=${source.absolutePath} mime=$mimeType", err)
        }.getOrNull()
    }
}
