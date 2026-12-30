package com.example.nextgen

import java.io.File
import java.io.RandomAccessFile
import java.io.FileOutputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Resumable local copy only; never deletes source or overwrites an existing destination. */
class LocalCopyRecovery(private val journal: TransferJournal) {
    companion object { private val lock = Mutex() }
    fun enqueue(source: File, destination: File): TransferJournal.Task {
        require(source.isFile && !destination.exists() && source.canonicalFile != destination.canonicalFile)
        require(journal.list().none { it.state != "COMPLETED" && it.destination == destination.canonicalPath }) {
            "Đích đã có trong hàng đợi khôi phục."
        }
        return TransferJournal.Task(UUID.randomUUID().toString(), source.canonicalPath,
            destination.canonicalPath, source.length(), source.lastModified(), 0, "QUEUED").also(journal::save)
    }
    private fun partial(task: TransferJournal.Task) = File(File(task.destination).parentFile, ".profiles-${task.id}.part")

    suspend fun discard(id: String) = withContext(Dispatchers.IO) {
        lock.withLock {
            val task = journal.load(id)
            // Final destination (including a possibly interrupted publication) is never removed.
            val temp = partial(task)
            check(!temp.exists() || temp.delete()) { "Không thể xóa tệp tạm." }
            journal.remove(id)
        }
    }

    suspend fun execute(id: String, checkpoint: suspend () -> Unit = {},
                        progress: (Long, Long) -> Unit = { _, _ -> }): File = withContext(Dispatchers.IO) {
        lock.withLock {
            val task = journal.load(id)
            val source = File(task.source); val destination = File(task.destination); val temp = partial(task)
            require(task.state in setOf("QUEUED", "RUNNING", "PAUSED", "INTERRUPTED", "PUBLISHING")) {
                "Tác vụ không còn có thể tiếp tục."
            }
            require(source.isFile && source.length() == task.size && source.lastModified() == task.modified && !destination.exists()) {
                "Nguồn đã thay đổi hoặc đích đã tồn tại. Không ghi đè."
            }
            require(destination.parentFile?.isDirectory == true)
            if (!temp.exists()) {
                check(task.bytes == 0L && temp.createNewFile())
            }
            check(temp.isFile && temp.canonicalFile == temp.absoluteFile && temp.length() >= task.bytes)
            var bytes = task.bytes
            RandomAccessFile(source, "r").use { input ->
                RandomAccessFile(temp, "rw").use { output ->
                    // Check every durable prefix byte before reusing it. No trusting length alone.
                    val buffer = ByteArray(128 * 1024)
                    val previous = ByteArray(buffer.size)
                    var validated = 0L
                    while (validated < bytes) {
                        currentCoroutineContext().ensureActive(); checkpoint()
                        val n = minOf(buffer.size.toLong(), bytes - validated).toInt()
                        input.readFully(buffer, 0, n); output.readFully(previous, 0, n)
                        check((0 until n).all { buffer[it] == previous[it] }) { "Bản sao tạm không khớp nguồn." }
                        validated += n
                    }
                    output.setLength(bytes); output.seek(bytes); input.seek(bytes)
                    journal.save(task.copy(bytes = bytes, state = "RUNNING"))
                    var lastCheckpoint = bytes; var lastReport = 0L
                    while (bytes < task.size) {
                        currentCoroutineContext().ensureActive(); checkpoint()
                        val n = input.read(buffer, 0, minOf(buffer.size.toLong(), task.size - bytes).toInt())
                        check(n > 0); output.write(buffer, 0, n); bytes += n
                        if (bytes - lastCheckpoint >= 8L * 1024 * 1024) {
                            output.fd.sync(); journal.save(task.copy(bytes = bytes, state = "RUNNING")); lastCheckpoint = bytes
                        }
                        val now = android.os.SystemClock.elapsedRealtime()
                        if (now - lastReport >= 100) { progress(bytes, task.size); lastReport = now }
                    }
                    output.fd.sync()
                }
            }
            check(source.length() == task.size && source.lastModified() == task.modified && temp.length() == task.size)
            journal.save(task.copy(bytes = bytes, state = "PUBLISHING"))
            currentCoroutineContext().ensureActive(); checkpoint()
            // A hard link is atomic where supported. FAT/emulated storage may reject it;
            // exclusive creation + streaming is the non-atomic fallback, never overwrite.
            if (runCatching { android.system.Os.link(temp.absolutePath, destination.absolutePath) }.isFailure) {
                check(destination.createNewFile()) { "Đích đã tồn tại; không ghi đè." }
                try {
                    temp.inputStream().use { input ->
                        FileOutputStream(destination).use { output ->
                            val buffer = ByteArray(128 * 1024)
                            while (true) {
                                currentCoroutineContext().ensureActive(); checkpoint()
                                val n = input.read(buffer); if (n < 0) break
                                output.write(buffer, 0, n)
                            }
                            output.fd.sync()
                        }
                    }
                    check(destination.length() == task.size)
                } catch (t: Throwable) {
                    // Leave ambiguous final files untouched if deletion fails; do not retry over them.
                    destination.delete()
                    throw t
                }
            }
            journal.save(task.copy(bytes = bytes, state = "COMPLETED"))
            temp.delete()
            progress(task.size, task.size)
            destination
        }
    }
}
