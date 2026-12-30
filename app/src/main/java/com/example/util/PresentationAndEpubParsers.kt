package com.example.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.InputStream
import java.nio.charset.Charset
import java.util.Locale
import java.util.zip.ZipFile

data class PresentationSlide(
    val index: Int,
    val title: String,
    val bullets: List<String>,
    val notes: String = "",
    val images: List<Bitmap> = emptyList()
)

data class PresentationContent(
    val slides: List<PresentationSlide>,
    val warningMessage: String? = null
)

data class EpubChapter(
    val title: String,
    val paragraphs: List<String>
)

data class EpubBookContent(
    val title: String,
    val author: String,
    val chapters: List<EpubChapter>,
    val warningMessage: String? = null
)

object PresentationAndEpubParsers {

    private const val MAX_SLIDE_IMAGE_DIM = 960

    fun parsePresentation(file: File): PresentationContent {
        val ext = file.extension.lowercase(Locale.ROOT)
        return when (ext) {
            "pptx" -> parsePptx(file)
            "odp" -> parseOdp(file)
            else -> parseLegacyPpt(file)
        }
    }

    fun parseEpub(file: File): EpubBookContent {
        ZipFile(file).use { zip ->
            DocumentParsers.ensurePreviewArchiveWithinLimit(zip)
            val opfPath = zip.getEntry("META-INF/container.xml")?.let { entry ->
                zip.getInputStream(entry).use { parseContainerOpfPath(it) }
            }

            var bookTitle = file.nameWithoutExtension.ifBlank { "E-Book" }
            var bookAuthor = "Không rõ tác giả"
            val chapterPaths = mutableListOf<String>()

            if (!opfPath.isNullOrBlank()) {
                val opfEntry = zip.getEntry(opfPath)
                if (opfEntry != null) {
                    val opfDir = opfPath.substringBeforeLast('/', "")
                    val meta = zip.getInputStream(opfEntry).use { parseOpfMetadataAndSpine(it, opfDir) }
                    if (!meta.title.isNullOrBlank()) bookTitle = meta.title
                    if (!meta.author.isNullOrBlank()) bookAuthor = meta.author
                    chapterPaths.addAll(meta.spinePaths)
                }
            }

            if (chapterPaths.isEmpty()) {
                zip.entries().asSequence()
                    .map { it.name }
                    .filter { name ->
                        val lower = name.lowercase(Locale.ROOT)
                        !name.startsWith("__MACOSX") &&
                            (lower.endsWith(".xhtml") || lower.endsWith(".html") || lower.endsWith(".htm"))
                    }
                    .sorted()
                    .forEach { chapterPaths.add(it) }
            }

            val chapters = mutableListOf<EpubChapter>()
            chapterPaths.distinct().forEachIndexed { idx, path ->
                val entry = zip.getEntry(path) ?: return@forEachIndexed
                val rawBytes = readZipEntryBytesCapped(zip, entry, maxBytes = 4 * 1024 * 1024) ?: return@forEachIndexed
                val rawHtml = rawBytes.toString(Charsets.UTF_8)
                val (parsedTitle, paragraphs) = extractHtmlParagraphs(rawHtml)
                if (paragraphs.isNotEmpty()) {
                    val title = parsedTitle?.takeIf { it.isNotBlank() } ?: "Chương ${chapters.size + 1}"
                    chapters.add(EpubChapter(title = title, paragraphs = paragraphs))
                }
            }

            return EpubBookContent(
                title = bookTitle,
                author = bookAuthor,
                chapters = chapters,
                warningMessage = if (chapters.isEmpty()) {
                    "Không tìm thấy nội dung văn bản đọc được trong tệp EPUB này (có thể là sách ảnh hoặc bị mã hóa DRM)."
                } else {
                    null
                }
            )
        }
    }

    // ------------------------------------------------------------------------
    // PPTX & ODP & Legacy PPT
    // ------------------------------------------------------------------------

