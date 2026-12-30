package com.example

import com.example.cloud.DownloadRangePolicy
import com.example.data.DirectoryPageEngine
import com.example.model.FileCategory
import com.example.model.SortDirection
import com.example.model.SortOption
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import com.example.cloud.CloudFileItem
import com.example.cloud.CloudProvider
import com.example.cloud.GoogleDriveClient
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Response
import okhttp3.Protocol
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.OkHttpClient
import okio.Buffer
import okio.BufferedSource
import okio.Source
import okio.Timeout
import okio.buffer
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NextGen26EngineTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun packageFormatsRecognized() {
        for (ext in listOf("apk", "aab", "APKS", "xapk", "apkm")) {
            assertEquals(FileCategory.APK, FileCategory.fromFile(false, ext, "application/zip"))
        }
        assertEquals(FileCategory.ARCHIVE, FileCategory.fromFile(false, "zip", "application/zip"))
        assertEquals(FileCategory.FOLDER, FileCategory.fromFile(true, "apk", null))
    }

    @Test fun rangeParserRejectsMalformedResponse() {
        assertEquals(DownloadRangePolicy.Range(128, 255, 256), DownloadRangePolicy.parse("bytes 128-255/256"))
        for (raw in listOf(null, "bytes 4-2/6", "bytes 0-10/10", "bytes 0-1/*", "bytes -1-3/4",
            "bytes 0-1/999999999999999999999", "bytes */100")) assertNull(DownloadRangePolicy.parse(raw))
    }

    @Test fun snapshotCacheIsBoundedByRefreshAndInvalidation() = runBlocking {
        val dir = temp.newFolder("pages")
        File(dir, "a").writeText("1")
        val first = DirectoryPageEngine.scan(dir, false, SortOption.NAME, SortDirection.ASCENDING, true)
        val reused = DirectoryPageEngine.scan(dir, false, SortOption.NAME, SortDirection.ASCENDING)
        assertSame(first, reused)
        val forced = DirectoryPageEngine.scan(dir, false, SortOption.NAME, SortDirection.ASCENDING, true)
        assertNotSame(first, forced)
        DirectoryPageEngine.invalidate(dir.absolutePath)
        val invalidated = DirectoryPageEngine.scan(dir, false, SortOption.NAME, SortDirection.ASCENDING)
        assertNotSame(forced, invalidated)
        assertEquals(listOf("a"), invalidated.names)
    }

    @Test fun sizeSortingDoesNotReuseSnapshot() = runBlocking {
        val dir = temp.newFolder("sizes")
        File(dir, "a").writeText("1")
        val b = File(dir, "b").apply { writeText("12") }
        val first = DirectoryPageEngine.scan(dir, false, SortOption.SIZE, SortDirection.ASCENDING)
        b.writeText("")
        val second = DirectoryPageEngine.scan(dir, false, SortOption.SIZE, SortDirection.ASCENDING)
        assertEquals(listOf("a", "b"), first.names)
        assertEquals(listOf("b", "a"), second.names)
    }

    @Test fun resumesOnlyWithMatchingStrongValidator() = runBlocking {
        val dir = temp.newFolder("downloads")
        var calls = 0
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            calls++
            val body = if (calls == 1) object : ResponseBody() {
                override fun contentType(): MediaType = "application/octet-stream".toMediaType()
                override fun contentLength() = 6L
                private val stream = object : Source {
                    var sent = false
                    override fun read(sink: Buffer, byteCount: Long): Long {
                        if (sent) throw java.io.EOFException("mock disconnect")
                        sent = true
                        sink.writeUtf8("abc")
                        return 3L
                    }
                    override fun timeout() = Timeout.NONE
                    override fun close() = Unit
                }.buffer()
                override fun source(): BufferedSource = stream
            } else {
                assertEquals("bytes=3-", request.header("Range"))
                assertEquals("\"v1\"", request.header("If-Range"))
                "def".toResponseBody("application/octet-stream".toMediaType())
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(if (calls == 1) 200 else 206).message("OK").header("ETag", "\"v1\"")
                .apply { if (calls > 1) header("Content-Range", "bytes 3-5/6") }
                .body(body).build()
        }.build()
        val item = CloudFileItem(id = "fixture", name = "test.bin", isFolder = false, sizeBytes = 6,
            lastModifiedMillis = 1000L, mimeType = "application/octet-stream", parentId = "root",
            provider = CloudProvider.GOOGLE_DRIVE)
        val result = GoogleDriveClient(client).downloadFile("test", item, dir).getOrThrow()
        assertEquals("abcdef", result.readText())
        assertEquals(2, calls)
        assertTrue(dir.listFiles().orEmpty().none { it.name.endsWith(".part") })
    }

}
