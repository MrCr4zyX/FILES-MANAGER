@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.example.ui.components.FileChecksumSection
import com.example.ui.components.ResponsiveActionGroup
import com.example.ui.theme.TepSachTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

class ResponsiveUiRegressionTest {
    @get:Rule val compose = createComposeRule()

    @Test fun checksumButtonAndFullHashesAreReadableInNarrowDialog() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File.createTempFile("checksum-ui", ".txt", ctx.cacheDir)
        file.writeText("abc")
        try {
            compose.setContent {
                TepSachTheme {
                    val density = LocalDensity.current.density
                    CompositionLocalProvider(LocalDensity provides Density(density, 1.3f)) {
                        Column(Modifier.width(216.dp).verticalScroll(rememberScrollState())) {
                            FileChecksumSection(file.path)
                        }
                    }
                }
            }
            assertNoOverflow("checksum_compute_label", "Tính MD5/SHA-256")
            compose.onNodeWithTag("checksum_compute_button").performScrollTo().performClick()
            compose.waitUntil(timeoutMillis = 10000) {
                compose.onAllNodesWithTag("checksum_copy_sha256_value", useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty()
            }
            assertNoOverflow("checksum_copy_md5_value", "900150983cd24fb0d6963f7d28e17f72")
            assertNoOverflow("checksum_copy_sha256_value", "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
        } finally {
            file.delete()
        }
    }

    @Test fun checksumLabelStaysSingleLineAtNormalFont() {
        compose.setContent {
            TepSachTheme {
                val density = LocalDensity.current.density
                CompositionLocalProvider(LocalDensity provides Density(density, 1f)) {
                    Box(Modifier.width(216.dp)) { FileChecksumSection("/unused.txt") }
                }
            }
        }
        assertNoOverflow("checksum_compute_label", "Tính MD5/SHA-256", scroll = false)
        val icon = compose.onNodeWithTag("checksum_compute_icon", useUnmergedTree = true)
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val label = compose.onNodeWithTag("checksum_compute_label", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertTrue("Fingerprint must remain beside the label", icon.right <= label.left)
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag("checksum_compute_label", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertTrue("Checksum label should fit one line at normal font", layouts.all { it.lineCount == 1 })
    }

    @Test fun actionGroupStacksButtonsWhenWidthOrFontRequiresIt() {
        compose.setContent {
            TepSachTheme {
                val density = LocalDensity.current.density
                CompositionLocalProvider(LocalDensity provides Density(density, 1.3f)) {
                    Box(Modifier.width(280.dp)) {
                        ResponsiveActionGroup {
                            Button(onClick = {}, modifier = Modifier.weight(1f).testTag("first")) {
                                Text("Giữ cả hai (Tự thêm số thứ tự)", modifier = Modifier.testTag("label_first"))
                            }
                            Button(onClick = {}, modifier = Modifier.weight(1f).testTag("second")) {
                                Text("Ghi đè tệp hiện có", modifier = Modifier.testTag("label_second"))
                            }
                        }
                    }
                }
            }
        }
        val first = compose.onNodeWithTag("first").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val second = compose.onNodeWithTag("second").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("Second action must be below first", second.top >= first.bottom)
        assertNoOverflow("label_first", "Giữ cả hai (Tự thêm số thứ tự)", scroll = false)
        assertNoOverflow("label_second", "Ghi đè tệp hiện có", scroll = false)
    }

    @Test fun shortActionsRemainOnOneRowAtNormalFont() {
        compose.setContent {
            TepSachTheme {
                val density = LocalDensity.current.density
                CompositionLocalProvider(LocalDensity provides Density(density, 1f)) {
                    Box(Modifier.width(240.dp)) {
                        ResponsiveActionGroup(minItemWidth = 96.dp) {
                            Button(onClick = {}, modifier = Modifier.weight(1f).testTag("skip")) {
                                Text("Bỏ qua")
                            }
                            Button(onClick = {}, modifier = Modifier.weight(1f).testTag("overwrite")) {
                                Text("Ghi đè")
                            }
                        }
                    }
                }
            }
        }
        val skip = compose.onNodeWithTag("skip").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val overwrite = compose.onNodeWithTag("overwrite").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("Short actions must share a row", overwrite.left >= skip.right && overwrite.top == skip.top)
    }

    private fun assertNoOverflow(tag: String, expected: String, scroll: Boolean = true) {
        val node = compose.onNodeWithTag(tag, useUnmergedTree = true)
        if (scroll) node.performScrollTo()
        node.assertIsDisplayed().assertTextEquals(expected)
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertTrue("Missing text layout: $tag", layouts.isNotEmpty())
        assertFalse("Text clipped: $tag", layouts.any { it.hasVisualOverflow })
    }
}
