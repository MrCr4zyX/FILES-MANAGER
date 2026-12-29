package com.example

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.example.cloud.CloudDriveRepository
import com.example.data.FileRepository
import com.example.data.PreferencesRepository
import com.example.model.ClipboardOperation
import com.example.model.ConflictResolution
import com.example.model.SearchFilterConfig
import com.example.model.SortDirection
import com.example.model.SortOption
import com.example.viewmodel.FileManagerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SearchIndexConsistencyTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var repo: FileRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        repo = FileRepository(context)
    }

    // 1. Sau khi sao chép/di chuyển, lập chỉ mục đúng đường dẫn đích thực tế, gồm toàn bộ tệp con.

    @Test
    fun `copy with KEEP_BOTH indexes actual renamed destination folder and nested children`() = runTest {
        val srcParent = tempFolder.newFolder("idx1_copy_src")
        val srcFolder = File(srcParent, "album").apply { mkdirs() }
        val srcNestedDir = File(srcFolder, "2026").apply { mkdirs() }
        File(srcNestedDir, "sunset_copy_unique.jpg").apply { writeText("img") }

        val dstParent = tempFolder.newFolder("idx1_copy_dst")
        // Pre-create conflicting folder so KEEP_BOTH creates "album (1)"
        val existing = File(dstParent, "album").apply { mkdirs() }
        File(existing, "existing.txt").apply { writeText("old") }

        val initialStats = repo.fileIndexRepository.indexDirectoryTree(dstParent)
        assertTrue(initialStats.isComplete)

        val pasteRes = repo.pasteFilesWithProgress(
            sourcePaths = listOf(srcFolder.absolutePath),
            destinationDir = dstParent,
            operation = ClipboardOperation.COPY,
            defaultConflictResolution = ConflictResolution.KEEP_BOTH
        ).getOrThrow()
        assertEquals(1, pasteRes.processedCount)

        val actualChild = File(dstParent, "album (1)/2026/sunset_copy_unique.jpg")
        assertTrue(actualChild.exists())

        val hits = repo.fileIndexRepository.searchIndexed(
            rootDirectory = dstParent,
            query = "sunset_copy_unique",
            showHidden = false,
            filterConfig = SearchFilterConfig()
        )
        assertNotNull("Index should remain complete and fresh after COPY", hits)
        assertEquals(listOf(actualChild.absolutePath), hits!!.map { it.path })
    }

    @Test
    fun `move with KEEP_BOTH removes source subtree and indexes actual renamed destination and children`() = runTest {
        val workspace = tempFolder.newFolder("idx1_move_ws")
        val srcParent = File(workspace, "from").apply { mkdirs() }
        val srcFolder = File(srcParent, "docs").apply { mkdirs() }
        val nestedDir = File(srcFolder, "q4").apply { mkdirs() }
        val srcLeaf = File(nestedDir, "budget_move_unique.txt").apply { writeText("100") }

        val dstParent = File(workspace, "to").apply { mkdirs() }
        val existingConflict = File(dstParent, "docs").apply { mkdirs() }
        File(existingConflict, "keep_old.txt").apply { writeText("stay") }

        assertTrue(repo.fileIndexRepository.indexDirectoryTree(workspace).isComplete)

        val moveRes = repo.pasteFilesWithProgress(
            sourcePaths = listOf(srcFolder.absolutePath),
            destinationDir = dstParent,
            operation = ClipboardOperation.MOVE,
            defaultConflictResolution = ConflictResolution.KEEP_BOTH
        ).getOrThrow()
        assertEquals(1, moveRes.processedCount)
        assertFalse(srcLeaf.exists())

        val movedLeaf = File(dstParent, "docs (1)/q4/budget_move_unique.txt")
        assertTrue(movedLeaf.exists())

        val hits = repo.fileIndexRepository.searchIndexed(
            rootDirectory = workspace,
            query = "budget_move_unique",
            showHidden = false,
            filterConfig = SearchFilterConfig()
        )
        assertNotNull("Index should remain valid after MOVE", hits)
        assertEquals(listOf(movedLeaf.absolutePath), hits!!.map { it.path })
    }

    @Test
    fun `copy overwrite removes stale old children and indexes new descendants`() = runTest {
        val srcParent = tempFolder.newFolder("idx1_ow_src")
        val srcFolder = File(srcParent, "pack").apply { mkdirs() }
        File(srcFolder, "fresh_child_ow.txt").apply { writeText("NEW") }

        val dstParent = tempFolder.newFolder("idx1_ow_dst")
        val oldTarget = File(dstParent, "pack").apply { mkdirs() }
        File(oldTarget, "stale_child_ow.txt").apply { writeText("OLD") }

        assertTrue(repo.fileIndexRepository.indexDirectoryTree(dstParent).isComplete)

        repo.pasteFilesWithProgress(
            sourcePaths = listOf(srcFolder.absolutePath),
            destinationDir = dstParent,
            operation = ClipboardOperation.COPY,
            defaultConflictResolution = ConflictResolution.OVERWRITE
        ).getOrThrow()

        val staleHits = repo.fileIndexRepository.searchIndexed(dstParent, "stale_child_ow", false, SearchFilterConfig())
        assertNotNull(staleHits)
        assertTrue("Overwritten old child must be removed from index", staleHits!!.isEmpty())

        val freshHits = repo.fileIndexRepository.searchIndexed(dstParent, "fresh_child_ow", false, SearchFilterConfig())
        assertNotNull(freshHits)
        assertEquals(listOf(File(dstParent, "pack/fresh_child_ow.txt").absolutePath), freshHits!!.map { it.path })
    }

    // 2. Sau giải nén, nén ZIP và các thao tác ghi tệp khác, cập nhật hoặc đánh dấu chỉ mục là chưa đầy đủ.

    @Test
    fun `extractZip marks index incomplete so search finds newly extracted nested files`() = runTest {
        val root = tempFolder.newFolder("idx2_unzip_root")
        val zipFile = File(root, "archive.zip")
        ZipOutputStream(zipFile.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("extracted_dir/inner_unzipped_note.txt"))
            zos.write("hello zip".toByteArray())
            zos.closeEntry()
        }
        val extractOut = File(root, "out").apply { mkdirs() }

        assertTrue(repo.fileIndexRepository.indexDirectoryTree(root).isComplete)

        repo.extractZip(zipFile, extractOut).getOrThrow()

        assertFalse(
            "Index must be marked incomplete after extractZip",
            repo.fileIndexRepository.isIndexCompleteAndFresh(root)
        )
        assertNull(repo.fileIndexRepository.searchIndexed(root, "inner_unzipped_note", false, SearchFilterConfig()))

        val found = repo.searchFiles(
            rootDirectory = root,
            query = "inner_unzipped_note",
            showHidden = false,
            sortOption = SortOption.NAME,
            sortDirection = SortDirection.ASCENDING,
            useIndex = true
        ).getOrThrow()
        assertEquals(listOf("inner_unzipped_note.txt"), found.map { it.name })
    }

    @Test
    fun `compressToZip updates index with created archive file`() = runTest {
        val root = tempFolder.newFolder("idx2_zip_root")
        val srcFile = File(root, "report.txt").apply { writeText("content") }
        assertTrue(repo.fileIndexRepository.indexDirectoryTree(root).isComplete)

        val createdZip = repo.compressToZip(
            sourcePaths = listOf(srcFile.absolutePath),
            rawZipName = "bundle_created_unique",
            destinationDir = root
        ).getOrThrow()
        assertTrue(createdZip.exists())

        val indexedHits = repo.fileIndexRepository.searchIndexed(
            rootDirectory = root,
            query = "bundle_created_unique",
            showHidden = false,
            filterConfig = SearchFilterConfig()
        )
        // Either index is updated directly OR marked incomplete for direct fallback.
        if (indexedHits != null) {
            assertEquals(listOf(createdZip.absolutePath), indexedHits.map { it.path })
        }
        val found = repo.searchFiles(
            rootDirectory = root,
            query = "bundle_created_unique",
            showHidden = false,
            sortOption = SortOption.NAME,
            sortDirection = SortDirection.ASCENDING,
            useIndex = true
        ).getOrThrow()
        assertEquals(listOf(createdZip.name), found.map { it.name })
    }

    @Test
    fun `renameFile batchRenameFiles create and delete keep indexed descendants consistent`() = runTest {
        val root = tempFolder.newFolder("idx2_ops_root")
        val folderA = repo.createFolder(root, "folderA").getOrThrow()
        val note = repo.createTextFile(folderA, "child_ops_unique", "data").getOrThrow()
        assertTrue(repo.fileIndexRepository.indexDirectoryTree(root).isComplete)

        val renamedFolder = repo.renameFile(folderA, "folderB").getOrThrow()
        val afterRename = repo.fileIndexRepository.searchIndexed(root, "child_ops_unique", false, SearchFilterConfig())
        assertNotNull(afterRename)
        assertEquals(listOf(File(renamedFolder, note.name).absolutePath), afterRename!!.map { it.path })

        // Batch rename folderB -> folderC
        repo.batchRenameFiles(listOf(renamedFolder.absolutePath to "folderC")).getOrThrow()
        val afterBatch = repo.fileIndexRepository.searchIndexed(root, "child_ops_unique", false, SearchFilterConfig())
        assertNotNull(afterBatch)
        assertEquals(listOf(File(root, "folderC/${note.name}").absolutePath), afterBatch!!.map { it.path })

        // Permanent delete removes subtree from index
        repo.deleteFilesPermanently(listOf(File(root, "folderC").absolutePath)).getOrThrow()
        val afterDelete = repo.fileIndexRepository.searchIndexed(root, "child_ops_unique", false, SearchFilterConfig())
        assertNotNull(afterDelete)
        assertTrue(afterDelete!!.isEmpty())
    }

    // 3. Thêm cách để người dùng làm mới kết quả bằng quét trực tiếp, bắt được tệp do app khác tạo.

    @Test
    fun `refreshSearchDirectly bypasses stale index and catches file created by another app`() = runTest {
        val root = tempFolder.newFolder("idx3_external_root")
        val oldMtime = 1_700_000_000_000L
        File(root, "existing_ext_tag.txt").apply { writeText("old") }
        root.setLastModified(oldMtime)

        assertTrue(repo.fileIndexRepository.indexDirectoryTree(root).isComplete)

        // Simulate another app writing a file while keeping the root mtime unchanged (coarse FS clock).
        val externalFile = File(root, "from_other_app_ext_tag.txt").apply { writeText("external") }
        root.setLastModified(oldMtime)
        assertTrue(externalFile.exists())

        // Indexed search still looks fresh so it misses the external file.
        val staleHits = repo.searchFiles(
            rootDirectory = root,
            query = "ext_tag",
            showHidden = false,
            sortOption = SortOption.NAME,
            sortDirection = SortDirection.ASCENDING,
            useIndex = true
        ).getOrThrow()
        assertEquals(listOf("existing_ext_tag.txt"), staleHits.map { it.name })

        // Direct scan via ViewModel.refreshSearchDirectly() finds BOTH files and marks index incomplete.
        val vm = FileManagerViewModel(
            appContext = context,
            fileRepository = repo,
            preferencesRepository = PreferencesRepository(context),
            cloudDriveRepository = CloudDriveRepository(context)
        )
        vm.navigateDirectoryInActiveTab(root.absolutePath)
        vm.openSearchInActiveTab()
        vm.onSearchQueryChanged("ext_tag")
        vm.refreshSearchDirectly()

        // Wait briefly for IO search coroutine inside viewModelScope to publish results.
        var foundNames: List<String> = emptyList()
        repeat(50) {
            shadowOf(Looper.getMainLooper()).idle()
            foundNames = vm.uiState.value.activeTab.items.map { it.name }.sorted()
            if (foundNames.size == 2) return@repeat
            withContext(Dispatchers.Default) { delay(50L) }
        }
        assertEquals(listOf("existing_ext_tag.txt", "from_other_app_ext_tag.txt"), foundNames)
        assertFalse(
            "Direct refresh should invalidate stale root index",
            repo.fileIndexRepository.isIndexCompleteAndFresh(root)
        )
    }
}
