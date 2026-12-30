package com.example

import com.example.cloud.CloudMediaKey
import com.example.data.DirectoryPageEngine
import com.example.model.SortDirection
import com.example.model.SortOption
import com.example.nextgen.LocalCopyPlan
import com.example.nextgen.LocalCopyRecovery
import com.example.nextgen.TransferJournal
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NextGen25EngineTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun sortedPagesAreCompleteAndDisjoint() = runBlocking {
        val directory = temp.newFolder("many")
        File(directory, "zz_folder").mkdir()
        File(directory, ".hidden").writeText("hidden")
        repeat(665) { File(directory, "file_%04d.txt".format(664 - it)).writeText("x") }
        val snapshot = DirectoryPageEngine.scan(directory, false, SortOption.NAME, SortDirection.ASCENDING)
        assertEquals(666, snapshot.total)
        assertEquals("zz_folder", snapshot.page(0, 300).first())
        val combined = snapshot.page(0, 300) + snapshot.page(300, 300) + snapshot.page(600, 300)
        assertEquals(snapshot.names, combined)
        assertEquals(666, combined.toSet().size)
        assertFalse(".hidden" in combined)
        assertTrue(snapshot.page(666, 300).isEmpty())
        assertTrue(snapshot.page(20, -1).isEmpty())
        val reverse = DirectoryPageEngine.scan(directory, true, SortOption.NAME, SortDirection.DESCENDING)
        assertEquals(667, reverse.total)
        assertEquals("zz_folder", reverse.names.first())
        assertEquals("file_0664.txt", reverse.names[1])
    }

    @Test fun privateOrConflictingTreeIsNotAutomaticallyQueued() = runBlocking {
        val source = temp.newFolder("source")
        File(source, "old.txt").writeText("original")
        val destination = temp.newFolder("dest")
        val plan = LocalCopyPlan.build(listOf(source.path), destination) { true }!!
        assertEquals(1, plan.files.size)
        assertEquals(1, plan.folders.size)
        File(destination, source.name).mkdir()
        assertNull(LocalCopyPlan.build(listOf(source.path), destination) { true })
        assertNull(LocalCopyPlan.build(listOf(source.path), source) { true })
        assertNull(LocalCopyPlan.build(listOf(source.path), destination) { it != source })
    }

    @Test fun publishingRecoveryOnlyAcceptsIdenticalBytes() = runBlocking {
        val journal = TransferJournal(temp.newFolder("journal"))
        val recovery = LocalCopyRecovery(journal)
        val source = temp.newFile("source.dat").apply { writeText("original") }
        val target = File(temp.root, "target.dat")
        val task = recovery.enqueue(source, target)
        journal.save(task.copy(bytes = task.size, state = "PUBLISHING"))
        target.writeText("badbytes")
        assertTrue(runCatching { recovery.execute(task.id) }.isFailure)
        assertEquals("badbytes", target.readText())
        target.writeText("original")
        assertEquals(target, recovery.execute(task.id))
        assertEquals("COMPLETED", journal.load(task.id).state)
        assertEquals("original", source.readText())
    }

    @Test fun cacheKeysSeparateAccountsAndRevisions() {
        val s1 = CloudMediaKey.session("token-example-1")
        val s2 = CloudMediaKey.session("token-example-2")
        val k1 = CloudMediaKey.content(s1, "https://example.invalid/file", 1L, 10L)
        assertNotEquals(k1, CloudMediaKey.content(s2, "https://example.invalid/file", 1L, 10L))
        assertNotEquals(k1, CloudMediaKey.content(s1, "https://example.invalid/file", 2L, 10L))
        assertFalse(k1.contains("token-example"))
        assertEquals(k1, CloudMediaKey.content(s1, "https://example.invalid/file", 1L, 10L))
    }
}
