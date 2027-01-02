package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.FileRepository
import com.example.data.TrashJournal
import com.example.data.VolumeTrashEngine
import com.example.util.FileMutationUiPolicy
import java.io.File
import java.util.UUID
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
class FileOperations50Test {
    @get:Rule val temp = TemporaryFolder()
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Test fun optimizationDefaultsOnButHonorsExplicitDisable() {
        context.getSharedPreferences("volume_trash50", Context.MODE_PRIVATE).edit().clear().commit()
        assertTrue(VolumeTrashEngine.enabled(context))
        VolumeTrashEngine.setEnabled(context, false)
        assertFalse(VolumeTrashEngine.enabled(context))
        VolumeTrashEngine.setEnabled(context, true)
        assertTrue(VolumeTrashEngine.enabled(context))
    }

    @Test fun validatesExactReservedSlot() {
        val root = temp.newFolder("trash")
        val slot = File(root, UUID.randomUUID().toString()).apply { mkdir() }
        assertTrue(VolumeTrashEngine.isPayload(File(slot, "01.jpg"), root))
        assertFalse(VolumeTrashEngine.isPayload(File(root, "01.jpg"), root))
        assertFalse(VolumeTrashEngine.isPayload(File(File(root, "not-uuid"), "01.jpg"), root))
        assertFalse(VolumeTrashEngine.isPayload(File(File(slot, "nested"), "01.jpg"), root))
    }

    @Test fun atomicMoveChecksExistingTargetAndPreservesBytes() {
        val source = temp.newFile("source").apply { writeText("source") }
        val target = temp.newFile("target").apply { writeText("existing") }
        assertTrue(runCatching { VolumeTrashEngine.atomicMoveNew(source, target) }.isFailure)
        assertEquals("existing", target.readText())
        assertEquals("source", source.readText())
        assertTrue(target.delete())
        if (VolumeTrashEngine.atomicMoveNew(source, target)) {
            assertFalse(source.exists())
            assertEquals("source", target.readText())
        } else {
            assertTrue(source.exists())
            assertFalse(target.exists())
        }
    }

    @Test fun relatedDirectoriesRespectPathSegments() {
        val deleted = setOf("/storage/photos/2027/a.jpg", "/storage/other")
        assertTrue(FileMutationUiPolicy.isRelatedDirectory("/storage/photos", deleted))
        assertTrue(FileMutationUiPolicy.isRelatedDirectory("/storage/other/sub", deleted))
        assertFalse(FileMutationUiPolicy.isRelatedDirectory("/storage/photos-old", deleted))
        assertFalse(FileMutationUiPolicy.isRelatedDirectory("/storage/music", deleted))
    }

    @Test fun unresolvedRecordBlocksPurgeAndPreservesOriginal() = runBlocking {
        val source = temp.newFile("original").apply { writeText("retain") }
        val missing = File(temp.root, "missing-external/slot/file")
        val journal = TrashJournal(context)
        journal.prepare(source, missing)
        try {
            assertTrue(FileRepository(context).emptyTrash().isFailure)
            assertTrue(source.exists())
            assertTrue(journal.paths().contains(missing.canonicalPath))
        } finally {
            journal.remove(missing)
            journal.close()
        }
    }
}
