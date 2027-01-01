package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.FileRepository
import com.example.nextgen.SafeFileEngine
import java.io.File
import java.io.RandomAccessFile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class DeleteManager40Test {
    @get:Rule val temp = TemporaryFolder()
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Test fun compareOnlyValidBytesAndRejectChangedFullBlock() {
        val a = ByteArray(128 * 1024) { 7 }
        val b = a.copyOf()
        assertTrue(SafeFileEngine.equalBlock(a, b, a.size))
        b[b.lastIndex] = 8
        assertFalse(SafeFileEngine.equalBlock(a, b, a.size))
        assertTrue(SafeFileEngine.equalBlock(a, b, a.size - 1))
        b[0] = 9
        assertFalse(SafeFileEngine.equalBlock(a, b, 1))
        assertTrue(SafeFileEngine.equalBlock(a, b, 0))
    }

    @Test fun oneSessionHandlesLargeSmallEmptyFilesAndDetectsChangedTail() = runBlocking {
        val root = temp.newFolder("verification")
        val session = SafeFileEngine.VerificationSession()
        for ((index, size) in listOf(262_151, 17, 0, 131_072).withIndex()) {
            val source = File(root, "source-$index").apply {
                writeBytes(ByteArray(size) { (it % 251).toByte() })
            }
            val copy = File(root, "copy-$index")
            session.copyVerified(source, copy)
            session.verifySameTree(source, copy)
            assertArrayEquals(source.readBytes(), copy.readBytes())
            if (size > 0) {
                RandomAccessFile(copy, "rw").use {
                    it.seek(size.toLong() - 1)
                    it.write(255)
                }
                assertTrue(runCatching { session.verifySameTree(source, copy) }.isFailure)
                assertTrue(source.exists())
            }
        }
    }

    @Test fun detectsChangedDirectoryAndNeverOverwritesExistingStage() = runBlocking {
        val source = temp.newFolder("tree")
        File(source, "first").writeText("one")
        val copy = File(temp.root, "copy-tree")
        val io = SafeFileEngine.VerificationSession()
        io.copyVerified(source, copy)
        File(source, "added").writeText("two")
        assertTrue(runCatching { io.verifySameTree(source, copy) }.isFailure)
        assertTrue(runCatching { io.copyVerified(source, copy) }.isFailure)
        assertEquals("one", File(copy, "first").readText())
        assertTrue(File(source, "added").exists())
    }

    @Test fun duplicateRequestsAndRecreatedRepositoryRestoreBothFiles() = runBlocking {
        val dirA = temp.newFolder("a")
        val dirB = temp.newFolder("b")
        val a = File(dirA, "same.txt").apply { writeText("first") }
        val b = File(dirB, "same.txt").apply { writeText("second") }
        val repo = FileRepository(context)
        val moves = mutableListOf<Pair<String, String>>()
        assertEquals(2, repo.moveToTrash(listOf(a.path, a.path, b.path)) { from, to -> moves.add(from to to) }.getOrThrow())
        assertEquals(2, moves.map { it.second }.distinct().size)
        assertFalse(a.exists())
        assertFalse(b.exists())
        assertEquals(2, FileRepository(context).restoreFromTrash(moves))
        assertEquals("first", a.readText())
        assertEquals("second", b.readText())
        assertEquals(1, repo.deleteFilesPermanently(listOf(a.path, a.path)).getOrThrow())
        assertFalse(a.exists())
        assertTrue(b.exists())
    }

    @Test fun cannotDeleteTrashRootAndEmptyTrashReportsActualCount() = runBlocking {
        val repo = FileRepository(context)
        val trash = repo.getTrashDirectory()
        assertTrue(repo.moveToTrash(listOf(trash.absolutePath)).isFailure)
        assertTrue(repo.deleteFilesPermanently(listOf(trash.absolutePath)).isFailure)
        assertTrue(trash.isDirectory)
        val source = temp.newFile("purge.txt")
        assertEquals(1, repo.moveToTrash(listOf(source.path)).getOrThrow())
        assertTrue(repo.emptyTrash().getOrThrow() >= 1)
        assertEquals(0, repo.emptyTrash().getOrThrow())
    }

    @Test fun unreadableTrashIsNotReportedAsEmpty() = runBlocking {
        val repo = FileRepository(context)
        val trash = repo.getTrashDirectory()
        val saved = File(trash.parentFile, ".trash-test-backup")
        assertTrue(trash.renameTo(saved))
        try {
            trash.writeText("not a directory")
            assertTrue(repo.emptyTrash().isFailure)
        } finally {
            trash.delete()
            assertTrue(saved.renameTo(trash))
        }
    }

    @Test fun indexedDeleteKeepsPrefixSiblingAndTreatsPercentLiterally() = runBlocking {
        val root = temp.newFolder("index")
        val album = File(root, "album_%").apply { mkdir() }
        val sibling = File(root, "album_%-old").apply { mkdir() }
        File(album, "a.txt").writeText("a")
        File(sibling, "b.txt").writeText("b")
        val index = FileRepository(context).fileIndexRepository
        index.indexDirectoryTree(root)
        val before = index.indexedDirectoryPage(root, showHidden = true).map { it.path }
        assertTrue(album.absolutePath in before)
        assertTrue(sibling.absolutePath in before)
        index.removeDeletedSubtree(album.absolutePath)
        val after = index.indexedDirectoryPage(root, showHidden = true).map { it.path }
        assertFalse(album.absolutePath in after)
        assertTrue(sibling.absolutePath in after)
        assertTrue(index.indexedDirectoryPage(album, showHidden = true).isEmpty())
        assertEquals(1, index.indexedDirectoryPage(sibling, showHidden = true).size)
    }
}