    private fun parsePptx(file: File): PresentationContent {
        val slides = mutableListOf<PresentationSlide>()
        ZipFile(file).use { zip ->
            DocumentParsers.ensurePreviewArchiveWithinLimit(zip)
            val slideEntries = zip.entries().asSequence()
                .map { it.name }
                .filter { it.matches(Regex("""ppt/slides/slide\d+\.xml""")) }
                .sortedBy { name ->
                    Regex("""slide(\d+)\.xml""").find(name)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                }
                .toList()

            slideEntries.forEachIndexed { idx, entryName ->
                val slideNum = Regex("""slide(\d+)\.xml""").find(entryName)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    ?: (idx + 1)
                val entry = zip.getEntry(entryName) ?: return@forEachIndexed

                val relPath = "ppt/slides/_rels/${entryName.substringAfterLast('/')}.rels"
                val relMap = zip.getEntry(relPath)?.let { relEntry ->
                    zip.getInputStream(relEntry).use { parseRelationships(it) }
                } ?: emptyMap()

                val (title, bullets, embedIds) = zip.getInputStream(entry).use { parsePptxSlideXml(it) }

                val notesTarget = relMap.values.firstOrNull { it.contains("notesSlide", ignoreCase = true) }
                val notesText = notesTarget?.let { relTarget ->
                    val normalized = normalizePptPath("ppt/slides", relTarget)
                    zip.getEntry(normalized)?.let { noteEntry ->
                        zip.getInputStream(noteEntry).use { parseNotesXml(it) }
                    }
                }.orEmpty()

                val images = embedIds.distinct().take(4).mapNotNull { rId ->
                    val target = relMap[rId] ?: return@mapNotNull null
                    val normalized = normalizePptPath("ppt/slides", target)
                    decodeSampledBitmap(zip, normalized)
                }

                slides.add(
                    PresentationSlide(
                        index = slideNum,
                        title = title.ifBlank { "Slide $slideNum" },
                        bullets = bullets,
                        notes = notesText,
                        images = images
                    )
                )
            }
        }
        return PresentationContent(slides = slides)
    }

    private fun parsePptxSlideXml(stream: InputStream): Triple<String, List<String>, List<String>> {
        val parser = newXmlParser(stream)
        var event = parser.eventType
        var inShape = false
        var isTitleShape = false
        var inParagraph = false
        val paraText = StringBuilder()
        val shapeLines = mutableListOf<String>()
        var slideTitle = ""
        val bodyBullets = mutableListOf<String>()
        val embedIds = mutableListOf<String>()

        while (event != XmlPullParser.END_DOCUMENT) {
            val tag = localName(parser.name)
            when (event) {
                XmlPullParser.START_TAG -> when (tag) {
                    "sp" -> {
                        inShape = true
                        isTitleShape = false
                        shapeLines.clear()
                    }
                    "ph" -> if (inShape) {
                        val phType = attrValue(parser, "type")?.lowercase(Locale.ROOT)
                        if (phType == "title" || phType == "ctrtitle") {
                            isTitleShape = true
                        }
                    }
                    "p" -> if (inShape) {
                        inParagraph = true
                        paraText.clear()
                    }
                    "t" -> if (inParagraph) {
                        paraText.append(parser.nextText())
                    }
                    "br" -> if (inParagraph) {
                        paraText.append('\n')
                    }
                    "blip" -> {
                        val rId = attrValue(parser, "embed") ?: attrValue(parser, "link")
                        if (!rId.isNullOrBlank()) embedIds.add(rId)
                    }
                }

                XmlPullParser.END_TAG -> when (tag) {
                    "p" -> if (inParagraph) {
                        val line = paraText.toString().trim()
                        if (line.isNotEmpty()) shapeLines.add(line)
                        inParagraph = false
                    }
                    "sp" -> if (inShape) {
                        if (shapeLines.isNotEmpty()) {
                            if (isTitleShape && slideTitle.isBlank()) {
                                slideTitle = shapeLines.joinToString(" ")
                            } else if (slideTitle.isBlank() && bodyBullets.isEmpty() && shapeLines[0].length <= 90) {
                                slideTitle = shapeLines[0]
                                if (shapeLines.size > 1) {
                                    bodyBullets.addAll(shapeLines.drop(1))
                                }
                            } else {
                                bodyBullets.addAll(shapeLines)
                            }
                        }
                        inShape = false
                    }
                }
            }
            event = parser.next()
        }
        return Triple(slideTitle, bodyBullets, embedIds)
    }

