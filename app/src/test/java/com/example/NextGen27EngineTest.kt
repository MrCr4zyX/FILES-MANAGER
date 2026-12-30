package com.example

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.example.cloud.*
import com.example.data.DirectoryPageEngine
import com.example.data.PasswordArchiveHelper
import com.example.model.SortDirection
import com.example.model.SortOption
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NextGen27EngineTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun sqlitePagesMatchLegacySortAndDoNotRetainNames() = runBlocking {
        val dir = temp.newFolder("files")
        val cache = temp.newFolder("cache")
        File(dir, "folder").mkdir()
        File(dir, ".hidden").writeText("hidden")
        repeat(650) { File(dir, "f%03d.%s".format(it, if (it % 2 == 0) "jpg" else "txt")).writeText("x".repeat(it % 13)) }
        for (sort in SortOption.entries) for (direction in SortDirection.entries) {
            val expected = DirectoryPageEngine.scan(dir, false, sort, direction, true)
            val sql = DirectoryPageEngine.scanSqlite(cache, dir, false, sort, direction)
            try {
                assertTrue(sql.names.isEmpty())
                assertEquals(expected.total, sql.total)
                assertEquals(expected.names, sql.page(0, 300) + sql.page(300, 300) + sql.page(600, 300))
                assertTrue(sql.page(sql.total, 300).isEmpty())
            } finally { sql.close() }
        }
    }

    @Test fun durableDriveJournalSurvivesNewInstance() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val key = "up_test"
        val first = DriveQueueStore(ctx)
        first.put(key, JSONObject().put("account", "a").put("uri", "content://test/x"))
        first.updateSession(key, "https://www.googleapis.com/upload/session")
        val second = DriveQueueStore(ctx)
        assertEquals("https://www.googleapis.com/upload/session", second.records("up_").first { it.first == key }.second.getString("session"))
        second.remove(key)
        first.updateSession(key, "late")
        assertTrue(second.records("up_").none { it.first == key })
    }

    @Test fun pendingDownloadsAreAccountScoped() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val store = DriveQueueStore(ctx)
        val file = CloudFileItem("id", "test.zip", false, 12L, 3L, "application/zip", "root", CloudProvider.GOOGLE_DRIVE)
        val a = store.saveDownload(CloudAccount("a", CloudProvider.GOOGLE_DRIVE, "a", "a"), file)
        val b = store.saveDownload(CloudAccount("b", CloudProvider.GOOGLE_DRIVE, "b", "b"), file)
        assertNotEquals(a, b)
        assertEquals(file, DriveQueueStore(ctx).downloads().first { it.key == a }.item)
        store.remove(a); store.remove(b)
    }

    @Test fun packageArchivesAreExtractableButNotSingleApks() {
        for (ext in listOf("xapk", "apks", "apkm", "aab")) {
            assertTrue(PasswordArchiveHelper.supports(File("sample.$ext")))
            assertTrue(PasswordArchiveHelper.isPackageArchive(File("sample.$ext")))
        }
        assertFalse(PasswordArchiveHelper.isPackageArchive(File("sample.apk")))
    }
}
