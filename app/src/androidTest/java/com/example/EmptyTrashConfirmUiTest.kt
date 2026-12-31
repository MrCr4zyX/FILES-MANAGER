package com.example

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.ui.components.EmptyTrashConfirmDialog
import com.example.ui.theme.TepSachTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class EmptyTrashConfirmUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun onlyExplicitConfirmationInvokesTheAction() {
        val open = mutableStateOf(true)
        var confirmed = 0
        compose.setContent {
            TepSachTheme {
                if (open.value) EmptyTrashConfirmDialog(
                    onDismiss = { open.value = false },
                    onConfirm = { confirmed++; open.value = false }
                )
            }
        }
        compose.onNodeWithTag("empty_trash_confirm_button").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, confirmed) }
        compose.onNodeWithTag("empty_trash_cancel_button").performClick()
        compose.runOnIdle {
            assertEquals(0, confirmed)
            open.value = true
        }
        compose.onNodeWithTag("empty_trash_confirm_button").performClick()
        compose.runOnIdle { assertEquals(1, confirmed) }
    }
}
