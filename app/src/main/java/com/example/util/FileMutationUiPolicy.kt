package com.example.util

/** UI-only path and pagination policy. Does not perform filesystem mutations. */
internal object FileMutationUiPolicy {
    fun isRemoved(path: String, deletedPaths: Set<String>): Boolean {
        if (deletedPaths.isEmpty()) return false
        if (path in deletedPaths) return true
        // Match ancestors on segment boundaries: /photos cannot match /photos-old.
        var separator = path.lastIndexOf('/')
        while (separator > 0) {
            if (path.substring(0, separator) in deletedPaths) return true
            separator = path.lastIndexOf('/', separator - 1)
        }
        return false
    }

    /** Related ancestor/descendant tabs only; callers normalize absolute paths on IO. */
    fun isRelatedDirectory(directory: String, deletedPaths: Set<String>): Boolean {
        if (directory.isBlank()) return true
        val root = directory.trimEnd('/') + "/"
        return deletedPaths.any { path ->
            val normalized = path.trimEnd('/')
            directory.trimEnd('/') == normalized || normalized.startsWith(root) ||
                directory.startsWith(normalized + "/")
        }
    }

    fun refreshPageSize(defaultPage: Int, loadedCount: Int, preserveLoaded: Boolean): Int =
        if (preserveLoaded) maxOf(defaultPage, loadedCount) else defaultPage
}
