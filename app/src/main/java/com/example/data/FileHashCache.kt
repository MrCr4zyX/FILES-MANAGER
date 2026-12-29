package com.example.data

import java.io.File

/**
 * Bounded LRU cache for partial and full SHA-256 digests keyed by (normalized path, size, mtime).
 * Avoids repeatedly re-hashing unchanged files across Cleaner and Storage Analyzer scans.
 */
object FileHashCache {

    data class Key(
        val path: String,
        val sizeBytes: Long,
        val lastModifiedMs: Long
    )

    private const val MAX_ENTRIES = 8_000

    private val lock = Any()
    private val partialHashes = LinkedHashMap<Key, String>(256, 0.75f, true)
    private val fullHashes = LinkedHashMap<Key, String>(256, 0.75f, true)

    fun keyFor(file: File, sizeBytes: Long, lastModifiedMs: Long): Key {
        return Key(
            path = file.absolutePath.trimEnd(File.separatorChar),
            sizeBytes = sizeBytes,
            lastModifiedMs = lastModifiedMs
        )
    }

    fun getPartial(key: Key): String? = synchronized(lock) { partialHashes[key] }

    fun putPartial(key: Key, hash: String) {
        synchronized(lock) {
            partialHashes[key] = hash
            evictToBoundsLocked(partialHashes)
        }
    }

    fun getFull(key: Key): String? = synchronized(lock) { fullHashes[key] }

    fun putFull(key: Key, hash: String) {
        synchronized(lock) {
            fullHashes[key] = hash
            evictToBoundsLocked(fullHashes)
        }
    }

    fun invalidatePath(path: String) {
        val normalized = path.trimEnd(File.separatorChar)
        synchronized(lock) {
            partialHashes.entries.removeAll { it.key.path == normalized }
            fullHashes.entries.removeAll { it.key.path == normalized }
        }
    }

    fun invalidateSubtree(path: String) {
        val normalized = path.trimEnd(File.separatorChar)
        val prefix = "$normalized${File.separator}"
        synchronized(lock) {
            partialHashes.entries.removeAll { it.key.path == normalized || it.key.path.startsWith(prefix) }
            fullHashes.entries.removeAll { it.key.path == normalized || it.key.path.startsWith(prefix) }
        }
    }

    fun trimMemory(aggressive: Boolean) {
        synchronized(lock) {
            if (aggressive) {
                partialHashes.clear()
                fullHashes.clear()
            } else {
                val target = MAX_ENTRIES / 4
                evictToTargetLocked(partialHashes, target)
                evictToTargetLocked(fullHashes, target)
            }
        }
    }

    fun clear() = trimMemory(aggressive = true)

    internal fun partialCountForTest(): Int = synchronized(lock) { partialHashes.size }

    internal fun fullCountForTest(): Int = synchronized(lock) { fullHashes.size }

    private fun evictToBoundsLocked(map: LinkedHashMap<Key, String>) {
        evictToTargetLocked(map, MAX_ENTRIES)
    }

    private fun evictToTargetLocked(map: LinkedHashMap<Key, String>, maxEntries: Int) {
        val iter = map.entries.iterator()
        while (iter.hasNext() && map.size > maxEntries) {
            iter.next()
            iter.remove()
        }
    }
}
