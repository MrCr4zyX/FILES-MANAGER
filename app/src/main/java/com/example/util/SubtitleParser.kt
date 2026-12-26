package com.example.util

import java.io.File

data class SubtitleCue(
    val startMs: Int,
    val endMs: Int,
    val text: String
)

object SubtitleParser {
    private val SRT_TIME_REGEX = Regex(
        """(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})"""
    )
    private val ASS_TIME_REGEX = Regex("""(\d+):(\d{2}):(\d{2})\.(\d{1,3})""")
    private val TAG_REGEX = Regex("""\{[^}]*\}|<[^>]*>""")

    fun loadMatchingSubtitle(videoFile: File): Pair<String, List<SubtitleCue>>? {
        val parent = videoFile.parentFile ?: return null
        val baseName = videoFile.nameWithoutExtension
        val candidates = listOf(
            File(parent, "$baseName.srt"),
            File(parent, "$baseName.ass"),
            File(parent, "$baseName.ssa")
        )
        val match = candidates.firstOrNull { it.exists() && it.isFile && it.canRead() } ?: return null
        val text = runCatching { match.readText(Charsets.UTF_8) }.getOrNull() ?: return null
        val cues = when (match.extension.lowercase()) {
            "srt" -> parseSrt(text)
            "ass", "ssa" -> parseAss(text)
            else -> emptyList()
        }
        return if (cues.isNotEmpty()) match.name to cues else null
    }

    fun parseSrt(content: String): List<SubtitleCue> {
        val cleaned = content.removePrefix("\uFEFF").replace("\r\n", "\n").replace("\r", "\n")
        val blocks = cleaned.split(Regex("""\n{2,}"""))
        val cues = mutableListOf<SubtitleCue>()
        for (block in blocks) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val timeLineIdx = lines.indexOfFirst { SRT_TIME_REGEX.containsMatchIn(it) }
            if (timeLineIdx < 0) continue
            val m = SRT_TIME_REGEX.find(lines[timeLineIdx]) ?: continue
            val start = toMillis(m.groupValues[1], m.groupValues[2], m.groupValues[3], m.groupValues[4])
            val end = toMillis(m.groupValues[5], m.groupValues[6], m.groupValues[7], m.groupValues[8])
            if (end <= start) continue
            val text = lines.drop(timeLineIdx + 1)
                .joinToString("\n")
                .replace(TAG_REGEX, "")
                .trim()
            if (text.isNotEmpty()) {
                cues.add(SubtitleCue(startMs = start, endMs = end, text = text))
            }
        }
        return cues.sortedBy { it.startMs }
    }

    fun parseAss(content: String): List<SubtitleCue> {
        val cleaned = content.removePrefix("\uFEFF").replace("\r\n", "\n").replace("\r", "\n")
        val cues = mutableListOf<SubtitleCue>()
        for (rawLine in cleaned.lines()) {
            val line = rawLine.trim()
            if (!line.startsWith("Dialogue:", ignoreCase = true)) continue
            val payload = line.substringAfter(':').trim()
            // ASS Dialogue has 9 comma-separated header fields before the Text field
            val parts = payload.split(',', limit = 10)
            if (parts.size < 10) continue
            val start = parseAssTimestamp(parts[1].trim()) ?: continue
            val end = parseAssTimestamp(parts[2].trim()) ?: continue
            if (end <= start) continue
            val text = parts[9]
                .replace("\\N", "\n")
                .replace("\\n", "\n")
                .replace("\\h", " ")
                .replace(TAG_REGEX, "")
                .trim()
            if (text.isNotEmpty()) {
                cues.add(SubtitleCue(startMs = start, endMs = end, text = text))
            }
        }
        return cues.sortedBy { it.startMs }
    }

    fun findActiveCue(cues: List<SubtitleCue>, positionMs: Int): SubtitleCue? {
        if (cues.isEmpty()) return null
        var low = 0
        var high = cues.lastIndex
        var candidate = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (cues[mid].startMs <= positionMs) {
                candidate = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        if (candidate < 0) return null
        val cue = cues[candidate]
        return if (positionMs <= cue.endMs) cue else null
    }

    private fun parseAssTimestamp(raw: String): Int? {
        val m = ASS_TIME_REGEX.find(raw) ?: return null
        val frac = m.groupValues[4]
        val ms = when (frac.length) {
            1 -> frac.toInt() * 100
            2 -> frac.toInt() * 10
            else -> frac.take(3).toInt()
        }
        return m.groupValues[1].toInt() * 3_600_000 +
            m.groupValues[2].toInt() * 60_000 +
            m.groupValues[3].toInt() * 1000 +
            ms
    }

    private fun toMillis(h: String, m: String, s: String, msRaw: String): Int {
        val ms = msRaw.padEnd(3, '0').take(3).toIntOrNull() ?: 0
        return (h.toIntOrNull() ?: 0) * 3_600_000 +
            (m.toIntOrNull() ?: 0) * 60_000 +
            (s.toIntOrNull() ?: 0) * 1000 +
            ms
    }
}
