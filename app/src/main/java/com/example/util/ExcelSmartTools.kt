package com.example.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.File
import java.io.FileOutputStream
import java.text.DecimalFormat
import java.util.Locale

enum class ExcelSortOrder {
    NONE,
    ASCENDING,
    DESCENDING
}

enum class ExcelDedupeMode {
    NONE,
    DUPLICATES_ONLY,
    UNIQUE_ONLY
}

enum class ExcelCustomFilterOp(val labelVi: String) {
    NONE("Không dùng"),
    CONTAINS("Chứa"),
    EQUALS("Bằng"),
    STARTS_WITH("Bắt đầu bằng"),
    NOT_EMPTY("Không trống"),
    EMPTY("Ô trống"),
    GREATER_THAN("Lớn hơn (>)"),
    LESS_THAN("Nhỏ hơn (<)"),
    GREATER_OR_EQUAL("Lớn hơn hoặc bằng (>=)"),
    LESS_OR_EQUAL("Nhỏ hơn hoặc bằng (<=)")
}

data class ExcelColumnFilterConfig(
    val columnIndex: Int = 0,
    val sortOrder: ExcelSortOrder = ExcelSortOrder.NONE,
    val dedupeMode: ExcelDedupeMode = ExcelDedupeMode.NONE,
    val selectedValues: Set<String>? = null, // null = Select All
    val customOp: ExcelCustomFilterOp = ExcelCustomFilterOp.NONE,
    val customOperand: String = ""
) {
    val isActive: Boolean
        get() = sortOrder != ExcelSortOrder.NONE ||
            dedupeMode != ExcelDedupeMode.NONE ||
            selectedValues != null ||
            customOp != ExcelCustomFilterOp.NONE
}

data class IndexedExcelRow(
    val originalRowIndex: Int,
    val cells: List<String>
)

data class ExcelColumnStats(
    val columnName: String,
    val totalCount: Int,
    val nonEmptyCount: Int,
    val uniqueCount: Int,
    val duplicateRowCount: Int,
    val numericCount: Int,
    val sum: Double?,
    val average: Double?,
    val min: Double?,
    val max: Double?
)

object ExcelSmartTools {

    fun parseNumeric(raw: String): Double? {
        val cleaned = raw.trim()
            .replace("₫", "")
            .replace("$", "")
            .replace("%", "")
            .replace(" ", "")
        if (cleaned.isEmpty()) return null
        // Handle both "1,234.56" and "1234.56" cleanly
        val normalized = if (cleaned.contains(',') && cleaned.contains('.')) {
            if (cleaned.lastIndexOf(',') > cleaned.lastIndexOf('.')) {
                cleaned.replace(".", "").replace(',', '.')
            } else {
                cleaned.replace(",", "")
            }
        } else if (cleaned.count { it == ',' } == 1 && cleaned.substringAfter(',').length <= 2) {
            cleaned.replace(',', '.')
        } else {
            cleaned.replace(",", "")
        }
        return normalized.toDoubleOrNull()
    }

    /**
     * Collects distinct values with occurrence counts for [columnIndex] across data rows.
     */
    fun collectDistinctValues(
        rows: List<List<String>>,
        columnIndex: Int,
        hasHeaderRow: Boolean
    ): List<Pair<String, Int>> {
        val dataRows = if (hasHeaderRow && rows.size > 1) rows.drop(1) else rows
        val counts = LinkedHashMap<String, Int>()
        for (row in dataRows) {
            val value = row.getOrNull(columnIndex)?.trim().orEmpty()
            counts[value] = (counts[value] ?: 0) + 1
        }
        return counts.entries.map { it.key to it.value }
    }

