package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import com.example.cloud.CloudFileItem
import com.example.cloud.CloudProvider
import com.example.cloud.GoogleDriveClient
import com.example.util.FileIntents
import com.example.util.MediaStoreSync
import com.example.util.ShareUriSource
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MediaShareAndDriveSyncTest {

    private val jpegHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0, 0x10)
    private val mp4Bytes = ByteArray(16) { 0 }.apply {
        this[4] = 'f'.code.toByte()
        this[5] = 't'.code.toByte()
        this[6] = 'y'.code.toByte()
        this[7] = 'p'.code.toByte()
        this[8] = 'i'.code.toByte()
        this[9] = 's'.code.toByte()
        this[10] = 'o'.code.toByte()
        this[11] = 'm'.code.toByte()
    }

    private val recordedLogs = mutableListOf<Triple<String, String, String>>()
    private lateinit var tempPublicDir: File

    @Before
    fun setUp() {
        runCatching {
            val field = FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            (field.get(null) as? MutableMap<*, *>)?.clear()
        }
        recordedLogs.clear()
        MediaStoreSync.resetTestHooks()
        MediaStoreSync.logSink = { level, tag, message ->
            recordedLogs.add(Triple(level, tag, message))
        }
        val context = ApplicationProvider.getApplicationContext<Context>()
        val extRoot = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
        tempPublicDir = File(extRoot, "media_share_test_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        MediaStoreSync.resetTestHooks()
        tempPublicDir.deleteRecursively()
    }

    @Test
    fun `prepareSharePayload prefers existing MediaStore URI for public image and logs MEDIASTORE_EXISTING`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val photo = File(tempPublicDir, "IMG_20190730_001.jpg").apply { writeBytes(jpegHeader) }
        val expectedUri = Uri.parse("content://media/external/images/media/42")
        var scannerCalled = false

        MediaStoreSync.mediaStoreQueryOverride = { _, target, mime ->
            assertEquals("image/jpeg", mime)
            assertEquals(photo.absolutePath, target.absolutePath)
            expectedUri
        }
        MediaStoreSync.mediaScannerOverride = { _, _, _, _ ->
            scannerCalled = true
            null
        }

        val items = FileIntents.prepareSharePayload(context, listOf(photo), com.example.util.ShareMode.MEDIASTORE).getOrThrow()
        assertEquals(1, items.size)
        val item = items.first()
        assertEquals(expectedUri, item.uri)
        assertEquals(ShareUriSource.MEDIASTORE_EXISTING, item.uriSource)
        assertFalse("Scanner must not be called when MediaStore URI already exists", scannerCalled)

        val chooser = FileIntents.buildShareChooserIntent(context, items)
        @Suppress("DEPRECATION")
        val sendIntent = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        @Suppress("DEPRECATION")
        assertEquals(expectedUri, sendIntent.getParcelableExtra(Intent.EXTRA_STREAM))
        assertTrue(
            recordedLogs.any { (_, tag, msg) ->
                tag == MediaStoreSync.LOG_TAG && msg.contains("MEDIASTORE_EXISTING") && msg.contains(expectedUri.toString())
            }
        )
    }

    @Test
    fun `prepareSharePayload scans missing public video and uses MEDIASTORE_SCANNED when scan succeeds`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val video = File(tempPublicDir, "clip_test.mp4").apply { writeBytes(mp4Bytes) }
        val scannedUri = Uri.parse("content://media/external/video/media/99")
        var scannedPathSeen: String? = null
        var scannedMimeSeen: String? = null

        MediaStoreSync.mediaStoreQueryOverride = { _, _, _ -> null }
        MediaStoreSync.mediaScannerOverride = { _, path, mime, _ ->
            scannedPathSeen = path
            scannedMimeSeen = mime
            scannedUri
        }

        val item = FileIntents.prepareSharePayload(context, listOf(video), com.example.util.ShareMode.MEDIASTORE).getOrThrow().single()
        assertEquals(scannedUri, item.uri)
        assertEquals(ShareUriSource.MEDIASTORE_SCANNED, item.uriSource)
        assertEquals("video/mp4", scannedMimeSeen)
        assertEquals(video.canonicalPath, scannedPathSeen)
        assertTrue(
            recordedLogs.any { (_, tag, msg) ->
                tag == MediaStoreSync.LOG_TAG && msg.contains("MEDIASTORE_SCANNED") && msg.contains(scannedUri.toString())
            }
        )
    }

    @Test
    fun `prepareSharePayload falls back to FileProvider and logs failure when MediaStore and scan return null`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val photo = File(tempPublicDir, "unindexed_photo.jpg").apply { writeBytes(jpegHeader) }
        File(tempPublicDir, ".nomedia").writeText("")

        MediaStoreSync.mediaStoreQueryOverride = { _, _, _ -> null }
        MediaStoreSync.mediaScannerOverride = { _, _, _, _ -> null }

        val item = FileIntents.prepareSharePayload(context, listOf(photo), com.example.util.ShareMode.MEDIASTORE).getOrThrow().single()
        assertEquals(ShareUriSource.FILE_PROVIDER_FALLBACK, item.uriSource)
        assertEquals("${context.packageName}.fileprovider", item.uri.authority)
        assertTrue(
            recordedLogs.any { (level, tag, msg) ->
                level == "W" && tag == MediaStoreSync.LOG_TAG && msg.contains("returned null") && msg.contains(".nomedia")
            }
        )
        assertTrue(
            recordedLogs.any { (_, tag, msg) ->
                tag == MediaStoreSync.LOG_TAG && msg.contains("FILE_PROVIDER_FALLBACK")
            }
        )
    }

    @Test
    fun `prepareSharePayload skips MediaStore for private storage images and logs PRIVATE_STORAGE`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val privateImg = File(context.cacheDir, "private_share_test.jpg").apply { writeBytes(jpegHeader) }
        var queryCalled = false
        var scanCalled = false
        MediaStoreSync.mediaStoreQueryOverride = { _, _, _ -> queryCalled = true; null }
        MediaStoreSync.mediaScannerOverride = { _, _, _, _ -> scanCalled = true; null }
        try {
            val item = FileIntents.prepareSharePayload(context, listOf(privateImg), com.example.util.ShareMode.MEDIASTORE).getOrThrow().single()
            assertEquals(ShareUriSource.FILE_PROVIDER_FALLBACK, item.uriSource)
            assertFalse(queryCalled)
            assertFalse(scanCalled)
            assertTrue(
                recordedLogs.any { (_, _, msg) ->
                    msg.contains("PRIVATE_STORAGE")
                }
            )
        } finally {
            privateImg.delete()
        }
    }

    @Test
    fun `ensureFileNameHasExtension handles missing extension and dotted names without real media extension`() {
        assertEquals("photo.jpg", MediaStoreSync.ensureFileNameHasExtension("photo", "image/jpeg"))
        assertEquals("trip.2026.jpg", MediaStoreSync.ensureFileNameHasExtension("trip.2026", "image/jpeg"))
        assertEquals("my.clip.mp4", MediaStoreSync.ensureFileNameHasExtension("my.clip", "video/mp4"))
        assertEquals("already_ok.png", MediaStoreSync.ensureFileNameHasExtension("already_ok.png", "image/png"))
        assertEquals("camera.JPG", MediaStoreSync.ensureFileNameHasExtension("camera.JPG", "image/jpeg"))
        assertFalse(MediaStoreSync.hasValidExtensionForMime("trip.2026", "image/jpeg"))
        assertTrue(MediaStoreSync.hasValidExtensionForMime("trip.2026.jpg", "image/jpeg"))
    }

    @Test
    fun `syncDownloadedFileToMediaStore appends missing extension scans file and logs path plus returned URI`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val downloaded = File(tempPublicDir, "drive_trip.2026").apply { writeBytes(jpegHeader) }
        val expectedUri = Uri.parse("content://media/external/images/media/777")
        var scannedPath: String? = null

        MediaStoreSync.mediaScannerOverride = { _, path, mime, _ ->
            scannedPath = path
            assertEquals("image/jpeg", mime)
            expectedUri
        }

        val returned = MediaStoreSync.syncDownloadedFileToMediaStore(context, downloaded, "image/jpeg")
        assertEquals(expectedUri, returned)
        assertNotNull(scannedPath)
        assertTrue("Scanned path must end with .jpg but was $scannedPath", scannedPath!!.endsWith("drive_trip.2026.jpg"))
        assertTrue(File(scannedPath).exists())
        assertTrue(
            recordedLogs.any { (_, tag, msg) ->
                tag == MediaStoreSync.LOG_TAG &&
                    msg.contains("[DRIVE_SYNC]") &&
                    msg.contains("drive_trip.2026.jpg") &&
                    msg.contains(expectedUri.toString())
            }
        )
    }

    @Test
    fun `syncDownloadedFileToMediaStore logs FAILED and null URI when MediaScanner returns null`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val downloaded = File(tempPublicDir, "drive_fail.jpg").apply { writeBytes(jpegHeader) }
        MediaStoreSync.mediaScannerOverride = { _, _, _, _ -> null }

        val scanOnlyResult = MediaStoreSync.scanFileAndAwaitUri(
            context = context,
            file = downloaded,
            mimeType = "image/jpeg",
            logPrefix = "[DRIVE_SYNC]"
        )
        assertNull(scanOnlyResult)
        assertTrue(
            recordedLogs.any { (level, tag, msg) ->
                level == "W" &&
                    tag == MediaStoreSync.LOG_TAG &&
                    msg.contains("[DRIVE_SYNC]") &&
                    msg.contains("returned null (FAILED)") &&
                    msg.contains("drive_fail.jpg")
            }
        )

        recordedLogs.clear()
        val syncResult = MediaStoreSync.syncDownloadedFileToMediaStore(context, downloaded, "image/jpeg")
        assertTrue(
            recordedLogs.any { (level, tag, msg) ->
                level == "W" &&
                    tag == MediaStoreSync.LOG_TAG &&
                    msg.contains("[DRIVE_SYNC]") &&
                    msg.contains("returned null (FAILED)") &&
                    msg.contains("drive_fail.jpg")
            }
        )
        // On Android 10+ (SDK 36), sync falls back to insertMediaStoreCopy and logs the outcome.
        assertTrue(
            recordedLogs.any { (_, tag, msg) ->
                tag == MediaStoreSync.LOG_TAG && msg.contains("Fallback insertMediaStoreCopy")
            }
        )
        if (syncResult != null) {
            assertEquals("content", syncResult.scheme)
        }
    }

    @Test
    fun `GoogleDriveClient downloadFile appends real extension from magic bytes when Drive name has dots`() = runBlocking {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .header("Content-Type", "application/octet-stream")
                    .body(jpegHeader.toResponseBody("application/octet-stream".toMediaType()))
                    .build()
            }
            .build()

        val driveClient = GoogleDriveClient(httpClient = client)
        val item = CloudFileItem(
            id = "drive_img_dotted",
            name = "album.2026.final",
            isFolder = false,
            sizeBytes = jpegHeader.size.toLong(),
            lastModifiedMillis = 1000L,
            mimeType = "application/octet-stream",
            parentId = "root",
            provider = CloudProvider.GOOGLE_DRIVE
        )

        val saved = driveClient.downloadFile(
            accessToken = "fake_token",
            item = item,
            destinationDir = tempPublicDir
        ).getOrThrow()

        assertEquals("album.2026.final.jpg", saved.name)
        assertTrue(saved.exists())
        assertTrue(
            recordedLogs.any { (_, _, msg) ->
                msg.contains("Post-download appended extension") && msg.contains("album.2026.final.jpg")
            }
        )
    }
}
