package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AutoDelete
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.CleanerCategory
import com.example.model.CleanerGroup
import com.example.model.CleanerItem
import com.example.model.CleanerState
import com.example.ui.theme.CategoryApkColor
import com.example.ui.theme.CategoryAudioColor
import com.example.ui.theme.CategoryCodeColor
import com.example.ui.theme.CategoryDocumentColor
import com.example.ui.theme.CategoryImageColor
import com.example.util.Formatters

@Composable
fun CleanerScreen(
    cleanerState: CleanerState,
    onRescan: () -> Unit,
    onToggleGroup: (CleanerCategory) -> Unit,
    onToggleItem: (String) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onCleanConfirmed: () -> Unit,
    onOpenItemLocation: (CleanerItem) -> Unit,
    onViewCleanerItem: (CleanerItem) -> Unit,
    onCleanerItemDetails: (CleanerItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val expandedGroups = remember { mutableStateMapOf<CleanerCategory, Boolean>() }
    var showConfirmDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
        ) {
            if (cleanerState.isScanning || cleanerState.isCleaning) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "cleaner_hero") {
                    CleanerHeroCard(
                        state = cleanerState,
                        onRescan = onRescan,
                        onSelectAll = onSelectAll,
                        onClearSelection = onClearSelection
                    )
                }

                if (!cleanerState.isScanning && cleanerState.hasScanned && cleanerState.groups.isEmpty()) {
                    item(key = "cleaner_all_clean") {
                        AllCleanCard(
                            lastFreedBytes = cleanerState.lastFreedBytes,
                            lastDeletedCount = cleanerState.lastDeletedCount,
                            scannedFilesCount = cleanerState.scannedFilesCount,
                            onRescan = onRescan
                        )
                    }
                } else {
                    items(cleanerState.groups, key = { it.category.name }) { group ->
                        val isExpanded = expandedGroups[group.category] ?: false
                        CleanerGroupCard(
                            group = group,
                            selectedPaths = cleanerState.selectedPaths,
                            isExpanded = isExpanded,
                            onToggleExpand = { expandedGroups[group.category] = !isExpanded },
                            onToggleGroup = { onToggleGroup(group.category) },
                            onToggleItem = onToggleItem,
                            onOpenItemLocation = onOpenItemLocation,
                            onViewCleanerItem = onViewCleanerItem,
                            onCleanerItemDetails = onCleanerItemDetails
                        )
                    }
                }

                item(key = "cleaner_bottom_pad") {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            if (!cleanerState.isScanning && cleanerState.groups.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Button(
                            onClick = { showConfirmDialog = true },
                            enabled = cleanerState.selectedCount > 0 && !cleanerState.isCleaning,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("cleaner_clean_now_button")
                        ) {
                            if (cleanerState.isCleaning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Đang dọn dẹp...")
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.CleaningServices,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (cleanerState.selectedCount > 0) {
                                        "Dọn dẹp ngay (${Formatters.formatFileSize(cleanerState.selectedBytes)} • ${cleanerState.selectedCount} mục)"
                                    } else {
                                        "Chọn mục rác để dọn dẹp"
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            title = { Text("Xác nhận dọn dẹp rác") },
            text = {
                Text(
                    "Bạn có chắc muốn xóa vĩnh viễn ${cleanerState.selectedCount} mục đã chọn (${
                        Formatters.formatFileSize(cleanerState.selectedBytes)
                    })? Hành động này không thể hoàn tác."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDialog = false
                        onCleanConfirmed()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("cleaner_confirm_delete_button")
                ) {
                    Text("Dọn ngay")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text("Hủy")
                }
            }
        )
    }
}

@Composable
private fun CleanerHeroCard(
    state: CleanerState,
    onRescan: () -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit
) {
    val gradient = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
            MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
        )
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(gradient)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    ) {
                        if (state.isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .padding(10.dp)
                                    .size(24.dp),
                                strokeWidth = 2.5.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.CleaningServices,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(10.dp)
                                    .size(24.dp)
                            )
                        }
                    }

                    Column {
                        Text(
                            text = when {
                                state.isScanning -> "Đang quét bộ nhớ..."
                                state.groups.isEmpty() -> "Không còn rác cần dọn"
                                else -> Formatters.formatFileSize(state.selectedBytes)
                            },
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = when {
                                state.isScanning -> "Đã kiểm tra ${state.scannedFilesCount} tệp..."
                                state.groups.isEmpty() -> "Đã kiểm tra ${state.scannedFilesCount} tệp cục bộ"
                                else -> "Có thể dọn ${Formatters.formatFileSize(state.totalJunkBytes)} (${state.totalJunkCount} mục)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                IconButton(
                    onClick = onRescan,
                    enabled = !state.isScanning && !state.isCleaning,
                    modifier = Modifier.testTag("cleaner_rescan_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Quét lại",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (!state.isScanning && state.groups.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val allSelected = state.selectedCount == state.totalJunkCount
                    OutlinedButton(
                        onClick = if (allSelected) onClearSelection else onSelectAll,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("cleaner_toggle_all_button")
                    ) {
                        Text(if (allSelected) "Bỏ chọn tất cả" else "Chọn tất cả")
                    }
                    if (state.lastDeletedCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = CategoryApkColor.copy(alpha = 0.16f),
                            modifier = Modifier.align(Alignment.CenterVertically)
                        ) {
                            Text(
                                text = "Vừa dọn ${Formatters.formatFileSize(state.lastFreedBytes)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = CategoryApkColor,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AllCleanCard(
    lastFreedBytes: Long,
    lastDeletedCount: Int,
    scannedFilesCount: Int,
    onRescan: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = CategoryApkColor,
                modifier = Modifier.size(56.dp)
            )
            Text(
                text = "Thiết bị đang rất sạch sẽ!",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (lastDeletedCount > 0) {
                    "Vừa giải phóng ${Formatters.formatFileSize(lastFreedBytes)} từ $lastDeletedCount mục rác."
                } else {
                    "Đã quét $scannedFilesCount tệp nhưng không phát hiện tệp tạm, cache hay thư mục rỗng dư thừa."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(
                onClick = onRescan,
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Quét lại bộ nhớ")
            }
        }
    }
}

@Composable
private fun CleanerGroupCard(
    group: CleanerGroup,
    selectedPaths: Set<String>,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onToggleGroup: () -> Unit,
    onToggleItem: (String) -> Unit,
    onOpenItemLocation: (CleanerItem) -> Unit,
    onViewCleanerItem: (CleanerItem) -> Unit,
    onCleanerItemDetails: (CleanerItem) -> Unit
) {
    val selectedInGroup = group.items.count { it.path in selectedPaths }
    val allSelected = selectedInGroup == group.items.size && group.items.isNotEmpty()
    val (icon, tint) = cleanerCategoryVisuals(group.category)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(tint.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = group.category.titleVi,
                        tint = tint,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group.category.titleVi,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = group.category.subtitleVi,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${Formatters.formatFileSize(group.totalBytes)} • $selectedInGroup/${group.items.size} mục",
                        style = MaterialTheme.typography.labelMedium,
                        color = tint
                    )
                }

                Checkbox(
                    checked = allSelected,
                    onCheckedChange = { onToggleGroup() },
                    modifier = Modifier.testTag("cleaner_group_check_${group.category.name.lowercase()}")
                )

                IconButton(onClick = onToggleExpand) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        contentDescription = if (isExpanded) "Thu gọn" else "Mở rộng",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    val displayItems = group.items.take(80)
                    displayItems.forEach { item ->
                        CleanerItemRow(
                            item = item,
                            checked = item.path in selectedPaths,
                            onToggle = { onToggleItem(item.path) },
                            onOpenLocation = { onOpenItemLocation(item) },
                            onViewItem = { onViewCleanerItem(item) },
                            onShowDetails = { onCleanerItemDetails(item) }
                        )
                    }
                    if (group.items.size > displayItems.size) {
                        Text(
                            text = "... và ${group.items.size - displayItems.size} mục khác trong nhóm này",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CleanerItemRow(
    item: CleanerItem,
    checked: Boolean,
    onToggle: () -> Unit,
    onOpenLocation: () -> Unit,
    onViewItem: () -> Unit,
    onShowDetails: () -> Unit
) {
    var menuExpanded by remember(item.path) { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = onToggle,
                    onLongClick = { menuExpanded = true }
                )
                .padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 6.dp)
                .testTag("cleaner_item_row_${item.name}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.parentPath,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (item.isDirectory && item.sizeBytes == 0L) "Rỗng" else Formatters.formatFileSize(item.sizeBytes),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Checkbox(
                checked = checked,
                onCheckedChange = { onToggle() }
            )
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            DropdownMenuItem(
                text = { Text("Mở vị trí tệp", color = MaterialTheme.colorScheme.onSurface) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.FolderOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                onClick = {
                    menuExpanded = false
                    onOpenLocation()
                },
                modifier = Modifier.testTag("cleaner_menu_open_location")
            )
            DropdownMenuItem(
                text = {
                    Text(
                        text = if (item.isDirectory) "Mở thư mục" else "Xem tệp",
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Visibility,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                },
                onClick = {
                    menuExpanded = false
                    onViewItem()
                },
                modifier = Modifier.testTag("cleaner_menu_view_file")
            )
            DropdownMenuItem(
                text = { Text("Thuộc tính tệp", color = MaterialTheme.colorScheme.onSurface) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                },
                onClick = {
                    menuExpanded = false
                    onShowDetails()
                },
                modifier = Modifier.testTag("cleaner_menu_details")
            )
        }
    }
}

private fun cleanerCategoryVisuals(category: CleanerCategory): Pair<ImageVector, Color> = when (category) {
    CleanerCategory.APP_CACHE_AND_TRASH -> Icons.Filled.DeleteSweep to CategoryAudioColor
    CleanerCategory.TEMP_AND_LOGS -> Icons.Filled.Description to CategoryImageColor
    CleanerCategory.EMPTY_FOLDERS -> Icons.Filled.FolderOff to CategoryDocumentColor
    CleanerCategory.REDUNDANT_APKS -> Icons.Filled.Android to CategoryApkColor
    CleanerCategory.DUPLICATE_FILES -> Icons.Filled.ContentCopy to CategoryCodeColor
}
