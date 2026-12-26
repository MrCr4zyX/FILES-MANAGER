package com.example.util

import java.io.File

data class LrcLine(
    val timestampMs: Int,
    val text: String
)

object LrcParser {
    private val TIMESTAMP_REGEX = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")

    fun loadMatchingLrc(audioFile: File): List<LrcLine> {
        val parent = audioFile.parentFile ?: return emptyList()
        val lrcFile = File(parent, "${audioFile.nameWithoutExtension}.lrc")
        if (!lrcFile.exists() || !lrcFile.isFile || !lrcFile.canRead()) return emptyList()
        val text = runCatching { lrcFile.readText(Charsets.UTF_8) }.getOrNull() ?: return emptyList()
        return parseLrc(text)
    }

    fun parseLrc(content: String): List<LrcLine> {
        val lines = mutableListOf<LrcLine>()
        val cleaned = content.removePrefix("\uFEFF").replace("\r\n", "\n").replace("\r", "\n")
        for (rawLine in cleaned.lines()) {
            val matches = TIMESTAMP_REGEX.findAll(rawLine).toList()
            if (matches.isEmpty()) continue
            val lyricText = rawLine.replace(TIMESTAMP_REGEX, "").trim()
            if (lyricText.isEmpty()) continue
            for (m in matches) {
                val min = m.groupValues[1].toIntOrNull() ?: continue
                val sec = m.groupValues[2].toIntOrNull() ?: continue
                val fracRaw = m.groupValues[3]
                val ms = if (fracRaw.isEmpty()) 0 else fracRaw.padEnd(3, '0').take(3).toIntOrNull() ?: 0
                lines.add(LrcLine(timestampMs = min * 60_000 + sec * 1000 + ms, text = lyricText))
            }
        }
        return lines.sortedBy { it.timestampMs }
    }

    fun findActiveLineIndex(lines: List<LrcLine>, positionMs: Int): Int {
        if (lines.isEmpty()) return -1
        var low = 0
        var high = lines.lastIndex
        var result = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timestampMs <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }
}
