package com.example.util

import com.example.model.FileItem
import java.io.File
import java.util.Locale

enum class BatchRenameMode(val labelVi: String) {
    PREFIX_SUFFIX("Tiền tố / Hậu tố"),
    FIND_REPLACE("Tìm & Thay thế"),
    NUMBERING("Đánh số thứ tự"),
    CASE_STYLE("Kiểu chữ")
}

enum class CaseStyle(val labelVi: String) {
    LOWERCASE("chữ thường"),
    UPPERCASE("CHỮ HOA"),
    TITLE_CASE("Viết Hoa Đầu Từ")
}

data class BatchRenameConfig(
    val mode: BatchRenameMode = BatchRenameMode.PREFIX_SUFFIX,
    val prefix: String = "",
    val suffix: String = "",
    val findText: String = "",
    val replaceText: String = "",
    val ignoreCase: Boolean = true,
    val baseName: String = "Tep_",
    val startNumber: Int = 1,
    val numberDigits: Int = 2,
    val caseStyle: CaseStyle = CaseStyle.TITLE_CASE,
    val keepExtension: Boolean = true
)

data class BatchRenamePreviewItem(
    val originalPath: String,
    val originalName: String,
    val newName: String,
    val isDirectory: Boolean,
    val hasConflict: Boolean,
    val errorReason: String? = null
)

object BatchRenameEngine {

    private val invalidFileNameChars = charArrayOf('/', '\u0000')

    fun generatePreviews(
        items: List<FileItem>,
        config: BatchRenameConfig,
        existingSiblingNamesProvider: ((File) -> Set<String>)? = null
    ): List<BatchRenamePreviewItem> {
        if (items.isEmpty()) return emptyList()

        val selectedPathsSet = items.map { File(it.path).absolutePath }.toSet()
        val rawTargets = items.mapIndexed { idx, item ->
            val candidate = transformName(
                originalName = item.name,
                isDirectory = item.isDirectory,
                index = idx,
                config = config
            ).trim()
            item to candidate
        }

        // Count duplicate names within the same parent folder among batch targets
        val parentTargetCounts = mutableMapOf<Pair<String, String>, Int>()
        rawTargets.forEach { (item, newName) ->
            val parent = File(item.path).parent.orEmpty()
            val key = parent to newName.lowercase(Locale.ROOT)
            parentTargetCounts[key] = (parentTargetCounts[key] ?: 0) + 1
        }

        // Cache sibling names (excluding items being batch-renamed) per parent directory
        val siblingCache = mutableMapOf<String, Set<String>>()

        return rawTargets.map { (item, newName) ->
            val file = File(item.path)
            val parentDir = file.parentFile
            val parentKey = parentDir?.absolutePath.orEmpty()

            val externalSiblings = siblingCache.getOrPut(parentKey) {
                if (existingSiblingNamesProvider != null && parentDir != null) {
                    existingSiblingNamesProvider(parentDir)
                } else {
                    parentDir?.listFiles()
                        ?.filter { it.absolutePath !in selectedPathsSet }
                        ?.map { it.name.lowercase(Locale.ROOT) }
                        ?.toSet()
                        ?: emptySet()
                }
            }

            val duplicateInBatch = (parentTargetCounts[parentKey to newName.lowercase(Locale.ROOT)] ?: 0) > 1
            val collidesOutsideBatch = newName.lowercase(Locale.ROOT) in externalSiblings
            val error = when {
                newName.isBlank() -> "Tên trống"
                newName == "." || newName == ".." -> "Tên không hợp lệ"
                newName.any { it in invalidFileNameChars } -> "Chứa ký tự cấm (/)"
                duplicateInBatch -> "Trùng tên trong danh sách"
                collidesOutsideBatch -> "Trùng tệp có sẵn"
                else -> null
            }

            BatchRenamePreviewItem(
                originalPath = item.path,
                originalName = item.name,
                newName = newName,
                isDirectory = item.isDirectory,
                hasConflict = error != null,
                errorReason = error
            )
        }
    }

    private fun transformName(
        originalName: String,
        isDirectory: Boolean,
        index: Int,
        config: BatchRenameConfig
    ): String {
        val splitExt = !isDirectory && config.keepExtension && originalName.contains('.') && !originalName.startsWith('.')
        val stem = if (splitExt) originalName.substringBeforeLast('.') else originalName
        val extPart = if (splitExt) ".${originalName.substringAfterLast('.')}" else ""

        val transformedStem = when (config.mode) {
            BatchRenameMode.PREFIX_SUFFIX -> "${config.prefix}$stem${config.suffix}"
            BatchRenameMode.FIND_REPLACE -> {
                if (config.findText.isEmpty()) stem
                else stem.replace(config.findText, config.replaceText, ignoreCase = config.ignoreCase)
            }
            BatchRenameMode.NUMBERING -> {
                val digits = config.numberDigits.coerceIn(1, 6)
                val number = (config.startNumber + index).coerceAtLeast(0)
                val formatted = number.toString().padStart(digits, '0')
                "${config.baseName}$formatted"
            }
            BatchRenameMode.CASE_STYLE -> when (config.caseStyle) {
                CaseStyle.LOWERCASE -> stem.lowercase(Locale.getDefault())
                CaseStyle.UPPERCASE -> stem.uppercase(Locale.getDefault())
                CaseStyle.TITLE_CASE -> toTitleCase(stem)
            }
        }
        return "$transformedStem$extPart"
    }

    private fun toTitleCase(input: String): String {
        val sb = StringBuilder(input.length)
        var capitalizeNext = true
        for (ch in input) {
            if (ch.isWhitespace() || ch == '_' || ch == '-' || ch == '.') {
                sb.append(ch)
                capitalizeNext = true
            } else if (capitalizeNext) {
                sb.append(ch.titlecaseChar())
                capitalizeNext = false
            } else {
                sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString()
    }
}
