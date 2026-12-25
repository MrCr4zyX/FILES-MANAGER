package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.FileRepository
import com.example.model.ArchiveSubFilter
import com.example.model.CleanerCategory
import com.example.model.FileCategory
import com.example.model.FileItem
import com.example.model.QuickFilter
import com.example.model.TabKind
import com.example.model.ViewPreset
import com.example.model.ViewStyle
import com.example.model.WorkspaceTab
import com.example.util.BatchRenameConfig
import com.example.util.BatchRenameEngine
import com.example.util.BatchRenameMode
import com.example.util.CaseStyle
import com.example.util.DocumentParsers
import com.example.util.PresentationAndEpubParsers
import com.example.util.VaultSecurityUtils
import com.example.util.WordBlock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProFilesStabilityTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun newFileRepository(): FileRepository {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return FileRepository(context)
    }

    private fun dummyItem(file: File): FileItem = FileItem(
        path = file.absolutePath,
        name = file.name,
        isDirectory = file.isDirectory,
        sizeBytes = if (file.isDirectory) 0L else file.length(),
        lastModified = file.lastModified(),
        childCount = 0,
        extension = file.extension.lowercase(),
        mimeType = "application/octet-stream",
        category = FileCategory.OTHER,
        isHidden = false,
        canRead = true,
        canWrite = true,
        permissionsLabel = "-rw"
    )

    @Test
    fun `vault pin hashing uses unique salt and verifies accurately`() {
        assertFalse(VaultSecurityUtils.isValidPinFormat("123"))
        assertFalse(VaultSecurityUtils.isValidPinFormat("1234567"))
        assertFalse(VaultSecurityUtils.isValidPinFormat("12a4"))
        assertTrue(VaultSecurityUtils.isValidPinFormat("1234"))
        assertTrue(VaultSecurityUtils.isValidPinFormat("654321"))

        val hash1 = VaultSecurityUtils.hashPin("2468")
        val hash2 = VaultSecurityUtils.hashPin("2468")
        assertNotEquals("Salted hashes for same PIN must differ", hash1, hash2)
        assertTrue(VaultSecurityUtils.verifyPin("2468", hash1))
        assertTrue(VaultSecurityUtils.verifyPin("2468", hash2))
        assertFalse(VaultSecurityUtils.verifyPin("2469", hash1))
        assertFalse(VaultSecurityUtils.verifyPin("2468", null))
        assertFalse(VaultSecurityUtils.verifyPin("2468", "malformed_hash"))
    }

    @Test
    fun `batch rename engine handles all modes and detects conflicts`() {
        val dir = tempFolder.newFolder("rename_engine")
        val f1 = File(dir, "holiday_photo.jpg").apply { writeText("a") }
        val f2 = File(dir, "beach_sunset.jpg").apply { writeText("b") }
        val existing = File(dir, "IMG_01.jpg").apply { writeText("c") }
        assertTrue(existing.exists())

        val items = listOf(dummyItem(f1), dummyItem(f2))

        // Prefix & Suffix keeping extension
        val prefixPreviews = BatchRenameEngine.generatePreviews(
            items = items,
            config = BatchRenameConfig(
                mode = BatchRenameMode.PREFIX_SUFFIX,
                prefix = "2026_",
                suffix = "_hd",
                keepExtension = true
            )
        )
        assertEquals("2026_holiday_photo_hd.jpg", prefixPreviews[0].newName)
        assertEquals("2026_beach_sunset_hd.jpg", prefixPreviews[1].newName)
        assertFalse(prefixPreviews.any { it.hasConflict })

        // Numbering colliding with external sibling IMG_01.jpg
        val numPreviews = BatchRenameEngine.generatePreviews(
            items = items,
            config = BatchRenameConfig(
                mode = BatchRenameMode.NUMBERING,
                baseName = "IMG_",
                startNumber = 1,
                numberDigits = 2,
                keepExtension = true
            )
        )
        assertEquals("IMG_01.jpg", numPreviews[0].newName)
        assertTrue("Expected collision with existing sibling", numPreviews[0].hasConflict)
        assertEquals("IMG_02.jpg", numPreviews[1].newName)
        assertFalse(numPreviews[1].hasConflict)

        // Find & Replace colliding within batch
        val dupPreviews = BatchRenameEngine.generatePreviews(
            items = items,
            config = BatchRenameConfig(
                mode = BatchRenameMode.FIND_REPLACE,
                findText = "holiday_photo",
                replaceText = "beach_sunset",
                keepExtension = true
            )
        )
        assertTrue(dupPreviews.all { it.hasConflict })

        // Title case
        val casePreviews = BatchRenameEngine.generatePreviews(
            items = items,
            config = BatchRenameConfig(
                mode = BatchRenameMode.CASE_STYLE,
                caseStyle = CaseStyle.TITLE_CASE,
                keepExtension = true
            )
        )
        assertEquals("Holiday_Photo.jpg", casePreviews[0].newName)
    }

    @Test
    fun `file repository compresses lists and safely extracts zip archives`() = runTest {
        val repo = newFileRepository()
        val srcDir = tempFolder.newFolder("zip_src")
        val subDir = File(srcDir, "docs").apply { mkdirs() }
        val fileA = File(srcDir, "hello.txt").apply { writeText("Xin chào PRO Files") }
        val fileB = File(subDir, "note.txt").apply { writeText("Nội dung con") }

        val destDir = tempFolder.newFolder("zip_out")
        val zipFile = repo.compressToZip(
            sourcePaths = listOf(fileA.absolutePath, subDir.absolutePath),
            rawZipName = "backup_test",
            destinationDir = destDir
        ).getOrThrow()

        assertTrue(zipFile.exists())
        assertEquals("backup_test.zip", zipFile.name)

        val entries = repo.listZipEntries(zipFile).getOrThrow()
        assertTrue(entries.any { it.entryName == "hello.txt" })
        assertTrue(entries.any { it.entryName == "docs/note.txt" })

        val extractDir = tempFolder.newFolder("zip_extract")
        val count = repo.extractZip(zipFile, extractDir).getOrThrow()
        assertEquals(2, count)
        assertEquals("Xin chào PRO Files", File(extractDir, "hello.txt").readText())
        assertEquals("Nội dung con", File(extractDir, "docs/note.txt").readText())
        assertTrue(fileB.exists())
    }

    @Test
    fun `extractZip rejects zip slip traversal entries`() = runTest {
        val repo = newFileRepository()
        val badZip = File(tempFolder.root, "malicious.zip")
        ZipOutputStream(badZip.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("../../escaped.txt"))
            zos.write("bad".toByteArray())
            zos.closeEntry()
        }
        val extractDir = tempFolder.newFolder("safe_target")
        val result = repo.extractZip(badZip, extractDir)
        assertTrue("Zip Slip traversal must fail", result.isFailure)
        assertFalse(File(tempFolder.root, "escaped.txt").exists())
    }

    @Test
    fun `batchRenameFiles performs atomic two-phase swap without losing files`() = runTest {
        val repo = newFileRepository()
        val dir = tempFolder.newFolder("atomic_swap")
        val fileA = File(dir, "alpha.txt").apply { writeText("CONTENT_A") }
        val fileB = File(dir, "beta.txt").apply { writeText("CONTENT_B") }

        val renamed = repo.batchRenameFiles(
            listOf(
                fileA.absolutePath to "beta.txt",
                fileB.absolutePath to "alpha.txt"
            )
        ).getOrThrow()

        assertEquals(2, renamed)
        assertEquals("CONTENT_B", File(dir, "alpha.txt").readText())
        assertEquals("CONTENT_A", File(dir, "beta.txt").readText())
    }

    @Test
    fun `document parsers read synthetic docx xlsx and csv accurately`() {
        val dir = tempFolder.newFolder("doc_parsers")

        // 1. DOCX
        val docx = File(dir, "sample.docx")
        ZipOutputStream(docx.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("word/document.xml"))
            zos.write(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
                  <w:body>
                    <w:p>
                      <w:pPr><w:pStyle w:val="Heading1"/></w:pPr>
                      <w:r><w:t>Báo cáo tổng hợp</w:t></w:r>
                    </w:p>
                    <w:p>
                      <w:r><w:rPr><w:b/></w:rPr><w:t>Dòng đậm</w:t></w:r>
                    </w:p>
                  </w:body>
                </w:document>
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()
        }
        val wordContent = DocumentParsers.parseWordDocument(docx)
        assertEquals(2, wordContent.blocks.size)
        val firstPara = wordContent.blocks[0] as WordBlock.Paragraph
        assertEquals(1, firstPara.headingLevel)
        assertEquals("Báo cáo tổng hợp", firstPara.spans.joinToString("") { it.text })
        val secondPara = wordContent.blocks[1] as WordBlock.Paragraph
        assertEquals("Dòng đậm", secondPara.spans.joinToString("") { it.text })
        assertTrue(secondPara.spans.first().bold)

        // 2. XLSX
        val xlsx = File(dir, "sheet.xlsx")
        ZipOutputStream(xlsx.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("xl/workbook.xml"))
            zos.write(
                """
                <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                  <sheets><sheet name="DoanhThu" sheetId="1" r:id="rId1"/></sheets>
                </workbook>
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("xl/_rels/workbook.xml.rels"))
            zos.write(
                """
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Target="worksheets/sheet1.xml"/>
                </Relationships>
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("xl/sharedStrings.xml"))
            zos.write(
                """
                <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                  <si><t>Tháng</t></si>
                  <si><t>Tháng 1</t></si>
                </sst>
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            zos.write(
                """
                <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                  <sheetData>
                    <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1"><v>100</v></c></row>
                    <row r="2"><c r="A2" t="s"><v>1</v></c><c r="B2"><v>250</v></c></row>
                  </sheetData>
                </worksheet>
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()
        }
        val wb = DocumentParsers.parseSpreadsheetDocument(xlsx)
        assertEquals(1, wb.sheets.size)
        assertEquals("DoanhThu", wb.sheets[0].name)
        assertEquals("Tháng", wb.sheets[0].rows[0][0])
        assertEquals("250", wb.sheets[0].rows[1][1])

        // 3. CSV
        val csv = File(dir, "data.csv").apply { writeText("Ten,So\n\"A, B\",42\n") }
        val csvWb = DocumentParsers.parseSpreadsheetDocument(csv)
        assertEquals("A, B", csvWb.sheets.first().rows[1][0])
        assertEquals("42", csvWb.sheets.first().rows[1][1])
    }

    @Test
    fun `presentation and epub parsers read synthetic pptx and epub files`() {
        val dir = tempFolder.newFolder("slides_books")

        // 1. PPTX
        val pptx = File(dir, "deck.pptx")
        ZipOutputStream(pptx.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("ppt/slides/slide1.xml"))
            zos.write(
                """
                <p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                       xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
                  <p:cSld><p:spTree>
                    <p:sp><p:txBody>
                      <a:p><a:r><a:t>Giới thiệu PRO Files</a:t></a:r></a:p>
                      <a:p><a:r><a:t>Hoàn toàn ngoại tuyến</a:t></a:r></a:p>
                    </p:txBody></p:sp>
                  </p:spTree></p:cSld>
                </p:sld>
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()
        }
        val presentation = PresentationAndEpubParsers.parsePresentation(pptx)
        assertEquals(1, presentation.slides.size)
        assertEquals("Giới thiệu PRO Files", presentation.slides[0].title)
        assertTrue(presentation.slides[0].bullets.contains("Hoàn toàn ngoại tuyến"))

        // 2. EPUB
        val epub = File(dir, "book.epub")
        ZipOutputStream(epub.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("META-INF/container.xml"))
            zos.write(
                """
                <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                  <rootfiles>
                    <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
                  </rootfiles>
                </container>
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("OEBPS/content.opf"))
            zos.write(
                """
                <package xmlns="http://www.idpf.org/2007/opf"
                         xmlns:dc="http://purl.org/dc/elements/1.1/">
                  <metadata>
                    <dc:title>Sổ Tay Kỹ Thuật</dc:title>
                    <dc:creator>PRO Author</dc:creator>
                  </metadata>
                  <manifest>
                    <item id="ch1" href="ch1.xhtml" media-type="application/xhtml+xml"/>
                  </manifest>
                  <spine><itemref idref="ch1"/></spine>
                </package>
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("OEBPS/ch1.xhtml"))
            zos.write(
                """
                <html><head><title>Chương Mở Đầu</title></head>
                <body>
                  <h1>Chương Mở Đầu</h1>
                  <p>Đây là đoạn văn thử nghiệm đầu tiên.</p>
                </body></html>
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()
        }
        val book = PresentationAndEpubParsers.parseEpub(epub)
        assertEquals("Sổ Tay Kỹ Thuật", book.title)
        assertEquals("PRO Author", book.author)
        assertEquals(1, book.chapters.size)
        assertEquals("Chương Mở Đầu", book.chapters[0].title)
        assertTrue(book.chapters[0].paragraphs.any { it.contains("đoạn văn thử nghiệm") })
    }

    @Test
    fun `archive sub-filter and jar detection filter workspace items accurately`() {
        assertEquals(FileCategory.ARCHIVE, FileCategory.fromFile(false, "jar", null))
        assertEquals(FileCategory.ARCHIVE, FileCategory.fromFile(false, "zip", null))
        assertEquals(FileCategory.ARCHIVE, FileCategory.fromFile(false, "rar", null))
        assertEquals(FileCategory.ARCHIVE, FileCategory.fromFile(false, "7z", null))

        val dir = tempFolder.newFolder("archives_tab")
        val zipItem = dummyItem(File(dir, "docs.zip").apply { writeText("z") })
        val rarItem = dummyItem(File(dir, "pack.rar").apply { writeText("r") })
        val sevenZItem = dummyItem(File(dir, "data.7z").apply { writeText("7") })
        val jarItem = dummyItem(File(dir, "plugin.jar").apply { writeText("j") })

        val baseTab = WorkspaceTab(
            id = "cat_archives",
            kind = TabKind.CATEGORY,
            title = "Tệp nén",
            quickFilter = QuickFilter.ARCHIVES,
            items = listOf(zipItem, rarItem, sevenZItem, jarItem)
        )

        assertTrue(baseTab.supportsArchiveSubFilters)
        assertEquals(4, baseTab.displayedItems.size)
        assertEquals(listOf(zipItem), baseTab.copy(selectedArchiveSubFilter = ArchiveSubFilter.ZIP).displayedItems)
        assertEquals(listOf(rarItem), baseTab.copy(selectedArchiveSubFilter = ArchiveSubFilter.RAR).displayedItems)
        assertEquals(listOf(sevenZItem), baseTab.copy(selectedArchiveSubFilter = ArchiveSubFilter.SEVEN_Z).displayedItems)
        assertEquals(listOf(jarItem), baseTab.copy(selectedArchiveSubFilter = ArchiveSubFilter.JAR).displayedItems)
    }

    @Test
    fun `new gallery waterfall and modern list presets map to expected styles`() {
        assertEquals(ViewStyle.GALLERY_GRID, ViewPreset.GALLERY_GRID.style)
        assertEquals(ViewStyle.WATERFALL, ViewPreset.WATERFALL.style)
        assertEquals(ViewStyle.MODERN_LIST, ViewPreset.MODERN_LIST.style)
    }

    @Test
    fun `scanJunkFiles groups duplicates protects oldest original and annotates reasons`() = runTest {
        val repo = newFileRepository()
        val root = tempFolder.newFolder("cleaner_dup_test")
        val dirA = File(root, "dirA").apply { mkdirs() }
        val dirB = File(root, "dirB").apply { mkdirs() }

        // Larger cluster: same filename in two folders (8192 bytes)
        val payloadLarge = ByteArray(8192) { (it % 251).toByte() }
        val largeOrig = File(dirA, "video_clip.bin").apply {
            writeBytes(payloadLarge)
            setLastModified(1_700_000_000_000L)
        }
        val largeCopy = File(dirB, "video_clip.bin").apply {
            writeBytes(payloadLarge)
            setLastModified(1_700_100_000_000L)
        }

        // Smaller cluster: different filenames in same folder (5120 bytes)
        val payloadSmall = ByteArray(5120) { ((it * 7) % 241).toByte() }
        val smallOrig = File(dirA, "report_v1.dat").apply {
            writeBytes(payloadSmall)
            setLastModified(1_700_000_000_000L)
        }
        val smallCopy = File(dirA, "report_copy.dat").apply {
            writeBytes(payloadSmall)
            setLastModified(1_700_200_000_000L)
        }

        // Unique file should not appear in duplicates
        File(dirA, "unique.dat").apply {
            writeBytes(ByteArray(5120) { 0x5A })
        }

        val result = repo.scanJunkFiles(root)
        val dupGroup = result.groups.first { it.category == CleanerCategory.DUPLICATE_FILES }
        assertEquals(2, dupGroup.duplicateClusters.size)

        // Largest reclaimable cluster comes first
        val firstCluster = dupGroup.duplicateClusters[0]
        assertEquals(largeOrig.absolutePath, firstCluster.originalFilePath)
        assertEquals(8192L, firstCluster.reclaimableBytes)
        assertTrue(firstCluster.reasonSummary.contains("SHA-256"))
        assertTrue(firstCluster.reasonSummary.contains("Cùng tên tệp"))
        assertEquals(1, firstCluster.items.count { it.isOriginalCopy })
        assertTrue(firstCluster.redundantItems.single().duplicateReason!!.contains("Cùng tên"))

        // Second cluster has different filenames in same folder
        val secondCluster = dupGroup.duplicateClusters[1]
        assertEquals(smallOrig.absolutePath, secondCluster.originalFilePath)
        assertEquals(5120L, secondCluster.reclaimableBytes)
        assertTrue(secondCluster.reasonSummary.contains("SHA-256"))
        assertTrue(secondCluster.reasonSummary.contains("Khác tên tệp"))
        assertTrue(secondCluster.reasonSummary.contains("Cùng thư mục"))
        assertTrue(secondCluster.redundantItems.single().duplicateReason!!.contains("Khác tên"))

        // Originals must never appear in deletable group.items
        val deletablePaths = dupGroup.items.map { it.path }.toSet()
        assertEquals(setOf(largeCopy.absolutePath, smallCopy.absolutePath), deletablePaths)
        assertFalse(deletablePaths.contains(largeOrig.absolutePath))
        assertFalse(deletablePaths.contains(smallOrig.absolutePath))
    }
}
