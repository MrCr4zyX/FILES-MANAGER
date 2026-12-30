package com.example.nextgen

import java.io.File
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Preflight an entirely non-conflicting public copy. Unsupported trees use the old copy engine. */
internal object LocalCopyPlan {
    data class Plan(val folders: List<File>, val files: List<Pair<File, File>>)
    suspend fun build(sources: Collection<String>, destination: File, allowed: (File) -> Boolean): Plan? {
        if (sources.isEmpty() || !destination.isDirectory || !allowed(destination)) return null
        val targetRoot = destination.canonicalFile
        val folders = ArrayList<File>()
        val files = ArrayList<Pair<File, File>>()
        val stack = ArrayDeque<Pair<File, File>>()
        val rootNames = HashSet<String>()
        for (path in sources) {
            val source = File(path)
            if (!rootNames.add(source.name) || !allowed(source)) return null
            val normalized = source.canonicalFile
            if (normalized != source.absoluteFile || targetRoot.path == normalized.path ||
                targetRoot.path.startsWith(normalized.path + File.separator)) return null
            stack.add(source to File(targetRoot, source.name))
        }
        while (stack.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            if (folders.size + files.size > 5_000) return null
            val (source, target) = stack.removeLast()
            if (!allowed(source) || !allowed(target) || source.canonicalFile != source.absoluteFile ||
                target.canonicalFile != target.absoluteFile || target.exists()) return null
            if (source.isDirectory) {
                folders.add(target)
                val children = source.listFiles() ?: return null
                for (child in children) stack.add(child to File(target, child.name))
            } else if (source.isFile && source.canRead()) files.add(source to target)
            else return null
        }
        return Plan(folders, files)
    }
}
