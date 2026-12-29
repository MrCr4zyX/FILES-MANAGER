package com.example.util

import com.example.model.FileCategory
import com.example.model.FileItem
import com.example.model.SearchDateFilter
import com.example.model.SearchFilterConfig
import com.example.model.SearchSizeFilter
import java.io.BufferedInputStream
import java.io.File
import java.util.Locale

/**
 * Pure filtering and bounded text-content matching helpers for Advanced Search.
 */
object AdvancedSearchUtils {

    private val searchableTextExtensions = setOf(
        "txt", "md", "log", "json", "xml", "csv", "tsv", "yaml", "yml",
        "kt", "java", "py", "js", "ts", "html", "htm", "css", "sql",
        "sh", "gradle", "kts", "ini", "conf", "properties", "lrc", "srt", "vtt"
    )

    fun isTextContentSearchable(file: File): Boolean {
        if (!file.isFile || !file.canRead()) return false
        val ext = file.extension.lowercase(Locale.ROOT)
        return ext in searchableTextExtensions
    }

    fun matchesMetadataFilters(
        item: FileItem,
        config: SearchFilterConfig,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        config.category?.let { targetCategory ->
            if (item.category != targetCategory) return false
        }

        if (config.sizeFilter != SearchSizeFilter.ALL) {
            if (item.isDirectory) return false
            val min = config.sizeFilter.minBytes
            val max = config.sizeFilter.maxBytes
            if (min != null && item.sizeBytes < min) return false
            if (max != null && item.sizeBytes > max) return false
        }

        if (config.dateFilter != SearchDateFilter.ALL) {
            val maxAge = config.dateFilter.maxAgeMillis
            if (maxAge != null) {
                val age = (nowMillis - item.lastModified).coerceAtLeast(0L)
                if (age > maxAge) return false
            }
        }

        return true
    }

    fun matchesItem(
        file: File,
        item: FileItem,
        cleanLowerQuery: String,
        config: SearchFilterConfig,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (!matchesMetadataFilters(item, config, nowMillis)) return false
        if (cleanLowerQuery.isEmpty()) return true
        val normQuery = VietnameseTextNormalizer.normalize(cleanLowerQuery)
        val normName = VietnameseTextNormalizer.normalize(item.name)
        if (normName.contains(normQuery)) return true
        if (config.searchInContent && isTextContentSearchable(file)) {
            return fileContentContainsQuery(file, cleanLowerQuery)
        }
        return false
    }

    fun fileContentContainsQuery(
        file: File,
        cleanLowerQuery: String,
        maxBytesToScan: Int = 512 * 1024
    ): Boolean {
        if (cleanLowerQuery.isEmpty() || !file.isFile || !file.canRead()) return false
        val len = file.length()
        if (len <= 0L) return false
        val bytesToRead = len.coerceAtMost(maxBytesToScan.toLong()).toInt()
        return runCatching {
            val buffer = ByteArray(bytesToRead)
            var offset = 0
            BufferedInputStream(file.inputStream()).use { input ->
                while (offset < bytesToRead) {
                    val read = input.read(buffer, offset, bytesToRead - offset)
                    if (read <= 0) break
                    offset += read
                }
            }
            if (offset == 0) return@runCatching false
            // Quick binary guard: reject files with NUL bytes in first 512 bytes
            val sampleEnd = offset.coerceAtMost(512)
            for (i in 0 until sampleEnd) {
                if (buffer[i].toInt() == 0) return@runCatching false
            }
            val text = buffer.copyOf(offset).decodeToString().lowercase(Locale.ROOT)
            text.contains(cleanLowerQuery)
        }.getOrDefault(false)
    }

    fun filterLabelForCategory(category: FileCategory): String = when (category) {
        FileCategory.FOLDER -> "Thư mục"
        FileCategory.IMAGE -> "Ảnh"
        FileCategory.VIDEO -> "Video"
        FileCategory.AUDIO -> "Nhạc"
        FileCategory.DOCUMENT -> "Tài liệu"
        FileCategory.ARCHIVE -> "Tệp nén"
        FileCategory.CODE -> "Mã nguồn"
        FileCategory.APK -> "APK"
        FileCategory.OTHER -> "Khác"
    }
}
