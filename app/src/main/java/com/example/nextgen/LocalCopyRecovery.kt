package com.example.nextgen

import java.io.File
import java.io.RandomAccessFile
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Explicit local-file recovery API. Never deletes source or overwrites a destination. */
class LocalCopyRecovery(private val journal: TransferJournal) {
    fun enqueue(source: File, destination: File): TransferJournal.Task {
        require(source.isFile && !destination.exists() && source.canonicalFile != destination.canonicalFile)
        return TransferJournal.Task(UUID.randomUUID().toString(), source.canonicalPath,
            destination.canonicalPath, source.length(), source.lastModified(), 0, "QUEUED").also(journal::save)
    }
    private fun partial(task: TransferJournal.Task) = File(File(task.destination).parentFile, ".profiles-${task.id}.part")
    suspend fun execute(id: String) = withContext(Dispatchers.IO) {
        val task = journal.load(id)
        val source = File(task.source); val destination = File(task.destination); val temp = partial(task)
        require(task.state in setOf("QUEUED", "RUNNING", "PAUSED", "INTERRUPTED"))
        require(source.isFile && source.length() == task.size && source.lastModified() == task.modified && !destination.exists())
        require(destination.parentFile?.isDirectory == true)
        if (task.state == "QUEUED") check(temp.createNewFile()) else check(temp.isFile && temp.length() >= task.bytes)
        var bytes = task.bytes
        RandomAccessFile(source, "r").use { input ->
            RandomAccessFile(temp, "rw").use { output ->
                output.setLength(bytes); output.seek(bytes); input.seek(bytes)
                journal.save(task.copy(state = "RUNNING"))
                val buffer = ByteArray(128 * 1024)
                var lastCheckpoint = bytes
                while (bytes < task.size) {
                    currentCoroutineContext().ensureActive()
                    val n = input.read(buffer, 0, minOf(buffer.size.toLong(), task.size - bytes).toInt())
                    check(n > 0); output.write(buffer, 0, n); bytes += n
                    if (bytes - lastCheckpoint >= 8L * 1024 * 1024) {
                        output.fd.sync(); journal.save(task.copy(bytes = bytes, state = "RUNNING")); lastCheckpoint = bytes
                    }
                }
                output.fd.sync()
            }
        }
        check(source.length() == task.size && source.lastModified() == task.modified && temp.length() == task.size)
        journal.save(task.copy(bytes = bytes, state = "RUNNING"))
        // Hard link publishes without replacing an existing destination; unsupported filesystems fail safely.
        android.system.Os.link(temp.absolutePath, destination.absolutePath)
        journal.save(task.copy(bytes = bytes, state = "COMPLETED"))
        temp.delete()
        destination
    }
}
