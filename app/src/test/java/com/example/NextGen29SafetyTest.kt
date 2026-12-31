package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.cloud.*
import com.example.data.DirectoryPageEngine
import com.example.data.FileRepository
import com.example.model.SortDirection
import com.example.model.SortOption
import com.example.nextgen.SafeFileEngine
import com.example.nextgen.SwapJournal
import com.example.ui.components.NOTICE_BACKGROUND_ALPHA
import com.example.ui.components.NOTICE_BLUR_LEVEL
import com.example.ui.components.noticeLiveBlurDp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Properties
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NextGen29SafetyTest {
    @get:Rule val temp = TemporaryFolder()
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Test fun trashRestoreSurvivesRepositoryRecreationAndNeverOverwrites() = runBlocking {
        val root = temp.newFolder("original")
        val file = File(root, "memo-${UUID.randomUUID()}.txt").apply { writeText("original") }
        val first = FileRepository(context)
        val moves = mutableListOf<Pair<String, String>>()
        assertEquals(1, first.moveToTrash(listOf(file.absolutePath)) { a, b -> moves.add(a to b) }.getOrThrow())
        assertFalse(file.exists())
        file.writeText("new")
        val recreated = FileRepository(context)
        assertEquals(0, recreated.restoreTrashPaths(moves.map { it.second }))
        assertEquals("new", file.readText())
        assertTrue(File(moves.single().second).exists())
        assertTrue(file.delete())
        assertEquals(1, recreated.restoreTrashPaths(moves.map { it.second }))
        assertEquals("original", file.readText())
        assertFalse(File(moves.single().second).exists())
    }

    @Test fun prefixIsNotAChildAndVerifiedCopyRejectsMutation() = runBlocking {
        val parent = temp.newFolder("trash")
        val sibling = temp.newFolder("trash-other")
        assertFalse(SafeFileEngine.isInside(sibling, parent))
        val source = File(sibling, "source.txt").apply { writeText("abc") }
        val target = File(parent, "copy.txt")
        SafeFileEngine.copyVerified(source, target)
        SafeFileEngine.verifySameTree(source, target)
        source.writeText("xyz")
        assertTrue(runCatching { SafeFileEngine.verifySameTree(source, target) }.isFailure)
        assertEquals("abc", target.readText())
        assertEquals("xyz", source.readText())
    }

    @Test fun interruptedOverwriteRestoresMissingTargetKeepsAmbiguousBackup() {
        val root = temp.newFolder("swap")
        val journal = temp.newFolder("journal")
        val target = File(root, "target.txt")
        val id = UUID.randomUUID().toString()
        val backup = File(root, ".tmp_old_$id").apply { writeText("old") }
        fun save() = File(journal, "$id.properties").outputStream().use { out ->
            Properties().apply {
                setProperty("target", target.absolutePath)
                setProperty("backup", backup.absolutePath)
            }.store(out, null)
        }
        save()
        assertEquals(0, SwapJournal(journal).recover())
        assertEquals("old", target.readText())
        backup.writeText("backup")
        save()
        assertEquals(1, SwapJournal(journal).recover())
        assertEquals("old", target.readText())
        assertEquals("backup", backup.readText())
    }

    @Test fun sqliteSnapshotReuseAndLeaseOnInvalidation() = runBlocking {
        val dir = temp.newFolder("files")
        val cache = temp.newFolder("cache")
        repeat(DirectoryPageEngine.IN_MEMORY_LIMIT + 1) { File(dir, "file-$it").createNewFile() }
        val a = DirectoryPageEngine.scanAdaptive(cache, dir, false, SortOption.NAME, SortDirection.ASCENDING)
        val b = DirectoryPageEngine.scanAdaptive(cache, dir, false, SortOption.NAME, SortDirection.ASCENDING)
        try {
            assertEquals(a.databaseFile, b.databaseFile)
            a.close()
            DirectoryPageEngine.invalidate(dir.absolutePath)
            assertEquals(10, b.page(0, 10).size)
        } finally { a.close(); b.close() }
        assertFalse(checkNotNull(b.databaseFile).exists())
    }

    @Test fun drivePublicationAndDestinationPersistWithoutDuplicatingQueue() {
        val store = DriveQueueStore(context)
        val account = CloudAccount("test-${UUID.randomUUID()}", CloudProvider.GOOGLE_DRIVE, "a", "a")
        val item = CloudFileItem("id", "test.zip", false, 12L, 3L, "application/zip", "root", CloudProvider.GOOGLE_DRIVE)
        val key = store.saveDownload(account, item)
        val dir = temp.newFolder("download")
        val other = temp.newFolder("other")
        try {
            assertEquals(dir, store.resolveDestination(account.id, item.id, dir, false).directory)
            val checkpoint = checkNotNull(store.checkpoint(account.id, item.id, dir))
            val final = File(dir, "test.zip")
            checkpoint.savePublication(DrivePublication(final, 12L, "a".repeat(64)))
            val reopened = DriveQueueStore(context)
            assertEquals(dir, reopened.resolveDestination(account.id, item.id, other, true).directory)
            assertFalse(reopened.resolveDestination(account.id, item.id, other, true).publicMedia)
            assertEquals(DrivePublication(final, 12L, "a".repeat(64)),
                checkNotNull(reopened.checkpoint(account.id, item.id, dir)).loadPublication())
            assertEquals(key, reopened.saveDownload(account, item))
        } finally { store.discardDownload(key) }
    }

    @Test fun noticeOpacityIsNinetyPercentAndBlurIsNine() {
        assertEquals(0.90f, NOTICE_BACKGROUND_ALPHA, 0.0001f)
        assertEquals(9f, NOTICE_BLUR_LEVEL, 0.0001f)
        assertEquals(15.75f, noticeLiveBlurDp(NOTICE_BLUR_LEVEL), 0.0001f)
        assertEquals(0f, noticeLiveBlurDp(-1f), 0.0001f)
        assertEquals(17.5f, noticeLiveBlurDp(11f), 0.0001f)
    }
}