    private fun parseNotesXml(stream: InputStream): String {
        val parser = newXmlParser(stream)
        var event = parser.eventType
        val sb = StringBuilder()
        var inParagraph = false
        val para = StringBuilder()

        while (event != XmlPullParser.END_DOCUMENT) {
            val tag = localName(parser.name)
            when (event) {
                XmlPullParser.START_TAG -> when (tag) {
                    "p" -> {
                        inParagraph = true
                        para.clear()
                    }
                    "t" -> if (inParagraph) para.append(parser.nextText())
                }
                XmlPullParser.END_TAG -> if (tag == "p" && inParagraph) {
                    val line = para.toString().trim()
                    if (line.isNotEmpty() && !line.all { it.isDigit() }) {
                        if (sb.isNotEmpty()) sb.append('\n')
                        sb.append(line)
                    }
                    inParagraph = false
                }
            }
            event = parser.next()
        }
        return sb.toString()
    }

    private fun parseOdp(file: File): PresentationContent {
        val slides = mutableListOf<PresentationSlide>()
        ZipFile(file).use { zip ->
            DocumentParsers.ensurePreviewArchiveWithinLimit(zip)
            val entry = zip.getEntry("content.xml")
                ?: throw IllegalStateException("Tệp ODP thiếu content.xml.")
            zip.getInputStream(entry).use { stream ->
                val parser = newXmlParser(stream)
                var event = parser.eventType
                var inPage = false
                var pageIdx = 0
                var inParagraph = false
                val paraText = StringBuilder()
                val pageLines = mutableListOf<String>()

                while (event != XmlPullParser.END_DOCUMENT) {
                    val tag = localName(parser.name)
                    when (event) {
                        XmlPullParser.START_TAG -> when (tag) {
                            "page" -> {
                                inPage = true
                                pageIdx++
                                pageLines.clear()
                            }
                            "p", "h" -> if (inPage) {
                                inParagraph = true
                                paraText.clear()
                            }
                        }
                        XmlPullParser.TEXT -> if (inParagraph) paraText.append(parser.text ?: "")
                        XmlPullParser.END_TAG -> when (tag) {
                            "p", "h" -> if (inParagraph) {
                                val t = paraText.toString().trim()
                                if (t.isNotEmpty()) pageLines.add(t)
                                inParagraph = false
                            }
                            "page" -> if (inPage) {
                                val title = pageLines.firstOrNull() ?: "Slide $pageIdx"
                                val bullets = if (pageLines.size > 1) pageLines.drop(1) else emptyList()
                                slides.add(PresentationSlide(index = pageIdx, title = title, bullets = bullets))
                                inPage = false
                            }
                        }
                    }
                    event = parser.next()
                }
            }
        }
        return PresentationContent(slides = slides)
    }

    private fun parseLegacyPpt(file: File): PresentationContent {
        DocumentParsers.ensureLegacyFileWithinLimit(file, "ppt")
        val bytes = file.readBytes()
        val lines = Regex("[\\p{L}\\p{N}\\p{P}\\p{Zs}]{4,}")
            .findAll(extractUtf16LeText(bytes))
            .map { it.value.trim() }
            .filter { it.count { c -> c.isLetterOrDigit() } >= 4 && !it.contains("PowerPoint", true) }
            .distinct()
            .take(200)
            .toList()

        val slides = if (lines.isEmpty()) {
            emptyList()
        } else {
            lines.chunked(8).mapIndexed { idx, chunk ->
                PresentationSlide(
                    index = idx + 1,
                    title = chunk.firstOrNull() ?: "Slide ${idx + 1}",
                    bullets = if (chunk.size > 1) chunk.drop(1) else emptyList()
                )
            }
        }
        return PresentationContent(
            slides = slides,
            warningMessage = "Tệp .ppt định dạng nhị phân cũ — hiển thị văn bản trích xuất. Dùng \"Mở bằng ứng dụng ngoài\" để xem đúng hiệu ứng và bố cục."
        )
    }

    // ------------------------------------------------------------------------
    // EPUB XML / XHTML Helpers
    // ------------------------------------------------------------------------

    private data class OpfParsedMeta(
        val title: String?,
        val author: String?,
        val spinePaths: List<String>
    )

