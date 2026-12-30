@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.ui.components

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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.Shield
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CleanerCategory
import com.example.model.CleanerGroup
import com.example.model.CleanerItem
import com.example.model.CleanerState
import com.example.model.DuplicateCluster
import com.example.ui.theme.CategoryApkColor
import com.example.ui.theme.CategoryAudioColor
import com.example.ui.theme.CategoryCodeColor
import com.example.ui.theme.CategoryDocumentColor
import com.example.ui.theme.CategoryImageColor
import com.example.ui.theme.readableAccentText
import com.example.util.Formatters

private sealed interface CleanerListEntry {
    val stableKey: String
    val contentType: String

    data class GroupHeader(
        val group: CleanerGroup,
        val isExpanded: Boolean,
        val selectedInGroup: Int
    ) : CleanerListEntry {
        override val stableKey: String = "header_${group.category.name}"
        override val contentType: String = "group_header"
    }

    data class DuplicateClusterHeader(
        val cluster: DuplicateCluster,
        val clusterIndex: Int,
        val totalClusters: Int,
        val selectedInCluster: Int
    ) : CleanerListEntry {
        override val stableKey: String = "dup_hdr_${cluster.id}"
        override val contentType: String = "dup_cluster_header"
    }

    data class ItemRow(
        val item: CleanerItem,
        val isLastInGroup: Boolean,
        val isClusteredDuplicate: Boolean,
        val isLastInCluster: Boolean
    ) : CleanerListEntry {
        override val stableKey: String =
            if (isClusteredDuplicate) "dup_item_${item.duplicateGroupId}_${item.path}"
            else "item_${item.category.name}_${item.path}"
        override val contentType: String =
            if (isClusteredDuplicate) "dup_item_row" else "cleaner_item_row"
    }

    data class ExpandMoreRow(
        val category: CleanerCategory,
        val remainingCount: Int
    ) : CleanerListEntry {
        override val stableKey: String = "more_${category.name}"
        override val contentType: String = "expand_more"
    }
}

