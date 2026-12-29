package com.example

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import com.example.util.FileIntents
import com.example.util.MediaStoreSync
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
class MediaSyncAndShareTest {

    @Before
    fun resetFileProviderCache() {
        runCatching {
            val field = FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            (field.get(null) as? MutableMap<*, *>)?.clear()
        }
    }

    private val jpegHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0, 0x10)
    private val pngHeader = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 0x0D, 0x0A, 0x1A, 0x0A, 0, 0)
    private val gifHeader = "GIF89a____".toByteArray(Charsets.US_ASCII)
    private val webpHeader = "RIFF____WEBP".toByteArray(Charsets.US_ASCII)
    private val bmpHeader = byteArrayOf('B'.code.toByte(), 'M'.code.toByte(), 0, 0)
    private val heicHeader = byteArrayOf(0, 0, 0, 0x18, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(), 'h'.code.toByte(), 'e'.code.toByte(), 'i'.code.toByte(), 'c'.code.toByte())

    @Test
    fun `detectImageMimeFromHeader identifies common image formats`() {
        assertEquals("image/jpeg", MediaStoreSync.detectImageMimeFromHeader(jpegHeader, jpegHeader.size))
        assertEquals("image/png", MediaStoreSync.detectImageMimeFromHeader(pngHeader, pngHeader.size))
        assertEquals("image/gif", MediaStoreSync.detectImageMimeFromHeader(gifHeader, gifHeader.size))
        assertEquals("image/webp", MediaStoreSync.detectImageMimeFromHeader(webpHeader, webpHeader.size))
        assertEquals("image/bmp", MediaStoreSync.detectImageMimeFromHeader(bmpHeader, bmpHeader.size))
        assertEquals("image/heic", MediaStoreSync.detectImageMimeFromHeader(heicHeader, heicHeader.size))
        assertNull(MediaStoreSync.detectImageMimeFromHeader("hello world".toByteArray(), 11))
    }

    @Test
    fun `resolveRealMimeType sniffs extensionless and mislabeled images`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val noExtJpeg = File(context.cacheDir, "drive_photo_no_ext").apply { writeBytes(jpegHeader) }
        val mislabeledPng = File(context.cacheDir, "fake_photo.JPG").apply { writeBytes(pngHeader) }
        try {
            assertEquals("image/jpeg", MediaStoreSync.resolveRealMimeType(noExtJpeg))
            assertEquals("image/png", MediaStoreSync.resolveRealMimeType(mislabeledPng))
        } finally {
            noExtJpeg.delete()
            mislabeledPng.delete()
        }
    }

    @Test
    fun `buildCleanShareFileName sanitizes Vietnamese diacritics and special characters`() {
        val clean = MediaStoreSync.buildCleanShareFileName(File("Ảnh đi chơi (1) #2.JPG"), "image/jpeg")
        assertEquals("Anh_di_choi_1_2.jpg", clean)

        val pngFromNoExt = MediaStoreSync.buildCleanShareFileName(File("tệp không đuôi"), "image/png")
        assertEquals("tep_khong_duoi.png", pngFromNoExt)
    }

    @Test
    fun `isCleanAsciiFileName rejects uppercase, spaces, diacritics, and mismatched extensions`() {
        assertTrue(MediaStoreSync.isCleanAsciiFileName("photo_01.jpg", "image/jpeg"))
        assertTrue(MediaStoreSync.isCleanAsciiFileName("photo_01.jpeg", "image/jpeg"))
        assertFalse(MediaStoreSync.isCleanAsciiFileName("PHOTO.JPG", "image/jpeg"))
        assertFalse(MediaStoreSync.isCleanAsciiFileName("my photo.jpg", "image/jpeg"))
        assertFalse(MediaStoreSync.isCleanAsciiFileName("Ảnh.jpg", "image/jpeg"))
        assertFalse(MediaStoreSync.isCleanAsciiFileName("photo.jpg", "image/png"))
        assertFalse(MediaStoreSync.isCleanAsciiFileName("photo", "image/jpeg"))
    }

    @Test
    fun `prepareSharePayload stages uppercase mislabeled image and builds valid Messenger-safe chooser`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sourceDir = File(context.cacheDir, "test_share_src").apply { mkdirs() }
        val rawImage = File(sourceDir, "Ảnh chụp (1).JPG").apply { writeBytes(pngHeader) }
        try {
            val prepared = FileIntents.prepareSharePayload(context, listOf(rawImage)).getOrThrow()
            assertEquals(1, prepared.size)
            val item = prepared.first()
            assertEquals("image/png", item.mimeType)
            assertTrue(item.displayName.endsWith(".png"))
            assertFalse(item.displayName.contains(" "))
            assertEquals("content", item.uri.scheme)
            assertEquals("${context.packageName}.fileprovider", item.uri.authority)
            assertTrue(item.uri.toString().contains("/shared_media/"))
            assertEquals("image/png", context.contentResolver.getType(item.uri))

            val chooser = FileIntents.buildShareChooserIntent(context, prepared)
            assertEquals(Intent.ACTION_CHOOSER, chooser.action)
            assertTrue((chooser.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
            assertEquals(item.displayName, chooser.getStringExtra(Intent.EXTRA_TITLE))
            assertNotNull(chooser.clipData)
            assertEquals("image/png", chooser.clipData!!.description.getMimeType(0))

            @Suppress("DEPRECATION")
            val sendIntent = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
            assertNotNull(sendIntent)
            assertEquals(Intent.ACTION_SEND, sendIntent!!.action)
            assertEquals("image/png", sendIntent.type)
            assertTrue((sendIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
            assertNull(sendIntent.getStringExtra(Intent.EXTRA_TITLE))
            @Suppress("DEPRECATION")
            assertEquals(item.uri, sendIntent.getParcelableExtra(Intent.EXTRA_STREAM))
            assertNotNull(sendIntent.clipData)
            assertEquals("image/png", sendIntent.clipData!!.description.getMimeType(0))
        } finally {
            sourceDir.deleteRecursively()
        }
    }

    @Test
    fun `buildShareChooserIntent handles multiple images with matching MIME and ClipData`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val img1 = File(context.cacheDir, "a_one.jpg").apply { writeBytes(jpegHeader) }
        val img2 = File(context.cacheDir, "a_two.jpg").apply { writeBytes(jpegHeader) }
        try {
            val prepared = FileIntents.prepareSharePayload(context, listOf(img1, img2)).getOrThrow()
            assertEquals(2, prepared.size)
            val chooser = FileIntents.buildShareChooserIntent(context, prepared)
            @Suppress("DEPRECATION")
            val sendIntent = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
            assertEquals(Intent.ACTION_SEND_MULTIPLE, sendIntent.action)
            assertEquals("image/jpeg", sendIntent.type)
            assertEquals(2, sendIntent.clipData?.itemCount)
            assertEquals("image/jpeg", sendIntent.clipData?.description?.getMimeType(0))
            assertTrue((sendIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        } finally {
            img1.delete()
            img2.delete()
        }
    }

    @Test
    fun `extensionForMimeType maps common cloud media types`() {
        assertEquals(".jpg", MediaStoreSync.extensionForMimeType("image/jpg"))
        assertEquals(".jpg", MediaStoreSync.extensionForMimeType("image/jpeg"))
        assertEquals(".png", MediaStoreSync.extensionForMimeType("image/png"))
        assertEquals(".webp", MediaStoreSync.extensionForMimeType("image/webp"))
        assertEquals(".heic", MediaStoreSync.extensionForMimeType("image/heif"))
        assertEquals(".mp4", MediaStoreSync.extensionForMimeType("video/mp4"))
        assertNull(MediaStoreSync.extensionForMimeType("application/octet-stream"))
    }
}
