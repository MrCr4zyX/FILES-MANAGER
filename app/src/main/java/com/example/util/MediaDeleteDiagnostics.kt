package com.example.util

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import java.io.File
import java.util.Locale

/**
 * Local, opt-in, bounded diagnostics. Never logs paths, URIs, filenames or
 * exception messages. Call begin/mark only on the existing IO mutation thread.
 * A process restart switches recording OFF; existing logs remain exportable.
 */
internal object MediaDeleteDiagnostics {
    enum class Operation { TRASH, PERMANENT, RESTORE }
    enum class Region { DCIM_CAMERA, DCIM_SCREENSHOTS, DCIM_OTHER, PICTURES, DOWNLOAD, OTHER }
    enum class Stage {
        BEGIN, CAPTURED, RENAME_BEGIN, RENAME_OK, COPY_BEGIN, COPY_VERIFIED,
        RAW_DELETE_BEGIN, RAW_DELETE_OK, RAW_DELETE_FAILED, REPORTED_OK,
        MEDIA_NOTIFY_BEGIN, MEDIA_NOTIFY_RETURNED, MEDIA_NO_ELIGIBLE,
        MEDIA_RECONCILE_COUNTS, SCAN_BEGIN, SCAN_SUBMITTED, SCAN_FAILED,
        FAST_MOVE_DISABLED, FAST_MOVE_INELIGIBLE, FAST_MOVE_NO_VOLUME, FAST_MOVE_BEGIN,
        FAST_MOVE_OK, FAST_MOVE_FALLBACK, COPY_SYNCED, COPY_HASH_VERIFIED,
        RESTORE_LINK_BEGIN, RESTORE_LINK_READY, RESTORE_LINK_FALLBACK, RESTORE_LINK_OK
    }

    internal class Trace internal constructor(
        internal val epoch: Long,
        internal val id: Long,
        internal val started: Long,
        internal val operation: Operation,
        internal val region: Region
    )

    private const val MAX_FILE_BYTES = 128 * 1024L
    private const val CURRENT = "media-delete-current.txt"
    private const val PREVIOUS = "media-delete-previous.txt"
    private val lock = Any()
    @Volatile var enabled = false
        private set
    @Volatile var writeFailed = false
        private set
    private val processStart = System.currentTimeMillis()
    private var epoch = 0L
    private var sequence = 0L

    fun setRecording(value: Boolean) = synchronized(lock) {
        if (enabled != value) {
            epoch++
            enabled = value
        }
        Unit
    }

    // Do not persist the actual path. Match only directory segments; not file names.
    internal fun classify(path: String): Region {
        val dirs = path.substringBeforeLast('/', "").split('/').map { it.lowercase(Locale.ROOT) }
        val dcim = dirs.indexOf("dcim")
        if (dcim >= 0) return when (dirs.getOrNull(dcim + 1)) {
            "camera" -> Region.DCIM_CAMERA
            "screenshots" -> Region.DCIM_SCREENSHOTS
            else -> Region.DCIM_OTHER
        }
        return when {
            "pictures" in dirs -> Region.PICTURES
            "download" in dirs || "downloads" in dirs -> Region.DOWNLOAD
            else -> Region.OTHER
        }
    }

    fun begin(context: Context, path: String, operation: Operation): Trace? {
        if (!enabled) return null
        return synchronized(lock) {
            if (!enabled) return@synchronized null
            try {
                val trace = Trace(epoch, ++sequence, SystemClock.elapsedRealtime(), operation, classify(path))
                val allFiles = if (Build.VERSION.SDK_INT >= 30)
                    runCatching { Environment.isExternalStorageManager().toString() }.getOrDefault("unknown")
                else "not_applicable"
                appendLocked(context, line(trace, Stage.BEGIN, null, null) +
                    " api=${Build.VERSION.SDK_INT} target=${context.applicationInfo.targetSdkVersion} allFiles=$allFiles\n")
                trace
            } catch (_: Exception) {
                writeFailed = true
                null
            }
        }
    }

