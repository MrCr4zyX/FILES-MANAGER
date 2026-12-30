package com.example

import com.example.data.DirectoryPageEngine
import com.example.model.SortDirection
import com.example.model.SortOption
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DirectoryPageAdaptiveTest {
    @get:Rule val temp = TemporaryFolder()

    private fun fill(dir: File, count: Int) = repeat(count) { File(dir, "f%05d.txt".format(it)).createNewFile() }

    private suspend fun open(cache: File, dir: File) = DirectoryPageEngine.scanAdaptive(
        cache, dir, false, SortOption.NAME, SortDirection.ASCENDING)

    @Test fun directoryAtLimitStaysInMemory() = runBlocking {
        val dir = temp.newFolder("small")
        val cache = temp.newFolder("cache")
        fill(dir, DirectoryPageEngine.IN_MEMORY_LIMIT)
        val snapshot = open(cache, dir)
        try {
            assertNull(snapshot.databaseFile)
            assertEquals(DirectoryPageEngine.IN_MEMORY_LIMIT, snapshot.total)
            assertEquals("f00000.txt", snapshot.page(0, 1).single())
            assertTrue(File(cache, "directory_pages_v27").listFiles().isNullOrEmpty())
        } finally { snapshot.close() }
    }

    @Test fun directoryAboveLimitUsesSqlite() = runBlocking {
        val dir = temp.newFolder("large")
        val cache = temp.newFolder("cache")
        val count = DirectoryPageEngine.IN_MEMORY_LIMIT + 1
        fill(dir, count)
        val snapshot = open(cache, dir)
        try {
            assertNotNull(snapshot.databaseFile)
            assertEquals(count, snapshot.total)
            assertEquals("f%05d.txt".format(count - 1), snapshot.page(count - 1, 300).single())
        } finally { snapshot.close() }
    }

    @Test fun smallDirectoryIsReadAgainOnEveryOpen() = runBlocking {
        val dir = temp.newFolder("changing")
        val cache = temp.newFolder("cache")
        fill(dir, 3)
        assertEquals(3, open(cache, dir).total)
        File(dir, "new.txt").createNewFile()
        assertEquals(4, open(cache, dir).total)
    }
}
