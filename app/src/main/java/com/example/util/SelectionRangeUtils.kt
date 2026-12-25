package com.example.util

/**
 * Pure selection helpers supporting toggle select-all / deselect-all
 * and ES-style contiguous range selection.
 */
object SelectionRangeUtils {

    fun isAllVisibleSelected(
        visiblePaths: List<String>,
        currentSelected: Set<String>
    ): Boolean {
        return visiblePaths.isNotEmpty() && visiblePaths.all { it in currentSelected }
    }

    /**
     * If all [visiblePaths] are already selected, returns an empty set (deselect all).
     * Otherwise selects every path in [visiblePaths].
     */
    fun toggleSelectAll(
        visiblePaths: List<String>,
        currentSelected: Set<String>
    ): Set<String> {
        if (visiblePaths.isEmpty()) return emptySet()
        return if (isAllVisibleSelected(visiblePaths, currentSelected)) {
            emptySet()
        } else {
            visiblePaths.toCollection(LinkedHashSet())
        }
    }

    /**
     * When at least two items in [visiblePaths] are selected and there is an unselected gap
     * between the first and last selected indices, fills every item in `[first..last]` and returns
     * the updated set. Returns `null` if no gap exists so the caller can toggle interactive range-pick mode.
     */
    fun fillRangeBetweenSelectedOrNull(
        visiblePaths: List<String>,
        currentSelected: Set<String>
    ): Pair<Set<String>, Int>? {
        val selectedIndices = visiblePaths.indices.filter { visiblePaths[it] in currentSelected }
        if (selectedIndices.size < 2) return null
        val first = selectedIndices.first()
        val last = selectedIndices.last()
        val hasUnselectedGap = (first..last).any { visiblePaths[it] !in currentSelected }
        if (!hasUnselectedGap) return null

        val updated = LinkedHashSet(currentSelected)
        for (i in first..last) {
            updated.add(visiblePaths[i])
        }
        return updated to (last - first + 1)
    }

    /**
     * Adds every path in [visiblePaths] between [anchorPath] and [targetPath] inclusive.
     */
    fun selectContiguousRange(
        visiblePaths: List<String>,
        currentSelected: Set<String>,
        anchorPath: String,
        targetPath: String
    ): Pair<Set<String>, Int> {
        val anchorIdx = visiblePaths.indexOf(anchorPath)
        val targetIdx = visiblePaths.indexOf(targetPath)
        val updated = LinkedHashSet(currentSelected)
        if (anchorIdx < 0 || targetIdx < 0) {
            updated.add(targetPath)
            return updated to 1
        }
        val start = minOf(anchorIdx, targetIdx)
        val end = maxOf(anchorIdx, targetIdx)
        for (i in start..end) {
            updated.add(visiblePaths[i])
        }
        return updated to (end - start + 1)
    }
}
