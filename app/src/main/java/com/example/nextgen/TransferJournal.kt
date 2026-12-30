package com.example.nextgen

import java.io.File
import java.util.Properties
import java.util.UUID
import android.util.AtomicFile

/** Durable local-copy checkpoints used by eligible local paste operations. */
class TransferJournal(private val directory: File) {
    data class Task(val id: String, val source: String, val destination: String,
                    val size: Long, val modified: Long, val bytes: Long, val state: String,
                    val createdAtMs: Long = System.currentTimeMillis())

    private fun file(id: String): AtomicFile {
        require(UUID.fromString(id).toString() == id)
        check(directory.isDirectory || directory.mkdirs())
        return AtomicFile(File(directory, "$id.properties"))
    }

    @Synchronized fun save(task: Task) {
        require(task.bytes in 0..task.size)
        val target = file(task.id)
        val props = Properties().apply {
            setProperty("source", task.source); setProperty("destination", task.destination)
            setProperty("size", task.size.toString()); setProperty("modified", task.modified.toString())
            setProperty("bytes", task.bytes.toString()); setProperty("state", task.state)
            setProperty("createdAtMs", task.createdAtMs.toString())
        }
        val stream = target.startWrite()
        try { props.store(stream, null); target.finishWrite(stream) }
        catch (e: Exception) { target.failWrite(stream); throw e }
    }

    @Synchronized fun load(id: String): Task {
        val p = Properties().apply { file(id).openRead().use { load(it) } }
        return Task(id, p.getProperty("source"), p.getProperty("destination"),
            p.getProperty("size").toLong(), p.getProperty("modified").toLong(),
            p.getProperty("bytes").toLong(), p.getProperty("state"),
            p.getProperty("createdAtMs")?.toLongOrNull() ?: 0L)
    }

    @Synchronized fun list(): List<Task> = directory.listFiles().orEmpty()
        .map { it.name.removeSuffix(".bak").removeSuffix(".new") }
        .filter { it.endsWith(".properties") }.distinct()
        .mapNotNull { runCatching { load(it.removeSuffix(".properties")) }.getOrNull() }
        .sortedWith(compareBy<Task> { it.createdAtMs }.thenBy { it.id })

    @Synchronized fun remove(id: String) { file(id).delete() }

    fun canResume(task: Task, partial: File): Boolean {
        val source = File(task.source)
        return task.state in setOf("PAUSED", "INTERRUPTED", "RUNNING") &&
            source.isFile && source.length() == task.size && source.lastModified() == task.modified &&
            partial.isFile && partial.length() == task.bytes && task.bytes in 0..task.size &&
            !File(task.destination).exists()
    }
}
