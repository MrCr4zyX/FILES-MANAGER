package com.example

import com.example.viewmodel.downloadCloudFile
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.example.cloud.CloudAccount
import com.example.cloud.CloudDriveRepository
import com.example.cloud.CloudFileItem
import com.example.cloud.CloudProvider
import com.example.cloud.CloudTokenBundle
import com.example.data.FileRepository
import com.example.data.PreferencesRepository
import com.example.viewmodel.FileManagerEvent
import com.example.viewmodel.FileManagerViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CloudDownloadFixTest {

    private fun createViewModelWithAccount(context: Context): FileManagerViewModel {
        val cloudRepo = CloudDriveRepository(context)
        val account = CloudAccount(
            id = "google_test@example.com",
            provider = CloudProvider.GOOGLE_DRIVE,
            email = "test@example.com",
            displayName = "Test User",
            isNativeGoogleAuth = false
        )
        val field = CloudDriveRepository::class.java.getDeclaredField("_accounts")
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val accountsFlow = field.get(cloudRepo) as kotlinx.coroutines.flow.MutableStateFlow<List<CloudAccount>>
        accountsFlow.value = listOf(account)

        val vm = FileManagerViewModel(
            appContext = context,
            fileRepository = FileRepository(context),
            preferencesRepository = PreferencesRepository(context),
            cloudDriveRepository = cloudRepo
        )
        runBlocking {
            withTimeout(3_000L) {
                while (vm.uiState.value.cloudDriveState.activeAccount == null) {
                    shadowOf(Looper.getMainLooper()).idle()
                    delay(10L)
                }
            }
        }
        return vm
    }

    private fun cloudItem(id: String, name: String): CloudFileItem = CloudFileItem(
        id = id,
        name = name,
        isFolder = false,
        sizeBytes = 2048L,
        lastModifiedMillis = 1_700_000_000_000L,
        mimeType = "image/jpeg",
        parentId = "root",
        provider = CloudProvider.GOOGLE_DRIVE
    )

    private fun pumpUntil(condition: () -> Boolean) {
        runBlocking {
            withTimeout(5_000L) {
                while (!condition()) {
                    shadowOf(Looper.getMainLooper()).idle()
                    delay(15L)
                }
                shadowOf(Looper.getMainLooper()).idle()
            }
        }
    }

    @Test
    fun `downloadCloudFile runs mediaStoreSyncRunner on Dispatchers IO`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vm = createViewModelWithAccount(context)
        val item = cloudItem("img_io_1", "photo_io.jpg")

        val mainThread = Looper.getMainLooper().thread
        var syncThread: Thread? = null
        var wasMainLooper = true
        var syncedFile: File? = null

        vm.cloudFileDownloader = { _, cloudItem, destDir, onProgress ->
            onProgress(0.5f)
            onProgress(1.0f)
            val saved = File(destDir, cloudItem.name).apply { writeText("jpeg-bytes") }
            Result.success(saved)
        }
        vm.mediaStoreSyncRunner = { _, file, _ ->
            syncThread = Thread.currentThread()
            wasMainLooper = Looper.myLooper() == Looper.getMainLooper()
            syncedFile = file
            null
        }

        val events = mutableListOf<FileManagerEvent>()
        val collectJob = runBlocking {
            val collector = launch(Dispatchers.Unconfined) {
                vm.events.collect { events.add(it) }
            }
            vm.downloadCloudFile(item)
            pumpUntil {
                syncedFile != null && vm.uiState.value.cloudDriveState.downloadingItemId == null
            }
            collector.cancel()
        }

        assertNotNull(syncThread)
        assertFalse("mediaStoreSyncRunner must NOT run on Main looper", wasMainLooper)
        assertTrue("mediaStoreSyncRunner must NOT run on Main thread", syncThread !== mainThread)
        assertEquals(item.name, syncedFile?.name)

        val cloudState = vm.uiState.value.cloudDriveState
        assertNull(cloudState.downloadingItemId)
        assertNull(cloudState.downloadProgress)
        assertNull(cloudState.operationMessage)
        assertNull(cloudState.errorMessage)
        assertTrue(events.any { it is FileManagerEvent.ShowMessage && it.message.contains("Đã tải xuống") })
        syncedFile?.delete()
    }

    @Test
    fun `downloadCloudFile prevents starting second file while active and notifies user`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vm = createViewModelWithAccount(context)
        val first = cloudItem("file_1", "first.jpg")
        val second = cloudItem("file_2", "second.jpg")

        val gate = CompletableDeferred<Result<File>>()
        val startedIds = mutableListOf<String>()

        vm.cloudFileDownloader = { _, item, destDir, _ ->
            startedIds.add(item.id)
            if (item.id == first.id) {
                gate.await()
            } else {
                Result.success(File(destDir, item.name).apply { writeText("second") })
            }
        }
        vm.mediaStoreSyncRunner = { _, _, _ -> null }

        val messages = mutableListOf<String>()
        runBlocking {
            val collector = launch(Dispatchers.Unconfined) {
                vm.events.collect { ev ->
                    if (ev is FileManagerEvent.ShowMessage) messages.add(ev.message)
                }
            }

            vm.downloadCloudFile(first)
            pumpUntil { startedIds.size == 1 }

            // Attempt second different file while first is active
            vm.downloadCloudFile(second)
            shadowOf(Looper.getMainLooper()).idle()

            assertEquals(listOf(first.id), startedIds)
            assertEquals(first.id, vm.uiState.value.cloudDriveState.downloadingItemId)
            assertTrue(
                "Expected user notification when trying to download another file",
                messages.any { it.contains("Đang có tệp khác đang tải xuống") }
            )

            // Finish first download and verify second can now start cleanly
            val savedFirst = File(context.cacheDir, "first_done.jpg").apply { writeText("first") }
            gate.complete(Result.success(savedFirst))
            pumpUntil { vm.uiState.value.cloudDriveState.downloadingItemId == null }

            vm.downloadCloudFile(second)
            pumpUntil { startedIds.size == 2 && vm.uiState.value.cloudDriveState.downloadingItemId == null }
            assertEquals(listOf(first.id, second.id), startedIds)
            savedFirst.delete()
            collector.cancel()
        }
    }

    @Test
    fun `downloadCloudFile resets state when active download is cancelled`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vm = createViewModelWithAccount(context)
        val item = cloudItem("cancel_1", "big_video.mp4")

        val neverCompletes = CompletableDeferred<Result<File>>()
        val started = CompletableDeferred<Unit>()
        vm.cloudFileDownloader = { _, _, _, _ ->
            started.complete(Unit)
            neverCompletes.await()
        }
        vm.mediaStoreSyncRunner = { _, _, _ -> null }

        vm.downloadCloudFile(item)
        pumpUntil { started.isCompleted }
        assertEquals(item.id, vm.uiState.value.cloudDriveState.downloadingItemId)
        assertNotNull(vm.cloudDownloadJob)

        vm.cloudDownloadJob?.cancel()
        pumpUntil { vm.uiState.value.cloudDriveState.downloadingItemId == null && vm.cloudDownloadJob == null }

        val cloudState = vm.uiState.value.cloudDriveState
        assertNull(cloudState.downloadingItemId)
        assertNull(cloudState.downloadProgress)
        assertNull(cloudState.operationMessage)
        assertNull("Cancellation should not leave a spurious error message", cloudState.errorMessage)
        assertNull(vm.cloudDownloadJob)
    }

    @Test
    fun `downloadCloudFile resets state when downloader throws unexpected exception`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vm = createViewModelWithAccount(context)
        val item = cloudItem("boom_1", "broken.jpg")
        val nextItem = cloudItem("ok_2", "ok.jpg")

        vm.cloudFileDownloader = { _, target, destDir, _ ->
            if (target.id == item.id) {
                throw IllegalStateException("Mất kết nối đột ngột")
            }
            Result.success(File(destDir, target.name).apply { writeText("ok") })
        }
        vm.mediaStoreSyncRunner = { _, _, _ -> null }

        vm.downloadCloudFile(item)
        pumpUntil { vm.uiState.value.cloudDriveState.downloadingItemId == null && vm.cloudDownloadJob == null }

        val afterError = vm.uiState.value.cloudDriveState
        assertNull(afterError.downloadingItemId)
        assertNull(afterError.downloadProgress)
        assertNull(afterError.operationMessage)
        assertEquals("Mất kết nối đột ngột", afterError.errorMessage)

        // Ensure another download can proceed right after the exception
        vm.downloadCloudFile(nextItem)
        pumpUntil { vm.uiState.value.cloudDriveState.downloadingItemId == null && vm.uiState.value.cloudDriveState.errorMessage == null }
        assertNull(vm.uiState.value.cloudDriveState.downloadingItemId)
    }

    @Test
    fun `downloadCloudFile resets state when Result wraps CancellationException`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vm = createViewModelWithAccount(context)
        val item = cloudItem("wrap_cancel", "cancelled.jpg")

        vm.cloudFileDownloader = { _, _, _, _ ->
            Result.failure(CancellationException("Cancelled inside runCatching"))
        }
        vm.mediaStoreSyncRunner = { _, _, _ -> null }

        vm.downloadCloudFile(item)
        pumpUntil { vm.uiState.value.cloudDriveState.downloadingItemId == null && vm.cloudDownloadJob == null }

        val cloudState = vm.uiState.value.cloudDriveState
        assertNull(cloudState.downloadingItemId)
        assertNull(cloudState.downloadProgress)
        assertNull(cloudState.operationMessage)
        assertNull(cloudState.errorMessage)
    }
}