    /**
     * Applies value checklist, custom operator, duplicate/unique extraction, and numeric-aware sorting
     * while preserving Row 0 as the header row when [hasHeaderRow] is true.
     */
    fun applyFilterAndSort(
        rows: List<List<String>>,
        config: ExcelColumnFilterConfig,
        hasHeaderRow: Boolean
    ): List<IndexedExcelRow> {
        if (rows.isEmpty()) return emptyList()
        val indexed = rows.mapIndexed { idx, r -> IndexedExcelRow(idx, r) }
        val header = if (hasHeaderRow && indexed.size > 1) listOf(indexed.first()) else emptyList()
        var data = if (hasHeaderRow && indexed.size > 1) indexed.drop(1) else indexed

        if (!config.isActive) return indexed

        val col = config.columnIndex.coerceAtLeast(0)

        // 1. Value checklist filter
        config.selectedValues?.let { allowed ->
            data = data.filter { row ->
                row.cells.getOrNull(col)?.trim().orEmpty() in allowed
            }
        }

        // 2. Custom condition filter
        if (config.customOp != ExcelCustomFilterOp.NONE) {
            val operand = config.customOperand.trim()
            val operandNum = parseNumeric(operand)
            data = data.filter { row ->
                val cell = row.cells.getOrNull(col)?.trim().orEmpty()
                when (config.customOp) {
                    ExcelCustomFilterOp.NONE -> true
                    ExcelCustomFilterOp.CONTAINS -> operand.isEmpty() || cell.contains(operand, ignoreCase = true)
                    ExcelCustomFilterOp.EQUALS -> cell.equals(operand, ignoreCase = true)
                    ExcelCustomFilterOp.STARTS_WITH -> operand.isEmpty() || cell.startsWith(operand, ignoreCase = true)
                    ExcelCustomFilterOp.NOT_EMPTY -> cell.isNotEmpty()
                    ExcelCustomFilterOp.EMPTY -> cell.isEmpty()
                    ExcelCustomFilterOp.GREATER_THAN -> {
                        val n = parseNumeric(cell)
                        n != null && operandNum != null && n > operandNum
                    }
                    ExcelCustomFilterOp.LESS_THAN -> {
                        val n = parseNumeric(cell)
                        n != null && operandNum != null && n < operandNum
                    }
                    ExcelCustomFilterOp.GREATER_OR_EQUAL -> {
                        val n = parseNumeric(cell)
                        n != null && operandNum != null && n >= operandNum
                    }
                    ExcelCustomFilterOp.LESS_OR_EQUAL -> {
                        val n = parseNumeric(cell)
                        n != null && operandNum != null && n <= operandNum
                    }
                }
            }
        }

        // 3. Duplicate / Unique filter
        when (config.dedupeMode) {
            ExcelDedupeMode.NONE -> Unit
            ExcelDedupeMode.DUPLICATES_ONLY -> {
                val freq = HashMap<String, Int>()
                data.forEach { row ->
                    val key = row.cells.getOrNull(col)?.trim().orEmpty().lowercase(Locale.getDefault())
                    freq[key] = (freq[key] ?: 0) + 1
                }
                data = data.filter { row ->
                    val key = row.cells.getOrNull(col)?.trim().orEmpty().lowercase(Locale.getDefault())
                    (freq[key] ?: 0) > 1
                }
            }
            ExcelDedupeMode.UNIQUE_ONLY -> {
                val seen = HashSet<String>()
                data = data.filter { row ->
                    val key = row.cells.getOrNull(col)?.trim().orEmpty().lowercase(Locale.getDefault())
                    seen.add(key)
                }
            }
        }

        // 4. Numeric-aware sorting (empty values always placed last)
        if (config.sortOrder != ExcelSortOrder.NONE) {
            val asc = config.sortOrder == ExcelSortOrder.ASCENDING
            val comparator = Comparator<IndexedExcelRow> { a, b ->
                val va = a.cells.getOrNull(col)?.trim().orEmpty()
                val vb = b.cells.getOrNull(col)?.trim().orEmpty()
                if (va.isEmpty() && vb.isEmpty()) return@Comparator 0
                if (va.isEmpty()) return@Comparator 1
                if (vb.isEmpty()) return@Comparator -1
                val na = parseNumeric(va)
                val nb = parseNumeric(vb)
                val cmp = if (na != null && nb != null) {
                    na.compareTo(nb)
                } else {
                    va.compareTo(vb, ignoreCase = true)
                }
                if (asc) cmp else -cmp
            }
            data = data.sortedWith(comparator)
        }

        return header + data
    }