@Composable
fun CleanerScreen(
    cleanerState: CleanerState,
    onRescan: () -> Unit,
    onToggleGroup: (CleanerCategory) -> Unit,
    onToggleItem: (String) -> Unit,
    onToggleDuplicateCluster: (String) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onCleanConfirmed: () -> Unit,
    onOpenItemLocation: (CleanerItem) -> Unit,
    onViewCleanerItem: (CleanerItem) -> Unit,
    onCleanerItemDetails: (CleanerItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val expandedGroups = remember { mutableStateMapOf<CleanerCategory, Boolean>() }
    val expandedLimits = remember { mutableStateMapOf<CleanerCategory, Int>() }
    var showConfirmDialog by remember { mutableStateOf(false) }

    // Flatten expanded groups into virtualized LazyColumn entries so scrolling stays 60-120fps even with hundreds of files
    val listEntries = remember(
        cleanerState.groups,
        cleanerState.selectedPaths,
        expandedGroups.toMap(),
        expandedLimits.toMap()
    ) {
        val entries = mutableListOf<CleanerListEntry>()
        for (group in cleanerState.groups) {
            val isExpanded = expandedGroups[group.category] ?: false
            val selectedInGroup = group.items.count { it.path in cleanerState.selectedPaths }
            entries.add(
                CleanerListEntry.GroupHeader(
                    group = group,
                    isExpanded = isExpanded,
                    selectedInGroup = selectedInGroup
                )
            )
            if (!isExpanded) continue

            if (group.category == CleanerCategory.DUPLICATE_FILES && group.duplicateClusters.isNotEmpty()) {
                val clusterLimit = expandedLimits[group.category] ?: 40
                val visibleClusters = group.duplicateClusters.take(clusterLimit)
                visibleClusters.forEachIndexed { clusterIdx, cluster ->
                    val selectedInCluster = cluster.redundantItems.count { it.path in cleanerState.selectedPaths }
                    entries.add(
                        CleanerListEntry.DuplicateClusterHeader(
                            cluster = cluster,
                            clusterIndex = clusterIdx,
                            totalClusters = group.duplicateClusters.size,
                            selectedInCluster = selectedInCluster
                        )
                    )
                    cluster.items.forEachIndexed { itemIdx, item ->
                        entries.add(
                            CleanerListEntry.ItemRow(
                                item = item,
                                isLastInGroup = clusterIdx == visibleClusters.lastIndex && itemIdx == cluster.items.lastIndex && group.duplicateClusters.size <= clusterLimit,
                                isClusteredDuplicate = true,
                                isLastInCluster = itemIdx == cluster.items.lastIndex
                            )
                        )
                    }
                }
                val remainingClusters = group.duplicateClusters.size - visibleClusters.size
                if (remainingClusters > 0) {
                    entries.add(
                        CleanerListEntry.ExpandMoreRow(
                            category = group.category,
                            remainingCount = remainingClusters
                        )
                    )
                }
            } else {
                val itemLimit = expandedLimits[group.category] ?: 120
                val visibleItems = group.items.take(itemLimit)
                val remaining = group.items.size - visibleItems.size
                visibleItems.forEachIndexed { idx, item ->
                    entries.add(
                        CleanerListEntry.ItemRow(
                            item = item,
                            isLastInGroup = remaining <= 0 && idx == visibleItems.lastIndex,
                            isClusteredDuplicate = false,
                            isLastInCluster = false
                        )
                    )
                }
                if (remaining > 0) {
                    entries.add(
                        CleanerListEntry.ExpandMoreRow(
                            category = group.category,
                            remainingCount = remaining
                        )
                    )
                }
            }
        }
        entries
    }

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
                modifier = Modifier
                    .weight(1f)
                    .testTag("cleaner_lazy_list"),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                item(key = "cleaner_hero", contentType = "hero") {
                    CleanerHeroCard(
                        state = cleanerState,
                        onRescan = onRescan,
                        onSelectAll = onSelectAll,
                        onClearSelection = onClearSelection
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }

                if (!cleanerState.isScanning && cleanerState.hasScanned && cleanerState.groups.isEmpty()) {
                    item(key = "cleaner_all_clean", contentType = "all_clean") {
                        AllCleanCard(
                            lastFreedBytes = cleanerState.lastFreedBytes,
                            lastDeletedCount = cleanerState.lastDeletedCount,
                            scannedFilesCount = cleanerState.scannedFilesCount,
                            onRescan = onRescan
                        )
                    }
                } else {
                    items(
                        items = listEntries,
                        key = { it.stableKey },
                        contentType = { it.contentType }
                    ) { entry ->
                        when (entry) {
                            is CleanerListEntry.GroupHeader -> {
                                CleanerGroupHeaderCard(
                                    group = entry.group,
                                    selectedInGroup = entry.selectedInGroup,
                                    isExpanded = entry.isExpanded,
                                    onToggleExpand = {
                                        expandedGroups[entry.group.category] = !entry.isExpanded
                                    },
                                    onToggleGroup = { onToggleGroup(entry.group.category) }
                                )
                            }

                            is CleanerListEntry.DuplicateClusterHeader -> {
                                DuplicateClusterHeaderRow(
                                    cluster = entry.cluster,
                                    clusterIndex = entry.clusterIndex,
                                    selectedInCluster = entry.selectedInCluster,
                                    onToggleCluster = { onToggleDuplicateCluster(entry.cluster.id) }
                                )
                            }

                            is CleanerListEntry.ItemRow -> {
                                val isChecked = entry.item.path in cleanerState.selectedPaths
                                CleanerVirtualizedItemRow(
                                    item = entry.item,
                                    checked = isChecked,
                                    isClusteredDuplicate = entry.isClusteredDuplicate,
                                    isLastInCluster = entry.isLastInCluster,
                                    isLastInGroup = entry.isLastInGroup,
                                    onToggle = {
                                        if (!entry.item.isOriginalCopy) {
                                            onToggleItem(entry.item.path)
                                        }
                                    },
                                    onOpenLocation = { onOpenItemLocation(entry.item) },
                                    onViewItem = { onViewCleanerItem(entry.item) },
                                    onShowDetails = { onCleanerItemDetails(entry.item) }
                                )
                            }

                            is CleanerListEntry.ExpandMoreRow -> {
                                val isDup = entry.category == CleanerCategory.DUPLICATE_FILES
                                CleanerLoadMoreRow(
                                    label = if (isDup) {
                                        "Hiện thêm ${entry.remainingCount} nhóm trùng khác"
                                    } else {
                                        "Hiện thêm ${entry.remainingCount} mục khác"
                                    },
                                    onClick = {
                                        val current = expandedLimits[entry.category] ?: if (isDup) 40 else 120
                                        expandedLimits[entry.category] = current + if (isDup) 40 else 120
                                    }
                                )
                            }
                        }
                    }
                }

                item(key = "cleaner_bottom_pad", contentType = "spacer") {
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
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("cleaner_clean_now_button")
                        ) {
                            if (cleanerState.isCleaning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Đang dọn...")
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.CleaningServices,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (cleanerState.selectedCount > 0) {
                                        "Dọn ngay (${Formatters.formatFileSize(cleanerState.selectedBytes)} • ${cleanerState.selectedCount} mục)"
                                    } else {
                                        "Chọn mục cần dọn"
                                    },
                                    softWrap = true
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
                    })? Bản gốc của các tệp trùng lặp sẽ luôn được giữ lại an toàn."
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
                ResponsiveActionGroup(minItemWidth = 128.dp) {
                    val allSelected = state.selectedCount == state.totalJunkCount
                    OutlinedButton(
                        onClick = if (allSelected) onClearSelection else onSelectAll,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("cleaner_toggle_all_button")
                    ) {
                        Text(if (allSelected) "Bỏ chọn tất cả" else "Chọn tất cả")
                    }
                    if (state.lastDeletedCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = CategoryApkColor.copy(alpha = 0.16f),
                            modifier = Modifier.weight(1f)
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
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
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
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Quét lại", softWrap = true)
            }
        }
    }
}

@Composable
private fun CleanerGroupHeaderCard(
    group: CleanerGroup,
    selectedInGroup: Int,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onToggleGroup: () -> Unit
) {
    val allSelected = selectedInGroup == group.items.size && group.items.isNotEmpty()
    val (icon, tint) = cleanerCategoryVisuals(group.category)
    val shape = if (isExpanded) {
        RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)
    } else {
        RoundedCornerShape(14.dp)
    }
    val subtitleText = remember(group.category, group.duplicateClusters.size) {
        if (group.category == CleanerCategory.DUPLICATE_FILES && group.duplicateClusters.isNotEmpty()) {
            "${group.duplicateClusters.size} nhóm giống nhau • Giữ lại bản gốc an toàn"
        } else {
            group.category.subtitleVi
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        val isLightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f
        val readableTint = readableAccentText(tint, isLightSurface)
        Spacer(modifier = Modifier.height(4.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = shape,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
        ) {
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
                        softWrap = true
                    )
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        softWrap = true
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${Formatters.formatFileSize(group.totalBytes)} • $selectedInGroup/${group.items.size} mục",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = readableTint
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
        }
        if (!isExpanded) {
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun DuplicateClusterHeaderRow(
    cluster: DuplicateCluster,
    clusterIndex: Int,
    selectedInCluster: Int,
    onToggleCluster: () -> Unit
) {
    val redundantCount = cluster.redundantItems.size
    val allSelected = redundantCount > 0 && selectedInCluster == redundantCount
    val sizeText = remember(cluster.fileSizeBytes) { Formatters.formatFileSize(cluster.fileSizeBytes) }
    val reclaimText = remember(cluster.reclaimableBytes) { Formatters.formatFileSize(cluster.reclaimableBytes) }

    val isLightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val clusterBadgeTextColor = readableAccentText(CategoryCodeColor, isLightSurface)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f))
            .padding(horizontal = 10.dp)
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
            .background(CategoryCodeColor.copy(alpha = 0.14f))
            .clickable(onClick = onToggleCluster)
            .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
            .testTag("duplicate_cluster_header_${clusterIndex}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = CategoryCodeColor.copy(alpha = 0.22f)
                    ) {
                        Text(
                            text = "Nhóm #${clusterIndex + 1}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = clusterBadgeTextColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = "${cluster.items.size} tệp • $sizeText/tệp • Dư $reclaimText",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        softWrap = true
                    )
                }
                Text(
                    text = "Lý do: ${cluster.reasonSummary}",
                    style = MaterialTheme.typography.labelSmall.copy(lineHeight = 15.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Checkbox(
                checked = allSelected,
                onCheckedChange = { onToggleCluster() },
                modifier = Modifier.testTag("duplicate_cluster_check_${clusterIndex}")
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CleanerVirtualizedItemRow(
    item: CleanerItem,
    checked: Boolean,
    isClusteredDuplicate: Boolean,
    isLastInCluster: Boolean,
    isLastInGroup: Boolean,
    onToggle: () -> Unit,
    onOpenLocation: () -> Unit,
    onViewItem: () -> Unit,
    onShowDetails: () -> Unit
) {
    var menuExpanded by remember(item.path) { mutableStateOf(false) }
    val sizeLabel = remember(item.sizeBytes, item.isDirectory) {
        if (item.isDirectory && item.sizeBytes == 0L) "Rỗng" else Formatters.formatFileSize(item.sizeBytes)
    }
    val dateLabel = remember(item.lastModified) {
        if (item.lastModified > 0L) Formatters.formatShortDate(item.lastModified) else ""
    }
    val outerBottomShape = if (isLastInGroup) {
        RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp)
    } else {
        RoundedCornerShape(0.dp)
    }
    val innerShape = if (isClusteredDuplicate && isLastInCluster) {
        RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp)
    } else {
        RoundedCornerShape(0.dp)
    }
    val innerBg = when {
        isClusteredDuplicate && item.isOriginalCopy -> CategoryApkColor.copy(alpha = 0.10f)
        isClusteredDuplicate -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f)
        else -> Color.Transparent
    }

    val isLightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val originalAccentText = readableAccentText(CategoryApkColor, isLightSurface)
    val dupReasonAccentText = readableAccentText(CategoryCodeColor, isLightSurface)

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(outerBottomShape)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f))
                .padding(horizontal = if (isClusteredDuplicate) 10.dp else 0.dp)
                .padding(bottom = if (isClusteredDuplicate && isLastInCluster) 6.dp else 0.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(innerShape)
                    .background(innerBg)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            onClick = {
                                if (item.isOriginalCopy) {
                                    menuExpanded = true
                                } else {
                                    onToggle()
                                }
                            },
                            onLongClick = { menuExpanded = true }
                        )
                        .padding(
                            start = if (isClusteredDuplicate) 12.dp else 16.dp,
                            end = 8.dp,
                            top = 7.dp,
                            bottom = 7.dp
                        )
                        .testTag("cleaner_item_row_${item.name}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (item.isOriginalCopy) {
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = CategoryApkColor.copy(alpha = 0.18f)
                                ) {
                                    Text(
                                        text = "Bản gốc",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = originalAccentText,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            } else if (isClusteredDuplicate) {
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = "Bản sao",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = if (dateLabel.isNotEmpty()) "${item.parentPath} • $dateLabel" else item.parentPath,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (isClusteredDuplicate && !item.duplicateReason.isNullOrBlank()) {
                            Text(
                                text = item.duplicateReason,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                color = if (item.isOriginalCopy) originalAccentText else dupReasonAccentText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Text(
                        text = sizeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (item.isOriginalCopy) {
                        Box(
                            modifier = Modifier.size(48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = "Bản gốc được giữ lại an toàn",
                                tint = originalAccentText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { onToggle() }
                        )
                    }
                }

                if (!isLastInCluster && !isLastInGroup) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = if (isClusteredDuplicate) 12.dp else 16.dp),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )
                }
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
        if (isLastInGroup) {
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun CleanerLoadMoreRow(
    label: String,
    onClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp))
                .clickable(onClick = onClick)
                .testTag("cleaner_load_more_button"),
            shape = RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
            contentColor = MaterialTheme.colorScheme.primary
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
    }
}

private fun cleanerCategoryVisuals(category: CleanerCategory): Pair<ImageVector, Color> = when (category) {
    CleanerCategory.APP_CACHE_AND_TRASH -> Icons.Filled.DeleteSweep to CategoryAudioColor
    CleanerCategory.TEMP_AND_LOGS -> Icons.Filled.Description to CategoryImageColor
    CleanerCategory.EMPTY_FOLDERS -> Icons.Filled.FolderOff to CategoryDocumentColor
    CleanerCategory.REDUNDANT_APKS -> Icons.Filled.Android to CategoryApkColor
    CleanerCategory.DUPLICATE_FILES -> Icons.Filled.ContentCopy to CategoryCodeColor
}
