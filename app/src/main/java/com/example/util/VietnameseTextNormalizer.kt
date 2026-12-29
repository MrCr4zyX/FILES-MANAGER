package com.example.util

import java.text.Normalizer
import java.util.Locale

/**
 * Normalizes Vietnamese and Latin text for diacritic-insensitive search matching.
 * Example: "Báo cáo Đề xuất tháng 12.pdf" -> "bao cao de xuat thang 12.pdf".
 */
object VietnameseTextNormalizer {

    private val combiningMarksRegex = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val ftsUnsafeRegex = Regex("[^\\p{L}\\p{N}]+")

    fun normalize(input: String): String {
        if (input.isEmpty()) return ""
        val lowered = input.lowercase(Locale.ROOT)
        // Fast path: pure ASCII strings need no Unicode decomposition.
        if (isAscii(lowered)) return lowered
        val replaced = lowered.replace('đ', 'd')
        val decomposed = Normalizer.normalize(replaced, Normalizer.Form.NFD)
        return combiningMarksRegex.replace(decomposed, "")
    }

    /**
     * Converts a user search query into safe SQLite FTS4 prefix-match terms, e.g.
     * "bao cao 2026" -> "bao* cao* 2026*". Returns null if no searchable token exists.
     */
    fun toFtsPrefixQuery(rawQuery: String): String? {
        val normalized = normalize(rawQuery)
        val tokens = ftsUnsafeRegex.split(normalized).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return null
        return tokens.joinToString(" ") { "$it*" }
    }

    private fun isAscii(text: String): Boolean {
        for (ch in text) {
            if (ch.code > 127) return false
        }
        return true
    }
}
