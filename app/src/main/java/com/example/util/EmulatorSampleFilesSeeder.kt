package com.example.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.media.ExifInterface
import android.os.Build
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.PI
import kotlin.math.sin

/**
 * Generates real, valid sample files (XLSX, CSV, DOCX, PDF, JPEG with EXIF, WAV + synced LRC)
 * on Android Emulators so every built-in viewer/player can be tested immediately in AI Studio.
 */
object EmulatorSampleFilesSeeder {

    private const val SAMPLE_FOLDER_NAME = "Sample_Test_Files"
    private const val SEED_MARKER = ".pro_files_emulator_samples_v1"

    fun isEmulatorDevice(): Boolean {
        val fingerprint = Build.FINGERPRINT.orEmpty().lowercase()
        val model = Build.MODEL.orEmpty().lowercase()
        val manufacturer = Build.MANUFACTURER.orEmpty().lowercase()
        val brand = Build.BRAND.orEmpty().lowercase()
        val device = Build.DEVICE.orEmpty().lowercase()
        val product = Build.PRODUCT.orEmpty().lowercase()
        val hardware = Build.HARDWARE.orEmpty().lowercase()

        return fingerprint.startsWith("generic") ||
            fingerprint.startsWith("unknown") ||
            model.contains("google_sdk") ||
            model.contains("emulator") ||
            model.contains("android sdk built for") ||
            manufacturer.contains("genymotion") ||
            (brand.startsWith("generic") && device.startsWith("generic")) ||
            product.contains("sdk") ||
            product.contains("emulator") ||
            hardware.contains("goldfish") ||
            hardware.contains("ranchu")
    }

    /**
     * Seeds sample files once into [rootDir]/Sample_Test_Files when running on an emulator
     * (or unconditionally when [force] is true for unit tests).
     */
    fun seedIfNeeded(rootDir: File, force: Boolean = false): File? {
        if (!force && !isEmulatorDevice()) return null
        if (!rootDir.exists() && !rootDir.mkdirs()) return null
        if (!rootDir.canWrite()) return null

        val marker = File(rootDir, SEED_MARKER)
        val sampleDir = File(rootDir, SAMPLE_FOLDER_NAME)
        if (marker.exists() && sampleDir.exists()) return sampleDir

        return runCatching {
            if (!sampleDir.exists()) sampleDir.mkdirs()

            runCatching { createSampleXlsx(File(sampleDir, "Bao_Cao_Ban_Hang_Mau.xlsx")) }
            runCatching { createSampleCsv(File(sampleDir, "Danh_Sach_San_Pham.csv")) }
            runCatching { createSampleDocx(File(sampleDir, "Huong_Dan_PRO_Files.docx")) }
            runCatching { createSamplePdf(File(sampleDir, "Tai_Lieu_Bao_Cao_Mau.pdf")) }
            runCatching {
                createSampleImage(
                    target = File(sampleDir, "Anh_Hoang_Hon_Mau.jpg"),
                    width = 1080,
                    height = 720,
                    topColor = Color.rgb(30, 58, 138),
                    midColor = Color.rgb(234, 88, 12),
                    bottomColor = Color.rgb(251, 191, 36),
                    title = "Hoang Hon"
                )
            }
            runCatching {
                createSampleImage(
                    target = File(sampleDir, "Anh_Nui_Xanh_Mau.jpg"),
                    width = 720,
                    height = 1080,
                    topColor = Color.rgb(14, 116, 144),
                    midColor = Color.rgb(16, 185, 129),
                    bottomColor = Color.rgb(15, 23, 42),
                    title = "Nui Xanh"
                )
            }
            runCatching {
                createSampleWav(
                    target = File(sampleDir, "Giai_Dieu_Piano_Mau.wav"),
                    frequencies = doubleArrayOf(261.63, 329.63, 392.00, 523.25, 392.00, 329.63, 293.66, 349.23, 440.00, 392.00),
                    noteDurationSec = 1.0
                )
            }
            runCatching {
                createSampleLrc(
                    target = File(sampleDir, "Giai_Dieu_Piano_Mau.lrc"),
                    title = "Giai Dieu Piano Mau",
                    lines = listOf(
                        "[00:00.50]Giai điệu mở đầu nhẹ nhàng vang lên",
                        "[00:02.50]Kiểm tra hiển thị lời bài hát đồng bộ .lrc",
                        "[00:05.00]Chạm vào từng câu hát để tua nhanh đúng nhịp",
                        "[00:07.50]Thử chế độ Shuffle, Loop All và Hẹn giờ tắt nhạc"
                    )
                )
            }
            runCatching {
                createSampleWav(
                    target = File(sampleDir, "Nhac_Thu_Gian_Mau.wav"),
                    frequencies = doubleArrayOf(220.00, 261.63, 329.63, 392.00, 329.63, 293.66, 261.63, 220.00),
                    noteDurationSec = 1.1
                )
            }
            runCatching {
                createSampleLrc(
                    target = File(sampleDir, "Nhac_Thu_Gian_Mau.lrc"),
                    title = "Nhac Thu Gian Mau",
                    lines = listOf(
                        "[00:00.50]Bản nhạc thứ hai trong danh sách phát mẫu",
                        "[00:03.00]Thử kéo thả sắp xếp thứ tự trong tab Playlist",
                        "[00:06.00]Thu nhỏ trình phát để xem thông báo xoay tròn"
                    )
                )
            }
            runCatching {
                File(sampleDir, "Ghi_Chu_Test.txt").writeText(
                    "Chào mừng bạn đến với PRO Files!\n\n" +
                        "Thư mục này chứa các tệp mẫu tạo sẵn trên Emulator để bạn thử nhanh:\n" +
                        "- Excel (.xlsx, .csv): Card view, Filter, Sort, Filter duplicates, Extract unique, Export PDF/PNG/CSV, Dark/Light mode.\n" +
                        "- Word (.docx) & PDF (.pdf): Chuyển đổi chế độ Sáng/Tối, tìm kiếm, phóng chữ.\n" +
                        "- Ảnh (.jpg): Xoay & Lưu ảnh, Slideshow, dải ảnh nhỏ, thông số EXIF.\n" +
                        "- Nhạc (.wav + .lrc): Trình phát mới, menu Shuffle/Loop, lời đồng bộ, phát nền 2 dòng trong suốt.\n",
                    Charsets.UTF_8
                )
            }

            marker.writeText("seeded=1")
            sampleDir
        }.getOrNull()
    }

