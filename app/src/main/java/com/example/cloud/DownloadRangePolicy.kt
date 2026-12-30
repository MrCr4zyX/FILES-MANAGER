package com.example.cloud

/** Strict validation for contiguous HTTP range continuation. Unknown/invalid bounds are rejected. */
internal object DownloadRangePolicy {
    data class Range(val start: Long, val end: Long, val total: Long)
    fun parse(value: String?): Range? {
        val match = Regex("bytes ([0-9]+)-([0-9]+)/([0-9]+)").matchEntire(value ?: return null) ?: return null
        val start = match.groupValues[1].toLongOrNull() ?: return null
        val end = match.groupValues[2].toLongOrNull() ?: return null
        val total = match.groupValues[3].toLongOrNull() ?: return null
        return if (start >= 0 && start <= end && end < total) Range(start, end, total) else null
    }
}
