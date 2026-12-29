package com.example

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Animatable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.DrawableWrapper
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import coil.decode.DecodeResult
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.ImageSource
import coil.drawable.ScaleDrawable
import coil.fetch.SourceResult
import coil.request.Options
import coil.size.Scale
import com.example.cloud.CloudFileItem
import com.example.cloud.CloudProvider
import com.example.model.FileCategory
import com.example.model.FileItem
import com.example.util.ImageCacheManager
import com.example.util.ImageExifUtils
import kotlinx.coroutines.runBlocking
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GifPlaybackSupportTest {

    // Minimal valid 2-frame 1x1 GIF89a with NETSCAPE2.0 loop extension
    private val minimalAnimatedGifBytes = byteArrayOf(
        // Header: GIF89a
        0x47, 0x49, 0x46, 0x38, 0x39, 0x61,
        // Logical screen descriptor: 1x1, GCT flag=1, 2 colors
        0x01, 0x00, 0x01, 0x00, 0x80.toByte(), 0x00, 0x00,
        // Global Color Table: color 0 black, color 1 white
        0x00, 0x00, 0x00, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(),
        // Application Extension: NETSCAPE2.0 infinite loop
        0x21, 0xFF.toByte(), 0x0B,
        0x4E, 0x45, 0x54, 0x53, 0x43, 0x41, 0x50, 0x45, 0x32, 0x2E, 0x30,
        0x03, 0x01, 0x00, 0x00, 0x00,
        // Graphic Control Extension frame 1 (delay 100ms)
        0x21, 0xF9.toByte(), 0x04, 0x00, 0x0A, 0x00, 0x00, 0x00,
        // Image Descriptor frame 1
        0x2C, 0x00, 0x00, 0x00, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00,
        // LZW data frame 1 (color index 0)
        0x02, 0x02, 0x44, 0x01, 0x00,
        // Graphic Control Extension frame 2 (delay 100ms)
        0x21, 0xF9.toByte(), 0x04, 0x00, 0x0A, 0x00, 0x00, 0x00,
        // Image Descriptor frame 2
        0x2C, 0x00, 0x00, 0x00, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00,
        // LZW data frame 2 (color index 1)
        0x02, 0x02, 0x4C, 0x01, 0x00,
        // Trailer
        0x3B
    )

    @Test
    fun `ImageCacheManager registers ImageDecoderDecoder on API 28+ and GifDecoder on API 24-27`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val modernLoader = ImageCacheManager.buildImageLoaderForSdk(
            context = context,
            sdkInt = Build.VERSION_CODES.P
        )
        assertTrue(
            "Expected ImageDecoderDecoder.Factory on API 28+",
            modernLoader.components.decoderFactories.any { it is ImageDecoderDecoder.Factory }
        )

        val legacyLoader = ImageCacheManager.buildImageLoaderForSdk(
            context = context,
            sdkInt = Build.VERSION_CODES.O
        )
        assertTrue(
            "Expected GifDecoder.Factory on API 24-27",
            legacyLoader.components.decoderFactories.any { it is GifDecoder.Factory }
        )

        val defaultLoader = ImageCacheManager.buildImageLoader(context)
        assertTrue(
            defaultLoader.components.decoderFactories.any { it is ImageDecoderDecoder.Factory }
        )
    }

    @Test
    fun `ImageDecoderDecoder and GifDecoder factories match GIF89a streams and reject non-GIF headers`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val modernLoader = ImageCacheManager.buildImageLoaderForSdk(context, sdkInt = Build.VERSION_CODES.P)
        val legacyLoader = ImageCacheManager.buildImageLoaderForSdk(context, sdkInt = Build.VERSION_CODES.O)

        val gifSource = SourceResult(
            source = ImageSource(Buffer().write(minimalAnimatedGifBytes), context),
            mimeType = "image/gif",
            dataSource = coil.decode.DataSource.DISK
        )
        val pngHeader = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 0x0D, 0x0A, 0x1A, 0x0A)
        val pngSource = SourceResult(
            source = ImageSource(Buffer().write(pngHeader), context),
            mimeType = "image/png",
            dataSource = coil.decode.DataSource.DISK
        )

        val imageDecoderFactory = modernLoader.components.decoderFactories
            .first { it is ImageDecoderDecoder.Factory }
        assertNotNull(
            "ImageDecoderDecoder must handle GIF89a stream",
            imageDecoderFactory.create(gifSource, Options(context), modernLoader)
        )
        assertNull(
            "ImageDecoderDecoder must skip static PNG stream",
            imageDecoderFactory.create(pngSource, Options(context), modernLoader)
        )

        val gifDecoderFactory = legacyLoader.components.decoderFactories
            .first { it is GifDecoder.Factory }
        assertNotNull(
            "GifDecoder must handle GIF89a stream",
            gifDecoderFactory.create(gifSource, Options(context), legacyLoader)
        )
        assertNull(
            "GifDecoder must skip static PNG stream",
            gifDecoderFactory.create(pngSource, Options(context), legacyLoader)
        )
    }

    @Test
    fun `extractAnimatable unwraps Coil ScaleDrawable and ignores static ScaleDrawable`() {
        val fakeAnimatable = FakeAnimatableDrawable()
        val wrappedByScale = ScaleDrawable(fakeAnimatable, Scale.FIT)
        val wrappedByAndroid = object : DrawableWrapper(wrappedByScale) {}

        val extracted = ImageCacheManager.extractAnimatable(wrappedByAndroid)
        assertSame(fakeAnimatable, extracted)

        val staticWrapped = ScaleDrawable(ColorDrawable(Color.BLACK), Scale.FIT)
        assertNull(ImageCacheManager.extractAnimatable(staticWrapped))
        assertNull(ImageCacheManager.extractAnimatable(ColorDrawable(Color.BLACK)))
        assertNull(ImageCacheManager.extractAnimatable(null))
    }

    @Test
    fun `FileItem and CloudFileItem accurately identify GIF images`() {
        val localGif = FileItem(
            path = "/storage/emulated/0/Download/funny.GIF",
            name = "funny.GIF",
            isDirectory = false,
            sizeBytes = 1024L,
            lastModified = 100L,
            childCount = 0,
            extension = "GIF",
            mimeType = "application/octet-stream",
            category = FileCategory.IMAGE,
            isHidden = false,
            canRead = true,
            canWrite = true
        )
        assertTrue(localGif.isImagePreviewable)
        assertTrue(localGif.isGifImage)

        val localPng = localGif.copy(
            path = "/storage/emulated/0/Download/static.png",
            name = "static.png",
            extension = "png",
            mimeType = "image/png"
        )
        assertTrue(localPng.isImagePreviewable)
        assertFalse(localPng.isGifImage)

        val cloudGif = CloudFileItem(
            id = "drive_gif_1",
            name = "meme_without_ext",
            isFolder = false,
            sizeBytes = 2048L,
            lastModifiedMillis = 100L,
            mimeType = "image/gif",
            parentId = "root",
            provider = CloudProvider.GOOGLE_DRIVE
        )
        assertTrue(cloudGif.isGifImage)

        val cloudGifFolder = cloudGif.copy(isFolder = true, mimeType = "application/vnd.google-apps.folder", name = "gifs.gif")
        assertFalse(cloudGifFolder.isGifImage)
    }

    @Test
    fun `saveRotatedImage refuses to overwrite animated GIF so frames are preserved`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val gifFile = File(context.cacheDir, "test_animated_preserve.gif").apply {
            writeBytes(minimalAnimatedGifBytes)
        }
        try {
            val result = ImageExifUtils.saveRotatedImage(gifFile, 90)
            assertTrue("Expected failure on GIF rotation save", result.isFailure)
            assertTrue(result.exceptionOrNull() is UnsupportedOperationException)
            assertEquals(
                minimalAnimatedGifBytes.toList(),
                gifFile.readBytes().toList()
            )
        } finally {
            gifFile.delete()
        }
    }

    private class FakeAnimatableDrawable : ColorDrawable(Color.TRANSPARENT), Animatable {
        private var running = false
        override fun start() {
            running = true
        }

        override fun stop() {
            running = false
        }

        override fun isRunning(): Boolean = running
    }
}
