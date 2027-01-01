package com.example.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import com.example.viewmodel.SelectionUiState

internal const val FILE_SELECTION_LONG_PRESS_MS = 300L

/** Use the shorter threshold for normal Android timing; keep a deliberately longer
 * accessibility/system timeout and never make an already faster setting slower. */
internal fun fileSelectionLongPressTimeout(systemTimeout: Long): Long =
    if (systemTimeout > 500L) systemTimeout else minOf(systemTimeout, FILE_SELECTION_LONG_PRESS_MS)

/**
 * Only the file item gets the adjusted timeout. The stock combinedClickable
 * still arbitrates scroll vs. tap vs. long press and provides haptics/semantics.
 * Observe only the two bits this item actually renders, rather than the complete
 * set of paths. No filesystem or thumbnail refresh here.
 */
@Composable
internal fun FileSelectionInteraction(
    selection: State<SelectionUiState>,
    path: String,
    content: @Composable (isSelected: Boolean, isSelectionMode: Boolean) -> Unit
) {
    val flags by remember(selection, path) {
        derivedStateOf(structuralEqualityPolicy()) {
            val current = selection.value
            (path in current.selectedPaths) to current.isSelectionMode
        }
    }
    val system = LocalViewConfiguration.current
    val timeout = fileSelectionLongPressTimeout(system.longPressTimeoutMillis)
    val configuration = remember(system, timeout) {
        object : ViewConfiguration by system {
            override val longPressTimeoutMillis: Long = timeout
        }
    }
    CompositionLocalProvider(LocalViewConfiguration provides configuration) {
        content(flags.first, flags.second)
    }
}
