package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.FileRepository
import com.example.data.VolumeTrashEngine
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
class FastTrash51Test {
    @get:Rule val temp = TemporaryFolder()
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Test fun joinedVerificationHandlesLargeTailAndEmptyFiles() = runBlocking {
        val io = SafeFileEngine.VerificationSession()
        for (size in listOf(0, 17, 2 * 1024 * 1024 + 37)) {
            val folder = temp.newFolder("size-$size")
            val original = File(folder, "source").apply {
                writeBytes(ByteArray(size) { (it % 251).toByte() })
            }
            val stage = File(folder, "stage")
            val target = File(folder, "target")
            var synced = 0
            val seal = io.copyVerifiedForRemoval(original, stage) { synced++ }
            assertNotNull(seal)
            assertEquals(1, synced)
            SafeFileEngine.publishNew(stage, target)
            io.verifyPublishedForRemoval(original, target, seal)
            assertArrayEquals(original.readBytes(), target.readBytes())
            assertTrue(original.exists())
        }
    }

    @Test fun changedSourceAfterFsyncIsRejected() = runBlocking {
        val original = temp.newFile("source").apply { writeText("original") }
        val stage = File(temp.root, "stage")
        val modified = original.lastModified()
        val io = SafeFileEngine.VerificationSession()
        assertTrue(runCatching {
            io.copyVerifiedForRemoval(original, stage) {
                // Same size, reset mtime: byte comparison must still reject.
                original.writeText("changed!")
                original.setLastModified(modified)
            }
        }.isFailure)
        assertTrue(original.exists())
    }

    @Test fun publishedSizeChangeNeverAuthorizesSourceRemoval() = runBlocking {
        val original = temp.newFile("source").apply { writeText("original") }
        val stage = File(temp.root, "stage")
        val published = File(temp.root, "published")
        val io = SafeFileEngine.VerificationSession()
        val seal = io.copyVerifiedForRemoval(original, stage)
        SafeFileEngine.publishNew(stage, published)
        RandomAccessFile(published, "rw").use { it.setLength(2) }
        assertTrue(runCatching { io.verifyPublishedForRemoval(original, published, seal) }.isFailure)
        assertEquals("original", original.readText())
    }

    @Test fun restoreNeverReplacesExistingOriginal() = runBlocking {
        val original = temp.newFile("collision").apply { writeText("trash content") }
        val repo = FileRepository(context)
        val moves = mutableListOf<Pair<String,String>>()
        assertEquals(1, repo.moveToTrash(listOf(original.path)) { from, to -> moves.add(from to to) }.getOrThrow())
        original.writeText("new version")
        assertEquals(0, repo.restoreFromTrash(moves))
        assertEquals("new version", original.readText())
        assertEquals("trash content", File(moves.single().second).readText())
    }

    @Test fun linkWithExistingTargetIsNeverDestructive() {
        val source = temp.newFile("source").apply { writeText("trash") }
        val target = temp.newFile("target").apply { writeText("new") }
        assertFalse(VolumeTrashEngine(context).tryRestoreLink(source, target))
        assertEquals("trash", source.readText())
        assertEquals("new", target.readText())
    }
}
