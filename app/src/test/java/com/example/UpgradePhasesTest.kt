package com.example

import com.example.data.ExtendedArchiveHelper
import com.example.util.MediaStoreSync
import com.example.util.VaultSecurityUtils
import java.io.File
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UpgradePhasesTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun extensionMatchesRealMime() {
        assertFalse(MediaStoreSync.hasValidExtensionForMime("image.jpg", "image/png"))
        assertTrue(MediaStoreSync.hasValidExtensionForMime("camera.JPG", "image/jpeg"))
        assertEquals("image.png", MediaStoreSync.ensureFileNameHasExtension("image.jpg", "image/png"))
        assertEquals("holiday.2026.jpg", MediaStoreSync.ensureFileNameHasExtension("holiday.2026", "image/jpeg"))
    }

    @Test fun gzipListingExtractionAndNoOverwrite() = runBlocking {
        val original = "Pro Files test content".toByteArray()
        val archive = temp.newFile("sample.txt.gz")
        GZIPOutputStream(archive.outputStream()).use { it.write(original) }
        val listed = ExtendedArchiveHelper.list(archive).getOrThrow()
        assertEquals("sample.txt", listed.single().entryName)
        val out = temp.newFolder("out")
        File(out, "sample.txt").writeText("existing")
        assertEquals(1, ExtendedArchiveHelper.extract(archive, out).getOrThrow())
        assertEquals("existing", File(out, "sample.txt").readText())
        assertArrayEquals(original, File(out, "sample (1).txt").readBytes())
    }

    @Test fun rejectsUnsafeArchivePaths() {
        for (path in listOf("../outside", "/absolute", "C:/test", "nested/../../outside", "a\\b")) {
            assertTrue("Expected rejection: $path", runCatching { ExtendedArchiveHelper.safePath(path) }.isFailure)
        }
        assertEquals("sub/a.txt", ExtendedArchiveHelper.safePath("./sub/a.txt"))
    }

    @Test fun legacyAndNewPinsBothVerify() {
        val pin = "2468"
        val salt = ByteArray(16) { it.toByte() }
        val digest = MessageDigest.getInstance("SHA-256").apply { update(salt); update(pin.toByteArray()) }.digest()
        fun ByteArray.hex() = joinToString("") { "%02x".format(it) }
        assertTrue(VaultSecurityUtils.verifyPin(pin, "${salt.hex()}:${digest.hex()}"))
        val modern = VaultSecurityUtils.hashPin(pin)
        assertTrue(modern.startsWith("v2:"))
        assertTrue(VaultSecurityUtils.verifyPin(pin, modern))
        assertFalse(VaultSecurityUtils.verifyPin("2469", modern))
    }
}
