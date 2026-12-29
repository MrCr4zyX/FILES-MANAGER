package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.FileRepository
import com.example.data.index.FileIndexDatabase
import com.example.data.index.FileIndexRepository
import com.example.model.ClipboardOperation
import com.example.model.ConflictResolution
import com.example.model.SearchFilterConfig
import com.example.model.SortDirection
import com.example.model.SortOption
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SafetyFixesTest {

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
    }

    @After
    fun tearDown() {
        db.close()
    }

    // 1. Khi sao chép/di chuyển, listFiles() trả null phải báo lỗi và không xóa nguồn.

    @Test
    fun `copy fails and cleans destination when listFiles returns null on subdirectory`() = runTest {
        val srcRoot = tempFolder.newFolder("fix1_copy_src")
        val okFile = File(srcRoot, "ok.txt").apply { writeText("OK") }
        val unreadableSub = File(srcRoot, "locked").apply { mkdirs() }
        val keepInside = File(unreadableSub, "secret.txt").apply { writeText("KEEP") }
        val dstParent = tempFolder.newFolder("fix1_copy_dst")

        // Let measureSource pass on unreadableSub only on first call or fail directly on null.
        val repo = FileRepository(
            context = context,
            directoryLister = { dir ->
                if (dir.canonicalPath == unreadableSub.canonicalPath) null else dir.listFiles()
            }
        )

        val result = repo.pasteFilesWithProgress(
            sourcePaths = listOf(srcRoot.absolutePath),
            destinationDir = dstParent,
            operation = ClipboardOperation.COPY
        )

        assertTrue("Expected failure when listFiles() returns null", result.isFailure)
        assertTrue(okFile.exists())
        assertTrue(keepInside.exists())
        assertFalse("Partial copied folder should not remain", File(dstParent, srcRoot.name).exists())
    }

    @Test
    fun `move fails and keeps source intact when listFiles returns null during copy fallback`() = runTest {
        val srcRoot = tempFolder.newFolder("fix1_move_src")
        val srcFolder = File(srcRoot, "bundle").apply { mkdirs() }
        val okFile = File(srcFolder, "ok.txt").apply { writeText("OK_MOVE") }
        val unreadableSub = File(srcFolder, "locked").apply { mkdirs() }
        val secretFile = File(unreadableSub, "keep.txt").apply { writeText("KEEP_ME") }

        val dstParent = tempFolder.newFolder("fix1_move_dst")
        val existingTarget = File(dstParent, "bundle").apply { mkdirs() }
        val existingKeep = File(existingTarget, "old.txt").apply { writeText("OLD_TARGET") }

        val repo = FileRepository(
            context = context,
            directoryLister = { dir ->
                if (dir.canonicalPath == unreadableSub.canonicalPath) null else dir.listFiles()
            },
            // Force copy+delete fallback as on cross-filesystem MOVE (EXDEV).
            moveRenamer = { _, _ -> false }
        )

        val result = repo.pasteFilesWithProgress(
            sourcePaths = listOf(srcFolder.absolutePath),
            destinationDir = dstParent,
            operation = ClipboardOperation.MOVE,
            defaultConflictResolution = ConflictResolution.OVERWRITE
        )

        assertTrue("Expected MOVE failure when listFiles() returns null", result.isFailure)
        assertTrue("Source folder must not be deleted", srcFolder.exists())
        assertTrue(okFile.exists())
        assertTrue(secretFile.exists())
        assertEquals("OLD_TARGET", existingKeep.readText())
        assertTrue(dstParent.listFiles().orEmpty().none { it.name.startsWith(".tmp_") })
    }

    // 2. Từ chối ghi đè nếu nguồn nằm trong đích.

    @Test
    fun `copy and move refuse overwrite when source is inside target directory`() = runTest {
        val repo = FileRepository(context)
        val root = tempFolder.newFolder("fix2_root")
        val outer = File(root, "docs").apply { mkdirs() }
        val sibling = File(outer, "sibling.txt").apply { writeText("SIBLING") }
        val innerSameName = File(outer, "docs").apply { mkdirs() }
        val innerFile = File(innerSameName, "source.txt").apply { writeText("INNER_SOURCE") }

        val copyResult = repo.pasteFilesWithProgress(
            sourcePaths = listOf(innerSameName.absolutePath),
            destinationDir = root,
            operation = ClipboardOperation.COPY,
            defaultConflictResolution = ConflictResolution.OVERWRITE
        )
        assertTrue("COPY overwrite must reject source inside target", copyResult.isFailure)
        assertTrue(outer.exists())
        assertEquals("SIBLING", sibling.readText())
        assertEquals("INNER_SOURCE", innerFile.readText())

        val moveResult = repo.pasteFilesWithProgress(
            sourcePaths = listOf(innerSameName.absolutePath),
            destinationDir = root,
            operation = ClipboardOperation.MOVE,
            defaultConflictResolution = ConflictResolution.OVERWRITE
        )
        assertTrue("MOVE overwrite must reject source inside target", moveResult.isFailure)
        assertTrue(outer.exists())
        assertEquals("SIBLING", sibling.readText())
        assertEquals("INNER_SOURCE", innerFile.readText())
    }

    // 3. Mọi lỗi khi chép đều phải xóa tệp dở dang do thao tác này tạo ra.

    @Test
    fun `copy deletes partial single file when IOException occurs mid-write`() = runTest {
        val srcDir = tempFolder.newFolder("fix3_single_src")
        val dstDir = tempFolder.newFolder("fix3_single_dst")
        val srcFile = File(srcDir, "big.bin").apply { writeBytes(ByteArray(32 * 1024) { 0x42 }) }

        var writeCalls = 0
        val repo = FileRepository(
            context = context,
            outputStreamOpener = { target ->
                object : FilterOutputStream(target.outputStream()) {
                    override fun write(b: ByteArray, off: Int, len: Int) {
                        writeCalls++
                        // Write a partial chunk first, then fail.
                        val half = (len / 2).coerceAtLeast(1)
                        out.write(b, off, half)
                        out.flush()
                        throw IOException("Simulated disk full")
                    }
                }
            }
        )

        val result = repo.pasteFilesWithProgress(
            sourcePaths = listOf(srcFile.absolutePath),
            destinationDir = dstDir,
            operation = ClipboardOperation.COPY
        )

        assertTrue("Expected IOException failure", result.isFailure)
        assertTrue("Write must have started before failing", writeCalls > 0)
        assertFalse("Partial file must be deleted on error", File(dstDir, "big.bin").exists())
        assertTrue("Destination directory must stay empty", dstDir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `copy directory deletes created folder and earlier files when later file throws IOException`() = runTest {
        val srcDir = tempFolder.newFolder("fix3_dir_src")
        val bundle = File(srcDir, "album").apply { mkdirs() }
        File(bundle, "a_first.bin").apply { writeBytes(ByteArray(1024) { 1 }) }
        val failingFile = File(bundle, "b_broken.bin").apply { writeBytes(ByteArray(4096) { 2 }) }
        val dstDir = tempFolder.newFolder("fix3_dir_dst")

        val repo = FileRepository(
            context = context,
            inputStreamOpener = { file ->
                if (file.canonicalPath == failingFile.canonicalPath) {
                    object : FilterInputStream(file.inputStream()) {
                        private var thrown = false
                        override fun read(b: ByteArray, off: Int, len: Int): Int {
                            if (!thrown) {
                                thrown = true
                                throw IOException("Simulated read error")
                            }
                            return -1
                        }
                    }
                } else {
                    file.inputStream()
                }
            }
        )

        val result = repo.pasteFilesWithProgress(
            sourcePaths = listOf(bundle.absolutePath),
            destinationDir = dstDir,
            operation = ClipboardOperation.COPY
        )

        assertTrue("Expected failure on broken child file", result.isFailure)
        assertFalse("Created destination directory and partial contents must be removed", File(dstDir, "album").exists())
        assertTrue(dstDir.listFiles().orEmpty().isEmpty())
    }

    // 4. Chỉ dùng chỉ mục tìm kiếm khi thư mục đã lập chỉ mục HOÀN TẤT và còn mới; nếu không thì quét trực tiếp.

    @Test
    fun `searchIndexed returns null when index is incomplete stale or modified`() = runTest {
        var fakeNow = 1_000_000L
        var simulateNullOnDir: File? = null
        val root = tempFolder.newFolder("fix4_root")
        val sub = File(root, "sub").apply { mkdirs() }
        val file1 = File(root, "alpha.txt").apply { writeText("1") }
        val file2 = File(sub, "beta.txt").apply { writeText("2") }
        assertTrue(file1.exists() && file2.exists())

        val indexRepo = FileIndexRepository(
            context = context,
            dao = db.fileIndexDao(),
            nowMsProvider = { fakeNow },
            indexFreshnessMs = 60_000L,
            directoryLister = { dir ->
                if (simulateNullOnDir != null && dir.canonicalPath == simulateNullOnDir!!.canonicalPath) null
                else dir.listFiles()
            }
        )

        // (a) Incomplete because maxDirs hit before queue drained
        val partialStats = indexRepo.indexDirectoryTree(root, maxDirs = 1)
        assertFalse(partialStats.isComplete)
        assertNull(indexRepo.searchIndexed(root, "alpha", false, SearchFilterConfig()))

        // (b) Incomplete because listFiles() returned null on subdir
        simulateNullOnDir = sub
        val nullStats = indexRepo.indexDirectoryTree(root)
        assertFalse(nullStats.isComplete)
        assertNull(indexRepo.searchIndexed(root, "alpha", false, SearchFilterConfig()))

        // (c) Complete & fresh -> index IS used
        simulateNullOnDir = null
        val okStats = indexRepo.indexDirectoryTree(root)
        assertTrue(okStats.isComplete)
        val hits = indexRepo.searchIndexed(root, "beta", false, SearchFilterConfig())
        assertNotNull(hits)
        assertEquals(listOf("beta.txt"), hits?.map { it.name })

        // (d) Subdirectory modified after indexing -> subdir query falls back to null
        val oldSubMtime = sub.lastModified()
        sub.setLastModified(oldSubMtime + 5_000L)
        assertNull(indexRepo.searchIndexed(sub, "beta", false, SearchFilterConfig()))
        sub.setLastModified(oldSubMtime)

        // (e) Root modified after indexing -> root query falls back to null
        val oldRootMtime = root.lastModified()
        root.setLastModified(oldRootMtime + 5_000L)
        assertNull(indexRepo.searchIndexed(root, "alpha", false, SearchFilterConfig()))
        root.setLastModified(oldRootMtime)

        // (f) TTL expired -> falls back to null
        fakeNow += 61_000L
        assertNull(indexRepo.searchIndexed(root, "alpha", false, SearchFilterConfig()))
    }

    @Test
    fun `fileRepository searchFiles falls back to direct scan when index is incomplete`() = runTest {
        val repo = FileRepository(context)
        val root = tempFolder.newFolder("fix4_repo_fallback")
        val sub = File(root, "deep").apply { mkdirs() }
        File(root, "one.txt").apply { writeText("1") }
        val deepFile = File(sub, "target_report.txt").apply { writeText("2") }

        // Index only 1 directory so deep/target_report.txt is NOT indexed and isComplete = false
        val stats = repo.fileIndexRepository.indexDirectoryTree(root, maxDirs = 1)
        assertFalse(stats.isComplete)

        // searchFiles must NOT trust the incomplete index — it must scan directly and find target_report.txt
        val found = repo.searchFiles(
            rootDirectory = root,
            query = "target_report",
            showHidden = false,
            sortOption = SortOption.NAME,
            sortDirection = SortDirection.ASCENDING,
            useIndex = true
        ).getOrThrow()

        assertEquals(listOf(deepFile.name), found.map { it.name })
    }
}