    fun mark(context: Context, trace: Trace?, stage: Stage, count: Int? = null, secondaryCount: Int? = null) {
        if (trace == null || !enabled) return
        synchronized(lock) {
            if (!enabled || trace.epoch != epoch) return
            try {
                appendLocked(context, line(trace, stage, count, secondaryCount) + "\n")
            } catch (_: Exception) {
                // Logging failure must never change the underlying mutation result.
                writeFailed = true
            }
        }
    }

    private fun line(trace: Trace, stage: Stage, count: Int?, secondaryCount: Int?): String =
        buildString {
            append("utcMs=").append(System.currentTimeMillis())
            append(" session=").append(processStart)
            append(" id=").append(trace.id)
            append(" elapsedMs=").append((SystemClock.elapsedRealtime() - trace.started).coerceAtLeast(0L))
            append(" op=").append(trace.operation.name)
            append(" region=").append(trace.region.name)
            append(" stage=").append(stage.name)
            if (count != null) append(" count=").append(count)
            if (secondaryCount != null) append(" secondaryCount=").append(secondaryCount)
        }

    private fun dir(context: Context) = File(context.filesDir, "diagnostic31")

    private fun appendLocked(context: Context, line: String) {
        val folder = dir(context)
        check(folder.isDirectory || folder.mkdirs())
        val current = File(folder, CURRENT)
        val previous = File(folder, PREVIOUS)
        val bytes = line.toByteArray(Charsets.UTF_8)
        check(bytes.size <= MAX_FILE_BYTES)
        if (current.length() + bytes.size > MAX_FILE_BYTES) {
            check(!previous.exists() || previous.delete())
            check(!current.exists() || current.renameTo(previous))
        }
        current.appendBytes(bytes)
    }

    fun compatibilityResult(context: Context, method: String, result: String) = synchronized(lock) {
        if (enabled) try {
            require(method in setOf("RAW", "MEDIA", "SAF"))
            require(result in setOf("SYSTEM_APPROVED", "CANCELLED", "DELETED", "FAILED", "PROVIDER_REPORTED_DELETED", "PERMISSION_DENIED", "FAILED_OR_UNSUPPORTED"))
            appendLocked(context, "utcMs=${System.currentTimeMillis()} compatibility32 method=$method result=$result\n")
        } catch (_: Exception) { writeFailed = true }
        Unit
    }

    fun sizeBytes(context: Context): Long = synchronized(lock) {
        val folder = dir(context)
        File(folder, CURRENT).length() + File(folder, PREVIOUS).length()
    }

    /** Capture a bounded snapshot under the lock; write to the chosen URI outside the lock. */
    fun export(context: Context, uri: Uri) {
        val snapshot = synchronized(lock) {
            val folder = dir(context)
            listOf(PREVIOUS, CURRENT).map { name ->
                val file = File(folder, name)
                if (!file.isFile) ByteArray(0) else {
                    // Fail closed if an unexpected oversized private file appears.
                    check(file.length() <= MAX_FILE_BYTES)
                    file.readBytes().also { check(it.size <= MAX_FILE_BYTES) }
                }
            }
        }
        val stream = context.contentResolver.openOutputStream(uri, "wt")
            ?: error("Cannot open selected destination")
        stream.use { out ->
            out.write("Pro Files • Media Delete Diagnostic 3.2 • Fast Trash 5.1\nUTC milliseconds; elapsed milliseconds per operation; no paths or photo content.\nMEDIA_RECONCILE_COUNTS: count=eligible, secondaryCount=scan. SCAN_SUBMITTED is not completion.\n\n".toByteArray(Charsets.UTF_8))
            snapshot.forEach { out.write(it) }
            out.write(PerfTrace.report().toByteArray(Charsets.UTF_8))
        }
    }

    fun clear(context: Context) = synchronized(lock) {
        // Invalidate in-flight traces even if recording remains on.
        epoch++
        val folder = dir(context)
        for (name in listOf(PREVIOUS, CURRENT)) {
            val file = File(folder, name)
            check(!file.exists() || file.delete())
        }
        writeFailed = false
        PerfTrace.clear()
        Unit
    }
}
