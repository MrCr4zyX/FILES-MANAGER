package com.example.util

import java.io.File
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

data class MultiFileStats(
    val fileCount: Int = 0,
    val folderCount: Int = 0,
    val totalSizeBytes: Long = 0L,
    val allocatedBytes: Long = 0L
)

object MultiFileStatsUtils {
    private const val BLOCK_SIZE_BYTES = 4096L

    /**
     * Rounds a file size up to the nearest filesystem allocation block (4 KB).
     */
    fun allocatedSizeForFile(sizeBytes: Long, blockSizeBytes: Long = BLOCK_SIZE_BYTES): Long {
        if (sizeBytes <= 0L) return 0L
        val safeBlock = blockSizeBytes.coerceAtLeast(1L)
        return ((sizeBytes + safeBlock - 1L) / safeBlock) * safeBlock
    }

    /**
     * Recursively counts files, folders, logical bytes, and allocated bytes on disk
     * for an arbitrary list of selected files/directories.
     */
    fun computeStats(paths: Collection<String>): MultiFileStats {
        var files = 0
        var folders = 0
        var logicalBytes = 0L
        var diskBytes = 0L

        val stack = ArrayDeque<File>()
        paths.asSequence()
            .distinct()
            .map { File(it) }
            .filter { it.exists() }
            .forEach { stack.add(it) }

        while (stack.isNotEmpty()) {
            val current = stack.removeLast()
            if (current.isDirectory) {
                folders++
                current.listFiles()?.forEach { child ->
                    stack.add(child)
                }
            } else {
                files++
                val len = current.length().coerceAtLeast(0L)
                logicalBytes += len
                diskBytes += allocatedSizeForFile(len)
            }
        }
        return MultiFileStats(
            fileCount = files,
            folderCount = folders,
            totalSizeBytes = logicalBytes,
            allocatedBytes = diskBytes
        )
    }

    /**
     * Formats exact byte counts with Vietnamese dot grouping: e.g. `26.596.342 Byte`.
     */
    fun formatExactBytes(bytes: Long): String {
        val symbols = DecimalFormatSymbols(Locale.forLanguageTag("vi-VN")).apply {
            groupingSeparator = '.'
            decimalSeparator = ','
        }
        val df = DecimalFormat("#,###", symbols)
        return "${df.format(bytes.coerceAtLeast(0L))} Byte"
    }

    /**
     * Formats size in MB/KB/GB with Vietnamese comma decimal separator: e.g. `25,36 MB`.
     */
    fun formatSizeVi(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L).toDouble()
        val symbols = DecimalFormatSymbols(Locale.forLanguageTag("vi-VN")).apply {
            groupingSeparator = '.'
            decimalSeparator = ','
        }
        return when {
            safe >= 1024.0 * 1024.0 * 1024.0 -> "${DecimalFormat("0.00", symbols).format(safe / (1024.0 * 1024.0 * 1024.0))} GB"
            safe >= 1024.0 * 1024.0 -> "${DecimalFormat("0.00", symbols).format(safe / (1024.0 * 1024.0))} MB"
            safe >= 1024.0 -> "${DecimalFormat("0.00", symbols).format(safe / 1024.0)} KB"
            else -> "${bytes.coerceAtLeast(0L)} B"
        }
    }
}
