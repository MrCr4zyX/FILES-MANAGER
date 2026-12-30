package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.DirectoryCache
import com.example.data.FileRepository
import com.example.model.FileCategory
import com.example.model.FileItem
import com.example.model.SortDirection
import com.example.model.SortOption
import com.example.util.FileIntents
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase1PerformanceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun newFileRepository(): FileRepository {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return FileRepository(context)
    }

    private fun makeDummyItem(path: String, name: String, isDir: Boolean = false): FileItem {
        return FileItem(
            path = path,
            name = name,
            isDirectory = isDir,
            sizeBytes = if (isDir) 0L else 1024L,
            lastModified = 1_700_000_000_000L,
            childCount = if (isDir) -1 else 0,
            extension = if (isDir) "" else File(name).extension.lowercase(),
            mimeType = FileIntents.resolveMimeType(isDir, File(name).extension.lowercase()),
            category = if (isDir) FileCategory.FOLDER else FileCategory.OTHER,
            isHidden = false,
            canRead = true,
            canWrite = true,
            permissionsLabel = if (isDir) "drw" else "-rw"
        )
    }

    @Before
    fun setUp() {
        DirectoryCache.configure(memoryClassMb = 256, lowRam = false)
        DirectoryCache.clear()
    }

    @After
    fun tearDown() {
        DirectoryCache.clear()
    }

    @Test
    fun `directory cache hits within ttl expires after ttl and invalidates on mtime change`() {
        val dir = tempFolder.newFolder("cache_ttl_dir")
        val sample = listOf(makeDummyItem(File(dir, "a.txt").absolutePath, "a.txt"))
        val t0 = 1_000_000L

        DirectoryCache.put(dir, showHidden = false, items = sample, nowMs = t0)
        assertNotNull(DirectoryCache.get(dir, showHidden = false, ttlMs = 15_000L, nowMs = t0 + 5_000L))
        assertNull(DirectoryCache.get(dir, showHidden = true, ttlMs = 15_000L, nowMs = t0 + 5_000L))

        // TTL expiry
        assertNull(DirectoryCache.get(dir, showHidden = false, ttlMs = 15_000L, nowMs = t0 + 16_000L))
        assertEquals(0, DirectoryCache.entryCountForTest())
        assertEquals(0, DirectoryCache.totalItemsForTest())

        // mtime change invalidation
        dir.setLastModified(1_700_000_000_000L)
        DirectoryCache.put(dir, showHidden = false, items = sample, nowMs = t0)
        assertNotNull(DirectoryCache.get(dir, showHidden = false, ttlMs = 15_000L, nowMs = t0 + 1_000L))

        dir.setLastModified(1_700_000_010_000L)
        assertNull(DirectoryCache.get(dir, showHidden = false, ttlMs = 15_000L, nowMs = t0 + 1_000L))
        assertEquals(0, DirectoryCache.entryCountForTest())
        assertEquals(0, DirectoryCache.totalItemsForTest())
    }

    @Test
    fun `directory cache invalidates subtree and tracks exact item count across lru eviction and trim`() {
        val root = tempFolder.newFolder("cache_tree")
        val child = File(root, "sub").apply { mkdirs() }
        val grandChild = File(child, "deep").apply { mkdirs() }
        val sibling = File(root, "sibling").apply { mkdirs() }

        DirectoryCache.put(root, false, listOf(makeDummyItem(child.absolutePath, "sub", isDir = true)))
        DirectoryCache.put(child, false, listOf(makeDummyItem(grandChild.absolutePath, "deep", isDir = true)))
        DirectoryCache.put(grandChild, false, listOf(makeDummyItem(File(grandChild, "x.txt").absolutePath, "x.txt")))
        DirectoryCache.put(sibling, false, listOf(makeDummyItem(File(sibling, "s.txt").absolutePath, "s.txt")))
        assertEquals(4, DirectoryCache.entryCountForTest())
        assertEquals(4, DirectoryCache.totalItemsForTest())

        // Invalidating child must drop child, grandChild, and parent (root), keeping sibling
        DirectoryCache.invalidateSubtree(child.absolutePath)
        assertNull(DirectoryCache.get(root, false))
        assertNull(DirectoryCache.get(child, false))
        assertNull(DirectoryCache.get(grandChild, false))
        assertNotNull(DirectoryCache.get(sibling, false))
        assertEquals(1, DirectoryCache.entryCountForTest())
        assertEquals(1, DirectoryCache.totalItemsForTest())

        // Fill beyond MAX_DIRECTORIES (64) and ensure totalItems matches exact surviving entries
        DirectoryCache.clear()
        val lruRoot = tempFolder.newFolder("cache_lru")
        for (i in 0 until 75) {
            val d = File(lruRoot, "d_$i").apply { mkdirs() }
            DirectoryCache.put(
                d,
                false,
                listOf(
                    makeDummyItem(File(d, "f1.txt").absolutePath, "f1.txt"),
                    makeDummyItem(File(d, "f2.txt").absolutePath, "f2.txt")
                )
            )
        }
        assertEquals(64, DirectoryCache.entryCountForTest())
        assertEquals(128, DirectoryCache.totalItemsForTest())

        // Non-aggressive trim reduces to <= 16 directories
        DirectoryCache.trimMemory(aggressive = false)
        assertEquals(16, DirectoryCache.entryCountForTest())
        assertEquals(32, DirectoryCache.totalItemsForTest())

        // Aggressive trim clears completely
        DirectoryCache.trimMemory(aggressive = true)
        assertEquals(0, DirectoryCache.entryCountForTest())
        assertEquals(0, DirectoryCache.totalItemsForTest())
    }

    @Test
    fun `resolveMimeType handles folders known extensions and blank extensions`() {
        assertEquals("resource/folder", FileIntents.resolveMimeType(isDirectory = true, extensionLower = ""))
        assertEquals("resource/folder", FileIntents.resolveMimeType(isDirectory = true, extensionLower = "pdf"))
        assertEquals("image/jpeg", FileIntents.resolveMimeType(isDirectory = false, extensionLower = "jpg"))
        assertEquals("video/mp4", FileIntents.resolveMimeType(isDirectory = false, extensionLower = "mp4"))
        assertEquals("audio/mpeg", FileIntents.resolveMimeType(isDirectory = false, extensionLower = "mp3"))
        assertEquals("application/pdf", FileIntents.resolveMimeType(isDirectory = false, extensionLower = "pdf"))
        assertEquals("application/zip", FileIntents.resolveMimeType(isDirectory = false, extensionLower = "zip"))
        assertEquals("text/plain", FileIntents.resolveMimeType(isDirectory = false, extensionLower = "kt"))
        assertEquals("*/*", FileIntents.resolveMimeType(isDirectory = false, extensionLower = ""))
    }

    @Test
    fun `file repository uses lazy child count caches listing and invalidates on mutations`() = runTest {
        val repo = newFileRepository()
        val root = tempFolder.newFolder("lazy_repo")
        val sub = File(root, "docs").apply { mkdirs() }
        File(sub, "inside1.txt").writeText("1")
        File(sub, "inside2.txt").writeText("2")
        File(root, "alpha.txt").writeText("a")

        // Initial list returns lazy childCount == -1 for subdirectories
        val first = repo.listDirectory(root, false, SortOption.NAME, SortDirection.ASCENDING).getOrThrow()
        assertEquals(2, first.size)
        val folderItem = first.first { it.isDirectory }
        assertEquals("docs", folderItem.name)
        assertEquals(-1, folderItem.childCount)

        // Details lookup computes real childCount on demand
        val detailedFolder = repo.buildFileItem(sub.absolutePath, includeChildCount = true)
        assertNotNull(detailedFolder)
        assertEquals(2, detailedFolder?.childCount)

        // Repeated call serves from cache
        val cachedBeforeRefresh = DirectoryCache.get(root, showHidden = false)
        assertNotNull(cachedBeforeRefresh)

        // Create folder invalidates cache
        val created = repo.createFolder(root, "new_folder").getOrThrow()
        assertNull(DirectoryCache.get(root, showHidden = false))
        val afterCreate = repo.listDirectory(root, false, SortOption.NAME, SortDirection.ASCENDING).getOrThrow()
        assertEquals(3, afterCreate.size)

        // Rename invalidates cache
        val renamed = repo.renameFile(created, "renamed_folder").getOrThrow()
        assertNull(DirectoryCache.get(root, showHidden = false))
        val afterRename = repo.listDirectory(root, false, SortOption.NAME, SortDirection.ASCENDING).getOrThrow()
        assertTrue(afterRename.any { it.name == "renamed_folder" })

        // Delete invalidates cache
        repo.deleteFilesPermanently(listOf(renamed.absolutePath)).getOrThrow()
        assertNull(DirectoryCache.get(root, showHidden = false))
        val afterDelete = repo.listDirectory(root, false, SortOption.NAME, SortDirection.ASCENDING, forceRefresh = true).getOrThrow()
        assertEquals(2, afterDelete.size)
    }

    @Test
    fun `searchFiles filters by filename accurately and sortItems keeps folders first`() = runTest {
        val repo = newFileRepository()
        val root = tempFolder.newFolder("search_sort_repo")
        val sub = File(root, "nested_reports").apply { mkdirs() }
        File(sub, "monthly_report.pdf").writeText("pdf")
        File(root, "notes.txt").writeText("notes")
        File(root, "annual_report.txt").writeText("txt")
        File(root, ".hidden_report.txt").writeText("hidden")

        val matches = repo.searchFiles(
            rootDirectory = root,
            query = "report",
            showHidden = false,
            sortOption = SortOption.NAME,
            sortDirection = SortDirection.ASCENDING
        ).getOrThrow()

        assertEquals(listOf("nested_reports", "annual_report.txt", "monthly_report.pdf"), matches.map { it.name })
        assertTrue(matches.first { it.isDirectory }.childCount == -1)

        val sortedDesc = repo.sortItems(matches, SortOption.NAME, SortDirection.DESCENDING)
        // Folder stays first even when sorting descending
        assertEquals("nested_reports", sortedDesc.first().name)
        assertEquals(listOf("monthly_report.pdf", "annual_report.txt"), sortedDesc.drop(1).map { it.name })
    }
}
