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

    data class Snapshot(val directory: File, val stamp: Long, val names: List<String>,
                        val option: SortOption, val direction: SortDirection, val showHidden: Boolean) {
        val total get() = names.size
        fun isCurrent() = directory.isDirectory && directory.canRead() && directory.lastModified() == stamp
        fun page(offset: Int, count: Int): List<String> {
            val start = offset.coerceIn(0, total)
            val end = (start.toLong() + count.coerceAtLeast(0)).coerceAtMost(total.toLong()).toInt()
            return names.subList(start, end)
        }
    }
    private data class Key(val name: String, val folder: Boolean, val nameKey: String,
                           val type: String, val value: Long)

    suspend fun scan(directory: File, showHidden: Boolean, option: SortOption, direction: SortDirection): Snapshot {
        require(directory.isDirectory && directory.canRead()) { "Không có quyền đọc thư mục." }
        val stamp = directory.lastModified()
        val names = directory.list() ?: error("Không thể đọc thư mục.")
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