    private fun createSampleCsv(target: File) {
        val csv = """
            Mã SP,Tên sản phẩm,Danh mục,Số lượng,Đơn giá (VND),Trạng thái
            SP01,Tai nghe Bluetooth Pro,Âm thanh,24,1250000,Còn hàng
            SP02,Bàn phím cơ 75%,Phụ kiện,15,1890000,Còn hàng
            SP03,Chuột không dây Silent,Phụ kiện,42,450000,Còn hàng
            SP04,Tai nghe Bluetooth Pro,Âm thanh,10,1250000,Còn hàng
            SP05,Cáp sạc USB-C 100W,Phụ kiện,80,180000,Còn hàng
            SP06,Đế tản nhiệt nhôm,Phụ kiện,0,620000,Hết hàng
            SP07,Loa di động Mini,Âm thanh,18,950000,Còn hàng
            SP08,Hub USB-C 7 trong 1,Kết nối,31,790000,Còn hàng
            SP09,Ổ cứng SSD 1TB NVMe,Lưu trữ,12,2150000,Còn hàng
            SP10,Thẻ nhớ 256GB V30,Lưu trữ,55,490000,Còn hàng
            SP11,Loa di động Mini,Âm thanh,7,950000,Sắp hết
            SP12,Hub USB-C 7 trong 1,Kết nối,0,790000,Hết hàng
        """.trimIndent()
        target.writeText(csv, Charsets.UTF_8)
    }

