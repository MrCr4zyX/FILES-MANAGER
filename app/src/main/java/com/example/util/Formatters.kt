package com.example.util

import java.io.File
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.log10
import kotlin.math.pow

object Formatters {
    private val sizeUnits = arrayOf("B", "KB", "MB", "GB", "TB")
    private val sizeFormat = object : ThreadLocal<DecimalFormat>() {
        override fun initialValue(): DecimalFormat = DecimalFormat("#,##0.#")
    }
    private val dateTimeFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("dd/MM/yyyy • HH:mm", Locale.getDefault())
    }
    private val shortDateFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("dd/MM/yy", Locale.getDefault())
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val digitGroups = (log10(bytes.toDouble()) / log10(1024.0)).toInt()
            .coerceIn(0, sizeUnits.lastIndex)
        val value = bytes / 1024.0.pow(digitGroups.toDouble())
        val formatter = sizeFormat.get() ?: DecimalFormat("#,##0.#")
        return "${formatter.format(value)} ${sizeUnits[digitGroups]}"
    }

    /**
     * Formats exact file size as `x.xx MB (xxxxxxxx Byte)` (with automatic KB/MB/GB/TB unit).
     */
    fun formatDetailedFileSize(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        if (safe < 1024L) return "$safe B ($safe Byte)"
        val digitGroups = (log10(safe.toDouble()) / log10(1024.0)).toInt()
            .coerceIn(1, sizeUnits.lastIndex)
        val value = safe / 1024.0.pow(digitGroups.toDouble())
        val formattedUnit = String.format(Locale.US, "%.2f %s", value, sizeUnits[digitGroups])
        return "$formattedUnit ($safe Byte)"
    }

    fun formatDateTime(timestampMillis: Long): String {
        if (timestampMillis <= 0L) return "--"
        val formatter = dateTimeFormat.get() ?: SimpleDateFormat("dd/MM/yyyy • HH:mm", Locale.getDefault())
        return formatter.format(Date(timestampMillis))
    }

    fun formatShortDate(timestampMillis: Long): String {
        if (timestampMillis <= 0L) return "--"
        val formatter = shortDateFormat.get() ?: SimpleDateFormat("dd/MM/yy", Locale.getDefault())
        return formatter.format(Date(timestampMillis))
    }

    data class BreadcrumbSegment(
        val label: String,
        val fullPath: String
    )

    fun buildBreadcrumbs(currentPath: String, rootPath: String, rootLabel: String): List<BreadcrumbSegment> {
        if (currentPath.isBlank()) return emptyList()
        val normalizedRoot = File(rootPath).absolutePath
        val normalizedCurrent = File(currentPath).absolutePath

        if (!normalizedCurrent.startsWith(normalizedRoot)) {
            return listOf(BreadcrumbSegment(File(normalizedCurrent).name.ifBlank { normalizedCurrent }, normalizedCurrent))
        }

        val segments = mutableListOf(BreadcrumbSegment(rootLabel, normalizedRoot))
        val relative = normalizedCurrent.removePrefix(normalizedRoot).trimStart(File.separatorChar)
        if (relative.isBlank()) return segments

        var accPath = normalizedRoot
        relative.split(File.separatorChar).filter { it.isNotBlank() }.forEach { part ->
            accPath = "$accPath${File.separator}$part"
            segments.add(BreadcrumbSegment(part, accPath))
        }
        return segments
    }
}
