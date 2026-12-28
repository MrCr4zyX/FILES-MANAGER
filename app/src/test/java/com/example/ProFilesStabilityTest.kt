package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioPlaybackState
import com.example.audio.CdArtworkRenderer
import com.example.data.FileRepository
import com.example.model.AnalyzeFilter
import com.example.model.AnalyzeOverviewBreakdown
import com.example.model.ArchiveSubFilter
import com.example.model.CleanerCategory
import com.example.model.CleanerGroup
import com.example.model.CleanerItem
import com.example.model.ComprehensiveStorageAnalysis
import com.example.model.DuplicateCluster
import com.example.model.DuplicateKeepRule
import com.example.model.DuplicateMediaFilter
import com.example.model.DuplicateSortOption
import com.example.model.FileCategory
import com.example.model.FileItem
import com.example.model.QuickFilter
import com.example.model.StorageFolderStat
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.example.model.TabKind
import com.example.model.ViewPreset
import com.example.model.ViewStyle
import com.example.model.WorkspaceTab
import com.example.ui.theme.CategoryApkColor
import com.example.ui.theme.CategoryCodeColor
import com.example.ui.theme.CategoryDocumentColor
import com.example.ui.theme.readableAccentText
import com.example.util.BatchRenameConfig
import com.example.util.BatchRenameEngine
import com.example.util.BatchRenameMode
import com.example.util.CaseStyle
import com.example.util.DocumentParsers
import com.example.util.DuplicateAnalyzerUtils
import com.example.util.MultiFileStatsUtils
import com.example.util.PresentationAndEpubParsers
import com.example.util.SelectionRangeUtils
import android.graphics.Bitmap
import android.media.ExifInterface
import com.example.audio.PlaybackMode
import com.example.audio.RepeatMode
import com.example.cloud.CloudOAuthManager
import com.example.cloud.CloudProvider
import com.example.cloud.GoogleDriveClient
import com.example.model.ClipboardOperation
import com.example.model.ConflictResolution
import com.example.model.SearchDateFilter
import com.example.model.SearchFilterConfig
import com.example.model.SearchSizeFilter
import com.example.model.SortDirection
import com.example.model.SortOption
import com.example.network.LocalFtpServer
import com.example.network.LocalHttpFileServer
import com.example.network.ViewOnPcSettings
import com.example.network.WifiNetworkUtils
import com.example.util.AdvancedSearchUtils
import com.example.util.ChecksumMatchState
import com.example.util.EmulatorSampleFilesSeeder
import com.example.util.ExcelColumnFilterConfig
import com.example.util.ExcelCustomFilterOp
import com.example.util.ExcelDedupeMode
import com.example.util.ExcelSmartTools
import com.example.util.ExcelSortOrder
import com.example.util.FileChecksumUtils
import com.example.util.Formatters
import com.example.util.ImageExifUtils
import com.example.util.LrcParser
import com.example.util.SubtitleParser
import com.example.util.VaultSecurityUtils
import com.example.util.WallpaperImageOptimizer
import com.example.util.WordBlock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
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

    @Test
    fun `readableAccentText darkens bright accents on light surfaces only`() {
        val brightColors = listOf(
            CategoryDocumentColor,
            CategoryApkColor,
            CategoryCodeColor,
            Color(0xFFF59E0B)
        )
        for (color in brightColors) {
            val onDark = readableAccentText(color, isLightSurface = false)
            assertEquals("Accent must stay unchanged on dark surfaces", color, onDark)

            val onLight = readableAccentText(color, isLightSurface = true)
            assertTrue(
                "Accent $color should darken on light surfaces (orig=${color.luminance()}, new=${onLight.luminance()})",
                onLight.luminance() < color.luminance()
            )
            assertEquals("Alpha must be preserved", color.alpha, onLight.alpha, 0.001f)
        }

        val alreadyDark = Color(0xFF0F172A)
        assertEquals(alreadyDark, readableAccentText(alreadyDark, isLightSurface = true))
    }

    @Test
    fun `duplicate analyzer utils apply keep rules protect locked paths and filter sort`() {
        val camOld = CleanerItem(
            path = "/storage/emulated/0/DCIM/Camera/photo.jpg",
            name = "photo.jpg",
            parentPath = "/storage/emulated/0/DCIM/Camera",
            sizeBytes = 200_000L,
            isDirectory = false,
            category = CleanerCategory.DUPLICATE_FILES,
            lastModified = 1_700_000_000_000L
        )
        val dlCopyNew = CleanerItem(
            path = "/storage/emulated/0/Download/photo (1).jpg",
            name = "photo (1).jpg",
            parentPath = "/storage/emulated/0/Download",
            sizeBytes = 200_000L,
            isDirectory = false,
            category = CleanerCategory.DUPLICATE_FILES,
            lastModified = 1_700_500_000_000L
        )
        val otherMid = CleanerItem(
            path = "/storage/emulated/0/Misc/p.jpg",
            name = "p.jpg",
            parentPath = "/storage/emulated/0/Misc",
            sizeBytes = 200_000L,
            isDirectory = false,
            category = CleanerCategory.DUPLICATE_FILES,
            lastModified = 1_700_250_000_000L
        )
        val items = listOf(dlCopyNew, otherMid, camOld)

        assertEquals(camOld.path, DuplicateAnalyzerUtils.chooseKeeper(items, DuplicateKeepRule.OLDEST).path)
        assertEquals(dlCopyNew.path, DuplicateAnalyzerUtils.chooseKeeper(items, DuplicateKeepRule.NEWEST).path)
        assertEquals(otherMid.path, DuplicateAnalyzerUtils.chooseKeeper(items, DuplicateKeepRule.SHORTEST_NAME).path)
        assertEquals(camOld.path, DuplicateAnalyzerUtils.chooseKeeper(items, DuplicateKeepRule.MAIN_FOLDER).path)

        // NEWEST tie-break prefers shorter path
        val newerShort = camOld.copy(path = "/a/b.jpg", lastModified = 1_700_900_000_000L)
        val newerLong = camOld.copy(path = "/a/very/long/path/b.jpg", lastModified = 1_700_900_000_000L)
        assertEquals(newerShort.path, DuplicateAnalyzerUtils.chooseKeeper(listOf(newerLong, newerShort), DuplicateKeepRule.NEWEST).path)

        // Copy-name detection prefers non-copy even if slightly longer
        val cleanLong = otherMid.copy(name = "holiday_2026.jpg", path = "/x/holiday_2026.jpg")
        val copyShort = otherMid.copy(name = "a (1).jpg", path = "/x/a (1).jpg")
        assertTrue(DuplicateAnalyzerUtils.looksLikeCopyName("a (1).jpg"))
        assertTrue(DuplicateAnalyzerUtils.looksLikeCopyName("doc - copy.pdf"))
        assertFalse(DuplicateAnalyzerUtils.looksLikeCopyName("holiday_2026.jpg"))
        assertEquals(cleanLong.path, DuplicateAnalyzerUtils.chooseKeeper(listOf(copyShort, cleanLong), DuplicateKeepRule.SHORTEST_NAME).path)

        val imgCluster = DuplicateCluster(
            id = "c_img",
            signatureShort = "AAA11111",
            fileSizeBytes = 200_000L,
            reasonSummary = "img",
            originalFileName = camOld.name,
            originalFilePath = camOld.path,
            items = items
        )
        val docItem1 = camOld.copy(path = "/Documents/report.pdf", name = "report.pdf", parentPath = "/Documents", sizeBytes = 900_000L, lastModified = 1_700_100_000_000L)
        val docItem2 = camOld.copy(path = "/Download/report_copy.pdf", name = "report_copy.pdf", parentPath = "/Download", sizeBytes = 900_000L, lastModified = 1_700_900_000_000L)
        val docCluster = DuplicateCluster(
            id = "c_doc",
            signatureShort = "BBB22222",
            fileSizeBytes = 900_000L,
            reasonSummary = "doc",
            originalFileName = docItem1.name,
            originalFilePath = docItem1.path,
            items = listOf(docItem1, docItem2)
        )

        // Protected paths must never be auto-selected
        val autoSelected = DuplicateAnalyzerUtils.computeAutoSelectedPaths(
            clusters = listOf(imgCluster),
            rule = DuplicateKeepRule.MAIN_FOLDER,
            protectedPaths = setOf(dlCopyNew.path)
        )
        assertEquals(setOf(otherMid.path), autoSelected)
        assertFalse(autoSelected.contains(camOld.path))
        assertFalse(autoSelected.contains(dlCopyNew.path))

        // Filtering & Sorting
        val allClusters = listOf(imgCluster, docCluster)
        assertEquals(listOf("c_img"), DuplicateAnalyzerUtils.filterAndSortClusters(allClusters, DuplicateMediaFilter.IMAGES, "", DuplicateSortOption.RECLAIMABLE_DESC).map { it.id })
        assertEquals(listOf("c_doc"), DuplicateAnalyzerUtils.filterAndSortClusters(allClusters, DuplicateMediaFilter.DOCUMENTS, "", DuplicateSortOption.RECLAIMABLE_DESC).map { it.id })
        assertEquals(listOf("c_img"), DuplicateAnalyzerUtils.filterAndSortClusters(allClusters, DuplicateMediaFilter.ALL, "aaa111", DuplicateSortOption.RECLAIMABLE_DESC).map { it.id })
        assertEquals(listOf("c_doc"), DuplicateAnalyzerUtils.filterAndSortClusters(allClusters, DuplicateMediaFilter.ALL, "documents", DuplicateSortOption.RECLAIMABLE_DESC).map { it.id })
        assertEquals(listOf("c_doc", "c_img"), DuplicateAnalyzerUtils.filterAndSortClusters(allClusters, DuplicateMediaFilter.ALL, "", DuplicateSortOption.RECLAIMABLE_DESC).map { it.id })
        assertEquals(listOf("c_img", "c_doc"), DuplicateAnalyzerUtils.filterAndSortClusters(allClusters, DuplicateMediaFilter.ALL, "", DuplicateSortOption.COUNT_DESC).map { it.id })
        assertEquals(listOf("c_doc", "c_img"), DuplicateAnalyzerUtils.filterAndSortClusters(allClusters, DuplicateMediaFilter.ALL, "", DuplicateSortOption.NEWEST_FIRST).map { it.id })
    }

    @Test
    fun `scanDuplicateClusters handles large files with two stage hashing without false positives`() = runTest {
        val repo = newFileRepository()
        val root = tempFolder.newFolder("large_dup_scan")
        val size = 300 * 1024 // > 256 KB to trigger Stage 1 partial fingerprint

        val payload = ByteArray(size) { ((it * 31) % 253).toByte() }
        val dup1 = File(root, "big_original.mp4").apply {
            writeBytes(payload)
            setLastModified(1_700_000_000_000L)
        }
        val dup2 = File(root, "big_copy.mp4").apply {
            writeBytes(payload)
            setLastModified(1_700_300_000_000L)
        }

        // Same size & same head+tail, differs only in middle chunk -> must NOT be grouped
        val diffMiddle = payload.copyOf()
        diffMiddle[size / 2] = (diffMiddle[size / 2].toInt() xor 0xFF).toByte()
        File(root, "big_diff_middle.mp4").apply {
            writeBytes(diffMiddle)
        }

        // Same size & same head+mid+tail 64KB chunks, differs at 80KB (between head & mid) -> Stage 2 must reject
        val diffBetween = payload.copyOf()
        diffBetween[80 * 1024] = (diffBetween[80 * 1024].toInt() xor 0xFF).toByte()
        File(root, "big_diff_between.mp4").apply {
            writeBytes(diffBetween)
        }

        val clusters = repo.scanDuplicateClusters(root)
        assertEquals(1, clusters.size)
        val cluster = clusters.single()
        assertEquals(size.toLong(), cluster.fileSizeBytes)
        assertEquals(size.toLong(), cluster.reclaimableBytes)
        assertEquals(setOf(dup1.absolutePath, dup2.absolutePath), cluster.items.map { it.path }.toSet())
    }

    @Test
    fun `pruneDuplicateClusters promotes oldest surviving file and drops singletons`() {
        val orig = CleanerItem(
            path = "/storage/DCIM/a.jpg",
            name = "a.jpg",
            parentPath = "/storage/DCIM",
            sizeBytes = 50_000L,
            isDirectory = false,
            category = CleanerCategory.DUPLICATE_FILES,
            lastModified = 1_700_000_000_000L,
            isOriginalCopy = true
        )
        val mid = orig.copy(
            path = "/storage/Download/a_mid.jpg",
            name = "a_mid.jpg",
            parentPath = "/storage/Download",
            lastModified = 1_700_200_000_000L,
            isOriginalCopy = false
        )
        val newest = orig.copy(
            path = "/storage/Download/a_new.jpg",
            name = "a_new.jpg",
            parentPath = "/storage/Download",
            lastModified = 1_700_400_000_000L,
            isOriginalCopy = false
        )
        val cluster = DuplicateCluster(
            id = "dup_50000_ABCDEF12",
            signatureShort = "ABCDEF12",
            fileSizeBytes = 50_000L,
            reasonSummary = "Trùng 100%",
            originalFileName = orig.name,
            originalFilePath = orig.path,
            items = listOf(orig, mid, newest)
        )

        // Delete original -> mid must be promoted as new original
        val afterDeleteOrig = DuplicateAnalyzerUtils.pruneDuplicateClusters(
            clusters = listOf(cluster),
            deletedPaths = setOf(orig.path)
        )
        assertEquals(1, afterDeleteOrig.size)
        val updated = afterDeleteOrig.single()
        assertEquals(mid.path, updated.originalFilePath)
        assertEquals(mid.name, updated.originalFileName)
        assertEquals(50_000L, updated.reclaimableBytes)
        assertTrue(updated.items.first { it.path == mid.path }.isOriginalCopy)
        assertFalse(updated.items.first { it.path == newest.path }.isOriginalCopy)

        // Delete another copy leaving 1 item -> cluster must disappear
        val afterSingleton = DuplicateAnalyzerUtils.pruneDuplicateClusters(
            clusters = afterDeleteOrig,
            deletedPaths = setOf(newest.path)
        )
        assertTrue(afterSingleton.isEmpty())
    }

    @Test
    fun `pruneAnalysisAfterDeletion updates stats without double counting and respects trash mode`() {
        val orig = CleanerItem(
            path = "/root/DCIM/v.mp4",
            name = "v.mp4",
            parentPath = "/root/DCIM",
            sizeBytes = 100_000L,
            isDirectory = false,
            category = CleanerCategory.DUPLICATE_FILES,
            lastModified = 1_700_000_000_000L,
            isOriginalCopy = true
        )
        val copy = orig.copy(
            path = "/root/Download/v_copy.mp4",
            name = "v_copy.mp4",
            parentPath = "/root/Download",
            lastModified = 1_700_100_000_000L,
            isOriginalCopy = false
        )
        val cluster = DuplicateCluster(
            id = "dup_100k",
            signatureShort = "11223344",
            fileSizeBytes = 100_000L,
            reasonSummary = "dup",
            originalFileName = orig.name,
            originalFilePath = orig.path,
            items = listOf(orig, copy)
        )
        val copyFileItem = FileItem(
            path = copy.path,
            name = copy.name,
            isDirectory = false,
            sizeBytes = 100_000L,
            lastModified = copy.lastModified,
            childCount = 0,
            extension = "mp4",
            mimeType = "video/mp4",
            category = FileCategory.VIDEO,
            isHidden = false,
            canRead = true,
            canWrite = true,
            permissionsLabel = "-rw"
        )
        val analysis = ComprehensiveStorageAnalysis(
            filter = AnalyzeFilter.DUPLICATES,
            overview = AnalyzeOverviewBreakdown(
                totalStorageBytes = 1_000_000L,
                usedStorageBytes = 500_000L,
                filteredBytes = 100_000L,
                filteredFileCount = 1
            ),
            folderStats = listOf(
                StorageFolderStat(name = "Download", path = "/root/Download", sizeBytes = 250_000L, itemCount = 3),
                StorageFolderStat(name = "DCIM", path = "/root/DCIM", sizeBytes = 200_000L, itemCount = 2)
            ),
            largeFiles = listOf(copyFileItem),
            recentFiles = listOf(copyFileItem),
            duplicateClusters = listOf(cluster)
        )

        // Move to Trash (permanent = false): usedStorageBytes unchanged, duplicate filteredBytes drops to 0
        val trashed = DuplicateAnalyzerUtils.pruneAnalysisAfterDeletion(
            analysis = analysis,
            deletedPaths = setOf(copy.path),
            permanent = false
        )
        assertTrue(trashed.duplicateClusters.isEmpty())
        assertTrue(trashed.largeFiles.isEmpty())
        assertTrue(trashed.recentFiles.isEmpty())
        assertEquals(500_000L, trashed.overview.usedStorageBytes)
        assertEquals(0L, trashed.overview.filteredBytes)
        assertEquals(0, trashed.overview.filteredFileCount)
        // Download shrunk by exactly 100_000 (not double/triple counted across dup + large + recent)
        assertEquals(150_000L, trashed.folderStats.first { it.name == "Download" }.sizeBytes)
        assertEquals(2, trashed.folderStats.first { it.name == "Download" }.itemCount)
        assertEquals(200_000L, trashed.folderStats.first { it.name == "DCIM" }.sizeBytes)

        // Permanent delete: usedStorageBytes drops by exactly 100_000
        val permanent = DuplicateAnalyzerUtils.pruneAnalysisAfterDeletion(
            analysis = analysis,
            deletedPaths = setOf(copy.path),
            permanent = true
        )
        assertEquals(400_000L, permanent.overview.usedStorageBytes)

        // Cleaner group helper drops empty group
        val dupGroup = CleanerGroup(
            category = CleanerCategory.DUPLICATE_FILES,
            items = listOf(copy),
            duplicateClusters = listOf(cluster)
        )
        assertTrue(DuplicateAnalyzerUtils.pruneCleanerGroups(listOf(dupGroup), setOf(copy.path)).isEmpty())
    }

    @Test
    fun `selection range utils toggle select all and select contiguous ranges accurately`() {
        val visible = listOf("/f/1", "/f/2", "/f/3", "/f/4", "/f/5")

        // Toggle select all from empty -> selects all
        val allSelected = SelectionRangeUtils.toggleSelectAll(visible, emptySet())
        assertEquals(visible.toSet(), allSelected)
        assertTrue(SelectionRangeUtils.isAllVisibleSelected(visible, allSelected))

        // Toggle select all when all selected -> deselects all
        val deselected = SelectionRangeUtils.toggleSelectAll(visible, allSelected)
        assertTrue(deselected.isEmpty())
        assertFalse(SelectionRangeUtils.isAllVisibleSelected(visible, deselected))

        // Toggle select all from partial -> selects all
        val fromPartial = SelectionRangeUtils.toggleSelectAll(visible, setOf("/f/2"))
        assertEquals(visible.toSet(), fromPartial)

        // Empty list edge case
        assertFalse(SelectionRangeUtils.isAllVisibleSelected(emptyList(), emptySet()))
        assertTrue(SelectionRangeUtils.toggleSelectAll(emptyList(), setOf("/f/1")).isEmpty())

        // fillRangeBetweenSelectedOrNull with < 2 selected -> null
        assertNull(SelectionRangeUtils.fillRangeBetweenSelectedOrNull(visible, setOf("/f/2")))

        // fillRangeBetweenSelectedOrNull with already contiguous selection -> null
        assertNull(SelectionRangeUtils.fillRangeBetweenSelectedOrNull(visible, setOf("/f/2", "/f/3")))

        // fillRangeBetweenSelectedOrNull with gap -> fills [1..4]
        val filled = SelectionRangeUtils.fillRangeBetweenSelectedOrNull(visible, setOf("/f/2", "/f/5"))
        assertEquals(setOf("/f/2", "/f/3", "/f/4", "/f/5"), filled?.first)
        assertEquals(4, filled?.second)

        // selectContiguousRange forward and backward, preserving prior selection
        val forward = SelectionRangeUtils.selectContiguousRange(
            visiblePaths = visible,
            currentSelected = setOf("/f/1"),
            anchorPath = "/f/2",
            targetPath = "/f/4"
        )
        assertEquals(setOf("/f/1", "/f/2", "/f/3", "/f/4"), forward.first)
        assertEquals(3, forward.second)

        val backward = SelectionRangeUtils.selectContiguousRange(
            visiblePaths = visible,
            currentSelected = emptySet(),
            anchorPath = "/f/5",
            targetPath = "/f/3"
        )
        assertEquals(setOf("/f/3", "/f/4", "/f/5"), backward.first)
        assertEquals(3, backward.second)
    }

    @Test
    fun `cd artwork renderer creates circular disc and rotates preserving size`() {
        val disc = CdArtworkRenderer.createCdBitmap(albumArt = null, sizePx = 112)
        assertEquals(112, disc.width)
        assertEquals(112, disc.height)
        // Outer corner must stay transparent (circular mask)
        assertEquals(0, android.graphics.Color.alpha(disc.getPixel(0, 0)))

        val rotated = CdArtworkRenderer.rotateBitmap(disc, 45f)
        assertEquals(112, rotated.width)
        assertEquals(112, rotated.height)

        val dir = tempFolder.newFolder("audio_state_test")
        val t1 = dummyItem(File(dir, "track1.mp3").apply { writeText("1") })
        val t2 = dummyItem(File(dir, "track2.mp3").apply { writeText("2") })

        val idle = AudioPlaybackState()
        assertFalse(idle.isActive)
        assertFalse(idle.canGoNext)
        assertFalse(idle.canGoPrevious)

        val playingFirst = AudioPlaybackState(
            currentItem = t1,
            playlist = listOf(t1, t2),
            title = "Bài 1",
            isPlaying = true,
            isLooping = false
        )
        assertTrue(playingFirst.isActive)
        assertEquals(0, playingFirst.currentIndex)
        assertTrue(playingFirst.canGoNext)
        assertFalse(playingFirst.canGoPrevious)
        assertTrue(playingFirst.copy(isLooping = true).canGoPrevious)
    }

    @Test
    fun `wallpaper image optimizer downscales 4k clamps crop rect and preserves aspect`() {
        // 1. inSampleSize safely downscales 4K/8K without shrinking small inputs
        assertEquals(2, WallpaperImageOptimizer.calculateInSampleSize(3840, 2160, 1080))
        assertEquals(1, WallpaperImageOptimizer.calculateInSampleSize(3840, 2160, 2048))
        assertEquals(4, WallpaperImageOptimizer.calculateInSampleSize(7680, 4320, 1080))
        assertEquals(1, WallpaperImageOptimizer.calculateInSampleSize(800, 600, 1080))

        // 2. computeCropRect centered at 1x on 16:9 image into 9:20 frame
        val frameAspect = 1080f / 2400f // 0.45
        val centered = WallpaperImageOptimizer.computeCropRect(
            srcWidth = 3840,
            srcHeight = 2160,
            frameAspect = frameAspect,
            zoom = 1f,
            panXFraction = 0f,
            panYFraction = 0f
        )
        assertEquals(2160, centered.height)
        assertEquals(972, centered.width)
        assertEquals((3840 - 972) / 2, centered.left)
        assertEquals(0, centered.top)

        // 3. computeCropRect zooms and clamps pan fractions within bounds
        val farLeft = WallpaperImageOptimizer.computeCropRect(3840, 2160, frameAspect, 2f, -5f, -5f)
        assertEquals(0, farLeft.left)
        assertEquals(0, farLeft.top)
        assertEquals(486, farLeft.width)
        assertEquals(1080, farLeft.height)

        val farRight = WallpaperImageOptimizer.computeCropRect(3840, 2160, frameAspect, 2f, 5f, 5f)
        assertEquals(3840, farRight.left + farRight.width)
        assertEquals(2160, farRight.top + farRight.height)

        // 4. computeOptimizedResolution caps 4K inputs and never upscales small inputs
        val downscaled = WallpaperImageOptimizer.computeOptimizedResolution(3840, 2160, 1080, 2400)
        assertEquals(1080, downscaled.width)
        assertEquals(608, downscaled.height)

        val tallDownscaled = WallpaperImageOptimizer.computeOptimizedResolution(1800, 4000, 1080, 2400)
        assertEquals(1080, tallDownscaled.width)
        assertEquals(2400, tallDownscaled.height)

        val small = WallpaperImageOptimizer.computeOptimizedResolution(600, 800, 1080, 2400)
        assertEquals(600, small.width)
        assertEquals(800, small.height)

        // 5. cropAndOptimizeBitmap caps output size and keeps aspect ratio without recycling source
        val source = Bitmap.createBitmap(2400, 1600, Bitmap.Config.ARGB_8888)
        val result = WallpaperImageOptimizer.cropAndOptimizeBitmap(
            source = source,
            frameAspect = 0.5f,
            zoom = 1f,
            panXFraction = 0.25f,
            panYFraction = 0f,
            maxWidth = 1080,
            maxHeight = 2400
        )
        assertFalse(source.isRecycled)
        assertTrue(result.width <= 1080)
        assertTrue(result.height <= 2400)
        assertEquals(0.5f, result.width.toFloat() / result.height.toFloat(), 0.02f)
        source.recycle()
        if (result !== source) result.recycle()
    }

    @Test
    fun `audio playback resolver stops single track and handles shuffle accurately`() {
        // Single track auto-completion with autoAdvance = false MUST stop (return null)
        assertNull(
            AudioPlaybackState.resolveNextIndex(
                currentIndex = 0,
                playlistSize = 1,
                isShuffle = false,
                isLooping = false,
                isAutoCompletion = true,
                autoAdvance = false
            )
        )
        // Even in a multi-item queue, autoAdvance = false stops after current track finishes
        assertNull(
            AudioPlaybackState.resolveNextIndex(
                currentIndex = 0,
                playlistSize = 3,
                isShuffle = false,
                isLooping = false,
                isAutoCompletion = true,
                autoAdvance = false
            )
        )
        // Multi-item queue with autoAdvance = true advances sequentially and stops at end
        assertEquals(
            1,
            AudioPlaybackState.resolveNextIndex(
                currentIndex = 0,
                playlistSize = 3,
                isShuffle = false,
                isLooping = false,
                isAutoCompletion = true,
                autoAdvance = true
            )
        )
        assertNull(
            AudioPlaybackState.resolveNextIndex(
                currentIndex = 2,
                playlistSize = 3,
                isShuffle = false,
                isLooping = false,
                isAutoCompletion = true,
                autoAdvance = true
            )
        )
        // Looping wraps around to index 0
        assertEquals(
            0,
            AudioPlaybackState.resolveNextIndex(
                currentIndex = 2,
                playlistSize = 3,
                isShuffle = false,
                isLooping = true,
                isAutoCompletion = true,
                autoAdvance = true
            )
        )
        // Shuffle with multiple tracks never picks the exact same current index
        val shuffled = AudioPlaybackState.resolveNextIndex(
            currentIndex = 1,
            playlistSize = 4,
            isShuffle = true,
            isLooping = false,
            isAutoCompletion = false,
            autoAdvance = true
        )
        assertNotEquals(1, shuffled)
        assertTrue(shuffled != null && shuffled in 0..3)
    }

    @Test
    fun `multi file stats utils count recursively calculate 4kb blocks and format vietnamese bytes`() {
        assertEquals(0L, MultiFileStatsUtils.allocatedSizeForFile(0L))
        assertEquals(4096L, MultiFileStatsUtils.allocatedSizeForFile(1L))
        assertEquals(4096L, MultiFileStatsUtils.allocatedSizeForFile(4096L))
        assertEquals(8192L, MultiFileStatsUtils.allocatedSizeForFile(4097L))

        val root = tempFolder.newFolder("multi_stats_test")
        val sub = File(root, "sub").apply { mkdirs() }
        val f1 = File(root, "a.bin").apply { writeBytes(ByteArray(100)) }
        File(sub, "b.bin").apply { writeBytes(ByteArray(5000)) }

        val stats = MultiFileStatsUtils.computeStats(listOf(f1.absolutePath, sub.absolutePath))
        assertEquals(2, stats.fileCount)
        assertEquals(1, stats.folderCount)
        assertEquals(5100L, stats.totalSizeBytes)
        assertEquals(4096L + 8192L, stats.allocatedBytes)

        assertEquals("26.596.342 Byte", MultiFileStatsUtils.formatExactBytes(26_596_342L))
        assertEquals("25,36 MB", MultiFileStatsUtils.formatSizeVi(26_596_342L))
    }

    @Test
    fun `exif orientation rotation helper steps clockwise and wraps cleanly`() {
        assertEquals(
            ExifInterface.ORIENTATION_ROTATE_90,
            ImageExifUtils.rotateExifOrientation(ExifInterface.ORIENTATION_NORMAL, 90)
        )
        assertEquals(
            ExifInterface.ORIENTATION_ROTATE_180,
            ImageExifUtils.rotateExifOrientation(ExifInterface.ORIENTATION_ROTATE_90, 90)
        )
        assertEquals(
            ExifInterface.ORIENTATION_ROTATE_270,
            ImageExifUtils.rotateExifOrientation(ExifInterface.ORIENTATION_ROTATE_180, 90)
        )
        assertEquals(
            ExifInterface.ORIENTATION_NORMAL,
            ImageExifUtils.rotateExifOrientation(ExifInterface.ORIENTATION_ROTATE_270, 90)
        )
        assertEquals(
            ExifInterface.ORIENTATION_ROTATE_270,
            ImageExifUtils.rotateExifOrientation(ExifInterface.ORIENTATION_NORMAL, 270)
        )
        assertEquals(
            ExifInterface.ORIENTATION_ROTATE_90,
            ImageExifUtils.rotateExifOrientation(ExifInterface.ORIENTATION_ROTATE_90, 0)
        )
    }

    @Test
    fun `subtitle parser reads srt and ass cues and finds active cue via binary search`() {
        val srt = """
            1
            00:00:01,000 --> 00:00:04,500
            <i>Xin chào</i> thế giới!

            2
            00:00:06,200 --> 00:00:09,000
            Dòng thứ hai
        """.trimIndent()
        val srtCues = SubtitleParser.parseSrt(srt)
        assertEquals(2, srtCues.size)
        assertEquals("Xin chào thế giới!", srtCues[0].text)
        assertNull(SubtitleParser.findActiveCue(srtCues, 500))
        assertEquals("Xin chào thế giới!", SubtitleParser.findActiveCue(srtCues, 2500)?.text)
        assertNull(SubtitleParser.findActiveCue(srtCues, 5000))
        assertEquals("Dòng thứ hai", SubtitleParser.findActiveCue(srtCues, 6200)?.text)

        val ass = """
            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:02.50,0:00:05.00,Default,,0,0,0,,{\an8}Câu đầu tiên\NDòng phụ
        """.trimIndent()
        val assCues = SubtitleParser.parseAss(ass)
        assertEquals(1, assCues.size)
        assertEquals(2500, assCues[0].startMs)
        assertEquals(5000, assCues[0].endMs)
        assertEquals("Câu đầu tiên\nDòng phụ", assCues[0].text)
    }

    @Test
    fun `lrc parser handles multiple timestamps ignores metadata and finds active index`() {
        val lrc = """
            [ti:Bài hát thử nghiệm]
            [ar:PRO Artist]
            [00:10.50][00:40.00]Điệp khúc lặp lại
            [00:22.100]Câu hát giữa
        """.trimIndent()
        val lines = LrcParser.parseLrc(lrc)
        assertEquals(3, lines.size)
        assertEquals(10_500, lines[0].timestampMs)
        assertEquals(22_100, lines[1].timestampMs)
        assertEquals(40_000, lines[2].timestampMs)
        assertEquals("Điệp khúc lặp lại", lines[0].text)
        assertEquals("Điệp khúc lặp lại", lines[2].text)

        assertEquals(-1, LrcParser.findActiveLineIndex(lines, 5_000))
        assertEquals(0, LrcParser.findActiveLineIndex(lines, 10_500))
        assertEquals(1, LrcParser.findActiveLineIndex(lines, 35_000))
        assertEquals(2, LrcParser.findActiveLineIndex(lines, 42_000))
    }

    @Test
    fun `repeat mode cycles 3 states resolves indices and reorders playlist items`() {
        assertEquals(RepeatMode.REPEAT_ALL, RepeatMode.OFF.next())
        assertEquals(RepeatMode.REPEAT_ONE, RepeatMode.REPEAT_ALL.next())
        assertEquals(RepeatMode.OFF, RepeatMode.REPEAT_ONE.next())

        assertNull(
            AudioPlaybackState.resolveNextIndex(
                currentIndex = 2,
                playlistSize = 3,
                isShuffle = false,
                repeatMode = RepeatMode.OFF,
                isAutoCompletion = true,
                autoAdvance = true
            )
        )
        assertEquals(
            0,
            AudioPlaybackState.resolveNextIndex(
                currentIndex = 2,
                playlistSize = 3,
                isShuffle = false,
                repeatMode = RepeatMode.REPEAT_ALL,
                isAutoCompletion = true,
                autoAdvance = true
            )
        )
        assertEquals(
            1,
            AudioPlaybackState.resolveNextIndex(
                currentIndex = 1,
                playlistSize = 3,
                isShuffle = false,
                repeatMode = RepeatMode.REPEAT_ONE,
                isAutoCompletion = true,
                autoAdvance = true
            )
        )

        val reordered = AudioPlaybackState.moveItem(listOf("A", "B", "C", "D"), 0, 2)
        assertEquals(listOf("B", "C", "A", "D"), reordered)
        val unchanged = AudioPlaybackState.moveItem(listOf("A", "B"), 0, 5)
        assertEquals(listOf("A", "B"), unchanged)
    }

    @Test
    fun `unified playback mode cycles in order maps state and detailed file size formats bytes`() {
        assertEquals(PlaybackMode.LOOP_ALL, PlaybackMode.SHUFFLE.next())
        assertEquals(PlaybackMode.REPEAT_ONE, PlaybackMode.LOOP_ALL.next())
        assertEquals(PlaybackMode.NO_LOOP, PlaybackMode.REPEAT_ONE.next())
        assertEquals(PlaybackMode.SHUFFLE, PlaybackMode.NO_LOOP.next())

        assertEquals(PlaybackMode.SHUFFLE, AudioPlaybackState(isShuffle = true).playbackMode)
        assertEquals(PlaybackMode.LOOP_ALL, AudioPlaybackState(repeatMode = RepeatMode.REPEAT_ALL).playbackMode)
        assertEquals(PlaybackMode.REPEAT_ONE, AudioPlaybackState(repeatMode = RepeatMode.REPEAT_ONE).playbackMode)
        assertEquals(PlaybackMode.NO_LOOP, AudioPlaybackState(repeatMode = RepeatMode.OFF).playbackMode)

        assertEquals("0 B (0 Byte)", Formatters.formatDetailedFileSize(0L))
        assertEquals("512 B (512 Byte)", Formatters.formatDetailedFileSize(512L))
        assertEquals("1.00 KB (1024 Byte)", Formatters.formatDetailedFileSize(1024L))
        assertEquals("25.36 MB (26596342 Byte)", Formatters.formatDetailedFileSize(26_596_342L))
    }

    @Test
    fun `excel smart tools sorts filters duplicates extracts unique computes stats and exports csv`() {
        val rows = listOf(
            listOf("Name", "Category", "Amount"),
            listOf("Item C", "Audio", "1250000"),
            listOf("Item A", "Audio", "500000"),
            listOf("Item B", "Cable", "2000000"),
            listOf("Item D", "Audio", "1250000")
        )

        val sortedAsc = ExcelSmartTools.applyFilterAndSort(
            rows = rows,
            config = ExcelColumnFilterConfig(columnIndex = 2, sortOrder = ExcelSortOrder.ASCENDING),
            hasHeaderRow = true
        )
        assertEquals(listOf("Amount", "500000", "1250000", "1250000", "2000000"), sortedAsc.map { it.cells[2] })

        val dupesOnly = ExcelSmartTools.applyFilterAndSort(
            rows = rows,
            config = ExcelColumnFilterConfig(columnIndex = 2, dedupeMode = ExcelDedupeMode.DUPLICATES_ONLY),
            hasHeaderRow = true
        )
        assertEquals(3, dupesOnly.size) // header + 2 duplicate rows of 1250000

        val uniqueOnly = ExcelSmartTools.applyFilterAndSort(
            rows = rows,
            config = ExcelColumnFilterConfig(columnIndex = 1, dedupeMode = ExcelDedupeMode.UNIQUE_ONLY),
            hasHeaderRow = true
        )
        assertEquals(3, uniqueOnly.size) // header + Audio + Cable

        val gtFilter = ExcelSmartTools.applyFilterAndSort(
            rows = rows,
            config = ExcelColumnFilterConfig(
                columnIndex = 2,
                customOp = ExcelCustomFilterOp.GREATER_THAN,
                customOperand = "1000000"
            ),
            hasHeaderRow = true
        )
        assertEquals(4, gtFilter.size) // header + 3 rows > 1,000,000

        val stats = ExcelSmartTools.computeColumnStats(sortedAsc, columnIndex = 2, hasHeaderRow = true)
        assertEquals(4, stats.totalCount)
        assertEquals(4, stats.nonEmptyCount)
        assertEquals(3, stats.uniqueCount)
        assertEquals(2, stats.duplicateRowCount)
        assertEquals(5_000_000.0, stats.sum!!, 0.01)
        assertEquals(1_250_000.0, stats.average!!, 0.01)
        assertEquals(500_000.0, stats.min!!, 0.01)
        assertEquals(2_000_000.0, stats.max!!, 0.01)

        val src = tempFolder.newFile("demo_sheet.xlsx")
        val csvOut = ExcelSmartTools.exportToCsv(src, "Sheet1", sortedAsc).getOrThrow()
        assertTrue(csvOut.exists() && csvOut.readText().contains("Item A,Audio,500000"))
    }

    @Test
    fun `emulator sample files seeder generates valid parseable office media and audio files`() {
        val root = tempFolder.newFolder("emu_root")
        val sampleDir = EmulatorSampleFilesSeeder.seedIfNeeded(root, force = true)
        assertTrue(sampleDir != null && sampleDir.exists())

        val xlsx = File(sampleDir, "Bao_Cao_Ban_Hang_Mau.xlsx")
        val csv = File(sampleDir, "Danh_Sach_San_Pham.csv")
        val docx = File(sampleDir, "Huong_Dan_PRO_Files.docx")
        val pdf = File(sampleDir, "Tai_Lieu_Bao_Cao_Mau.pdf")
        val img = File(sampleDir, "Anh_Hoang_Hon_Mau.jpg")
        val wav = File(sampleDir, "Giai_Dieu_Piano_Mau.wav")
        val lrc = File(sampleDir, "Giai_Dieu_Piano_Mau.lrc")

        assertTrue(xlsx.exists() && xlsx.length() > 0)
        assertTrue(csv.exists() && csv.length() > 0)
        assertTrue(docx.exists() && docx.length() > 0)
        assertTrue(pdf.exists() && pdf.length() > 0)
        assertTrue(img.exists() && img.length() > 0)
        assertTrue(wav.exists() && wav.length() > 44)
        assertTrue(lrc.exists() && lrc.length() > 0)

        val wb = DocumentParsers.parseSpreadsheetDocument(xlsx)
        assertEquals(2, wb.sheets.size)
        assertTrue(wb.sheets[0].rows.size >= 10)

        val csvWb = DocumentParsers.parseSpreadsheetDocument(csv)
        assertTrue(csvWb.sheets.first().rows.size >= 10)

        val wordDoc = DocumentParsers.parseWordDocument(docx)
        assertTrue(wordDoc.blocks.isNotEmpty())

        val lyrics = LrcParser.parseLrc(lrc.readText())
        assertTrue(lyrics.size >= 3)
    }

    @Test
    fun `file checksum utils computes exact md5 and sha256 and verifies normalized input`() = runTest {
        val sample = tempFolder.newFile("checksum_sample.txt").apply {
            writeText("hello")
        }
        var lastProgress = 0f
        val result = FileChecksumUtils.computeChecksums(sample) { pct ->
            lastProgress = pct
        }.getOrThrow()

        assertEquals("5d41402abc4b2a76b9719d911017c592", result.md5)
        assertEquals(
            "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824",
            result.sha256
        )
        assertEquals(5L, result.fileSizeBytes)
        assertEquals(1f, lastProgress, 0.001f)

        assertEquals(ChecksumMatchState.EMPTY, FileChecksumUtils.compareChecksum("   ", result))
        assertEquals(
            ChecksumMatchState.MATCH_MD5,
            FileChecksumUtils.compareChecksum("5D41-402A BC4B 2A76B9719D911017C592", result)
        )
        assertEquals(
            ChecksumMatchState.MATCH_SHA256,
            FileChecksumUtils.compareChecksum(result.sha256.uppercase(), result)
        )
        assertEquals(
            ChecksumMatchState.MISMATCH,
            FileChecksumUtils.compareChecksum("deadbeef1234", result)
        )
    }

    @Test
    fun `paste conflict detection and resolution handle overwrite skip keep both and self copy safely`() = runTest {
        val repo = newFileRepository()
        val srcDir = tempFolder.newFolder("paste_src")
        val dstDir = tempFolder.newFolder("paste_dst")

        val srcA = File(srcDir, "a.txt").apply { writeText("NEW_A") }
        val srcB = File(srcDir, "b.txt").apply { writeText("NEW_B") }
        val srcC = File(srcDir, "c.txt").apply { writeText("NEW_C") }

        File(dstDir, "a.txt").writeText("OLD_A")
        File(dstDir, "b.txt").writeText("OLD_B")
        File(dstDir, "c.txt").writeText("OLD_C")

        val conflicts = repo.detectPasteConflicts(
            sourcePaths = listOf(srcA.absolutePath, srcB.absolutePath, srcC.absolutePath),
            destinationDir = dstDir,
            operation = ClipboardOperation.COPY
        )
        assertEquals(3, conflicts.size)

        var progressReports = 0
        val execution = repo.pasteFilesWithProgress(
            sourcePaths = listOf(srcA.absolutePath, srcB.absolutePath, srcC.absolutePath),
            destinationDir = dstDir,
            operation = ClipboardOperation.COPY,
            conflictOverrides = mapOf(
                srcA.absolutePath to ConflictResolution.OVERWRITE,
                srcB.absolutePath to ConflictResolution.SKIP,
                srcC.absolutePath to ConflictResolution.KEEP_BOTH
            ),
            onProgress = { progressReports++ }
        ).getOrThrow()

        assertEquals(2, execution.processedCount)
        assertEquals(1, execution.skippedCount)
        assertTrue(progressReports > 0)
        assertEquals("NEW_A", File(dstDir, "a.txt").readText())
        assertEquals("OLD_B", File(dstDir, "b.txt").readText())
        assertEquals("OLD_C", File(dstDir, "c.txt").readText())
        assertTrue(File(dstDir, "c (1).txt").exists())
        assertEquals("NEW_C", File(dstDir, "c (1).txt").readText())

        // Self-copy with OVERWRITE must never destroy the original file
        repo.pasteFilesWithProgress(
            sourcePaths = listOf(srcA.absolutePath),
            destinationDir = srcDir,
            operation = ClipboardOperation.COPY,
            defaultConflictResolution = ConflictResolution.OVERWRITE
        ).getOrThrow()
        assertTrue(srcA.exists())
        assertEquals("NEW_A", srcA.readText())
        assertTrue(File(srcDir, "a (1).txt").exists())
    }

    @Test
    fun `zip archive helper supports selective extraction and single entry preview`() = runTest {
        val repo = newFileRepository()
        val zipFile = File(tempFolder.root, "multi_entry.zip")
        ZipOutputStream(zipFile.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("docs/readme.txt"))
            zos.write("README_CONTENT".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("docs/guide.md"))
            zos.write("# Guide".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("images/logo.txt"))
            zos.write("LOGO_DATA".toByteArray())
            zos.closeEntry()
        }

        // Selective extraction: extract only docs/guide.md
        val selectiveOut = tempFolder.newFolder("zip_selective")
        val extracted = repo.extractZip(
            zipFile = zipFile,
            destinationDir = selectiveOut,
            selectedEntryNames = setOf("docs/guide.md")
        ).getOrThrow()
        assertEquals(1, extracted)
        assertTrue(File(selectiveOut, "docs/guide.md").exists())
        assertFalse(File(selectiveOut, "docs/readme.txt").exists())
        assertFalse(File(selectiveOut, "images/logo.txt").exists())

        // Single entry preview
        val previewFile = repo.extractZipEntryForPreview(zipFile, "docs/readme.txt").getOrThrow()
        assertTrue(previewFile.exists())
        assertEquals("README_CONTENT", previewFile.readText())
    }

    @Test
    fun `advanced search filters by category size date and text content while skipping binary files`() = runTest {
        val repo = newFileRepository()
        val root = tempFolder.newFolder("adv_search_root")
        val now = System.currentTimeMillis()

        val recentCode = File(root, "engine.kt").apply {
            writeText("fun computeSecretToken() = \"PRO_FILES_MAGIC_42\"")
            setLastModified(now - 60_000L) // 1 min ago
        }
        val oldDoc = File(root, "archive_note.txt").apply {
            writeText("old note with PRO_FILES_MAGIC_42")
            setLastModified(now - 45L * 24 * 60 * 60 * 1000L) // 45 days ago
        }
        val largeBin = File(root, "movie.mp4").apply {
            writeBytes(ByteArray(1_200_000) { 0 })
            setLastModified(now - 60_000L)
        }
        val binaryWithNul = File(root, "fake.txt").apply {
            writeBytes(byteArrayOf(0x00, 0x01, 0x02) + "PRO_FILES_MAGIC_42".toByteArray())
            setLastModified(now - 60_000L)
        }
        assertTrue(oldDoc.exists() && largeBin.exists() && binaryWithNul.exists())

        // Content search + 24h date filter -> should match recentCode only (skips oldDoc & NUL binary)
        val contentMatches = repo.searchFiles(
            rootDirectory = root,
            query = "PRO_FILES_MAGIC_42",
            showHidden = false,
            sortOption = SortOption.NAME,
            sortDirection = SortDirection.ASCENDING,
            filterConfig = SearchFilterConfig(
                dateFilter = SearchDateFilter.TODAY,
                searchInContent = true
            )
        ).getOrThrow()
        assertEquals(listOf(recentCode.absolutePath), contentMatches.map { it.path })

        // Filter-only search (blank query) for 1 - 50 MB videos
        val mediumVideoMatches = repo.searchFiles(
            rootDirectory = root,
            query = "",
            showHidden = false,
            sortOption = SortOption.NAME,
            sortDirection = SortDirection.ASCENDING,
            filterConfig = SearchFilterConfig(
                category = FileCategory.VIDEO,
                sizeFilter = SearchSizeFilter.MEDIUM
            )
        ).getOrThrow()
        assertEquals(listOf(largeBin.absolutePath), mediumVideoMatches.map { it.path })

        // Direct binary guard check
        assertFalse(AdvancedSearchUtils.fileContentContainsQuery(binaryWithNul, "pro_files_magic_42"))
    }

    @Test
    fun `resolve recent files prioritizes recorded paths and tops up with newest files`() = runTest {
        val repo = newFileRepository()
        val root = tempFolder.newFolder("recent_root")
        val now = System.currentTimeMillis()

        val pinnedOld = File(root, "pinned.txt").apply {
            writeText("pinned")
            setLastModified(now - 5_000_000L)
        }
        val newerA = File(root, "newer_a.txt").apply {
            writeText("a")
            setLastModified(now - 1_000L)
        }
        val newerB = File(root, "newer_b.txt").apply {
            writeText("b")
            setLastModified(now - 2_000L)
        }

        val resolved = repo.resolveRecentFiles(
            recordedPaths = listOf(pinnedOld.absolutePath, "/non/existent/file.txt"),
            fallbackRoot = root,
            showHidden = false,
            limit = 3
        )
        assertEquals(
            listOf(pinnedOld.absolutePath, newerA.absolutePath, newerB.absolutePath),
            resolved.map { it.path }
        )
    }

    @Test
    fun `wifi network utils confines paths hashes passwords and escapes html safely`() {
        val root = tempFolder.newFolder("ftp_root")
        val docs = File(root, "docs").apply { mkdirs() }
        val file = File(docs, "hello.txt").apply { writeText("hi") }

        val valid = WifiNetworkUtils.resolveConfinedPath(root, "/", "docs/hello.txt")
        assertEquals(file.canonicalPath, valid?.canonicalPath)

        // Path traversal clamps inside root and never escapes above root
        val traversal = WifiNetworkUtils.resolveConfinedPath(root, "/docs", "../../../../etc/passwd")
        assertTrue(traversal == null || traversal.canonicalPath.startsWith(root.canonicalPath))
        assertNull(WifiNetworkUtils.resolveConfinedPath(root, "/", "bad\u0000name.txt"))

        // Salted password verification
        val hash1 = WifiNetworkUtils.hashPassword("secret123")
        val hash2 = WifiNetworkUtils.hashPassword("secret123")
        assertNotEquals(hash1, hash2)
        assertTrue(WifiNetworkUtils.verifyPassword("secret123", hash1))
        assertFalse(WifiNetworkUtils.verifyPassword("wrong", hash1))

        // HTML escaping prevents XSS in Web file browser
        val escaped = LocalHttpFileServer.escapeHtml("<script>alert(\"x&'y\")</script>")
        assertFalse(escaped.contains("<script>"))
        assertTrue(escaped.contains("&lt;script&gt;"))
        assertTrue(escaped.contains("&amp;"))
        assertTrue(escaped.contains("&quot;"))
        assertTrue(escaped.contains("&#39;"))
    }

    @Test
    fun `local ftp server authenticates and executes directory and file commands over loopback`() {
        val root = tempFolder.newFolder("ftp_live_root")
        File(root, "sample.txt").writeText("12345")

        val settings = ViewOnPcSettings(
            port = 0, // ephemeral test port
            rootPath = root.absolutePath,
            anonymousAllowed = false,
            username = "admin",
            passwordHash = WifiNetworkUtils.hashPassword("pass99")
        )
        // Use a dedicated ephemeral free port inside valid range
        val freePort = java.net.ServerSocket(0).use { it.localPort }.coerceIn(1025, 65534)
        val server = LocalFtpServer(
            settings = settings.copy(port = freePort),
            rootDir = root,
            bindIpForPasv = "127.0.0.1",
            onEvent = {}
        )
        val bound = server.start().getOrThrow()
        try {
            java.net.Socket("127.0.0.1", bound).use { sock ->
                sock.soTimeout = 5000
                val reader = sock.getInputStream().bufferedReader()
                val writer = sock.getOutputStream().bufferedWriter()

                fun cmd(line: String): String {
                    writer.write(line + "\r\n")
                    writer.flush()
                    return reader.readLine()
                }

                assertTrue(reader.readLine().startsWith("220"))
                assertTrue(cmd("USER admin").startsWith("331"))
                assertTrue(cmd("PASS wrong").startsWith("530"))
                assertTrue(cmd("USER admin").startsWith("331"))
                assertTrue(cmd("PASS pass99").startsWith("230"))
                assertTrue(cmd("PWD").contains("\"/\""))
                assertEquals("213 5", cmd("SIZE sample.txt"))
                assertTrue(cmd("MKD sub").startsWith("257"))
                assertTrue(File(root, "sub").isDirectory)
                assertTrue(cmd("CWD sub").startsWith("250"))
                assertTrue(cmd("CDUP").startsWith("250"))
                assertTrue(cmd("RNFR sample.txt").startsWith("350"))
                assertTrue(cmd("RNTO renamed.txt").startsWith("250"))
                assertTrue(File(root, "renamed.txt").exists())
                assertTrue(cmd("DELE renamed.txt").startsWith("250"))
                assertFalse(File(root, "renamed.txt").exists())
                assertTrue(cmd("QUIT").startsWith("221"))
            }
        } finally {
            server.stop()
        }
    }

    @Test
    fun `cloud oauth pkce and google drive json parsers work accurately`() {
        val verifier = CloudOAuthManager.generateCodeVerifier()
        assertTrue(verifier.length >= 43)
        val challenge = CloudOAuthManager.computeS256Challenge(verifier)
        assertFalse(challenge.contains("="))
        assertFalse(challenge.contains("+"))
        assertFalse(challenge.contains("/"))

        val googleUrl = CloudOAuthManager.buildAuthorizationUrl(
            provider = CloudProvider.GOOGLE_DRIVE,
            clientId = "test-google-id",
            codeChallenge = challenge,
            state = "state123"
        )
        assertTrue(googleUrl.startsWith("https://accounts.google.com/o/oauth2/v2/auth"))
        assertTrue(googleUrl.contains("code_challenge_method=S256"))
        assertTrue(googleUrl.contains("state=state123"))

        // Google Drive parsers & sanitization
        val gAccount = GoogleDriveClient.parseAboutJson(
            """{"user":{"displayName":"Nguyen Van A","emailAddress":"a@gmail.com"},"storageQuota":{"usage":"1048576","limit":"16106127360"}}"""
        )
        assertEquals(CloudProvider.GOOGLE_DRIVE, gAccount.provider)
        assertEquals("a@gmail.com", gAccount.email)
        assertEquals(1048576L, gAccount.usedBytes)

        val gFiles = GoogleDriveClient.parseFilesJson(
            """{"files":[{"id":"f1","name":"Docs","mimeType":"application/vnd.google-apps.folder","modifiedTime":"2026-12-20T10:00:00.000Z"},{"id":"f2","name":"Report","mimeType":"application/vnd.google-apps.document","size":"2048"}]}""",
            fallbackParentId = "root"
        )
        assertEquals(2, gFiles.size)
        assertTrue(gFiles[0].isFolder)
        assertEquals(".docx", GoogleDriveClient.resolveExportSpec(gFiles[1].mimeType)?.fileExtension)
        assertEquals("evil.txt", GoogleDriveClient.sanitizeRemoteFileName("../../evil.txt"))
        assertTrue(googleUrl.contains("select_account"))
    }

    @Test
    fun `cloud oauth rejects spoofed error redirect and maps native auth errors`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = CloudOAuthManager(context)

        // Store a pending OAuth session directly in SharedPreferences
        val prefs = context.getSharedPreferences("pro_files_cloud_oauth_store", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("pending_oauth_provider", CloudProvider.GOOGLE_DRIVE.id)
            .putString("pending_oauth_state", "valid_state_abc")
            .putString("pending_oauth_verifier", "verifier_xyz")
            .putLong("pending_oauth_created_at", System.currentTimeMillis())
            .apply()

        // Spoofed error redirect with wrong state must fail with SecurityException and preserve pending state
        val spoofed = android.net.Uri.parse(
            "com.aistudio.tepsach.vqmrkx://oauth/google?error=access_denied&state=wrong_state"
        )
        val spoofResult = manager.handleRedirectUri(spoofed)
        assertTrue(spoofResult.isFailure)
        assertTrue(spoofResult.exceptionOrNull() is SecurityException)
        assertEquals("valid_state_abc", prefs.getString("pending_oauth_state", null))

        // Expired pending OAuth session must fail and clear state
        prefs.edit()
            .putLong("pending_oauth_created_at", System.currentTimeMillis() - 15L * 60L * 1000L)
            .apply()
        val expiredUri = android.net.Uri.parse(
            "com.aistudio.tepsach.vqmrkx://oauth/google?code=abc&state=valid_state_abc"
        )
        val expiredResult = manager.handleRedirectUri(expiredUri)
        assertTrue(expiredResult.isFailure)
        assertNull(prefs.getString("pending_oauth_state", null))

        // NativeGoogleAuthHelper error classification & Web Client ID validation
        val devErr = com.google.android.gms.common.api.ApiException(
            com.google.android.gms.common.api.Status(com.google.android.gms.common.api.CommonStatusCodes.DEVELOPER_ERROR)
        )
        assertTrue(com.example.cloud.NativeGoogleAuthHelper.isConfigurationError(devErr))
        assertTrue(com.example.cloud.NativeGoogleAuthHelper.formatAuthErrorMessage(devErr).contains("SHA-1"))

        val unregErr = com.google.android.gms.common.api.ApiException(
            com.google.android.gms.common.api.Status(8, "Unknown error [status=UNREGISTERED_ON_API_CONSOLE]")
        )
        assertTrue(com.example.cloud.NativeGoogleAuthHelper.isConfigurationError(unregErr))
        assertTrue(com.example.cloud.NativeGoogleAuthHelper.formatAuthErrorMessage(unregErr).contains("SHA-1"))

        val canceled = com.google.android.gms.common.api.ApiException(
            com.google.android.gms.common.api.Status(12501)
        )
        assertFalse(com.example.cloud.NativeGoogleAuthHelper.isConfigurationError(canceled))
        assertTrue(com.example.cloud.NativeGoogleAuthHelper.formatAuthErrorMessage(canceled).contains("hủy"))

        assertTrue(
            com.example.cloud.NativeGoogleAuthHelper.isValidGoogleWebClientId(
                "450311768751-b8ql9d7ipm09g3e5rujk0eu88ui87kc5.apps.googleusercontent.com"
            )
        )
        assertFalse(
            com.example.cloud.NativeGoogleAuthHelper.isValidGoogleWebClientId(
                "com.aistudio.tepsach.vqmrkx://oauth/google"
            )
        )
    }

    @Test
    fun `google drive parseFilesJson resolves folder and file shortcuts and thumbnails`() {
        val sampleJson = """
            {
              "files": [
                {
                  "id": "sc_folder_1",
                  "name": "Thu muc lien ket",
                  "mimeType": "application/vnd.google-apps.shortcut",
                  "modifiedTime": "2026-12-28T01:00:00Z",
                  "parents": ["root"],
                  "shortcutDetails": {
                    "targetId": "real_folder_99",
                    "targetMimeType": "application/vnd.google-apps.folder"
                  }
                },
                {
                  "id": "sc_img_1",
                  "name": "Anh chia se.jpg",
                  "mimeType": "application/vnd.google-apps.shortcut",
                  "thumbnailLink": "https://lh3.googleusercontent.com/drive-storage/abc=s220",
                  "shortcutDetails": {
                    "targetId": "real_img_77",
                    "targetMimeType": "image/jpeg"
                  }
                }
              ]
            }
        """.trimIndent()

        val items = GoogleDriveClient.parseFilesJson(sampleJson, fallbackParentId = "root")
        assertEquals(2, items.size)

        val folderShortcut = items[0]
        assertTrue(folderShortcut.isShortcut)
        assertTrue(folderShortcut.effectiveIsFolder)
        assertEquals("sc_folder_1", folderShortcut.id)
        assertEquals("real_folder_99", folderShortcut.effectiveId)
        assertEquals("https://drive.google.com/drive/folders/real_folder_99", folderShortcut.webUrl)

        val imgShortcut = items[1]
        assertTrue(imgShortcut.isShortcut)
        assertFalse(imgShortcut.effectiveIsFolder)
        assertEquals("real_img_77", imgShortcut.effectiveId)
        assertEquals("image/jpeg", imgShortcut.effectiveMimeType)
        assertEquals("https://lh3.googleusercontent.com/drive-storage/abc=s220", imgShortcut.thumbnailUrl)
        assertEquals("https://drive.google.com/file/d/real_img_77/view", imgShortcut.webUrl)
    }

    @Test
    fun `upgradeDriveThumbUrl scales drive thumbnails and proxy rejects invalid token`() {
        assertEquals(
            "https://lh3.googleusercontent.com/drive-storage/abc=s800",
            com.example.ui.components.upgradeDriveThumbUrl(
                "https://lh3.googleusercontent.com/drive-storage/abc=s220",
                800
            )
        )
        assertNull(com.example.ui.components.upgradeDriveThumbUrl(null, 560))
        assertNull(com.example.ui.components.upgradeDriveThumbUrl("", 560))

        val proxy = com.example.cloud.CloudVideoStreamProxy(
            targetUrl = "https://www.googleapis.com/drive/v3/files/demo?alt=media",
            accessToken = "dummy-token"
        )
        val url = proxy.start()
        try {
            assertTrue(url.startsWith("http://127.0.0.1:"))
            val port = url.substringAfter("http://127.0.0.1:").substringBefore("/").toInt()
            val conn = java.net.URL("http://127.0.0.1:$port/stream/wrong-token")
                .openConnection() as java.net.HttpURLConnection
            conn.connectTimeout = 3000
            conn.readTimeout = 3000
            assertEquals(403, conn.responseCode)
            conn.disconnect()
        } finally {
            proxy.stop()
        }
    }

    @Test
    fun `image cache manager defaults to 50mb clamps bounds persists and clears disk cache`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(50, com.example.util.ImageCacheManager.DEFAULT_LIMIT_MB)
        assertEquals(50, com.example.util.ImageCacheManager.readSavedLimitMb(context))
        assertEquals(10, com.example.util.ImageCacheManager.normalizeLimitMb(0))
        assertEquals(500, com.example.util.ImageCacheManager.normalizeLimitMb(999))
        assertEquals(100, com.example.util.ImageCacheManager.saveLimitMb(context, 100))
        assertEquals(100, com.example.util.ImageCacheManager.readSavedLimitMb(context))

        val cacheDir = File(context.cacheDir, "image_cache").apply { mkdirs() }
        val dummyFile = File(cacheDir, "thumb_1.bin").apply { writeBytes(ByteArray(2048)) }
        assertTrue(dummyFile.exists())
        assertTrue(com.example.util.ImageCacheManager.getDiskCacheSizeBytes(context) >= 2048L)

        com.example.util.ImageCacheManager.clearCache(context)
        assertEquals(0L, com.example.util.ImageCacheManager.getDiskCacheSizeBytes(context))
    }

    @Test
    fun `google drive parseFilesPageJson preserves nextPageToken and upload progress computes cleanly`() {
        val pageJson = """
            {
              "nextPageToken": "next_page_token_xyz_123",
              "files": [
                {
                  "id": "file_p1",
                  "name": "bao_cao_2026.xlsx",
                  "mimeType": "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                  "size": "4096"
                }
              ]
            }
        """.trimIndent()
        val page = GoogleDriveClient.parseFilesPageJson(pageJson, fallbackParentId = "root")
        assertEquals("next_page_token_xyz_123", page.nextPageToken)
        assertEquals(1, page.items.size)
        assertEquals("bao_cao_2026.xlsx", page.items.first().name)

        val task = com.example.cloud.CloudUploadTask(
            id = "up1",
            accountId = "acc_1",
            folderId = "root",
            fileName = "video.mp4",
            totalBytes = 1000L,
            uploadedBytes = 450L,
            status = com.example.cloud.CloudUploadStatus.RUNNING
        )
        assertEquals(0.45f, task.progressFraction, 0.001f)
    }

    @Test
    fun `parseXlsx stops cleanly at MAX_EXCEL_ROWS on large workbooks`() {
        val xlsxFile = File(tempFolder.root, "large_sheet.xlsx")
        val sheetXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8"?>""")
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            for (r in 1..4050) {
                append("""<row r="$r"><c r="A$r"><v>$r</v></c></row>""")
            }
            append("""</sheetData></worksheet>""")
        }
        ZipOutputStream(xlsxFile.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("xl/workbook.xml"))
            zos.write("""<?xml version="1.0"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="BigData" sheetId="1" r:id="rId1"/></sheets></workbook>""".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("xl/_rels/workbook.xml.rels"))
            zos.write("""<?xml version="1.0"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>""".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            zos.write(sheetXml.toByteArray())
            zos.closeEntry()
        }

        val workbook = DocumentParsers.parseSpreadsheetDocument(xlsxFile)
        assertEquals(1, workbook.sheets.size)
        assertEquals(4000, workbook.sheets.first().rows.size)
        assertFalse(workbook.warningMessage.isNullOrBlank())
    }

    @Test
    fun `legacy doc xls ppt reject files larger than 20mb before reading`() {
        val oversizedBytes = DocumentParsers.MAX_LEGACY_FILE_BYTES + 1L
        val docFile = File(tempFolder.root, "huge.doc").apply {
            java.io.RandomAccessFile(this, "rw").use { it.setLength(oversizedBytes) }
        }
        val xlsFile = File(tempFolder.root, "huge.xls").apply {
            java.io.RandomAccessFile(this, "rw").use { it.setLength(oversizedBytes) }
        }
        val pptFile = File(tempFolder.root, "huge.ppt").apply {
            java.io.RandomAccessFile(this, "rw").use { it.setLength(oversizedBytes) }
        }

        val docErr = runCatching { DocumentParsers.parseWordDocument(docFile) }.exceptionOrNull()
        assertTrue(docErr is com.example.util.LegacyFileTooLargeException)
        assertTrue(docErr!!.message.orEmpty().contains("20 MB"))

        val xlsErr = runCatching { DocumentParsers.parseSpreadsheetDocument(xlsFile) }.exceptionOrNull()
        assertTrue(xlsErr is com.example.util.LegacyFileTooLargeException)
        assertTrue(xlsErr!!.message.orEmpty().contains("20 MB"))

        val pptErr = runCatching { PresentationAndEpubParsers.parsePresentation(pptFile) }.exceptionOrNull()
        assertTrue(pptErr is com.example.util.LegacyFileTooLargeException)
        assertTrue(pptErr!!.message.orEmpty().contains("20 MB"))
    }
}
