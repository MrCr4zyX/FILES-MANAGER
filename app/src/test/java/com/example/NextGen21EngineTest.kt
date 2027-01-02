package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.PasswordArchiveHelper
import com.example.nextgen.LocalCopyRecovery
import com.example.nextgen.TransferJournal
import com.example.util.FileIntents
import com.example.util.ShareMode
import com.example.util.MediaMutationSync
import kotlinx.coroutines.runBlocking
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.EncryptionMethod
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
class NextGen21EngineTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun smartModeIgnoresLegacyManualPreference() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("pro_share_settings", Context.MODE_PRIVATE)
        val previous = prefs.getString("mode", null)
        try {
            prefs.edit().remove("mode").commit()
            assertEquals(ShareMode.SMART, FileIntents.readShareMode(context))
            for (mode in ShareMode.entries) {
                prefs.edit().putString("mode", mode.name).commit()
                assertEquals(ShareMode.SMART, FileIntents.readShareMode(context))
            }
            assertFalse(MediaMutationSync.isPublicMediaPath(context, File(context.filesDir, "private.png")))
        } finally {
            prefs.edit().putString("mode", previous).commit()
        }
    }

    @Test fun copyResumesVerifiedPrefix() = runBlocking {
        val journal = TransferJournal(temp.newFolder("journal"))
        val worker = LocalCopyRecovery(journal)
        val bytes = ByteArray(512 * 1024) { (it % 251).toByte() }
        val original = temp.newFile("original.bin").apply { writeBytes(bytes) }
        val target = File(temp.root, "target.bin")
        val task = worker.enqueue(original, target)
        val prefix = bytes.copyOf(64 * 1024)
        File(target.parentFile, ".profiles-${task.id}.part").writeBytes(prefix)
        journal.save(task.copy(bytes = prefix.size.toLong(), state = "RUNNING"))
        worker.execute(task.id)
        assertArrayEquals(bytes, target.readBytes())
        assertArrayEquals(bytes, original.readBytes())
        assertEquals("COMPLETED", journal.load(task.id).state)
    }

    @Test fun copyDoesNotOverwriteExistingTarget() = runBlocking {
        val journal = TransferJournal(temp.newFolder("journal"))
        val worker = LocalCopyRecovery(journal)
        val original = temp.newFile("original.bin").apply { writeText("source") }
        val target = File(temp.root, "target.bin")
        val task = worker.enqueue(original, target)
        target.writeText("existing")
        assertTrue(runCatching { worker.execute(task.id) }.isFailure)
        assertEquals("existing", target.readText())
    }

    @Test fun encryptedZipCorrectAndWrongPassword() = runBlocking {
        val file = temp.newFile("private.txt").apply { writeText("original content") }
        val archive = File(temp.root, "protected.zip")
        ZipFile(archive, "correct".toCharArray()).use {
            it.addFile(file, ZipParameters().apply {
                isEncryptFiles = true
                encryptionMethod = EncryptionMethod.AES
            })
        }
        val output = temp.newFolder("output")
        assertTrue(PasswordArchiveHelper.extract(archive, output, password = "wrong").isFailure)
        assertFalse(File(output, file.name).exists())
        assertEquals(1, PasswordArchiveHelper.extract(archive, output, password = "correct").getOrThrow())
        assertEquals("original content", File(output, file.name).readText())
    }
}
