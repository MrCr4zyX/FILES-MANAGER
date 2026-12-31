package com.example.data

import com.example.model.FileItem
import java.io.File

/**
 * Bounded LRU directory listing cache shared across tabs and wired to system memory pressure.
 * Stores entries keyed by (normalized path, showHidden) so sort-order changes reuse cached items
 * without hitting disk again.
 */
object DirectoryCache {

    data class Key(
        val path: String,
        val showHidden: Boolean
    )

    private data class Entry(
        val items: List<FileItem>,
        val cachedAtMs: Long,
        val dirLastModifiedMs: Long
    )

    private const val MAX_DIRECTORIES = 64
    private const val MAX_TOTAL_ITEMS = 12_000
    private const val DEFAULT_TTL_MS = 15_000L

    private val lock = Any()
    private var directoryLimit = MAX_DIRECTORIES
    private var itemLimit = MAX_TOTAL_ITEMS

    fun configure(memoryClassMb: Int, lowRam: Boolean) = synchronized(lock) {
        directoryLimit = if (lowRam || memoryClassMb < 128) 16 else MAX_DIRECTORIES
        itemLimit = when {
            lowRam || memoryClassMb < 128 -> 3000
            memoryClassMb < 256 -> 6000
            else -> MAX_TOTAL_ITEMS
        }
        evictToBoundsLocked()
    }
    private val entries = LinkedHashMap<Key, Entry>(32, 0.75f, true)
    private var totalCachedItems = 0

    fun get(
        directory: File,
        showHidden: Boolean,
        ttlMs: Long = DEFAULT_TTL_MS,
        nowMs: Long = System.currentTimeMillis()
    ): List<FileItem>? {
        val key = Key(normalizePath(directory.absolutePath), showHidden)
        val entry = synchronized(lock) { entries[key] } ?: return null
        if (nowMs - entry.cachedAtMs > ttlMs) {
            remove(key)
            return null
        }
        val currentMod = runCatching { directory.lastModified() }.getOrDefault(0L)
        if (currentMod != 0L && entry.dirLastModifiedMs != 0L && currentMod != entry.dirLastModifiedMs) {
            remove(key)
            return null
        }
        return entry.items
    }

    fun put(
        directory: File,
        showHidden: Boolean,
        items: List<FileItem>,
        nowMs: Long = System.currentTimeMillis()
    ) {
        // Avoid caching a single gigantic directory that would evict everything else.
        
        val key = Key(normalizePath(directory.absolutePath), showHidden)
        val dirMod = runCatching { directory.lastModified() }.getOrDefault(0L)
        synchronized(lock) {
            if (items.size > itemLimit / 2) { remove(key); return }
            val previous = entries.put(key, Entry(items, nowMs, dirMod))
            if (previous != null) {
                totalCachedItems = (totalCachedItems - previous.items.size).coerceAtLeast(0)
            }
            totalCachedItems += items.size
            evictToBoundsLocked()
        }
    }

    fun invalidateDirectory(path: String) {
        DirectoryPageEngine.invalidate(path)
        val normalized = normalizePath(path)
        synchronized(lock) {
            removeMatchingLocked { key -> key.path == normalized }
        }
    }

    fun invalidatePathAndParent(path: String) {
        DirectoryPageEngine.invalidate(path)
        File(path).parent?.let { DirectoryPageEngine.invalidate(it) }
        val normalized = normalizePath(path)
        val parent = File(normalized).parent?.let(::normalizePath)
        synchronized(lock) {
            removeMatchingLocked { key ->
                key.path == normalized || (parent != null && key.path == parent)
            }
        }
    }

    fun invalidateSubtree(path: String) {
        DirectoryPageEngine.invalidateSubtree(path)
        File(path).parent?.let { DirectoryPageEngine.invalidate(it) }
        val normalized = normalizePath(path)
        val prefix = "$normalized${File.separator}"
        val parent = File(normalized).parent?.let(::normalizePath)
        synchronized(lock) {
            removeMatchingLocked { key ->
                key.path == normalized ||
                    key.path.startsWith(prefix) ||
                    (parent != null && key.path == parent)
            }
        }
    }

    fun trimMemory(aggressive: Boolean) {
        if (aggressive) DirectoryPageEngine.trimCache()
        synchronized(lock) {
            if (aggressive) {
                entries.clear()
                totalCachedItems = 0
            } else {
                val targetDirs = (directoryLimit / 4).coerceAtLeast(1)
                val targetItems = itemLimit / 4
                val iter = entries.entries.iterator()
                while (iter.hasNext() && (entries.size > targetDirs || totalCachedItems > targetItems)) {
                    val removed = iter.next()
                    totalCachedItems = (totalCachedItems - removed.value.items.size).coerceAtLeast(0)
                    iter.remove()
                }
            }
        }
    }

    fun clear() = trimMemory(aggressive = true)

    internal fun entryCountForTest(): Int = synchronized(lock) { entries.size }

    internal fun totalItemsForTest(): Int = synchronized(lock) { totalCachedItems }

    private fun remove(key: Key) {
        synchronized(lock) {
            val removed = entries.remove(key)
            if (removed != null) {
                totalCachedItems = (totalCachedItems - removed.items.size).coerceAtLeast(0)
            }
        }
    }

    private fun removeMatchingLocked(predicate: (Key) -> Boolean) {
        val iter = entries.entries.iterator()
        while (iter.hasNext()) {
            val entry = iter.next()
            if (predicate(entry.key)) {
                totalCachedItems = (totalCachedItems - entry.value.items.size).coerceAtLeast(0)
                iter.remove()
            }
        }
    }

    private fun evictToBoundsLocked() {
        val iter = entries.entries.iterator()
        while (iter.hasNext() && (entries.size > directoryLimit || totalCachedItems > itemLimit)) {
            val eldest = iter.next()
            totalCachedItems = (totalCachedItems - eldest.value.items.size).coerceAtLeast(0)
            iter.remove()
        }
    }

    private fun normalizePath(raw: String): String {
        val trimmed = raw.trimEnd(File.separatorChar)
        return trimmed.ifEmpty { File.separator }
    }
}
