package com.example.data

import com.example.model.SortDirection
import com.example.model.SortOption
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.util.Locale

/**
 * A compact, live directory-name snapshot. Only page-sized FileItems are materialized.
 * Directory enumeration/sorting is necessarily O(n); the long-lived snapshot holds names,
 * not FileItems, bitmaps, MIME data, permissions or child counts.
 */
internal object DirectoryPageEngine {
    const val PAGE_SIZE = 300
    /** Up to this many entries are sorted in RAM; larger directories use an SQLite snapshot. */
    const val IN_MEMORY_LIMIT = 2_000

    /** A directory listing with the modification stamp read BEFORE it, so later changes are detected. */
    private class Listing(val stamp: Long, val names: Array<String>)

    private fun list(directory: File): Listing {
        require(directory.isDirectory && directory.canRead()) { "Không có quyền đọc thư mục." }
        val stamp = directory.lastModified()
        return Listing(stamp, directory.list() ?: error("Không thể đọc thư mục."))
    }

    data class Snapshot(val directory: File, val stamp: Long, val names: List<String>,
                        val option: SortOption, val direction: SortDirection, val showHidden: Boolean,
                        val databaseFile: File? = null, val indexedTotal: Int = names.size) {
        val total get() = indexedTotal
        fun close() { databaseFile?.let { android.database.sqlite.SQLiteDatabase.deleteDatabase(it) } }
        fun isCurrent() = directory.isDirectory && directory.canRead() && directory.lastModified() == stamp
        fun page(offset: Int, count: Int): List<String> {
            val start = offset.coerceIn(0, total)
            val end = (start.toLong() + count.coerceAtLeast(0)).coerceAtMost(total.toLong()).toInt()
            val db = databaseFile ?: return names.subList(start, end)
            return android.database.sqlite.SQLiteDatabase.openDatabase(db.path, null,
                android.database.sqlite.SQLiteDatabase.OPEN_READONLY).use { sql ->
                sql.rawQuery("SELECT name FROM pages WHERE rowid > ? ORDER BY rowid LIMIT ?",
                    arrayOf(start.toString(), (end - start).toString())).use { cursor ->
                    buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }.also {
                        check(it.size == end - start) { "Snapshot SQLite không còn đầy đủ." }
                    }
                }
            }
        }
    }
    private data class CacheKey(val path: String, val hidden: Boolean, val option: SortOption, val direction: SortDirection)
    private data class Cached(val snapshot: Snapshot, val timestamp: Long)
    private val cache = LinkedHashMap<CacheKey, Cached>(8, 0.75f, true)
    private const val CACHE_TTL_MS = 5_000L
    private const val MAX_CACHED_NAMES = 30_000

    fun invalidate(path: String) {
        synchronized(cache) { cache.keys.removeAll { it.path == path } }
    }

    private data class Key(val name: String, val folder: Boolean, val nameKey: String,
                           val type: String, val value: Long)

    /** Choose the snapshot type by entry count (hidden entries included). Never uses the TTL cache,
     * so every load still reads the directory again. */
    suspend fun scanAdaptive(cache: File, directory: File, showHidden: Boolean,
                             option: SortOption, direction: SortDirection): Snapshot {
        // Also runs for small directories, so abandoned snapshots do not wait for a large one.
        purgeStaleSnapshots(cache)
        val listing = list(directory)
        if (listing.names.size <= IN_MEMORY_LIMIT) {
            return sortInMemory(listing, directory, showHidden, option, direction)
        }
        return try {
            writeSqlite(listing, cache, directory, showHidden, option, direction)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // List again: the failure may be that the directory changed during the SQLite pass.
            sortInMemory(list(directory), directory, showHidden, option, direction)
        }
    }

    private fun snapshotDir(cache: File) = File(cache, "directory_pages_v27")

    // Abandoned process snapshots are disposable and contain no file contents.
    private fun purgeStaleSnapshots(cache: File) {
        snapshotDir(cache).listFiles()?.filter { it.name.endsWith(".db") && System.currentTimeMillis() - it.lastModified() > 24 * 60 * 60 * 1000L }
            ?.forEach { android.database.sqlite.SQLiteDatabase.deleteDatabase(it) }
    }

    /** Dedicated full-directory snapshot (not the filtered search index). SQLite sorts once,
     * then pages by indexed rowid, without OFFSET or retaining all names in the UI. */
    suspend fun scanSqlite(cache: File, directory: File, showHidden: Boolean,
                           option: SortOption, direction: SortDirection): Snapshot {
        purgeStaleSnapshots(cache)
        return writeSqlite(list(directory), cache, directory, showHidden, option, direction)
    }

    private suspend fun writeSqlite(listing: Listing, cache: File, directory: File, showHidden: Boolean,
                                    option: SortOption, direction: SortDirection): Snapshot {
        val stamp = listing.stamp
        val dir = snapshotDir(cache).apply { mkdirs() }
        val dbFile = File.createTempFile("page_", ".db", dir)
        try {
            val count = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { db ->
                db.execSQL("CREATE TABLE staging (name TEXT NOT NULL, folder INTEGER NOT NULL, name_key BLOB NOT NULL, type_key BLOB NOT NULL, num INTEGER NOT NULL, tie_key BLOB NOT NULL)")
                db.execSQL("CREATE TABLE pages (name TEXT NOT NULL)")
                db.beginTransaction()
                try {
                    var included = 0
                    db.compileStatement("INSERT INTO staging VALUES(?,?,?,?,?,?)").use { insert ->
                        for (name in listing.names) {
                            currentCoroutineContext().ensureActive()
                            val child = File(directory, name)
                            if (!showHidden && (name.startsWith(".") || child.isHidden)) continue
                            val folder = child.isDirectory
                            val num = when (option) {
                                SortOption.DATE -> child.lastModified()
                                SortOption.SIZE -> if (folder) 0L else child.length()
                                else -> 0L
                            }
                            insert.bindString(1, name)
                            insert.bindLong(2, if (folder) 1L else 0L)
                            insert.bindBlob(3, name.lowercase(Locale.ROOT).toByteArray(Charsets.UTF_16BE))
                            insert.bindBlob(4, (if (folder || option != SortOption.TYPE) "" else name.substringAfterLast('.', "").lowercase(Locale.ROOT)).toByteArray(Charsets.UTF_16BE))
                            insert.bindLong(5, num)
                            insert.bindBlob(6, name.toByteArray(Charsets.UTF_16BE))
                            insert.executeInsert()
                            included++
                        }
                    }
                    val order = if (direction == SortDirection.ASCENDING) "ASC" else "DESC"
                    val sort = when (option) {
                        SortOption.NAME -> "name_key $order"
                        SortOption.TYPE -> "type_key $order, name_key $order"
                        SortOption.DATE, SortOption.SIZE -> "num $order"
                    }
                    db.execSQL("INSERT INTO pages(name) SELECT name FROM staging ORDER BY folder DESC, $sort, tie_key ASC")
                    db.execSQL("DROP TABLE staging")
                    currentCoroutineContext().ensureActive()
                    check(directory.lastModified() == stamp) { "Thư mục vừa thay đổi. Hãy làm mới." }
                    db.setTransactionSuccessful()
                    included
                } finally { db.endTransaction() }
            }
            return Snapshot(directory, stamp, emptyList(), option, direction, showHidden, dbFile, count)
        } catch (t: Throwable) {
            android.database.sqlite.SQLiteDatabase.deleteDatabase(dbFile)
            throw t
        }
    }

    suspend fun scan(directory: File, showHidden: Boolean, option: SortOption, direction: SortDirection, forceRefresh: Boolean = false, allowCache: Boolean = true): Snapshot {
        require(directory.isDirectory && directory.canRead()) { "Không có quyền đọc thư mục." }
        val cacheKey = CacheKey(directory.absolutePath, showHidden, option, direction)
        val cacheable = allowCache && (option == SortOption.NAME || option == SortOption.TYPE)
        if (forceRefresh) synchronized(cache) { cache.remove(cacheKey) }
        if (cacheable && !forceRefresh) {
            val cached = synchronized(cache) { cache[cacheKey] }
            if (cached != null && System.nanoTime() / 1_000_000L - cached.timestamp <= CACHE_TTL_MS &&
                cached.snapshot.isCurrent()) return cached.snapshot
        }
        val snapshot = sortInMemory(list(directory), directory, showHidden, option, direction)
        if (cacheable && snapshot.total <= MAX_CACHED_NAMES) synchronized(cache) {
            cache[cacheKey] = Cached(snapshot, System.nanoTime() / 1_000_000L)
            while (cache.size > 6 || cache.values.sumOf { it.snapshot.total } > MAX_CACHED_NAMES) {
                val iterator = cache.entries.iterator()
                if (!iterator.hasNext()) break
                iterator.next()
                iterator.remove()
            }
        }
        return snapshot
    }

    private suspend fun sortInMemory(listing: Listing, directory: File, showHidden: Boolean,
                                     option: SortOption, direction: SortDirection): Snapshot {
        val stamp = listing.stamp
        val names = listing.names
        val keys = ArrayList<Key>(names.size)
        for (name in names) {
            currentCoroutineContext().ensureActive()
            val child = File(directory, name)
            if (!showHidden && (name.startsWith(".") || child.isHidden)) continue
            val folder = child.isDirectory
            val value = when (option) {
                SortOption.DATE -> child.lastModified()
                SortOption.SIZE -> if (folder) 0L else child.length()
                else -> 0L
            }
            keys.add(Key(name, folder, name.lowercase(Locale.ROOT),
                if (folder || option != SortOption.TYPE) "" else name.substringAfterLast('.', "").lowercase(Locale.ROOT), value))
        }
        val comparator: Comparator<Key> = when (option) {
            SortOption.NAME -> compareBy { it.nameKey }
            SortOption.TYPE -> compareBy<Key> { it.type }.thenBy { it.nameKey }
            SortOption.DATE, SortOption.SIZE -> compareBy { it.value }
        }
        keys.sortWith(compareBy<Key> { !it.folder }.then(
            if (direction == SortDirection.ASCENDING) comparator else comparator.reversed()
        ).thenBy { it.name })
        currentCoroutineContext().ensureActive()
        check(directory.lastModified() == stamp) { "Thư mục vừa thay đổi. Hãy làm mới." }
        return Snapshot(directory, stamp, keys.map { it.name }, option, direction, showHidden)
    }
}
