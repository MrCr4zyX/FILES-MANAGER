package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.example.model.FileCategory
import com.example.model.FileItem
import com.example.ui.components.ArchiveExtractDialog
import com.example.ui.theme.TepSachTheme
import com.example.util.ArchiveDestinationPolicy
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Real Compose instrumentation; to be run on a connected Android device or emulator. */
class ArchiveUiRegressionTest {
    @get:Rule val compose = createComposeRule()

    @Test fun destinationDialogExposesPasswordAndNewFolderActions() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val root = File(context.cacheDir, "archive-ui-" + System.nanoTime()).apply { mkdirs() }
        try {
            val file = File(root, "fixture.zip").apply { writeBytes(byteArrayOf(1)) }
            val item = FileItem(file.path, file.name, false, 1L, file.lastModified(), 0,
                "zip", "application/zip", FileCategory.ARCHIVE, false, true, true)
            val policy = ArchiveDestinationPolicy(file, root, File(root, "vault"))
            compose.setContent {
                TepSachTheme { ArchiveExtractDialog(item, policy, {}, { _, _ -> }) }
            }
            compose.onNodeWithTag("archive_password_visibility_toggle").assertExists()
            compose.onNodeWithTag("archive_new_folder_button").performClick()
            compose.onNodeWithTag("archive_new_folder_input").assertIsDisplayed()
        } finally { root.deleteRecursively() }
    }
}
