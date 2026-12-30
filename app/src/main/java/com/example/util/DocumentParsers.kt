package com.example.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.nio.charset.Charset
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipFile
import kotlin.math.max
import kotlin.math.min

data class WordSpanStyle(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strike: Boolean = false,
    val colorRgb: Int? = null
)

enum class WordTextAlign {
    START,
    CENTER,
    END,
    JUSTIFY
}

sealed interface WordBlock {
    data class Paragraph(
        val spans: List<WordSpanStyle>,
        val headingLevel: Int = 0,
        val isListItem: Boolean = false,
        val listBullet: String = "• ",
        val align: WordTextAlign = WordTextAlign.START
    ) : WordBlock

    data class Table(
        val rows: List<List<String>>
    ) : WordBlock

    data class EmbeddedImage(
        val bitmap: Bitmap,
        val label: String
    ) : WordBlock
}

data class WordDocumentContent(
    val blocks: List<WordBlock>,
    val wordCount: Int,
    val paragraphCount: Int,
    val warningMessage: String? = null
)

data class SpreadsheetSheet(
    val name: String,
    val rows: List<List<String>>,
    val maxCols: Int
)

data class SpreadsheetWorkbook(
    val sheets: List<SpreadsheetSheet>,
    val warningMessage: String? = null
)

class LegacyFileTooLargeException(message: String) : IllegalStateException(message)

object DocumentParsers {

    const val MAX_LEGACY_FILE_BYTES = 20L * 1024L * 1024L
    private const val MAX_EXCEL_ROWS = 4000
    private const val MAX_EXCEL_COLS = 80
    private const val MAX_WORD_IMAGE_DIM = 1080

    internal fun ensureLegacyFileWithinLimit(file: File, fallbackExt: String) {
        val sizeBytes = file.length()
        if (sizeBytes > MAX_LEGACY_FILE_BYTES) {
            val extLabel = file.extension.lowercase(Locale.ROOT).ifBlank { fallbackExt }
            val sizeLabel = Formatters.formatFileSize(sizeBytes)
            throw LegacyFileTooLargeException(
                "Tệp .$extLabel có dung lượng $sizeLabel, vượt quá giới hạn xem trực tiếp 20 MB. Vui lòng mở bằng ứng dụng khác."
            )
        }
    }

