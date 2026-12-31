package com.example.ui.components

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.TabKind
import com.example.model.WorkspaceTab
import java.io.File

/**
 * Compact header bar for each pane in Dual-Pane Split View mode.
 */
@Composable
fun DualPaneHeaderBar(
    paneLabel: String,
    tab: WorkspaceTab,
    allTabs: List<WorkspaceTab>,
    isFocused: Boolean,
    onFocusPane: () -> Unit,
    onNavigateUp: () -> Unit,
    onSelectTabForPane: (Int) -> Unit
) {
    var showTabPicker by remember { mutableStateOf(false) }

    Surface(
        color = if (isFocused) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        },
        border = BorderStroke(
            width = if (isFocused) 1.2.dp else 0.6.dp,
            color = if (isFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .clickable(onClick = onFocusPane)
            .testTag("dual_pane_header_$paneLabel")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (tab.canNavigateUp) {
                IconButton(
                    onClick = {
                        onFocusPane()
                        onNavigateUp()
                    },
                    modifier = Modifier.testTag("dual_pane_up_$paneLabel")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Lên thư mục cha",
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.Filled.Folder,
                    contentDescription = null,
                    tint = if (isFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .size(18.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tab.title,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (isFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (tab.kind == TabKind.DIRECTORY && tab.currentPath.isNotBlank()) {
                    val shortPath = remember(tab.currentPath, tab.rootPath, tab.rootLabel) {
                        if (tab.currentPath == tab.rootPath) {
                            tab.rootLabel
                        } else {
                            tab.currentPath.removePrefix(tab.rootPath).trimStart(File.separatorChar)
                        }
                    }
                    Text(
                        text = shortPath.ifBlank { tab.rootLabel },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box {
                IconButton(
                    onClick = { showTabPicker = true },
                    modifier = Modifier.testTag("dual_pane_switch_$paneLabel")
                ) {
                    Icon(
                        imageVector = Icons.Filled.SwapHoriz,
                        contentDescription = "Đổi tab cho khung này",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
                DropdownMenu(
                    expanded = showTabPicker,
                    onDismissRequest = { showTabPicker = false },
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    allTabs.forEachIndexed { idx, candidate ->
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Filled.Tab, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) },
                            text = {
                                Text(
                                    text = candidate.title,
                                    fontWeight = if (candidate.id == tab.id) FontWeight.Bold else FontWeight.Normal,
                                    color = if (candidate.id == tab.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                showTabPicker = false
                                onSelectTabForPane(idx)
                            }
                        )
                    }
                }
            }
        }
    }
}

/**
 * One-tap Copy/Move bar shown in Dual-Pane mode when files are selected in the active pane
 * and the opposite pane is a directory.
 */
@Composable
fun CrossPaneTransferBar(
    selectedCount: Int,
    targetPaneTitle: String,
    onCopyToOtherPane: () -> Unit,
    onMoveToOtherPane: () -> Unit,
    isOverTarget: (androidx.compose.ui.geometry.Offset) -> Boolean = { false },
    onHoverTarget: (Boolean) -> Unit = {}
) {
    var origin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var finger by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var askDrop by remember { mutableStateOf(false) }
    val overTarget by rememberUpdatedState(isOverTarget)
    val hover by rememberUpdatedState(onHoverTarget)
    if (askDrop) {
        AlertDialog(
            onDismissRequest = { askDrop = false },
            title = { Text("Thả $selectedCount mục vào $targetPaneTitle") },
            confirmButton = { TextButton(onClick = { askDrop = false; onMoveToOtherPane() }) { Text("Di chuyển") } },
            dismissButton = { TextButton(onClick = { askDrop = false; onCopyToOtherPane() }) { Text("Sao chép") } }
        )
    }
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag("dual_pane_transfer_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Filled.DragIndicator,
                contentDescription = "Kéo sang khung bên phải",
                modifier = Modifier
                    .size(40.dp)
                    .padding(8.dp)
                    .onGloballyPositioned { origin = it.positionInRoot() }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { finger = origin + it },
                            onDrag = { change, amount -> change.consume(); finger += amount; hover(overTarget(finger)) },
                            onDragEnd = { if (overTarget(finger)) askDrop = true; hover(false) },
                            onDragCancel = { hover(false) }
                        )
                    }
                    .testTag("dual_pane_drag_handle")
            )
            Text(
                text = "Chuyển nhanh $selectedCount mục → $targetPaneTitle",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = onCopyToOtherPane,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("dual_pane_quick_copy_button")
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Chép")
            }
            Button(
                onClick = onMoveToOtherPane,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("dual_pane_quick_move_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Chuyển")
            }
        }
    }
}
