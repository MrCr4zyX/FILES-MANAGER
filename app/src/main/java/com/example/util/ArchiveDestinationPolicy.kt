package com.example.util

import java.io.File

/** Local archive destinations remain in the source storage scope and never cross the vault boundary. */
class ArchiveDestinationPolicy(
    source: File,
    storageRoot: File,
    vaultRoot: File
) {
    val sourceParent: File = requireNotNull(source.canonicalFile.parentFile)
    private val vault = vaultRoot.canonicalFile
    val sourceInVault = contains(vault, source.canonicalFile)
    val root: File = if (sourceInVault) vault else storageRoot.canonicalFile
        .takeIf { contains(it, sourceParent) } ?: sourceParent

    fun canBrowse(folder: File): Boolean = runCatching {
        val dir = folder.canonicalFile
        contains(root, dir) && (sourceInVault || !contains(vault, dir)) &&
            dir.isDirectory && dir.canRead()
    }.getOrDefault(false)

    fun destination(folder: File, childName: String?): File? = runCatching {
        require(canBrowse(folder))
        val base = folder.canonicalFile
        val name = childName?.trim()
        if (name != null) require(name.isNotEmpty() && name != "." && name != ".." &&
            name.none { it == '/' || it == '\\' || it == '\u0000' })
        val target = (if (name == null) base else File(base, name)).canonicalFile
        require(contains(base, target) && contains(root, target))
        require(if (sourceInVault) contains(vault, target)
            else !contains(vault, target) && !contains(target, vault))
        require(if (target.exists()) target.isDirectory && target.canWrite() else base.canWrite())
        target
    }.getOrNull()

    companion object {
        private fun contains(root: File, file: File): Boolean =
            file.path == root.path || file.path.startsWith(root.path.trimEnd(File.separatorChar) + File.separator)

        fun suggestedFolderName(name: String): String {
            val base = if (name.endsWith(".tar.gz", ignoreCase = true)) name.dropLast(7)
                else name.substringBeforeLast('.')
            return base.takeIf { it.isNotBlank() && it != "." && it != ".." } ?: "Archive"
        }
    }
}