    internal fun ensurePreviewArchiveWithinLimit(zip: ZipFile) {
        var bytes = 0L
        require(zip.size() <= 20_000) { "Tài liệu có quá nhiều thành phần; hãy mở bằng ứng dụng chuyên dụng." }
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val entry = entries.nextElement()
            if (entry.isDirectory) continue
            require(entry.size >= 0L && entry.size <= 128L * 1024 * 1024 &&
                entry.size <= 256L * 1024 * 1024 - bytes) {
                "Tài liệu quá lớn để xem trực tiếp; hãy mở bằng ứng dụng chuyên dụng."
            }
            bytes += entry.size
        }
    }

    fun parseWordDocument(file: File): WordDocumentContent {
        val ext = file.extension.lowercase(Locale.ROOT)
        return when (ext) {
            "docx" -> parseDocx(file)
            "odt" -> parseOdt(file)
            "rtf" -> parseRtf(file)
            "doc" -> parseLegacyDoc(file)
            else -> parseLegacyDoc(file)
        }
    }

    fun parseSpreadsheetDocument(file: File): SpreadsheetWorkbook {
        val ext = file.extension.lowercase(Locale.ROOT)
        return when (ext) {
            "xlsx" -> parseXlsx(file)
            "ods" -> parseOds(file)
            "csv", "tsv" -> parseCsv(file, forceTab = ext == "tsv")
            "xls" -> parseLegacyXls(file)
            else -> parseCsv(file, forceTab = false)
        }
    }

    // ------------------------------------------------------------------------
    // DOCX
    // ------------------------------------------------------------------------

    private fun parseDocx(file: File): WordDocumentContent {
        val blocks = mutableListOf<WordBlock>()
        ZipFile(file).use { zip ->
            ensurePreviewArchiveWithinLimit(zip)
            val docEntry = zip.getEntry("word/document.xml")
                ?: throw IllegalStateException("Tệp DOCX thiếu nội dung word/document.xml.")

            val relMap = zip.getEntry("word/_rels/document.xml.rels")?.let { entry ->
                zip.getInputStream(entry).use { parseRelationships(it) }
            } ?: emptyMap()

            val loadedImages = mutableSetOf<String>()

            zip.getInputStream(docEntry).use { stream ->
                val parser = newXmlParser(stream)
                var event = parser.eventType

                var inTable = false
                var inTableRow = false
                var inTableCell = false
                val currentTableRows = mutableListOf<List<String>>()
                var currentRow = mutableListOf<String>()
                val currentCellText = StringBuilder()

                var inParagraph = false
                var headingLevel = 0
                var isListItem = false
                var align = WordTextAlign.START
                val paragraphSpans = mutableListOf<WordSpanStyle>()

                var inRun = false
                var runBold = false
                var runItalic = false
                var runUnderline = false
                var runStrike = false
                var runColor: Int? = null
                val runText = StringBuilder()

                while (event != XmlPullParser.END_DOCUMENT) {
                    val tag = localName(parser.name)
                    when (event) {
                        XmlPullParser.START_TAG -> {
                            when (tag) {
                                "tbl" -> if (!inTable) {
                                    inTable = true
                                    currentTableRows.clear()
                                }
                                "tr" -> if (inTable) {
                                    inTableRow = true
                                    currentRow = mutableListOf()
                                }
                                "tc" -> if (inTableRow) {
                                    inTableCell = true
                                    currentCellText.clear()
                                }
                                "p" -> if (!inTableCell) {
                                    inParagraph = true
                                    headingLevel = 0
                                    isListItem = false
                                    align = WordTextAlign.START
                                    paragraphSpans.clear()
                                }
                                "pStyle" -> if (inParagraph && !inTableCell) {
                                    val styleVal = attrValue(parser, "val").orEmpty()
                                    headingLevel = detectHeadingLevel(styleVal)
                                }
                                "numPr" -> if (inParagraph && !inTableCell) {
                                    isListItem = true
                                }
                                "jc" -> if (inParagraph && !inTableCell) {
                                    align = when (attrValue(parser, "val")?.lowercase(Locale.ROOT)) {
                                        "center" -> WordTextAlign.CENTER
                                        "right", "end" -> WordTextAlign.END
                                        "both", "distribute" -> WordTextAlign.JUSTIFY
                                        else -> WordTextAlign.START
                                    }
                                }
                                "r" -> {
                                    inRun = true
                                    runBold = false
                                    runItalic = false
                                    runUnderline = false
                                    runStrike = false
                                    runColor = null
                                    runText.clear()
                                }
                                "b" -> if (inRun) {
                                    val v = attrValue(parser, "val")
                                    runBold = v == null || (v != "0" && !v.equals("false", true))
                                }
                                "i" -> if (inRun) {
                                    val v = attrValue(parser, "val")
                                    runItalic = v == null || (v != "0" && !v.equals("false", true))
                                }
                                "u" -> if (inRun) {
                                    val v = attrValue(parser, "val")
                                    runUnderline = v == null || !v.equals("none", true)
                                }
                                "strike", "dstrike" -> if (inRun) {
                                    val v = attrValue(parser, "val")
                                    runStrike = v == null || (v != "0" && !v.equals("false", true))
                                }
                                "color" -> if (inRun) {
                                    val hex = attrValue(parser, "val")
                                    if (!hex.isNullOrBlank() && !hex.equals("auto", true)) {
                                        runColor = hex.toLongOrNull(16)?.let { (0xFF000000L or it).toInt() }
                                    }
                                }
                                "t", "delText" -> if (inRun) {
                                    val textChunk = parser.nextText()
                                    if (inTableCell) {
                                        currentCellText.append(textChunk)
                                    } else {
                                        runText.append(textChunk)
                                    }
                                }
                                "tab" -> if (inRun) {
                                    if (inTableCell) currentCellText.append("  ") else runText.append("    ")
                                }
                                "br" -> if (inRun) {
                                    if (inTableCell) currentCellText.append("\n") else runText.append("\n")
                                }
                                "blip" -> if (!inTableCell) {
                                    val rId = attrValue(parser, "embed") ?: attrValue(parser, "link")
                                    val relTarget = rId?.let { relMap[it] }
                                    if (!relTarget.isNullOrBlank() && loadedImages.add(relTarget)) {
                                        val normalizedPath = if (relTarget.startsWith("/")) {
                                            relTarget.trimStart('/')
                                        } else if (relTarget.startsWith("word/")) {
                                            relTarget
                                        } else {
                                            "word/${relTarget.removePrefix("./")}"
                                        }
                                        zip.getEntry(normalizedPath)?.let { imgEntry ->
                                            decodeSampledBitmap(zip, imgEntry.name)?.let { bmp ->
                                                blocks.add(
                                                    WordBlock.EmbeddedImage(
                                                        bitmap = bmp,
                                                        label = normalizedPath.substringAfterLast('/')
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        XmlPullParser.END_TAG -> {
                            when (tag) {
                                "r" -> {
                                    if (inRun && !inTableCell && runText.isNotEmpty()) {
                                        paragraphSpans.add(
                                            WordSpanStyle(
                                                text = runText.toString(),
                                                bold = runBold,
                                                italic = runItalic,
                                                underline = runUnderline,
                                                strike = runStrike,
                                                colorRgb = runColor
                                            )
                                        )
                                    }
                                    inRun = false
                                }
                                "p" -> {
                                    if (inTableCell) {
                                        if (currentCellText.isNotEmpty() && !currentCellText.endsWith("\n")) {
                                            currentCellText.append("\n")
                                        }
                                    } else if (inParagraph) {
                                        if (paragraphSpans.isNotEmpty()) {
                                            blocks.add(
                                                WordBlock.Paragraph(
                                                    spans = mergeAdjacentSpans(paragraphSpans),
                                                    headingLevel = headingLevel,
                                                    isListItem = isListItem,
                                                    align = align
                                                )
                                            )
                                        }
                                        inParagraph = false
                                    }
                                }
                                "tc" -> if (inTableCell) {
                                    currentRow.add(currentCellText.toString().trim())
                                    inTableCell = false
                                }
                                "tr" -> if (inTableRow) {
                                    if (currentRow.isNotEmpty()) {
                                        currentTableRows.add(currentRow.toList())
                                    }
                                    inTableRow = false
                                }
                                "tbl" -> if (inTable) {
                                    if (currentTableRows.isNotEmpty()) {
                                        blocks.add(WordBlock.Table(normalizeTable(currentTableRows)))
                                    }
                                    inTable = false
                                }
                            }
                        }
                    }
                    event = parser.next()
                }
            }
        }
        return summarizeWordBlocks(blocks)
    }

    // ------------------------------------------------------------------------
    // ODT
    // ------------------------------------------------------------------------

    private fun parseOdt(file: File): WordDocumentContent {
        val blocks = mutableListOf<WordBlock>()
        ZipFile(file).use { zip ->
            ensurePreviewArchiveWithinLimit(zip)
            val contentEntry = zip.getEntry("content.xml")
                ?: throw IllegalStateException("Tệp ODT thiếu content.xml.")
            zip.getInputStream(contentEntry).use { stream ->
                val parser = newXmlParser(stream)
                var event = parser.eventType
                var inParagraph = false
                var headingLevel = 0
                var inListItem = false
                var inTable = false
                var inRow = false
                var inCell = false
                val tableRows = mutableListOf<List<String>>()
                var currentRow = mutableListOf<String>()
                val cellText = StringBuilder()
                val paraText = StringBuilder()

                while (event != XmlPullParser.END_DOCUMENT) {
                    val tag = localName(parser.name)
                    when (event) {
                        XmlPullParser.START_TAG -> when (tag) {
                            "table" -> {
                                inTable = true
                                tableRows.clear()
                            }
                            "table-row" -> if (inTable) {
                                inRow = true
                                currentRow = mutableListOf()
                            }
                            "table-cell" -> if (inRow) {
                                inCell = true
                                cellText.clear()
                            }
                            "list-item" -> inListItem = true
                            "h" -> if (!inCell) {
                                inParagraph = true
                                headingLevel = (attrValue(parser, "outline-level")?.toIntOrNull() ?: 1).coerceIn(1, 3)
                                paraText.clear()
                            }
                            "p" -> if (!inCell) {
                                inParagraph = true
                                headingLevel = 0
                                paraText.clear()
                            }
                            "tab" -> if (inCell) cellText.append("  ") else if (inParagraph) paraText.append("    ")
                            "line-break" -> if (inCell) cellText.append("\n") else if (inParagraph) paraText.append("\n")
                            "s" -> {
                                val count = (attrValue(parser, "c")?.toIntOrNull() ?: 1).coerceIn(1, 16)
                                repeat(count) {
                                    if (inCell) cellText.append(' ') else if (inParagraph) paraText.append(' ')
                                }
                            }
                        }

                        XmlPullParser.TEXT -> {
                            val txt = parser.text ?: ""
                            if (inCell) cellText.append(txt)
                            else if (inParagraph) paraText.append(txt)
                        }

                        XmlPullParser.END_TAG -> when (tag) {
                            "h", "p" -> {
                                if (inCell) {
                                    if (cellText.isNotEmpty() && !cellText.endsWith("\n")) cellText.append("\n")
                                } else if (inParagraph) {
                                    val text = paraText.toString().trim()
                                    if (text.isNotEmpty()) {
                                        blocks.add(
                                            WordBlock.Paragraph(
                                                spans = listOf(WordSpanStyle(text, bold = headingLevel > 0)),
                                                headingLevel = headingLevel,
                                                isListItem = inListItem
                                            )
                                        )
                                    }
                                    inParagraph = false
                                }
                            }
                            "list-item" -> inListItem = false
                            "table-cell" -> if (inCell) {
                                currentRow.add(cellText.toString().trim())
                                inCell = false
                            }
                            "table-row" -> if (inRow) {
                                if (currentRow.isNotEmpty()) tableRows.add(currentRow.toList())
                                inRow = false
                            }
                            "table" -> if (inTable) {
                                if (tableRows.isNotEmpty()) blocks.add(WordBlock.Table(normalizeTable(tableRows)))
                                inTable = false
                            }
                        }
                    }
                    event = parser.next()
                }
            }
        }
        return summarizeWordBlocks(blocks)
    }

    // ------------------------------------------------------------------------
    // RTF
    // ------------------------------------------------------------------------

    private fun parseRtf(file: File): WordDocumentContent {
        ensureLegacyFileWithinLimit(file, "rtf")
        val raw = file.readText(Charsets.ISO_8859_1)
        val out = StringBuilder()
        var i = 0
        var depth = 0
        var skipDepth = Int.MAX_VALUE
        val skipGroups = setOf("fonttbl", "colortbl", "stylesheet", "info", "pict", "object", "header", "footer", "themedata")

        while (i < raw.length) {
            val ch = raw[i]
            when (ch) {
                '{' -> {
                    depth++
                    i++
                }
                '}' -> {
                    if (depth == skipDepth) skipDepth = Int.MAX_VALUE
                    depth = (depth - 1).coerceAtLeast(0)
                    i++
                }
                '\\' -> {
                    i++
                    if (i >= raw.length) break
                    val next = raw[i]
                    when (next) {
                        '\\', '{', '}' -> {
                            if (depth < skipDepth) out.append(next)
                            i++
                        }
                        '\'' -> {
                            if (i + 2 < raw.length) {
                                val hex = raw.substring(i + 1, i + 3)
                                val byteVal = hex.toIntOrNull(16)
                                if (byteVal != null && depth < skipDepth) {
                                    out.append(byteArrayOf(byteVal.toByte()).toString(Charset.forName("windows-1252")))
                                }
                                i += 3
                            } else {
                                i++
                            }
                        }
                        '*' -> {
                            skipDepth = min(skipDepth, depth)
                            i++
                        }
                        '\r', '\n' -> {
                            if (depth < skipDepth) out.append('\n')
                            i++
                        }
                        else -> {
                            val wordStart = i
                            while (i < raw.length && raw[i].isLetter()) i++
                            val word = raw.substring(wordStart, i)
                            val paramStart = i
                            if (i < raw.length && (raw[i] == '-' || raw[i].isDigit())) {
                                if (raw[i] == '-') i++
                                while (i < raw.length && raw[i].isDigit()) i++
                            }
                            val param = raw.substring(paramStart, i).toIntOrNull()
                            if (i < raw.length && raw[i] == ' ') i++

                            if (word in skipGroups) {
                                skipDepth = min(skipDepth, depth)
                            } else if (depth < skipDepth) {
                                when (word) {
                                    "par", "line" -> out.append('\n')
                                    "tab" -> out.append("    ")
                                    "emdash" -> out.append("—")
                                    "endash" -> out.append("–")
                                    "u" -> {
                                        if (param != null) {
                                            val code = if (param < 0) param + 65536 else param
                                            out.append(code.toChar())
                                            if (i < raw.length && raw[i] == '?') i++
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                '\r', '\n' -> i++
                else -> {
                    if (depth < skipDepth) out.append(ch)
                    i++
                }
            }
        }

        val blocks = out.toString()
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { line -> WordBlock.Paragraph(spans = listOf(WordSpanStyle(line))) }

        return summarizeWordBlocks(blocks)
    }

    // ------------------------------------------------------------------------
    // Legacy .DOC (Best-effort readable text extraction without native libs)
    // ------------------------------------------------------------------------

    private fun parseLegacyDoc(file: File): WordDocumentContent {
        ensureLegacyFileWithinLimit(file, "doc")
        val bytes = file.readBytes()
        val utf16Matches = Regex("[\\p{L}\\p{N}\\p{P}\\p{Zs}\\r\\n]{8,}")
            .findAll(extractUtf16LeText(bytes))
            .map { it.value.trim() }
            .filter { it.count { c -> c.isLetterOrDigit() } >= 5 }
            .toList()

        val candidates = if (utf16Matches.size >= 3) {
            utf16Matches
        } else {
            val latin = bytes.toString(Charset.forName("windows-1252"))
            Regex("[\\x20-\\x7E\\xA0-\\xFF\\r\\n]{12,}")
                .findAll(latin)
                .map { it.value.trim() }
                .filter { line ->
                    val alpha = line.count { it.isLetter() }
                    alpha >= 6 && !line.contains("Microsoft Word", ignoreCase = true) && !line.contains("Root Entry")
                }
                .toList()
        }

        val blocks = candidates
            .flatMap { it.split('\r', '\n') }
            .map { it.trim() }
            .filter { it.length >= 2 }
            .distinct()
            .take(1500)
            .map { line -> WordBlock.Paragraph(spans = listOf(WordSpanStyle(line))) }

        val warning = "Tệp .doc định dạng nhị phân cũ — hiển thị văn bản trích xuất. Dùng \"Mở bằng ứng dụng ngoài\" nếu cần giữ nguyên bố cục."
        return summarizeWordBlocks(blocks, warningMessage = warning)
    }

    // ------------------------------------------------------------------------
    // XLSX
    // ------------------------------------------------------------------------

    private fun parseXlsx(file: File): SpreadsheetWorkbook {
        val sheets = mutableListOf<SpreadsheetSheet>()
        var truncatedNotice: String? = null

        ZipFile(file).use { zip ->
            ensurePreviewArchiveWithinLimit(zip)
            val sharedStrings = zip.getEntry("xl/sharedStrings.xml")?.let { entry ->
                zip.getInputStream(entry).buffered(64 * 1024).use { parseSharedStrings(it) }
            } ?: emptyList()

            val dateStyleIndices = zip.getEntry("xl/styles.xml")?.let { entry ->
                zip.getInputStream(entry).buffered(64 * 1024).use { parseXlsxDateStyleIndices(it) }
            } ?: emptySet()

            val rels = zip.getEntry("xl/_rels/workbook.xml.rels")?.let { entry ->
                zip.getInputStream(entry).buffered(32 * 1024).use { parseRelationships(it) }
            } ?: emptyMap()

            val sheetMetaList = zip.getEntry("xl/workbook.xml")?.let { entry ->
                zip.getInputStream(entry).buffered(32 * 1024).use { parseWorkbookSheets(it, rels) }
            } ?: emptyList()

            val targets = if (sheetMetaList.isNotEmpty()) {
                sheetMetaList
            } else {
                zip.entries().asSequence()
                    .filter { it.name.startsWith("xl/worksheets/sheet") && it.name.endsWith(".xml") }
                    .sortedBy { it.name }
                    .mapIndexed { idx, entry -> "Trang tính ${idx + 1}" to entry.name }
                    .toList()
            }

            for ((sheetName, targetPath) in targets) {
                val entry = zip.getEntry(targetPath) ?: continue
                val (rows, maxCols, wasTruncated) = zip.getInputStream(entry).buffered(64 * 1024).use { stream ->
                    parseXlsxSheet(stream, sharedStrings, dateStyleIndices)
                }
                if (wasTruncated) {
                    truncatedNotice = "Bảng tính lớn được giới hạn hiển thị tối đa $MAX_EXCEL_ROWS dòng và $MAX_EXCEL_COLS cột mỗi trang tính."
                }
                sheets.add(SpreadsheetSheet(name = sheetName, rows = rows, maxCols = maxCols))
            }
        }

        if (sheets.isEmpty()) {
            sheets.add(SpreadsheetSheet(name = "Sheet1", rows = emptyList(), maxCols = 0))
        }
        return SpreadsheetWorkbook(sheets = sheets, warningMessage = truncatedNotice)
    }

    private fun parseSharedStrings(stream: InputStream): List<String> {
        val list = mutableListOf<String>()
        val parser = newXmlParser(stream)
        var event = parser.eventType
        var inSi = false
        var totalChars = 0L
        val sb = StringBuilder()

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (localName(parser.name)) {
                        "si" -> {
                            inSi = true
                            sb.clear()
                        }
                        "t" -> if (inSi) {
                            sb.append(parser.nextText())
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (localName(parser.name) == "si" && inSi) {
                        totalChars += sb.length
                        require(list.size < 200_000 && totalChars <= 16_000_000L) {
                            "Bảng tính có quá nhiều chuỗi; hãy mở bằng ứng dụng chuyên dụng."
                        }
                        list.add(sb.toString())
                        inSi = false
                    }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseXlsxDateStyleIndices(stream: InputStream): Set<Int> {
        val customDateFmtIds = mutableSetOf<Int>()
        val dateStyleIndices = mutableSetOf<Int>()
        val parser = newXmlParser(stream)
        var event = parser.eventType
        var inCellXfs = false
        var xfIndex = 0

        val builtInDateIds = setOf(14, 15, 16, 17, 18, 19, 20, 21, 22, 45, 46, 47)

        while (event != XmlPullParser.END_DOCUMENT) {
            val tag = localName(parser.name)
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (tag) {
                        "numFmt" -> {
                            val id = attrValue(parser, "numFmtId")?.toIntOrNull()
                            val code = attrValue(parser, "formatCode")?.lowercase(Locale.ROOT).orEmpty()
                            if (id != null && (code.contains('y') || code.contains('d')) && !code.contains("red")) {
                                customDateFmtIds.add(id)
                            }
                        }
                        "cellXfs" -> {
                            inCellXfs = true
                            xfIndex = 0
                        }
                        "xf" -> if (inCellXfs) {
                            val numFmtId = attrValue(parser, "numFmtId")?.toIntOrNull()
                            if (numFmtId != null && (numFmtId in builtInDateIds || numFmtId in customDateFmtIds)) {
                                dateStyleIndices.add(xfIndex)
                            }
                            xfIndex++
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (tag == "cellXfs") inCellXfs = false
                }
            }
            event = parser.next()
        }
        return dateStyleIndices
    }

    private fun parseWorkbookSheets(
        stream: InputStream,
        rels: Map<String, String>
    ): List<Pair<String, String>> {
        val result = mutableListOf<Pair<String, String>>()
        val parser = newXmlParser(stream)
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && localName(parser.name) == "sheet") {
                val name = attrValue(parser, "name") ?: "Sheet"
                val rId = attrValue(parser, "id")
                val target = rId?.let { rels[it] }
                if (!target.isNullOrBlank()) {
                    val normalized = when {
                        target.startsWith("/") -> target.trimStart('/')
                        target.startsWith("xl/") -> target
                        else -> "xl/${target.removePrefix("./")}"
                    }
                    result.add(name to normalized)
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun parseXlsxSheet(
        stream: InputStream,
        sharedStrings: List<String>,
        dateStyleIndices: Set<Int>
    ): Triple<List<List<String>>, Int, Boolean> {
        val parser = newXmlParser(stream)
        var event = parser.eventType
        val rowArrays = arrayOfNulls<Array<String?>?>(MAX_EXCEL_ROWS)
        var maxRowSeen = -1
        var maxColSeen = -1
        var truncated = false

        var currentRowIdx = -1
        var currentColIdx = -1
        var cellType: String? = null
        var cellStyleIdx: Int? = null
        var cellValText: String? = null
        var inlineStrText: StringBuilder? = null
        var formulaText: String? = null
        var inInlineStr = false

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (localName(parser.name)) {
                        "row" -> {
                            val r = attrValue(parser, "r")?.toIntOrNull()
                            currentRowIdx = if (r != null) r - 1 else (maxRowSeen + 1)
                            if (currentRowIdx >= MAX_EXCEL_ROWS) {
                                truncated = true
                                break
                            }
                            currentColIdx = -1
                        }
                        "c" -> if (currentRowIdx in 0 until MAX_EXCEL_ROWS) {
                            val ref = attrValue(parser, "r")
                            currentColIdx = if (!ref.isNullOrBlank()) parseColumnIndex(ref) else (currentColIdx + 1)
                            if (currentColIdx >= MAX_EXCEL_COLS) truncated = true
                            cellType = attrValue(parser, "t")
                            cellStyleIdx = attrValue(parser, "s")?.toIntOrNull()
                            cellValText = null
                            inlineStrText = null
                            formulaText = null
                            inInlineStr = false
                        }
                        "is" -> if (currentRowIdx in 0 until MAX_EXCEL_ROWS) {
                            inInlineStr = true
                            inlineStrText = StringBuilder()
                        }
                        "t" -> if (inInlineStr) {
                            inlineStrText?.append(parser.nextText())
                        }
                        "v" -> if (currentRowIdx in 0 until MAX_EXCEL_ROWS) {
                            cellValText = parser.nextText()
                        }
                        "f" -> if (currentRowIdx in 0 until MAX_EXCEL_ROWS) {
                            formulaText = parser.nextText()
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (localName(parser.name)) {
                        "is" -> inInlineStr = false
                        "c" -> {
                            if (currentRowIdx in 0 until MAX_EXCEL_ROWS && currentColIdx in 0 until MAX_EXCEL_COLS) {
                                val resolved = resolveXlsxCellValue(
                                    cellType = cellType,
                                    styleIdx = cellStyleIdx,
                                    rawValue = cellValText,
                                    inlineValue = inlineStrText?.toString(),
                                    formula = formulaText,
                                    sharedStrings = sharedStrings,
                                    dateStyleIndices = dateStyleIndices
                                )
                                if (resolved.isNotEmpty()) {
                                    val arr = rowArrays[currentRowIdx] ?: arrayOfNulls<String?>(MAX_EXCEL_COLS).also {
                                        rowArrays[currentRowIdx] = it
                                    }
                                    arr[currentColIdx] = resolved
                                    if (currentRowIdx > maxRowSeen) maxRowSeen = currentRowIdx
                                    if (currentColIdx > maxColSeen) maxColSeen = currentColIdx
                                }
                            }
                        }
                    }
                }
            }
            event = parser.next()
        }

        if (maxRowSeen < 0 || maxColSeen < 0) {
            return Triple(emptyList(), 0, truncated)
        }

        val colCount = (maxColSeen + 1).coerceAtMost(MAX_EXCEL_COLS)
        val emptyRow = List(colCount) { "" }
        val denseRows = ArrayList<List<String>>(maxRowSeen + 1)
        for (r in 0..maxRowSeen) {
            val arr = rowArrays[r]
            if (arr == null) {
                denseRows.add(emptyRow)
            } else {
                denseRows.add(List(colCount) { c -> arr[c].orEmpty() })
            }
        }
        return Triple(denseRows, colCount, truncated)
    }

    private fun resolveXlsxCellValue(
        cellType: String?,
        styleIdx: Int?,
        rawValue: String?,
        inlineValue: String?,
        formula: String?,
        sharedStrings: List<String>,
        dateStyleIndices: Set<Int>
    ): String {
        if (!inlineValue.isNullOrEmpty()) return inlineValue
        if (rawValue == null) return if (!formula.isNullOrBlank()) "=$formula" else ""
        return when (cellType) {
            "s" -> {
                val idx = rawValue.toIntOrNull()
                if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else rawValue
            }
            "b" -> if (rawValue == "1" || rawValue.equals("true", true)) "TRUE" else "FALSE"
            "str", "inlineStr", "e" -> rawValue
            else -> {
                val num = rawValue.toDoubleOrNull()
                if (num != null && styleIdx != null && styleIdx in dateStyleIndices && num in 1.0..2958465.0) {
                    formatExcelSerialDate(num)
                } else if (num != null) {
                    formatExcelNumber(num, rawValue)
                } else {
                    rawValue
                }
            }
        }
    }

    // ------------------------------------------------------------------------
    // ODS & CSV & Legacy XLS
    // ------------------------------------------------------------------------

    private fun parseOds(file: File): SpreadsheetWorkbook {
        val sheets = mutableListOf<SpreadsheetSheet>()
        ZipFile(file).use { zip ->
            ensurePreviewArchiveWithinLimit(zip)
            val contentEntry = zip.getEntry("content.xml")
                ?: throw IllegalStateException("Tệp ODS thiếu content.xml.")
            zip.getInputStream(contentEntry).use { stream ->
                val parser = newXmlParser(stream)
                var event = parser.eventType
                var inSheet = false
                var sheetName = "Sheet"
                val rows = mutableListOf<List<String>>()
                var currentRow = mutableListOf<String>()
                var inRow = false
                var inCell = false
                var colRepeat = 1
                var rowRepeat = 1
                val cellText = StringBuilder()

                while (event != XmlPullParser.END_DOCUMENT) {
                    val tag = localName(parser.name)
                    when (event) {
                        XmlPullParser.START_TAG -> when (tag) {
                            "table" -> {
                                inSheet = true
                                sheetName = attrValue(parser, "name") ?: "Sheet ${sheets.size + 1}"
                                rows.clear()
                            }
                            "table-row" -> if (inSheet && rows.size < MAX_EXCEL_ROWS) {
                                inRow = true
                                rowRepeat = (attrValue(parser, "number-rows-repeated")?.toIntOrNull() ?: 1).coerceIn(1, 50)
                                currentRow = mutableListOf()
                            }
                            "table-cell" -> if (inRow && currentRow.size < MAX_EXCEL_COLS) {
                                inCell = true
                                colRepeat = (attrValue(parser, "number-columns-repeated")?.toIntOrNull() ?: 1).coerceIn(1, 32)
                                cellText.clear()
                            }
                            "p" -> if (inCell && cellText.isNotEmpty()) cellText.append('\n')
                        }
                        XmlPullParser.TEXT -> if (inCell) cellText.append(parser.text ?: "")
                        XmlPullParser.END_TAG -> when (tag) {
                            "table-cell" -> if (inCell) {
                                val text = cellText.toString().trim()
                                val reps = if (text.isEmpty()) min(colRepeat, 8) else colRepeat
                                repeat(reps) {
                                    if (currentRow.size < MAX_EXCEL_COLS) currentRow.add(text)
                                }
                                inCell = false
                            }
                            "table-row" -> if (inRow) {
                                val trimmedRow = currentRow.dropLastWhile { it.isEmpty() }
                                if (trimmedRow.isNotEmpty()) {
                                    repeat(rowRepeat) {
                                        if (rows.size < MAX_EXCEL_ROWS) rows.add(trimmedRow)
                                    }
                                }
                                inRow = false
                            }
                            "table" -> if (inSheet) {
                                val maxCols = rows.maxOfOrNull { it.size } ?: 0
                                val normalized = rows.map { r ->
                                    if (r.size == maxCols) r else r + List(maxCols - r.size) { "" }
                                }
                                sheets.add(SpreadsheetSheet(sheetName, normalized, maxCols))
                                inSheet = false
                            }
                        }
                    }
                    event = parser.next()
                }
            }
        }
        return SpreadsheetWorkbook(sheets = sheets.ifEmpty { listOf(SpreadsheetSheet("Sheet1", emptyList(), 0)) })
    }

    private fun parseCsv(file: File, forceTab: Boolean): SpreadsheetWorkbook {
        val rawText = readTextWithBomDetection(file)
        val lines = rawText.replace("\r\n", "\n").replace('\r', '\n')
        val sampleLine = lines.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
        val delimiter = when {
            forceTab -> '\t'
            sampleLine.count { it == ';' } > sampleLine.count { it == ',' } -> ';'
            sampleLine.count { it == '\t' } > sampleLine.count { it == ',' } -> '\t'
            else -> ','
        }

        val parsedRows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < lines.length && parsedRows.size < MAX_EXCEL_ROWS) {
            val ch = lines[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < lines.length && lines[i + 1] == '"') {
                        field.append('"')
                        i += 2
                    } else {
                        inQuotes = false
                        i++
                    }
                } else {
                    field.append(ch)
                    i++
                }
            } else {
                when (ch) {
                    '"' -> {
                        inQuotes = true
                        i++
                    }
                    delimiter -> {
                        if (currentRow.size < MAX_EXCEL_COLS) currentRow.add(field.toString())
                        field.clear()
                        i++
                    }
                    '\n' -> {
                        if (currentRow.size < MAX_EXCEL_COLS) currentRow.add(field.toString())
                        field.clear()
                        if (currentRow.any { it.isNotEmpty() }) parsedRows.add(currentRow)
                        currentRow = mutableListOf()
                        i++
                    }
                    else -> {
                        field.append(ch)
                        i++
                    }
                }
            }
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            if (currentRow.size < MAX_EXCEL_COLS) currentRow.add(field.toString())
            if (currentRow.any { it.isNotEmpty() }) parsedRows.add(currentRow)
        }

        val maxCols = parsedRows.maxOfOrNull { it.size } ?: 0
        val normalized = parsedRows.map { r ->
            if (r.size == maxCols) r else r + List(maxCols - r.size) { "" }
        }
        return SpreadsheetWorkbook(
            sheets = listOf(SpreadsheetSheet(name = file.nameWithoutExtension.ifBlank { "CSV" }, rows = normalized, maxCols = maxCols))
        )
    }

    private fun parseLegacyXls(file: File): SpreadsheetWorkbook {
        ensureLegacyFileWithinLimit(file, "xls")
        val bytes = file.readBytes()
        val textRuns = Regex("[\\p{L}\\p{N}\\p{P}\\p{Zs}]{2,}")
            .findAll(extractUtf16LeText(bytes))
            .map { it.value.trim() }
            .filter { it.isNotBlank() && !it.contains("Workbook") && !it.contains("SummaryInformation") }
            .distinct()
            .take(1000)
            .map { listOf(it) }
            .toList()
        val rows = textRuns.ifEmpty { emptyList() }
        return SpreadsheetWorkbook(
            sheets = listOf(SpreadsheetSheet(name = "Dữ liệu trích xuất", rows = rows, maxCols = if (rows.isEmpty()) 0 else 1)),
            warningMessage = "Tệp .xls định dạng nhị phân cũ — hiển thị chuỗi dữ liệu trích xuất. Dùng \"Mở bằng ứng dụng ngoài\" để xem đầy đủ công thức và cột."
        )
    }

    // ------------------------------------------------------------------------
    // Shared helpers
    // ------------------------------------------------------------------------

    private fun parseRelationships(stream: InputStream): Map<String, String> {
        val map = mutableMapOf<String, String>()
        val parser = newXmlParser(stream)
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && localName(parser.name) == "Relationship") {
                val id = attrValue(parser, "Id")
                val target = attrValue(parser, "Target")
                if (!id.isNullOrBlank() && !target.isNullOrBlank()) {
                    map[id] = target
                }
            }
            event = parser.next()
        }
        return map
    }

    private fun decodeSampledBitmap(zip: ZipFile, entryName: String): Bitmap? = runCatching {
        val entry = zip.getEntry(entryName) ?: return null
        val bytes = readZipEntryBytesCapped(zip, entry, maxBytes = 8 * 1024 * 1024) ?: return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        var sampleSize = 1
        while (opts.outWidth / sampleSize > MAX_WORD_IMAGE_DIM || opts.outHeight / sampleSize > MAX_WORD_IMAGE_DIM) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
    }.getOrNull()

    private fun readZipEntryBytesCapped(zip: ZipFile, entry: java.util.zip.ZipEntry, maxBytes: Int): ByteArray? {
        if (entry.size > maxBytes.toLong()) return null
        return zip.getInputStream(entry).use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) return null
                out.write(buf, 0, read)
            }
            out.toByteArray()
        }
    }

    private fun detectHeadingLevel(styleVal: String): Int {
        val lower = styleVal.lowercase(Locale.ROOT)
        return when {
            lower == "title" || lower.contains("heading1") || lower == "1" -> 1
            lower == "subtitle" || lower.contains("heading2") || lower == "2" -> 2
            lower.contains("heading3") || lower == "3" -> 3
            else -> 0
        }
    }

    private fun mergeAdjacentSpans(spans: List<WordSpanStyle>): List<WordSpanStyle> {
        if (spans.isEmpty()) return emptyList()
        if (spans.size == 1) return spans.toList()
        val merged = mutableListOf<WordSpanStyle>()
        for (span in spans) {
            val prev = merged.lastOrNull()
            if (prev != null &&
                prev.bold == span.bold &&
                prev.italic == span.italic &&
                prev.underline == span.underline &&
                prev.strike == span.strike &&
                prev.colorRgb == span.colorRgb
            ) {
                merged[merged.lastIndex] = prev.copy(text = prev.text + span.text)
            } else {
                merged.add(span)
            }
        }
        return merged
    }

    private fun normalizeTable(rows: List<List<String>>): List<List<String>> {
        val maxCols = rows.maxOfOrNull { it.size } ?: 0
        if (maxCols == 0) return emptyList()
        return rows.map { row ->
            if (row.size == maxCols) row else row + List(maxCols - row.size) { "" }
        }
    }

    private fun summarizeWordBlocks(
        blocks: List<WordBlock>,
        warningMessage: String? = null
    ): WordDocumentContent {
        var words = 0
        var paras = 0
        for (block in blocks) {
            when (block) {
                is WordBlock.Paragraph -> {
                    paras++
                    val txt = block.spans.joinToString("") { it.text }.trim()
                    if (txt.isNotEmpty()) words += txt.split(Regex("\\s+")).size
                }
                is WordBlock.Table -> {
                    for (row in block.rows) {
                        for (cell in row) {
                            val trimmed = cell.trim()
                            if (trimmed.isNotEmpty()) words += trimmed.split(Regex("\\s+")).size
                        }
                    }
                }
                is WordBlock.EmbeddedImage -> Unit
            }
        }
        return WordDocumentContent(
            blocks = blocks,
            wordCount = words,
            paragraphCount = paras,
            warningMessage = warningMessage
        )
    }

    private fun newXmlParser(stream: InputStream): XmlPullParser {
        return Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(stream, null)
        }
    }

    private fun localName(raw: String?): String = raw?.substringAfter(':') ?: ""

    private fun attrValue(parser: XmlPullParser, localAttr: String): String? {
        for (i in 0 until parser.attributeCount) {
            val name = parser.getAttributeName(i)
            if (name == localAttr || name.substringAfter(':') == localAttr) {
                return parser.getAttributeValue(i)
            }
        }
        return null
    }

    private fun parseColumnIndex(cellRef: String): Int {
        var col = 0
        for (ch in cellRef) {
            if (ch.isLetter()) {
                col = col * 26 + (ch.uppercaseChar() - 'A' + 1)
            } else {
                break
            }
        }
        return (col - 1).coerceAtLeast(0)
    }

    fun columnIndexToName(index: Int): String {
        var n = index + 1
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append(('A'.code + rem).toChar())
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    private fun formatExcelNumber(value: Double, rawText: String): String {
        if (value.isNaN() || value.isInfinite()) return rawText
        if (value % 1.0 == 0.0 && value in -1e12..1e12) {
            return value.toLong().toString()
        }
        return String.format(Locale.US, "%.4f", value)
            .trimEnd('0')
            .trimEnd('.')
    }

    private fun formatExcelSerialDate(serial: Double): String {
        val days = serial.toInt()
        val adjustedDays = if (days > 59) days - 1 else days // Excel 1900 leap year bug
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US).apply {
            clear()
            set(1899, Calendar.DECEMBER, 31, 0, 0, 0)
            add(Calendar.DAY_OF_YEAR, adjustedDays)
        }
        val fmt = SimpleDateFormat("dd/MM/yyyy", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(cal.time)
    }

    private fun extractUtf16LeText(bytes: ByteArray): String {
        val sb = StringBuilder()
        var i = 0
        while (i + 1 < bytes.size) {
            val lo = bytes[i].toInt() and 0xFF
            val hi = bytes[i + 1].toInt() and 0xFF
            val code = (hi shl 8) or lo
            val ch = code.toChar()
            if (ch == '\r' || ch == '\n' || ch == '\t' || (code >= 0x20 && code != 0xFFFD && Character.isDefined(code))) {
                sb.append(ch)
            } else {
                sb.append('\n')
            }
            i += 2
        }
        return sb.toString()
    }

    private fun readTextWithBomDetection(file: File): String {
        val bytes = file.inputStream().use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (total < 4 * 1024 * 1024) {
                val read = input.read(buf)
                if (read <= 0) break
                out.write(buf, 0, read)
                total += read
            }
            out.toByteArray()
        }
        return when {
            bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() ->
                bytes.copyOfRange(3, bytes.size).toString(Charsets.UTF_8)
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() ->
                bytes.copyOfRange(2, bytes.size).toString(Charsets.UTF_16LE)
            bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() ->
                bytes.copyOfRange(2, bytes.size).toString(Charsets.UTF_16BE)
            else -> bytes.toString(Charsets.UTF_8)
        }
    }
}