    private fun createSampleXlsx(target: File) {
        val sheet1Rows = listOf(
            listOf("Mã đơn", "Khách hàng", "Khu vực", "Sản phẩm", "Số lượng", "Doanh thu"),
            listOf("DH001", "Nguyễn Minh An", "Hà Nội", "Tai nghe Pro", "2", "2500000"),
            listOf("DH002", "Trần Thu Hà", "TP.HCM", "Bàn phím cơ", "1", "1890000"),
            listOf("DH003", "Lê Quốc Bảo", "Đà Nẵng", "Chuột Silent", "3", "1350000"),
            listOf("DH004", "Phạm Lan Anh", "Hà Nội", "Ổ cứng SSD 1TB", "1", "2150000"),
            listOf("DH005", "Nguyễn Minh An", "Hà Nội", "Cáp USB-C 100W", "4", "720000"),
            listOf("DH006", "Hoàng Gia Huy", "TP.HCM", "Hub USB-C 7in1", "2", "1580000"),
            listOf("DH007", "Đỗ Khánh Linh", "Hải Phòng", "Loa Mini", "2", "1900000"),
            listOf("DH008", "Trần Thu Hà", "TP.HCM", "Tai nghe Pro", "1", "1250000"),
            listOf("DH009", "Vũ Đức Mạnh", "Cần Thơ", "Thẻ nhớ 256GB", "5", "2450000"),
            listOf("DH010", "Bùi Ngọc Mai", "Đà Nẵng", "Bàn phím cơ", "2", "3780000"),
            listOf("DH011", "Lê Quốc Bảo", "Đà Nẵng", "Loa Mini", "1", "950000"),
            listOf("DH012", "Phạm Lan Anh", "Hà Nội", "Đế tản nhiệt", "3", "1860000")
        )
        val sheet2Rows = listOf(
            listOf("Kho", "Mã SP", "Tên hàng", "Tồn đầu", "Nhập", "Tồn cuối"),
            listOf("Kho Bắc", "SP01", "Tai nghe Pro", "30", "15", "42"),
            listOf("Kho Nam", "SP02", "Bàn phím cơ", "20", "10", "27"),
            listOf("Kho Trung", "SP03", "Chuột Silent", "50", "20", "67"),
            listOf("Kho Bắc", "SP09", "Ổ cứng SSD 1TB", "18", "8", "25")
        )

        ZipOutputStream(FileOutputStream(target)).use { zip ->
            zipEntry(
                zip,
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8"?>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                  <Default Extension="xml" ContentType="application/xml"/>
                  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                  <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                </Types>""".trimIndent()
            )
            zipEntry(
                zip,
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
                </Relationships>""".trimIndent()
            )
            zipEntry(
                zip,
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8"?>
                <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                  <sheets>
                    <sheet name="DoanhThu" sheetId="1" r:id="rId1"/>
                    <sheet name="TonKho" sheetId="2" r:id="rId2"/>
                  </sheets>
                </workbook>""".trimIndent()
            )
            zipEntry(
                zip,
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
                  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
                </Relationships>""".trimIndent()
            )
            zipEntry(zip, "xl/worksheets/sheet1.xml", buildSheetXml(sheet1Rows))
            zipEntry(zip, "xl/worksheets/sheet2.xml", buildSheetXml(sheet2Rows))
        }
    }