    /**
     * Computes live column analytics (count, non-empty, unique, duplicates, sum, avg, min, max).
     */
    fun computeColumnStats(
        rows: List<IndexedExcelRow>,
        columnIndex: Int,
        hasHeaderRow: Boolean
    ): ExcelColumnStats {
        val data = if (hasHeaderRow && rows.size > 1) rows.drop(1) else rows
        val colName = DocumentParsers.columnIndexToName(columnIndex)
        var nonEmpty = 0
        val freq = HashMap<String, Int>()
        val numbers = mutableListOf<Double>()

        for (row in data) {
            val raw = row.cells.getOrNull(columnIndex)?.trim().orEmpty()
            if (raw.isNotEmpty()) {
                nonEmpty++
                val key = raw.lowercase(Locale.getDefault())
                freq[key] = (freq[key] ?: 0) + 1
                parseNumeric(raw)?.let { numbers.add(it) }
            }
        }
        val duplicateRows = freq.values.filter { it > 1 }.sum()
        val sumVal = if (numbers.isNotEmpty()) numbers.sum() else null
        return ExcelColumnStats(
            columnName = colName,
            totalCount = data.size,
            nonEmptyCount = nonEmpty,
            uniqueCount = freq.size,
            duplicateRowCount = duplicateRows,
            numericCount = numbers.size,
            sum = sumVal,
            average = sumVal?.div(numbers.size),
            min = numbers.minOrNull(),
            max = numbers.maxOrNull()
        )
    }

    fun formatStatNumber(value: Double?): String {
        if (value == null || value.isNaN() || value.isInfinite()) return "--"
        return DecimalFormat("#,##0.##").format(value)
    }

