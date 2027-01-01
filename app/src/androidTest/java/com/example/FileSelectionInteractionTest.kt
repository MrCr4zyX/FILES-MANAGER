package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.swipeUp
import com.example.model.FileCategory
import com.example.model.FileItem
import com.example.model.TabKind
import com.example.model.ViewPreset
import com.example.model.WorkspaceTab
import com.example.ui.TabFileBrowserContent
import com.example.ui.theme.TepSachTheme
import com.example.viewmodel.SelectionUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FileSelectionInteractionTest {
    @get:Rule val compose = createComposeRule()

    private val items = List(80) { index ->
        FileItem("/test/file-$index.txt", "file-$index.txt", false, 1024L,
            0L, -1, "txt", "text/plain", FileCategory.DOCUMENT, false, true, true)
    }
    private val tab = WorkspaceTab("selection-test", TabKind.DIRECTORY, "Test", items = items)
    private val selection = mutableStateOf(SelectionUiState())
    private val preset = mutableStateOf(ViewPreset.LIST_MEDIUM)
    private var taps = 0
    private var holds = 0

    private fun showBrowser() {
        compose.setContent {
            TepSachTheme {
                val base = LocalViewConfiguration.current
                val fixedSystem = remember(base) {
                    object : ViewConfiguration by base {
                        override val longPressTimeoutMillis: Long = 500L
                    }
                }
                CompositionLocalProvider(LocalViewConfiguration provides fixedSystem) {
                    Box(Modifier.fillMaxSize().testTag("selection_browser")) {
                        TabFileBrowserContent(
                            tab = tab,
                            viewPreset = preset.value,
                            selectionState = selection,
                            favoritePaths = emptySet(),
                            recentMediaFolderPaths = emptyList(),
                            folderTint = Color.Blue,
                            storageUsedPercent = 0,
                            isWideScreen = false,
                            onItemClick = { taps++ },
                            onItemLongClick = {
                                holds++
                                selection.value = SelectionUiState(
                                    selectedPaths = setOf(it.path),
                                    isExplicitSelectionMode = true
                                )
                            },
                            onCreateFolderClick = {},
                            onLoadDirectoryPage = {},
                            onSelectFolderGroup = {},
                            onSelectDocumentSubFilter = {},
                            onSelectArchiveSubFilter = {},
                            onOpenSourceFolder = { _, _ -> }
                        )
                    }
                }
            }
        }
    }

    @Test fun allFiveRenderersRecognize350msHoldOnlyOnce() {
        showBrowser()
        val styles = listOf(
            ViewPreset.LIST_MEDIUM to "file_row_",
            ViewPreset.DETAIL_MEDIUM to "file_row_",
            ViewPreset.MODERN_LIST to "file_modern_list_",
            ViewPreset.ICON_MEDIUM to "file_grid_",
            ViewPreset.GALLERY_GRID to "file_gallery_grid_",
            ViewPreset.WATERFALL to "file_waterfall_"
        )
        for ((index, style) in styles.withIndex()) {
            compose.runOnIdle {
                preset.value = style.first
                selection.value = SelectionUiState()
            }
            compose.onNodeWithTag(style.second + items.first().name)
                .performTouchInput { longClick(durationMillis = 350L) }
            compose.runOnIdle {
                assertEquals(index + 1, holds)
                assertEquals(0, taps)
                assertEquals(setOf(items.first().path), selection.value.selectedPaths)
            }
        }
    }

    @Test fun tapAndFastScrollNeverTriggerSelection() {
        showBrowser()
        compose.onNodeWithTag("file_row_file-0.txt").performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(1, taps)
            assertEquals(0, holds)
        }
        compose.onNodeWithTag("selection_browser").performTouchInput { swipeUp(durationMillis = 180L) }
        compose.runOnIdle {
            assertEquals(0, holds)
            assertTrue(selection.value.selectedPaths.isEmpty())
        }
    }
}
