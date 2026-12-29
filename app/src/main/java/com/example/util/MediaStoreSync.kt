package com.example.util

import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileInputStream
import java.text.Normalizer
import java.util.Locale

/**
 * Helpers to detect real MIME types, sync downloaded Cloud files with Android MediaStore
 * (so Gallery / Messenger pickers see them immediately), and sanitize filenames for sharing.
 */
object MediaStoreSync {

    private val NON_ASCII_MARKS = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val UNSAFE_FILE_CHARS = Regex("[^A-Za-z0-9_-]+")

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
            canonical.startsWith("$filesRoot${File.separator}") ||
                canonical == filesRoot ||
                canonical.startsWith("$cacheRoot${File.separator}") ||
                canonical == cacheRoot
        }.getOrDefault(false)
    }

    /**
     * Immediately indexes a downloaded Cloud file into Android MediaStore so Gallery and
     * messaging apps (Facebook Messenger, Zalo, etc.) see it right away.
     *
     * When the file fell back to app-private storage on Android 10+ (so MediaScanner cannot index it),
     * copies media files into the corresponding public MediaStore collection.
     */
    fun syncDownloadedFileToMediaStore(
        context: Context,
        file: File,
        hintMimeType: String? = null
    ) {
        if (!file.exists() || !file.isFile || file.length() <= 0L) return
        val appContext = context.applicationContext
        val mimeType = resolveRealMimeType(file, hintMimeType)
        val isMedia = mimeType.startsWith("image/") ||
            mimeType.startsWith("video/") ||
            mimeType.startsWith("audio/")

        if (isInAppPrivateStorage(appContext, file)) {
            if (isMedia && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                insertMediaStoreCopy(appContext, file, mimeType)
            }
            return
        }

        val scanPath = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
        val mimeArray = if (mimeType != "*/*") arrayOf(mimeType) else null
        runCatching {
            MediaScannerConnection.scanFile(appContext, arrayOf(scanPath), mimeArray) { _, uri ->
                if (uri == null && isMedia && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    insertMediaStoreCopy(appContext, file, mimeType)
                }
            }
        }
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
            val displayName = source.name.let { raw ->
                val expectedExt = extensionForMimeType(mimeType)
                if (expectedExt != null && !raw.contains('.')) "$raw$expectedExt" else raw
            }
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
                resolver.update(inserted, finalizeValues, null, null)
                inserted
            } catch (t: Throwable) {
                resolver.delete(inserted, null, null)
                throw t
            }
        }.getOrNull()
    }
}