    /**
     * Exports currently visible/filtered rows to an RFC-4180 CSV file next to [sourceFile].
     */
    fun exportToCsv(
        sourceFile: File,
        sheetName: String,
        rows: List<IndexedExcelRow>
    ): Result<File> = runCatching {
        val outFile = buildExportFile(sourceFile, sheetName, "csv")
        val sb = StringBuilder()
        for (row in rows) {
            sb.append(
                row.cells.joinToString(",") { cell ->
                    val needsQuote = cell.contains(',') || cell.contains('"') || cell.contains('\n')
                    if (needsQuote) "\"${cell.replace("\"", "\"\"")}\"" else cell
                }
            )
            sb.append('\n')
        }
        outFile.writeText(sb.toString(), Charsets.UTF_8)
        outFile
    }

    /**
     * Exports currently visible/filtered rows to a clean multi-page A4 landscape PDF next to [sourceFile].
     */
    fun exportToPdf(
        sourceFile: File,
        sheetName: String,
        rows: List<IndexedExcelRow>,
        maxCols: Int
    ): Result<File> = runCatching {
        val outFile = buildExportFile(sourceFile, sheetName, "pdf")
        val pageW = 842
        val pageH = 595
        val margin = 28f
        val cols = maxCols.coerceIn(1, 12)
        val colW = (pageW - margin * 2f) / cols
        val rowH = 22f
        val headerH = 28f
        val usableH = pageH - margin * 2f - headerH
        val rowsPerPage = (usableH / rowH).toInt().coerceAtLeast(1)

        val pdf = PdfDocument()
        try {
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 23, 42)
                textSize = 12f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(30, 41, 59)
                textSize = 9.5f
            }
            val headerCellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 23, 42)
                textSize = 9.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val borderPaint = Paint().apply {
                color = Color.rgb(203, 213, 225)
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
            }
            val headerBgPaint = Paint().apply {
                color = Color.rgb(226, 232, 240)
                style = Paint.Style.FILL
            }
            val zebraBgPaint = Paint().apply {
                color = Color.rgb(248, 250, 252)
                style = Paint.Style.FILL
            }

            val totalPages = ((rows.size + rowsPerPage - 1) / rowsPerPage).coerceAtLeast(1)
            for (p in 0 until totalPages) {
                val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, p + 1).create()
                val page = pdf.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                canvas.drawText(
                    "${sourceFile.nameWithoutExtension} • $sheetName (Trang ${p + 1}/$totalPages)",
                    margin,
                    margin + 14f,
                    titlePaint
                )

                val startIdx = p * rowsPerPage
                val endIdx = minOf(rows.size, startIdx + rowsPerPage)
                var y = margin + headerH

                for (rIdx in startIdx until endIdx) {
                    val row = rows[rIdx]
                    val isFirst = rIdx == 0
                    if (isFirst) {
                        canvas.drawRect(margin, y, margin + colW * cols, y + rowH, headerBgPaint)
                    } else if (rIdx % 2 == 1) {
                        canvas.drawRect(margin, y, margin + colW * cols, y + rowH, zebraBgPaint)
                    }
                    for (c in 0 until cols) {
                        val x = margin + c * colW
                        canvas.drawRect(x, y, x + colW, y + rowH, borderPaint)
                        val text = row.cells.getOrNull(c).orEmpty()
                        val paint = if (isFirst) headerCellPaint else cellPaint
                        val clipped = ellipsizeForWidth(text, paint, colW - 8f)
                        canvas.drawText(clipped, x + 4f, y + rowH - 6f, paint)
                    }
                    y += rowH
                }
                pdf.finishPage(page)
            }

            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        outFile
    }

    /**
     * Exports currently visible/filtered rows (up to first 120 rows × 12 cols) to a crisp PNG snapshot.
     */
    fun exportToPng(
        sourceFile: File,
        sheetName: String,
        rows: List<IndexedExcelRow>,
        maxCols: Int
    ): Result<File> = runCatching {
        val outFile = buildExportFile(sourceFile, sheetName, "png")
        val cols = maxCols.coerceIn(1, 12)
        val previewRows = rows.take(120)
        val colW = 160
        val rowH = 44
        val pad = 28
        val titleH = 48
        val width = (pad * 2 + cols * colW).coerceAtMost(2400)
        val height = (pad * 2 + titleH + previewRows.size.coerceAtLeast(1) * rowH).coerceAtMost(6000)

        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 23, 42)
                textSize = 24f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 23, 42)
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(30, 41, 59)
                textSize = 17f
            }
            val borderPaint = Paint().apply {
                color = Color.rgb(203, 213, 225)
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
            }
            val headerBg = Paint().apply { color = Color.rgb(226, 232, 240) }
            val zebraBg = Paint().apply { color = Color.rgb(248, 250, 252) }

            canvas.drawText("${sourceFile.nameWithoutExtension} — $sheetName", pad.toFloat(), pad + 28f, titlePaint)

            val actualColW = (width - pad * 2f) / cols
            var y = (pad + titleH).toFloat()
            previewRows.forEachIndexed { idx, row ->
                if (idx == 0) {
                    canvas.drawRect(pad.toFloat(), y, pad + actualColW * cols, y + rowH, headerBg)
                } else if (idx % 2 == 1) {
                    canvas.drawRect(pad.toFloat(), y, pad + actualColW * cols, y + rowH, zebraBg)
                }
                for (c in 0 until cols) {
                    val x = pad + c * actualColW
                    canvas.drawRect(x, y, x + actualColW, y + rowH, borderPaint)
                    val p = if (idx == 0) headerPaint else cellPaint
                    val clipped = ellipsizeForWidth(row.cells.getOrNull(c).orEmpty(), p, actualColW - 14f)
                    canvas.drawText(clipped, x + 7f, y + rowH - 14f, p)
                }
                y += rowH
            }

            FileOutputStream(outFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
                out.flush()
            }
        } finally {
            if (!bmp.isRecycled) bmp.recycle()
        }
        outFile
    }

    private fun buildExportFile(sourceFile: File, sheetName: String, ext: String): File {
        val safeSheet = sheetName.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(24).ifBlank { "sheet" }
        val base = "${sourceFile.nameWithoutExtension}_${safeSheet}"
        val parent = sourceFile.parentFile ?: File(".")
        var candidate = File(parent, "$base.$ext")
        var counter = 1
        while (candidate.exists()) {
            candidate = File(parent, "${base}_$counter.$ext")
            counter++
        }
        return candidate
    }

    private fun ellipsizeForWidth(text: String, paint: Paint, maxWidth: Float): String {
        if (text.isEmpty() || maxWidth <= 8f) return ""
        val singleLine = text.replace('\n', ' ').trim()
        if (paint.measureText(singleLine) <= maxWidth) return singleLine
        val ellipsis = "…"
        val ellW = paint.measureText(ellipsis)
        val count = paint.breakText(singleLine, true, (maxWidth - ellW).coerceAtLeast(1f), null)
        return singleLine.take(count) + ellipsis
    }
}