    private fun parseContainerOpfPath(stream: InputStream): String? {
        val parser = newXmlParser(stream)
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && localName(parser.name) == "rootfile") {
                val fullPath = attrValue(parser, "full-path")
                if (!fullPath.isNullOrBlank()) return fullPath
            }
            event = parser.next()
        }
        return null
    }

    private fun parseOpfMetadataAndSpine(stream: InputStream, opfDir: String): OpfParsedMeta {
        val parser = newXmlParser(stream)
        var event = parser.eventType
        var title: String? = null
        var author: String? = null
        val manifestMap = mutableMapOf<String, String>()
        val spineOrderIds = mutableListOf<String>()

        while (event != XmlPullParser.END_DOCUMENT) {
            val tag = localName(parser.name)
            if (event == XmlPullParser.START_TAG) {
                when (tag) {
                    "title" -> if (title == null) title = parser.nextText().trim()
                    "creator" -> if (author == null) author = parser.nextText().trim()
                    "item" -> {
                        val id = attrValue(parser, "id")
                        val href = attrValue(parser, "href")
                        val mediaType = attrValue(parser, "media-type")
                        if (!id.isNullOrBlank() && !href.isNullOrBlank() &&
                            (mediaType.isNullOrBlank() || mediaType.contains("html") || mediaType.contains("xml"))
                        ) {
                            val decodedHref = java.net.URLDecoder.decode(href, "UTF-8")
                            val fullPath = if (opfDir.isBlank()) decodedHref else "$opfDir/${decodedHref.removePrefix("./")}"
                            manifestMap[id] = fullPath
                        }
                    }
                    "itemref" -> {
                        val idref = attrValue(parser, "idref")
                        if (!idref.isNullOrBlank()) spineOrderIds.add(idref)
                    }
                }
            }
            event = parser.next()
        }

        val paths = spineOrderIds.mapNotNull { manifestMap[it] }
        return OpfParsedMeta(title = title, author = author, spinePaths = paths)
    }

    private fun extractHtmlParagraphs(html: String): Pair<String?, List<String>> {
        val titleMatch = Regex("""<(h1|h2|title)[^>]*>(.*?)</\1>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)
        val rawTitle = titleMatch?.groupValues?.getOrNull(2)?.let { decodeHtmlText(stripTags(it)) }?.trim()

        val cleaned = html
            .replace(Regex("""<head[^>]*>.*?</head>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<(script|style)[^>]*>.*?</\1>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<(br|hr)\s*/?>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""</(p|div|li|h[1-6]|blockquote|tr)>""", RegexOption.IGNORE_CASE), "\n\n")
            .replace(Regex("""<li[^>]*>""", RegexOption.IGNORE_CASE), "• ")

        val plain = decodeHtmlText(stripTags(cleaned))
        val paragraphs = plain
            .split(Regex("""\n\s*\n+"""))
            .map { it.replace(Regex("""[ \t\r]+"""), " ").trim() }
            .filter { it.isNotEmpty() }

        return rawTitle to paragraphs
    }

    private fun stripTags(input: String): String =
        input.replace(Regex("""<[^>]+>"""), "")

    private fun decodeHtmlText(input: String): String {
        var text = input
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace("&hellip;", "…")
        text = Regex("""&#(\d+);""").replace(text) { m ->
            m.groupValues[1].toIntOrNull()?.let { code -> runCatching { code.toChar().toString() }.getOrNull() } ?: ""
        }
        text = Regex("""&#x([0-9a-fA-F]+);""").replace(text) { m ->
            m.groupValues[1].toIntOrNull(16)?.let { code -> runCatching { code.toChar().toString() }.getOrNull() } ?: ""
        }
        return text
    }

    // ------------------------------------------------------------------------
    // Shared XML / Bitmap Helpers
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

    private fun normalizePptPath(baseDir: String, relTarget: String): String {
        val combined = if (relTarget.startsWith("/")) {
            relTarget.trimStart('/')
        } else {
            "$baseDir/$relTarget"
        }
        val parts = mutableListOf<String>()
        for (segment in combined.split('/')) {
            when (segment) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                else -> parts.add(segment)
            }
        }
        return parts.joinToString("/")
    }

    private fun decodeSampledBitmap(zip: ZipFile, entryName: String): Bitmap? = runCatching {
        val entry = zip.getEntry(entryName) ?: return null
        val bytes = readZipEntryBytesCapped(zip, entry, maxBytes = 8 * 1024 * 1024) ?: return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        var sampleSize = 1
        while (opts.outWidth / sampleSize > MAX_SLIDE_IMAGE_DIM || opts.outHeight / sampleSize > MAX_SLIDE_IMAGE_DIM) {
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

    private fun newXmlParser(stream: InputStream): XmlPullParser = Xml.newPullParser().apply {
        setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        setInput(stream, null)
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
}
