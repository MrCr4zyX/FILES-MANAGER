package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.util.MediaDeleteDiagnostics as D
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class MediaDeleteDiagnosticsTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private fun journal() = File(context.filesDir, "diagnostic31")
    private fun readLog() = listOf("media-delete-previous.txt", "media-delete-current.txt")
        .map { File(journal(), it) }.filter { it.isFile }.joinToString("") { it.readText() }

    @Before fun reset() { D.setRecording(false); D.clear(context) }
    @After fun cleanup() { D.setRecording(false); D.clear(context) }

    @Test fun offDoesNotWriteAndEnabledLogsOnlySafeCategories() {
        val path = "/storage/emulated/0/DCIM/Camera/private-person.jpg"
        assertNull(D.begin(context, path, D.Operation.TRASH))
        assertEquals(0L, D.sizeBytes(context))
        D.setRecording(true)
        val trace = assertNotNullTrace(D.begin(context, path, D.Operation.TRASH))
        D.mark(context, trace, D.Stage.CAPTURED, 1)
        val log = readLog()
        assertTrue(log.contains("region=DCIM_CAMERA"))
        assertTrue(log.contains("stage=CAPTURED count=1"))
        assertFalse(log.contains("private-person"))
        assertFalse(log.contains("/storage"))
        val before = D.sizeBytes(context)
        D.setRecording(false)
        D.mark(context, trace, D.Stage.REPORTED_OK)
        assertEquals(before, D.sizeBytes(context))
    }

    @Test fun locationLabelsAndClearInvalidateOldTrace() {
        assertEquals(D.Region.DCIM_SCREENSHOTS, D.classify("/sdcard/DCIM/Screenshots/a.png"))
        assertEquals(D.Region.PICTURES, D.classify("/sdcard/Pictures/a.png"))
        assertEquals(D.Region.OTHER, D.classify("/sdcard/Documents/DCIM.jpg"))
        D.setRecording(true)
        val old = assertNotNullTrace(D.begin(context, "/sdcard/DCIM/Camera/a.jpg", D.Operation.PERMANENT))
        D.clear(context)
        D.mark(context, old, D.Stage.RAW_DELETE_OK)
        assertEquals(0L, D.sizeBytes(context))
        assertNotNull(D.begin(context, "/sdcard/Pictures/b.jpg", D.Operation.PERMANENT))
        assertTrue(D.sizeBytes(context) > 0)
    }

    @Test fun rotationIsBounded() {
        D.setRecording(true)
        val trace = assertNotNullTrace(D.begin(context, "/sdcard/DCIM/Camera/a.jpg", D.Operation.PERMANENT))
        repeat(2500) { D.mark(context, trace, D.Stage.RAW_DELETE_BEGIN) }
        assertTrue(File(journal(), "media-delete-previous.txt").isFile)
        assertTrue(D.sizeBytes(context) in 1L..262144L)
    }

    private fun assertNotNullTrace(trace: D.Trace?): D.Trace = checkNotNull(trace)
}
