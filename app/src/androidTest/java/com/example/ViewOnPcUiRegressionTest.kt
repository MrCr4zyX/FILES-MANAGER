package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.network.ViewOnPcSettings
import com.example.service.ViewOnPcRuntimeState
import com.example.ui.components.ViewOnPcScreen
import com.example.ui.theme.TepSachTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ViewOnPcUiRegressionTest {
    @get:Rule val compose = createComposeRule()

    @Test fun narrowScreenWithLargeFontShowsFullAddressesSettingsAndQrChoices() {
        val ftp = "ftp://192.168.100.200:65534/"
        val web = "http://192.168.100.200:65533/"
        compose.setContent {
            TepSachTheme {
                val density = LocalDensity.current.density
                CompositionLocalProvider(LocalDensity provides Density(density, 1.3f)) {
                    Box(Modifier.width(280.dp).fillMaxHeight()) {
                        ViewOnPcScreen(
                            settings = ViewOnPcSettings(port = 65534),
                            runtimeState = ViewOnPcRuntimeState(
                                isRunning = true,
                                ftpAddress = ftp,
                                webAddress = web,
                                activePort = 65534
                            ),
                            defaultRootPath = "/storage/emulated/0",
                            onToggleServer = {},
                            onUpdateSettings = {},
                            onClearHistory = {},
                            onShowMessage = {}
                        )
                    }
                }
            }
        }

        assertUnclippedText("ftp_address_text", ftp)
        assertUnclippedText("web_address_text", web)
        compose.onNodeWithTag("web_address_copy_button").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("web_address_share_button").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("view_on_pc_qr_web").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("view_on_pc_qr_ftp").performScrollTo().assertIsDisplayed().performClick()
        assertUnclippedText("view_on_pc_qr_address", ftp)
        compose.onNodeWithTag("view_on_pc_qr_web").performScrollTo().performClick()
        assertUnclippedText("view_on_pc_qr_address", web)
        assertUnclippedText("view_on_pc_settings_label", "Cài đặt cổng, thư mục gốc & tài khoản")
        compose.onNodeWithTag("view_on_pc_open_settings_button").performScrollTo().performClick()
        compose.onNodeWithTag("pc_setting_port").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText("Đặt cổng FTP (1025 – 65534)").assertIsDisplayed()
    }

    private fun assertUnclippedText(tag: String, expected: String) {
        val node = compose.onNodeWithTag(tag, useUnmergedTree = true)
        node.performScrollTo().assertIsDisplayed().assertTextEquals(expected)
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertTrue("Missing text layout: $tag", layouts.isNotEmpty())
        assertFalse("Text overflows: $tag", layouts.any { it.hasVisualOverflow })
    }
}
