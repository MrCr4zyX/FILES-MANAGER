package com.example.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.security.MessageDigest
import java.util.Locale

data class FileChecksumResult(
    val md5: String,
    val sha256: String,
    val fileSizeBytes: Long
)

enum class ChecksumMatchState {
    EMPTY,
    MATCH_MD5,
    MATCH_SHA256,
    MISMATCH
}

/**
 * Single-pass streaming MD5 & SHA-256 calculator and verifier for local files.
 */
object FileChecksumUtils {

    private const val BUFFER_SIZE = 64 * 1024

    suspend fun computeChecksums(
        file: File,
        onProgress: ((Float) -> Unit)? = null
    ): Result<FileChecksumResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(file.exists() && file.isFile) { "Tệp không tồn tại." }
            require(file.canRead()) { "Không có quyền đọc tệp." }

            val md5Digest = MessageDigest.getInstance("MD5")
            val sha256Digest = MessageDigest.getInstance("SHA-256")
            val totalBytes = file.length()
            val buffer = ByteArray(BUFFER_SIZE)
            var processed = 0L
            var lastReportedPercent = -1

            BufferedInputStream(file.inputStream(), BUFFER_SIZE).use { input ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = input.read(buffer)
                    if (read <= 0) break
                    md5Digest.update(buffer, 0, read)
                    sha256Digest.update(buffer, 0, read)
                    processed += read
                    if (onProgress != null && totalBytes > 0L) {
                        val pct = ((processed * 100L) / totalBytes).toInt().coerceIn(0, 100)
                        if (pct != lastReportedPercent) {
                            lastReportedPercent = pct
                            onProgress(pct / 100f)
                        }
                    }
                }
            }
            onProgress?.invoke(1f)

            FileChecksumResult(
                md5 = md5Digest.digest().toHexLower(),
                sha256 = sha256Digest.digest().toHexLower(),
                fileSizeBytes = totalBytes
            )
        }
    }

    fun compareChecksum(expectedInput: String, result: FileChecksumResult): ChecksumMatchState {
        val normalized = expectedInput
            .trim()
            .replace(" ", "")
            .replace("-", "")
            .lowercase(Locale.ROOT)
        if (normalized.isEmpty()) return ChecksumMatchState.EMPTY
        return when (normalized) {
            result.sha256.lowercase(Locale.ROOT) -> ChecksumMatchState.MATCH_SHA256
            result.md5.lowercase(Locale.ROOT) -> ChecksumMatchState.MATCH_MD5
            else -> ChecksumMatchState.MISMATCH
        }
    }

    private fun ByteArray.toHexLower(): String {
        val hexChars = "0123456789abcdef"
        val out = StringBuilder(size * 2)
        for (b in this) {
            val v = b.toInt() and 0xFF
            out.append(hexChars[v ushr 4])
            out.append(hexChars[v and 0x0F])
        }
        return out.toString()
    }
}
