package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.FileHashCache
import com.example.data.FileRepository
import com.example.data.index.FileIndexDatabase
import com.example.data.index.FileIndexRepository
import com.example.model.AnalyzeFilter
import com.example.model.FileCategory
import com.example.model.SearchFilterConfig
import com.example.model.SearchSizeFilter
import com.example.model.SortDirection
import com.example.model.SortOption
import com.example.util.VietnameseTextNormalizer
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
class Phase2IndexAndScannerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var db: FileIndexDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, FileIndexDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        FileHashCache.clear()
    }

    @After
    fun tearDown() {
        db.close()
        FileHashCache.clear()
    }

    @Test
    fun `vietnamese text normalizer handles diacritics d-stroke and fts prefix queries`() {
        assertEquals("bao cao de xuat thang 12.pdf", VietnameseTextNormalizer.normalize("Báo cáo Đề xuất tháng 12.pdf"))
        assertEquals("duong dan thu muc", VietnameseTextNormalizer.normalize("Đường Dẫn Thư Mục"))
        assertEquals("plain_file.txt", VietnameseTextNormalizer.normalize("PLAIN_FILE.TXT"))
        assertEquals("bao* cao* 2026*", VietnameseTextNormalizer.toFtsPrefixQuery("Báo cáo 2026!"))
        assertNull(VietnameseTextNormalizer.toFtsPrefixQuery("   ---  "))
    }

    @Test
    fun `file hash cache keys by size and mtime and invalidates subtrees`() {
        val dir = tempFolder.newFolder("hash_cache_dir")
        val f = File(dir, "clip.bin").apply { writeBytes(ByteArray(16) { 1 }) }

        val k1 = FileHashCache.keyFor(f, sizeBytes = 16L, lastModifiedMs = 1_000L)
        val k2 = FileHashCache.keyFor(f, sizeBytes = 16L, lastModifiedMs = 2_000L)
        val k3 = FileHashCache.keyFor(f, sizeBytes = 32L, lastModifiedMs = 1_000L)

        FileHashCache.putPartial(k1, "partial_1")
        FileHashCache.putFull(k1, "full_1")

        assertEquals("partial_1", FileHashCache.getPartial(k1))
        assertEquals("full_1", FileHashCache.getFull(k1))
        assertNull(FileHashCache.getFull(k2))
        assertNull(FileHashCache.getFull(k3))

        FileHashCache.invalidateSubtree(dir.absolutePath)
        assertNull(FileHashCache.getPartial(k1))
        assertNull(FileHashCache.getFull(k1))
        assertEquals(0, FileHashCache.partialCountForTest())
        assertEquals(0, FileHashCache.fullCountForTest())
    }

    @Test
    fun `room fts4 index supports incremental updates pruning and vietnamese diacritic search`() = runTest {
        val root = tempFolder.newFolder("index_root")
        val docs = File(root, "Tài liệu").apply { mkdirs() }
        val f1 = File(docs, "Báo cáo Đề xuất tháng 12.pdf").apply { writeBytes(ByteArray(2048)) }
        val f2 = File(docs, "ghi_chu_noi_bo.txt").apply { writeText("hello") }
        val hidden = File(root, ".secret_bao_cao.txt").apply { writeText("secret") }
        assertTrue(hidden.exists())

        val indexRepo = FileIndexRepository(context = context, dao = db.fileIndexDao())

        // Initial index
        val firstStats = indexRepo.indexDirectoryTree(root)
        assertTrue(firstStats.upsertedCount >= 4)
        assertEquals(0, firstStats.deletedCount)

        // Second run with no changes must skip rewriting every entry
        val secondStats = indexRepo.indexDirectoryTree(root)
        assertEquals(0, secondStats.upsertedCount)
        assertEquals(0, secondStats.deletedCount)

        // Vietnamese query without diacritics matches file WITH diacritics
        val noDiacritic = indexRepo.searchIndexed(
            rootDirectory = root,
            query = "bao cao de xuat",
            showHidden = false,
            filterConfig = SearchFilterConfig()
        )
        assertNotNull(noDiacritic)
        assertEquals(listOf(f1.name), noDiacritic?.map { it.name })

        // Vietnamese query WITH diacritics also matches
        val withDiacritic = indexRepo.searchIndexed(
            rootDirectory = root,
            query = "Báo cáo",
            showHidden = false,
            filterConfig = SearchFilterConfig()
        )
        assertEquals(listOf(f1.name), withDiacritic?.map { it.name })

        // Hidden file excluded when showHidden = false, included when showHidden = true
        val hiddenIncluded = indexRepo.searchIndexed(
            rootDirectory = root,
            query = "bao cao",
            showHidden = true,
            filterConfig = SearchFilterConfig()
        )
        assertEquals(2, hiddenIncluded?.size)

        // Filter by category & size works directly inside SQL
        val docOnly = indexRepo.searchIndexed(
            rootDirectory = root,
            query = "",
            showHidden = false,
            filterConfig = SearchFilterConfig(
                category = FileCategory.DOCUMENT,
                sizeFilter = SearchSizeFilter.SMALL
            )
        )
        assertTrue(docOnly?.any { it.name == f1.name } == true)
        assertTrue(docOnly?.any { it.name == f2.name } == true)

        // Deleting a file is pruned cleanly during incremental re-index
        assertTrue(f2.delete())
        val thirdStats = indexRepo.indexDirectoryTree(root)
        assertEquals(1, thirdStats.deletedCount)
        val afterDelete = indexRepo.searchIndexed(
            rootDirectory = root,
            query = "ghi_chu",
            showHidden = false,
            filterConfig = SearchFilterConfig()
        )
        assertTrue(afterDelete.isNullOrEmpty())
    }

    @Test
    fun `unified internal storage scan computes folders empty dirs duplicates and fallback search in one pass`() = runTest {
        val repo = FileRepository(context)
        val root = tempFolder.newFolder("unified_scan_root")
        val dirA = File(root, "TaiLieu").apply { mkdirs() }
        val dirB = File(root, "SaoLuu").apply { mkdirs() }
        val emptyDir = File(root, "ThuMucTrong").apply { mkdirs() }

        val payload = ByteArray(8192) { (it % 199).toByte() }
        File(dirA, "Báo cáo tổng kết.pdf").apply {
            writeBytes(payload)
            setLastModified(System.currentTimeMillis() - 60_000L)
        }
        File(dirB, "Báo cáo tổng kết (copy).pdf").apply {
            writeBytes(payload)
            setLastModified(System.currentTimeMillis())
        }

        val analysis = repo.analyzeStorageComprehensive(
            root = root,
            filter = AnalyzeFilter.INTERNAL,
            showHidden = false
        )

        // Top folder stats accumulated accurately
        assertEquals(8192L, analysis.folderStats.first { it.name == "TaiLieu" }.sizeBytes)
        assertEquals(8192L, analysis.folderStats.first { it.name == "SaoLuu" }.sizeBytes)
        assertEquals(1, analysis.folderStats.first { it.name == "TaiLieu" }.itemCount)

        // Empty folder detected
        assertTrue(analysis.emptyFolders.any { it.path == emptyDir.absolutePath })

        // Duplicate cluster detected in the same pass
        assertEquals(1, analysis.duplicateClusters.size)
        assertEquals(8192L, analysis.duplicateClusters.first().reclaimableBytes)

        // Recent files detected
        assertEquals(2, analysis.recentFiles.size)

        // Direct fallback search supports Vietnamese without diacritics
        val fallbackSearch = repo.searchFiles(
            rootDirectory = root,
            query = "bao cao tong ket",
            showHidden = false,
            sortOption = SortOption.NAME,
            sortDirection = SortDirection.ASCENDING,
            useIndex = false
        ).getOrThrow()
        assertEquals(2, fallbackSearch.size)
    }
}
