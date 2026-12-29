package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.FileRepository
import com.example.model.ClipboardOperation
import com.example.model.ConflictResolution
import com.example.util.PresentationAndEpubParsers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class Phase3TransferAndViewerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun newRepo(): FileRepository = FileRepository(ApplicationProvider.getApplicationContext<Context>())

    @Test
    fun `paste overwrite uses temp swap without leaving temp files on copy and move`() = runTest {
        val repo = newRepo()
        val srcDir = tempFolder.newFolder("p3_src")
        val dstDir = tempFolder.newFolder("p3_dst")

        val srcCopy = File(srcDir, "report.txt").apply { writeText("NEW_COPY_CONTENT") }
        val dstFile = File(dstDir, "report.txt").apply { writeText("OLD_CONTENT") }

        val copyRes = repo.pasteFilesWithProgress(
            sourcePaths = listOf(srcCopy.absolutePath),
            destinationDir = dstDir,
            operation = ClipboardOperation.COPY,
            defaultConflictResolution = ConflictResolution.OVERWRITE
        ).getOrThrow()

        assertEquals(1, copyRes.processedCount)
        assertEquals("NEW_COPY_CONTENT", dstFile.readText())
        assertTrue(srcCopy.exists())
        assertTrue(dstDir.listFiles().orEmpty().none { it.name.startsWith(".tmp_") })

        // Move overwrite replaces target and removes source cleanly
        val srcMove = File(srcDir, "move_me.txt").apply { writeText("NEW_MOVE_CONTENT") }
        val dstMove = File(dstDir, "move_me.txt").apply { writeText("OLD_MOVE_CONTENT") }

        val moveRes = repo.pasteFilesWithProgress(
            sourcePaths = listOf(srcMove.absolutePath),
            destinationDir = dstDir,
            operation = ClipboardOperation.MOVE,
            defaultConflictResolution = ConflictResolution.OVERWRITE
        ).getOrThrow()

        assertEquals(1, moveRes.processedCount)
        assertEquals("NEW_MOVE_CONTENT", dstMove.readText())
        assertFalse(srcMove.exists())
        assertTrue(dstDir.listFiles().orEmpty().none { it.name.startsWith(".tmp_") })
    }

    @Test
    fun `paste overwrite keeps existing destination untouched when source is missing`() = runTest {
        val repo = newRepo()
        val dstDir = tempFolder.newFolder("p3_safe_dst")
        val existing = File(dstDir, "important.txt").apply { writeText("SAFE_DATA") }
        val missingSource = File(tempFolder.root, "nonexistent/important.txt")

        repo.pasteFilesWithProgress(
            sourcePaths = listOf(missingSource.absolutePath),
            destinationDir = dstDir,
            operation = ClipboardOperation.COPY,
            defaultConflictResolution = ConflictResolution.OVERWRITE
        ).getOrThrow()

        assertEquals("SAFE_DATA", existing.readText())
    }

    @Test
    fun `epub parser skips oversized chapter entries safely without crashing`() {
        val dir = tempFolder.newFolder("p3_epub")
        val epub = File(dir, "huge_chapter.epub")
        ZipOutputStream(epub.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("META-INF/container.xml"))
            zos.write(
                """
                <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                  <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>
                </container>
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("OEBPS/content.opf"))
            zos.write(
                """
                <package xmlns="http://www.idpf.org/2007/opf" xmlns:dc="http://purl.org/dc/elements/1.1/">
                  <metadata><dc:title>Book Cap Test</dc:title></metadata>
                  <manifest>
                    <item id="ok" href="ok.xhtml" media-type="application/xhtml+xml"/>
                    <item id="big" href="big.xhtml" media-type="application/xhtml+xml"/>
                  </manifest>
                  <spine><itemref idref="ok"/><itemref idref="big"/></spine>
                </package>
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("OEBPS/ok.xhtml"))
            zos.write("<html><body><p>Chương bình thường.</p></body></html>".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("OEBPS/big.xhtml"))
            // Write 4.2 MB (> 4 MB cap)
            val huge = ByteArray(4 * 1024 * 1024 + 200_000) { 'A'.code.toByte() }
            zos.write(huge)
            zos.closeEntry()
        }

        val parsed = PresentationAndEpubParsers.parseEpub(epub)
        assertEquals("Book Cap Test", parsed.title)
        assertEquals(1, parsed.chapters.size)
        assertTrue(parsed.chapters.first().paragraphs.any { it.contains("Chương bình thường") })
    }
}