    private fun buildSheetXml(rows: List<List<String>>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        rows.forEachIndexed { rIdx, row ->
            val rNum = rIdx + 1
            sb.append("""<row r="$rNum">""")
            row.forEachIndexed { cIdx, cell ->
                val ref = "${DocumentParsers.columnIndexToName(cIdx)}$rNum"
                val isNum = cell.toDoubleOrNull() != null && rIdx > 0
                if (isNum) {
                    sb.append("""<c r="$ref"><v>${escapeXml(cell)}</v></c>""")
                } else {
                    sb.append("""<c r="$ref" t="inlineStr"><is><t>${escapeXml(cell)}</t></is></c>""")
                }
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    private fun createSampleDocx(target: File) {
        val documentXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
          <w:body>
            <w:p>
              <w:pPr><w:pStyle w:val="Heading1"/></w:pPr>
              <w:r><w:rPr><w:b/></w:rPr><w:t>Báo cáo giới thiệu PRO Files</w:t></w:r>
            </w:p>
            <w:p>
              <w:r><w:t>Đây là tài liệu Word (.docx) mẫu được tạo tự động để kiểm tra nhanh trình đọc Word trên Emulator.</w:t></w:r>
            </w:p>
            <w:p>
              <w:pPr><w:pStyle w:val="Heading2"/></w:pPr>
              <w:r><w:rPr><w:b/></w:rPr><w:t>1. Tính năng nổi bật</w:t></w:r>
            </w:p>
            <w:p>
              <w:pPr><w:numPr><w:ilvl w:val="0"/><w:numId w:val="1"/></w:numPr></w:pPr>
              <w:r><w:rPr><w:b/></w:rPr><w:t>Chế độ đọc Sáng / Tối: </w:t></w:r>
              <w:r><w:t>Chuyển đổi tức thì bằng biểu tượng Mặt trăng / Mặt trời trên thanh công cụ.</w:t></w:r>
            </w:p>
            <w:p>
              <w:pPr><w:numPr><w:ilvl w:val="0"/><w:numId w:val="1"/></w:numPr></w:pPr>
              <w:r><w:rPr><w:i/></w:rPr><w:t>Tìm kiếm từ khóa và phóng to/thu nhỏ cỡ chữ linh hoạt.</w:t></w:r>
            </w:p>
            <w:p>
              <w:pPr><w:pStyle w:val="Heading2"/></w:pPr>
              <w:r><w:rPr><w:b/></w:rPr><w:t>2. Bảng tổng hợp định dạng</w:t></w:r>
            </w:p>
            <w:tbl>
              <w:tr>
                <w:tc><w:p><w:r><w:t>Loại tệp</w:t></w:r></w:p></w:tc>
                <w:tc><w:p><w:r><w:t>Định dạng hỗ trợ</w:t></w:r></w:p></w:tc>
                <w:tc><w:p><w:r><w:t>Trạng thái</w:t></w:r></w:p></w:tc>
              </w:tr>
              <w:tr>
                <w:tc><w:p><w:r><w:t>Văn bản</w:t></w:r></w:p></w:tc>
                <w:tc><w:p><w:r><w:t>DOCX, PDF, TXT, EPUB</w:t></w:r></w:p></w:tc>
                <w:tc><w:p><w:r><w:t>Hoạt động 100% offline</w:t></w:r></w:p></w:tc>
              </w:tr>
              <w:tr>
                <w:tc><w:p><w:r><w:t>Bảng tính</w:t></w:r></w:p></w:tc>
                <w:tc><w:p><w:r><w:t>XLSX, CSV</w:t></w:r></w:p></w:tc>
                <w:tc><w:p><w:r><w:t>Lọc, sắp xếp, Card view, Xuất PDF/PNG</w:t></w:r></w:p></w:tc>
              </w:tr>
            </w:tbl>
          </w:body>
        </w:document>""".trimIndent()

        ZipOutputStream(FileOutputStream(target)).use { zip ->
            zipEntry(
                zip,
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8"?>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                  <Default Extension="xml" ContentType="application/xml"/>
                  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
                </Types>""".trimIndent()
            )
            zipEntry(
                zip,
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
                </Relationships>""".trimIndent()
            )
            zipEntry(zip, "word/document.xml", documentXml)
        }
    }

    private fun createSamplePdf(target: File) {
        val written = runCatching {
            val pdf = PdfDocument()
            try {
                val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(15, 23, 42)
                    textSize = 22f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(51, 65, 85)
                    textSize = 14f
                }
                val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(3, 105, 161)
                    style = Paint.Style.FILL
                }

                for (pageNum in 1..2) {
                    val info = PdfDocument.PageInfo.Builder(595, 842, pageNum).create()
                    val page = pdf.startPage(info)
                    val c = page.canvas
                    c.drawColor(Color.WHITE)
                    c.drawRect(0f, 0f, 595f, 12f, accentPaint)
                    c.drawText("PRO Files — Tài liệu PDF mẫu (Trang $pageNum/2)", 42f, 72f, titlePaint)
                    c.drawText("• Chạm nút Mặt trăng ở góc trên để thử chế độ đọc ban đêm.", 42f, 120f, bodyPaint)
                    c.drawText("• Chạm đúp hoặc chụm 2 ngón tay để phóng to / thu nhỏ trang.", 42f, 150f, bodyPaint)
                    c.drawText("• Mở hộp thoại Thuộc tính để xem kích thước dạng x.xx MB (Byte).", 42f, 180f, bodyPaint)
                    pdf.finishPage(page)
                }
                FileOutputStream(target).use { pdf.writeTo(it) }
                target.exists() && target.length() > 64L
            } finally {
                pdf.close()
            }
        }.getOrDefault(false)

        if (!written) {
            writeMinimalValidPdf(target)
        }
    }

    private fun writeMinimalValidPdf(target: File) {
        val stream = "BT /F1 18 Tf 42 780 Td (PRO Files Sample PDF) Tj ET\n"
        val objects = listOf(
            "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n",
            "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n",
            "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>\nendobj\n",
            "4 0 obj\n<< /Length ${stream.length} >>\nstream\n${stream}endstream\nendobj\n",
            "5 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n"
        )
        val sb = StringBuilder("%PDF-1.4\n")
        val offsets = mutableListOf<Int>()
        for (obj in objects) {
            offsets.add(sb.length)
            sb.append(obj)
        }
        val xrefPos = sb.length
        sb.append("xref\n0 ${objects.size + 1}\n0000000000 65535 f \n")
        for (off in offsets) {
            sb.append(String.format("%010d 00000 n \n", off))
        }
        sb.append("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefPos\n%%EOF\n")
        target.writeText(sb.toString(), Charsets.US_ASCII)
    }

    private fun createSampleImage(
        target: File,
        width: Int,
        height: Int,
        topColor: Int,
        midColor: Int,
        bottomColor: Int,
        title: String
    ) {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            val c = Canvas(bmp)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, height.toFloat(),
                    intArrayOf(topColor, midColor, bottomColor),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

            // Sun / moon circle
            val sunPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(220, 255, 250, 220) }
            c.drawCircle(width * 0.68f, height * 0.28f, minOf(width, height) * 0.11f, sunPaint)

            // Layered mountain silhouettes
            val m1 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(175, 15, 23, 42) }
            val path1 = Path().apply {
                moveTo(0f, height.toFloat())
                lineTo(0f, height * 0.66f)
                lineTo(width * 0.28f, height * 0.48f)
                lineTo(width * 0.58f, height * 0.64f)
                lineTo(width * 0.84f, height * 0.45f)
                lineTo(width.toFloat(), height * 0.58f)
                lineTo(width.toFloat(), height.toFloat())
                close()
            }
            c.drawPath(path1, m1)

            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = minOf(width, height) * 0.055f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            c.drawText("PRO Files • $title", width * 0.06f, height * 0.90f, labelPaint)

            FileOutputStream(target).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
                out.flush()
            }
        } finally {
            if (!bmp.isRecycled) bmp.recycle()
        }

        // Write realistic EXIF tags so the user can verify EXIF display in Details
        runCatching {
            val exif = ExifInterface(target.absolutePath)
            exif.setAttribute(ExifInterface.TAG_MAKE, "PRO Camera")
            exif.setAttribute(ExifInterface.TAG_MODEL, "Emulator Sample Lens")
            exif.setAttribute(ExifInterface.TAG_F_NUMBER, "1.8")
            exif.setAttribute("PhotographicSensitivity", "200")
            exif.setAttribute(ExifInterface.TAG_EXPOSURE_TIME, "0.004")
            exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2026:12:27 12:00:00")
            exif.saveAttributes()
        }
    }

    private fun createSampleWav(
        target: File,
        frequencies: DoubleArray,
        noteDurationSec: Double
    ) {
        val sampleRate = 22050
        val samplesPerNote = (sampleRate * noteDurationSec).toInt()
        val totalSamples = samplesPerNote * frequencies.size
        val dataBytes = totalSamples * 2 // 16-bit mono PCM

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataBytes)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM chunk size
            putShort(1) // PCM format
            putShort(1) // Mono
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2)
            putShort(16)
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataBytes)
        }.array()

        val pcm = ByteArray(dataBytes)
        var byteOffset = 0
        for (freq in frequencies) {
            for (i in 0 until samplesPerNote) {
                val t = i.toDouble() / sampleRate
                // Gentle piano-like attack & exponential decay envelope
                val progress = i.toDouble() / samplesPerNote
                val env = when {
                    progress < 0.03 -> progress / 0.03
                    else -> kotlin.math.exp(-3.2 * (progress - 0.03))
                }
                val wave = 0.65 * sin(2.0 * PI * freq * t) + 0.25 * sin(4.0 * PI * freq * t)
                val sample = (wave * env * 14000.0).toInt().coerceIn(-32768, 32767)
                pcm[byteOffset++] = (sample and 0xFF).toByte()
                pcm[byteOffset++] = ((sample shr 8) and 0xFF).toByte()
            }
        }

        FileOutputStream(target).use { out ->
            out.write(header)
            out.write(pcm)
            out.flush()
        }
    }

    private fun createSampleLrc(target: File, title: String, lines: List<String>) {
        val content = buildString {
            appendLine("[ti:$title]")
            appendLine("[ar:PRO Files Demo]")
            lines.forEach { appendLine(it) }
        }
        target.writeText(content, Charsets.UTF_8)
    }

    private fun zipEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun escapeXml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
