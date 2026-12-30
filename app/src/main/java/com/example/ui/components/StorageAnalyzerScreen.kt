package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FileCopy
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AnalyzeFilter
import com.example.model.AnalyzeOverviewBreakdown
import com.example.model.ComprehensiveStorageAnalysis
import com.example.model.FileItem
import com.example.model.StorageFolderStat
import com.example.ui.theme.CategoryApkColor
import com.example.ui.theme.CategoryAudioColor
import com.example.ui.theme.CategoryCodeColor
import com.example.ui.theme.CategoryDocumentColor
import com.example.ui.theme.CategoryImageColor
import com.example.ui.theme.CategoryOtherColor
import com.example.ui.theme.CategoryVideoColor
import com.example.ui.theme.readableAccentText
import com.example.util.Formatters

private enum class InspectSheetKind {
    ALL_FOLDERS,
    LARGE_FILES,
    RECENT_FILES,
    EMPTY_FOLDERS
}

@Composable
fun StorageAnalyzerScreen(
    analysis: ComprehensiveStorageAnalysis?,
    activeFilter: AnalyzeFilter,
    isLoading: Boolean,
    folderTint: Color,
    onSelectFilter: (AnalyzeFilter) -> Unit,
    onFolderClick: (StorageFolderStat) -> Unit,
    onFileClick: (FileItem) -> Unit,
    onDeleteItems: (paths: Collection<String>, permanent: Boolean) -> Unit,
    onOpenDuplicatePath: (String) -> Unit = {},
    onRefreshAnalysis: () -> Unit = {}
) {
    var showFilterMenu by remember { mutableStateOf(false) }
    var inspectKind by remember { mutableStateOf<InspectSheetKind?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        if (isLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        // Top Multi-Function Analyze Filter Selector (chips on wide screens, dropdown on compact screens) + Rescan action
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth()
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                val useHorizontalChips = maxWidth >= 600.dp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (useHorizontalChips) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AnalyzeFilter.entries.forEach { option ->
                                FilterChip(
                                    selected = option == activeFilter,
                                    onClick = { onSelectFilter(option) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = analyzeFilterIcon(option),
                                            contentDescription = null,
                                            tint = analyzeFilterColor(option),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = option.labelVi,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1
                                        )
                                    },
                                    modifier = Modifier.testTag("analyzer_filter_chip_${option.name.lowercase()}")
                                )
                            }
                        }
                    } else {
                        Box(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                    .clickable { showFilterMenu = true }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("analyzer_filter_dropdown_trigger"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = analyzeFilterIcon(activeFilter),
                                    contentDescription = null,
                                    tint = analyzeFilterColor(activeFilter),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = activeFilter.labelVi,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    contentDescription = "Chọn bộ lọc phân tích",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }

                            DropdownMenu(
                                expanded = showFilterMenu,
                                onDismissRequest = { showFilterMenu = false },
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                AnalyzeFilter.entries.forEach { option ->
                                    val isSelected = option == activeFilter
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = option.labelVi,
                                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = analyzeFilterIcon(option),
                                                contentDescription = null,
                                                tint = analyzeFilterColor(option),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        },
                                        trailingIcon = if (isSelected) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = "Đang chọn",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        } else {
                                            null
                                        },
                                        onClick = {
                                            showFilterMenu = false
                                            onSelectFilter(option)
                                        },
                                        modifier = Modifier.testTag("analyzer_filter_option_${option.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = onRefreshAnalysis,
                        enabled = !isLoading,
                        modifier = Modifier.testTag("analyzer_rescan_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Quét lại bộ nhớ"
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        if (!isLoading && analysis == null) {
            EmptyDirectoryState(
                title = "Chưa có dữ liệu phân tích",
                subtitle = "Hãy cấp quyền bộ nhớ hoặc thêm tệp vào Kho riêng để phân tích."
            )
        } else if (activeFilter == AnalyzeFilter.DUPLICATES && analysis != null) {
            DuplicateAnalyzerPane(
                clusters = analysis.duplicateClusters,
                onDeleteItems = onDeleteItems,
                onOpenPath = onOpenDuplicatePath
            )
        } else if (analysis != null) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("analyzer_sections_list"),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Overview Donut Card
                item(key = "overview") {
                    AnalyzeOverviewCard(
                        filter = analysis.filter,
                        overview = analysis.overview,
                        onSelectCategoryFilter = onSelectFilter
                    )
                }

                // 1b. Duplicate Cleaner Highlight Card (Internal mode)
                if (analysis.filter == AnalyzeFilter.INTERNAL) {
                    item(key = "duplicates_summary") {
                        val isLightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f
                        val dupAccentText = readableAccentText(CategoryCodeColor, isLightSurface)
                        AnalyzeSectionCard(
                            icon = Icons.Filled.FileCopy,
                            iconTint = CategoryCodeColor,
                            title = "Tệp trùng lặp",
                            summaryText = if (analysis.duplicateClusters.isEmpty()) {
                                "0 nhóm"
                            } else {
                                Formatters.formatFileSize(analysis.totalDuplicateReclaimableBytes)
                            },
                            buttonLabel = if (analysis.duplicateClusters.isEmpty()) {
                                "Mở trình phân tích trùng"
                            } else {
                                "Phân tích & dọn ${analysis.totalDuplicateRedundantCount} bản sao"
                            },
                            onActionClick = { onSelectFilter(AnalyzeFilter.DUPLICATES) },
                            testTag = "analyzer_card_duplicates"
                        ) {
                            if (analysis.duplicateClusters.isEmpty()) {
                                Text(
                                    text = "Chưa phát hiện tệp trùng 100% nội dung (hỗ trợ cả tệp lớn > 50 MB).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            } else {
                                analysis.duplicateClusters.take(3).forEachIndexed { idx, cluster ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onSelectFilter(AnalyzeFilter.DUPLICATES) }
                                            .padding(horizontal = 6.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = CategoryCodeColor.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                text = "#${idx + 1}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = dupAccentText,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${cluster.originalFileName} (${cluster.items.size} bản)",
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = cluster.reasonSummary,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = Formatters.formatFileSize(cluster.reclaimableBytes),
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. All Partitions / Top Folders
                if (analysis.folderStats.isNotEmpty()) {
                    item(key = "partitions") {
                        AnalyzeSectionCard(
                            icon = Icons.Filled.SdStorage,
                            iconTint = Color(0xFFEC4899),
                            title = if (analysis.filter == AnalyzeFilter.INTERNAL) {
                                "Tất cả thư mục gốc"
                            } else {
                                "Thư mục chứa nhiều nhất"
                            },
                            summaryText = Formatters.formatFileSize(analysis.totalFoldersBytes),
                            buttonLabel = "Xem & dọn dẹp",
                            onActionClick = { inspectKind = InspectSheetKind.ALL_FOLDERS },
                            testTag = "analyzer_card_folders"
                        ) {
                            val topFolders = analysis.folderStats.take(4)
                            topFolders.forEach { stat ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onFolderClick(stat) }
                                        .padding(horizontal = 6.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Folder3DIcon(
                                        tint = folderTint,
                                        modifier = Modifier.size(32.dp),
                                        contentDescription = stat.name
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stat.name,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${stat.itemCount} mục • ${stat.path}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = Formatters.formatFileSize(stat.sizeBytes),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Large Files
                if (analysis.largeFiles.isNotEmpty()) {
                    item(key = "large_files") {
                        AnalyzeSectionCard(
                            icon = Icons.Filled.Storage,
                            iconTint = Color(0xFFF59E0B),
                            title = "Tệp dung lượng lớn",
                            summaryText = Formatters.formatFileSize(analysis.totalLargeFilesBytes),
                            buttonLabel = "Xem & dọn dẹp",
                            onActionClick = { inspectKind = InspectSheetKind.LARGE_FILES },
                            testTag = "analyzer_card_large_files"
                        ) {
                            analysis.largeFiles.take(4).forEach { file ->
                                AnalyzeFileMiniRow(
                                    file = file,
                                    folderTint = folderTint,
                                    trailingLabel = Formatters.formatFileSize(file.sizeBytes),
                                    onClick = { onFileClick(file) }
                                )
                            }
                        }
                    }
                }

                // 4. Recent Files
                if (analysis.recentFiles.isNotEmpty()) {
                    item(key = "recent_files") {
                        AnalyzeSectionCard(
                            icon = Icons.Filled.Schedule,
                            iconTint = Color(0xFFF43F5E),
                            title = "Tệp gần đây",
                            summaryText = Formatters.formatFileSize(analysis.totalRecentFilesBytes),
                            buttonLabel = "Xem & dọn dẹp",
                            onActionClick = { inspectKind = InspectSheetKind.RECENT_FILES },
                            testTag = "analyzer_card_recent_files"
                        ) {
                            analysis.recentFiles.take(4).forEach { file ->
                                AnalyzeFileMiniRow(
                                    file = file,
                                    folderTint = folderTint,
                                    trailingLabel = Formatters.formatFileSize(file.sizeBytes),
                                    onClick = { onFileClick(file) }
                                )
                            }
                        }
                    }
                }

                // 5. Empty Folders (Internal mode)
                if (analysis.filter == AnalyzeFilter.INTERNAL) {
                    item(key = "empty_folders") {
                        val isLightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f
                        val amberTextColor = readableAccentText(Color(0xFFF59E0B), isLightSurface)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(enabled = analysis.emptyFolders.isNotEmpty()) {
                                    inspectKind = InspectSheetKind.EMPTY_FOLDERS
                                }
                                .testTag("analyzer_card_empty_folders")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.FolderOpen,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        text = "Thư mục rỗng",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "${analysis.emptyFolders.size} thư mục",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = amberTextColor
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val currentInspect = inspectKind
    if (currentInspect != null && analysis != null) {
        AnalyzerInspectSheet(
            kind = currentInspect,
            analysis = analysis,
            folderTint = folderTint,
            onDismiss = { inspectKind = null },
            onFolderClick = { stat ->
                inspectKind = null
                onFolderClick(stat)
            },
            onFileClick = onFileClick,
            onDeleteItems = { paths, permanent ->
                onDeleteItems(paths, permanent)
                inspectKind = null
            }
        )
    }
}

@Composable
private fun AnalyzeOverviewCard(
    filter: AnalyzeFilter,
    overview: AnalyzeOverviewBreakdown,
    onSelectCategoryFilter: (AnalyzeFilter) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("analyzer_overview_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (filter == AnalyzeFilter.INTERNAL) "Tổng quan" else filter.labelVi,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (filter != AnalyzeFilter.INTERNAL) {
                    Text(
                        text = "${overview.filteredFileCount} mục • ${Formatters.formatFileSize(overview.filteredBytes)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Text(
                        text = "${Formatters.formatFileSize(overview.usedStorageBytes)} / ${Formatters.formatFileSize(overview.totalStorageBytes)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Donut Chart
                val chartPercent = if (filter == AnalyzeFilter.INTERNAL) {
                    overview.usedPercent
                } else if (overview.usedStorageBytes > 0L) {
                    ((overview.filteredBytes.toDouble() / overview.usedStorageBytes.toDouble()) * 100.0)
                        .toInt()
                        .coerceIn(1, 100)
                } else {
                    0
                }
                Box(
                    modifier = Modifier.size(92.dp),
                    contentAlignment = Alignment.Center
                ) {
                    StorageDonutCanvas(
                        overview = overview,
                        activeFilter = filter,
                        modifier = Modifier.fillMaxSize()
                    )
                    Text(
                        text = "$chartPercent%",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                // 6-item Legend
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LegendItem(
                            label = "Hình ảnh",
                            bytes = overview.imagesBytes,
                            color = CategoryImageColor,
                            selected = filter == AnalyzeFilter.PICTURES,
                            onClick = { onSelectCategoryFilter(AnalyzeFilter.PICTURES) },
                            modifier = Modifier.weight(1f)
                        )
                        LegendItem(
                            label = "Nhạc",
                            bytes = overview.audioBytes,
                            color = CategoryAudioColor,
                            selected = filter == AnalyzeFilter.MUSIC,
                            onClick = { onSelectCategoryFilter(AnalyzeFilter.MUSIC) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LegendItem(
                            label = "Video",
                            bytes = overview.videosBytes,
                            color = CategoryVideoColor,
                            selected = filter == AnalyzeFilter.VIDEOS,
                            onClick = { onSelectCategoryFilter(AnalyzeFilter.VIDEOS) },
                            modifier = Modifier.weight(1f)
                        )
                        LegendItem(
                            label = "APP",
                            bytes = overview.appsBytes,
                            color = CategoryApkColor,
                            selected = filter == AnalyzeFilter.APPS,
                            onClick = { onSelectCategoryFilter(AnalyzeFilter.APPS) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LegendItem(
                            label = "Tài liệu",
                            bytes = overview.documentsBytes,
                            color = CategoryDocumentColor,
                            selected = filter == AnalyzeFilter.DOCUMENTS,
                            onClick = { onSelectCategoryFilter(AnalyzeFilter.DOCUMENTS) },
                            modifier = Modifier.weight(1f)
                        )
                        LegendItem(
                            label = "Khác",
                            bytes = overview.othersBytes,
                            color = CategoryOtherColor,
                            selected = filter == AnalyzeFilter.INTERNAL,
                            onClick = { onSelectCategoryFilter(AnalyzeFilter.INTERNAL) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StorageDonutCanvas(
    overview: AnalyzeOverviewBreakdown,
    activeFilter: AnalyzeFilter,
    modifier: Modifier = Modifier
) {
    val segments = listOf(
        Triple(overview.imagesBytes.toFloat(), CategoryImageColor, AnalyzeFilter.PICTURES),
        Triple(overview.audioBytes.toFloat(), CategoryAudioColor, AnalyzeFilter.MUSIC),
        Triple(overview.videosBytes.toFloat(), CategoryVideoColor, AnalyzeFilter.VIDEOS),
        Triple(overview.documentsBytes.toFloat(), CategoryDocumentColor, AnalyzeFilter.DOCUMENTS),
        Triple(overview.appsBytes.toFloat(), CategoryApkColor, AnalyzeFilter.APPS),
        Triple(overview.othersBytes.toFloat(), CategoryOtherColor, AnalyzeFilter.INTERNAL)
    )
    val total = segments.sumOf { it.first.toDouble() }.toFloat().coerceAtLeast(1f)
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)

    Canvas(modifier = modifier) {
        val strokeWidth = 11.dp.toPx()
        drawCircle(
            color = trackColor,
            style = Stroke(width = strokeWidth)
        )
        var startAngle = -90f
        segments.forEach { (bytes, color, segFilter) ->
            if (bytes > 0f) {
                val sweep = (bytes / total) * 360f
                val alpha = if (activeFilter == AnalyzeFilter.INTERNAL || activeFilter == segFilter) 1f else 0.28f
                drawArc(
                    color = color.copy(alpha = alpha),
                    startAngle = startAngle,
                    sweepAngle = sweep.coerceAtLeast(2f),
                    useCenter = false,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                )
                startAngle += sweep
            }
        }
    }
}

@Composable
private fun LegendItem(
    label: String,
    bytes: Long,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 3.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .padding(top = 4.dp)
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Column {
            Text(
                text = "$label:",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = Formatters.formatFileSize(bytes),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AnalyzeSectionCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    summaryText: String,
    buttonLabel: String,
    onActionClick: () -> Unit,
    testTag: String,
    content: @Composable () -> Unit
) {
    val isLightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val summaryAccentColor = readableAccentText(Color(0xFFF59E0B), isLightSurface)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onActionClick)
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = summaryAccentColor
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            content()

            Button(
                onClick = onActionClick,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
            ) {
                Text(
                    text = buttonLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }
    }
}

@Composable
private fun AnalyzeFileMiniRow(
    file: FileItem,
    folderTint: Color,
    trailingLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FolderOrFileIcon(
            item = file,
            size = 38.dp,
            folderTint = folderTint
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = file.name,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = file.path,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = trailingLabel,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnalyzerInspectSheet(
    kind: InspectSheetKind,
    analysis: ComprehensiveStorageAnalysis,
    folderTint: Color,
    onDismiss: () -> Unit,
    onFolderClick: (StorageFolderStat) -> Unit,
    onFileClick: (FileItem) -> Unit,
    onDeleteItems: (paths: Collection<String>, permanent: Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val files = remember(kind, analysis) {
        when (kind) {
            InspectSheetKind.ALL_FOLDERS -> emptyList()
            InspectSheetKind.LARGE_FILES -> analysis.largeFiles
            InspectSheetKind.RECENT_FILES -> analysis.recentFiles
            InspectSheetKind.EMPTY_FOLDERS -> analysis.emptyFolders
        }
    }
    var selectedPaths by remember(kind) {
        mutableStateOf(
            if (kind == InspectSheetKind.EMPTY_FOLDERS) {
                analysis.emptyFolders.map { it.path }.toSet()
            } else {
                emptySet()
            }
        )
    }
    var showConfirmDelete by remember { mutableStateOf(false) }

    val sheetTitle = when (kind) {
        InspectSheetKind.ALL_FOLDERS -> "Tất cả thư mục (${analysis.folderStats.size})"
        InspectSheetKind.LARGE_FILES -> "Tệp dung lượng lớn (${files.size})"
        InspectSheetKind.RECENT_FILES -> "Tệp gần đây (${files.size})"
        InspectSheetKind.EMPTY_FOLDERS -> "Thư mục rỗng (${files.size})"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = sheetTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (kind != InspectSheetKind.ALL_FOLDERS && files.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            selectedPaths = if (selectedPaths.size == files.size) {
                                emptySet()
                            } else {
                                files.map { it.path }.toSet()
                            }
                        }
                    ) {
                        Text(if (selectedPaths.size == files.size) "Bỏ chọn" else "Chọn tất cả")
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (kind == InspectSheetKind.ALL_FOLDERS) {
                    items(analysis.folderStats, key = { it.path }) { stat ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onFolderClick(stat) }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Folder3DIcon(
                                tint = folderTint,
                                modifier = Modifier.size(32.dp),
                                contentDescription = stat.name
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stat.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${stat.itemCount} mục • ${stat.path}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = Formatters.formatFileSize(stat.sizeBytes),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                } else {
                    items(files, key = { it.path }) { file ->
                        val isSelected = file.path in selectedPaths
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                                    else Color.Transparent
                                )
                                .clickable {
                                    selectedPaths = if (isSelected) {
                                        selectedPaths - file.path
                                    } else {
                                        selectedPaths + file.path
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FolderOrFileIcon(
                                item = file,
                                size = 38.dp,
                                folderTint = folderTint
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = file.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${Formatters.formatFileSize(file.sizeBytes)} • ${file.path}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!file.isDirectory) {
                                TextButton(onClick = { onFileClick(file) }) {
                                    Text("Mở")
                                }
                            }
                            Icon(
                                imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                contentDescription = if (isSelected) "Đã chọn" else "Chưa chọn",
                                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            if (kind != InspectSheetKind.ALL_FOLDERS && files.isNotEmpty()) {
                val totalSelectedBytes = remember(files, selectedPaths) {
                    files.filter { it.path in selectedPaths }.sumOf { it.sizeBytes }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Đóng")
                    }
                    Button(
                        onClick = { showConfirmDelete = true },
                        enabled = selectedPaths.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(1.4f)
                    ) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (selectedPaths.isEmpty()) {
                                "Chọn để dọn"
                            } else {
                                "Dọn ${selectedPaths.size} mục (${Formatters.formatFileSize(totalSelectedBytes)})"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    if (showConfirmDelete) {
        AlertDialog(
            onDismissRequest = { showConfirmDelete = false },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            icon = {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Xác nhận dọn dẹp") },
            text = {
                Text(
                    text = if (kind == InspectSheetKind.EMPTY_FOLDERS) {
                        "Xóa vĩnh viễn ${selectedPaths.size} thư mục rỗng đã chọn?"
                    } else {
                        "Bạn muốn chuyển ${selectedPaths.size} tệp vào Thùng rác hay xóa vĩnh viễn?"
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDelete = false
                        onDeleteItems(selectedPaths, true)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Xóa vĩnh viễn")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (kind != InspectSheetKind.EMPTY_FOLDERS) {
                        TextButton(
                            onClick = {
                                showConfirmDelete = false
                                onDeleteItems(selectedPaths, false)
                            }
                        ) {
                            Text("Vào thùng rác")
                        }
                    }
                    TextButton(onClick = { showConfirmDelete = false }) {
                        Text("Hủy")
                    }
                }
            }
        )
    }
}

private fun analyzeFilterIcon(filter: AnalyzeFilter): ImageVector = when (filter) {
    AnalyzeFilter.INTERNAL -> Icons.Filled.SdStorage
    AnalyzeFilter.DUPLICATES -> Icons.Filled.FileCopy
    AnalyzeFilter.PICTURES -> Icons.Filled.Image
    AnalyzeFilter.MUSIC -> Icons.Filled.MusicNote
    AnalyzeFilter.VIDEOS -> Icons.Filled.Movie
    AnalyzeFilter.DOCUMENTS -> Icons.Filled.Description
    AnalyzeFilter.APPS -> Icons.Filled.Android
}

private fun analyzeFilterColor(filter: AnalyzeFilter): Color = when (filter) {
    AnalyzeFilter.INTERNAL -> Color(0xFFEC4899)
    AnalyzeFilter.DUPLICATES -> CategoryCodeColor
    AnalyzeFilter.PICTURES -> CategoryImageColor
    AnalyzeFilter.MUSIC -> CategoryAudioColor
    AnalyzeFilter.VIDEOS -> CategoryVideoColor
    AnalyzeFilter.DOCUMENTS -> CategoryDocumentColor
    AnalyzeFilter.APPS -> CategoryApkColor
}
