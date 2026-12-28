package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SaveAs
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableRows
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SuppressForceDarkForReader
import com.example.util.DocumentParsers
import com.example.util.ExcelColumnFilterConfig
import com.example.util.ExcelColumnStats
import com.example.util.ExcelCustomFilterOp
import com.example.util.ExcelDedupeMode
import com.example.util.ExcelSmartTools
import com.example.util.ExcelSortOrder
import com.example.util.IndexedExcelRow

private val ExcelAccentGreen = Color(0xFF22C55E)

/**
 * Bottom smart action bar matching reference screenshot 4:
 * [Card view] [Find] [Filter] [All tools]
 */
@Composable
fun ExcelBottomSmartBar(
    isCardView: Boolean,
    isSearchVisible: Boolean,
    isFilterActive: Boolean,
    onToggleCardView: () -> Unit,
    onToggleFind: () -> Unit,
    onOpenFilter: () -> Unit,
    onOpenAllTools: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("excel_bottom_smart_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExcelBottomBarItem(
                icon = Icons.Filled.ViewAgenda,
                label = "Card view",
                active = isCardView,
                onClick = onToggleCardView,
                testTag = "excel_bar_card_view"
            )
            ExcelBottomBarItem(
                icon = Icons.Filled.Search,
                label = "Find",
                active = isSearchVisible,
                onClick = onToggleFind,
                testTag = "excel_bar_find"
            )
            ExcelBottomBarItem(
                icon = Icons.Filled.FilterAlt,
                label = "Filter",
                active = isFilterActive,
                onClick = onOpenFilter,
                testTag = "excel_bar_filter"
            )
            ExcelBottomBarItem(
                icon = Icons.Filled.GridView,
                label = "All tools",
                active = false,
                onClick = onOpenAllTools,
                testTag = "excel_bar_all_tools"
            )
        }
    }
}

@Composable
private fun ExcelBottomBarItem(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val tint = if (active) ExcelAccentGreen else MaterialTheme.colorScheme.onSurface
    Column(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                fontSize = 11.sp
            ),
            color = tint
        )
    }
}

/**
 * Mobile-friendly Card View for spreadsheet rows (each row rendered as a structured card using header names).
 */
@Composable
fun ExcelCardViewList(
    rows: List<IndexedExcelRow>,
    headerRow: List<String>,
    hasHeaderRow: Boolean,
    selectedRowOriginalIndex: Int?,
    onSelectRow: (Int) -> Unit
) {
    val dataRows = remember(rows, hasHeaderRow) {
        if (hasHeaderRow && rows.size > 1) rows.drop(1) else rows
    }
    if (dataRows.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Không có dòng nào khớp bộ lọc hiện tại.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("excel_card_view_list")
    ) {
        items(
            items = dataRows,
            key = { it.originalRowIndex }
        ) { row ->
            val isSelected = selectedRowOriginalIndex == row.originalRowIndex
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) ExcelAccentGreen else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelectRow(row.originalRowIndex) }
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Dòng #${row.originalRowIndex + 1}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = ExcelAccentGreen
                        )
                        val titlePreview = row.cells.firstOrNull { it.isNotBlank() }.orEmpty()
                        if (titlePreview.isNotBlank()) {
                            Text(
                                text = titlePreview,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 12.dp)
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    val colCount = maxOf(headerRow.size, row.cells.size)
                    for (c in 0 until colCount) {
                        val value = row.cells.getOrNull(c)?.trim().orEmpty()
                        if (value.isEmpty()) continue
                        val fieldLabel = if (hasHeaderRow) {
                            headerRow.getOrNull(c)?.trim().takeUnless { it.isNullOrBlank() }
                                ?: "Cột ${DocumentParsers.columnIndexToName(c)}"
                        } else {
                            "Cột ${DocumentParsers.columnIndexToName(c)}"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = fieldLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(112.dp)
                            )
                            Text(
                                text = value,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Smart Filter & Sort bottom sheet matching screenshots 1, 2 & 5:
 * Cancel | Filter | Finish
 * Action chips: Reset, Ascending, Descending, Filter duplicates, Extract unique items, Custom
 * Search filter + Select all + Distinct value checklist with counts.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExcelFilterBottomSheet(
    rawRows: List<List<String>>,
    maxCols: Int,
    hasHeaderRow: Boolean,
    initialConfig: ExcelColumnFilterConfig,
    onApply: (ExcelColumnFilterConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draftCol by remember { mutableIntStateOf(initialConfig.columnIndex.coerceIn(0, (maxCols - 1).coerceAtLeast(0))) }
    var draftSort by remember { mutableStateOf(initialConfig.sortOrder) }
    var draftDedupe by remember { mutableStateOf(initialConfig.dedupeMode) }
    var draftCustomOp by remember { mutableStateOf(initialConfig.customOp) }
    var draftCustomOperand by remember { mutableStateOf(initialConfig.customOperand) }
    var showCustomEditor by remember { mutableStateOf(initialConfig.customOp != ExcelCustomFilterOp.NONE) }
    var valueSearch by remember { mutableStateOf("") }

    val distinctValues = remember(rawRows, draftCol, hasHeaderRow) {
        ExcelSmartTools.collectDistinctValues(rawRows, draftCol, hasHeaderRow)
    }
    val allDistinctSet = remember(distinctValues) { distinctValues.map { it.first }.toSet() }
    var draftSelected by remember(draftCol, initialConfig) {
        mutableStateOf(
            if (draftCol == initialConfig.columnIndex && initialConfig.selectedValues != null) {
                initialConfig.selectedValues
            } else {
                allDistinctSet
            }
        )
    }

    val filteredDistinct = remember(distinctValues, valueSearch) {
        val q = valueSearch.trim()
        if (q.isEmpty()) distinctValues else distinctValues.filter { it.first.contains(q, ignoreCase = true) }
    }
    val isAllSelected = draftSelected.size >= allDistinctSet.size && allDistinctSet.all { it in draftSelected }

    val isDarkSheet = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        SuppressForceDarkForReader(isDarkSheet)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 18.dp)
                .testTag("excel_filter_sheet")
        ) {
            // Header: Cancel | Filter | Finish
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("excel_filter_cancel")
                ) {
                    Text("Cancel", color = ExcelAccentGreen, fontWeight = FontWeight.Medium, fontSize = 15.sp)
                }
                Text(
                    text = "Filter • Cột ${DocumentParsers.columnIndexToName(draftCol)}",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                TextButton(
                    onClick = {
                        val normalizedSelection = if (isAllSelected) null else draftSelected
                        onApply(
                            ExcelColumnFilterConfig(
                                columnIndex = draftCol,
                                sortOrder = draftSort,
                                dedupeMode = draftDedupe,
                                selectedValues = normalizedSelection,
                                customOp = if (showCustomEditor) draftCustomOp else ExcelCustomFilterOp.NONE,
                                customOperand = if (showCustomEditor) draftCustomOperand else ""
                            )
                        )
                    },
                    modifier = Modifier.testTag("excel_filter_finish")
                ) {
                    Text("Finish", color = ExcelAccentGreen, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                }
            }

            // Column selector strip
            if (maxCols > 1) {
                val headerRow = rawRows.firstOrNull().orEmpty()
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(maxCols) { colIdx ->
                        val colLetter = DocumentParsers.columnIndexToName(colIdx)
                        val title = if (hasHeaderRow) {
                            headerRow.getOrNull(colIdx)?.trim()?.take(14).orEmpty()
                        } else ""
                        val label = if (title.isNotBlank()) "$colLetter: $title" else "Cột $colLetter"
                        val selected = colIdx == draftCol
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) ExcelAccentGreen.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, if (selected) ExcelAccentGreen else Color.Transparent),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    draftCol = colIdx
                                    val nextVals = ExcelSmartTools.collectDistinctValues(rawRows, colIdx, hasHeaderRow)
                                        .map { it.first }
                                        .toSet()
                                    draftSelected = nextVals
                                    valueSearch = ""
                                }
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) ExcelAccentGreen else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            // Horizontal smart action chips matching screenshots 1, 2 & 5
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val canReset = draftSort != ExcelSortOrder.NONE ||
                    draftDedupe != ExcelDedupeMode.NONE ||
                    !isAllSelected ||
                    (showCustomEditor && draftCustomOp != ExcelCustomFilterOp.NONE)

                ExcelFilterPillChip(
                    icon = Icons.Filled.Refresh,
                    label = "Reset",
                    selected = false,
                    enabled = canReset,
                    onClick = {
                        draftSort = ExcelSortOrder.NONE
                        draftDedupe = ExcelDedupeMode.NONE
                        draftCustomOp = ExcelCustomFilterOp.NONE
                        draftCustomOperand = ""
                        showCustomEditor = false
                        draftSelected = allDistinctSet
                        valueSearch = ""
                    }
                )
                ExcelFilterPillChip(
                    icon = Icons.Filled.ArrowUpward,
                    label = "Ascending",
                    selected = draftSort == ExcelSortOrder.ASCENDING,
                    onClick = {
                        draftSort = if (draftSort == ExcelSortOrder.ASCENDING) ExcelSortOrder.NONE else ExcelSortOrder.ASCENDING
                    }
                )
                ExcelFilterPillChip(
                    icon = Icons.Filled.ArrowDownward,
                    label = "Descending",
                    selected = draftSort == ExcelSortOrder.DESCENDING,
                    onClick = {
                        draftSort = if (draftSort == ExcelSortOrder.DESCENDING) ExcelSortOrder.NONE else ExcelSortOrder.DESCENDING
                    }
                )
                ExcelFilterPillChip(
                    icon = Icons.Filled.FilterList,
                    label = "Filter duplicates",
                    selected = draftDedupe == ExcelDedupeMode.DUPLICATES_ONLY,
                    onClick = {
                        draftDedupe = if (draftDedupe == ExcelDedupeMode.DUPLICATES_ONLY) {
                            ExcelDedupeMode.NONE
                        } else {
                            ExcelDedupeMode.DUPLICATES_ONLY
                        }
                    }
                )
                ExcelFilterPillChip(
                    icon = Icons.Filled.FilterAlt,
                    label = "Extract unique items",
                    selected = draftDedupe == ExcelDedupeMode.UNIQUE_ONLY,
                    onClick = {
                        draftDedupe = if (draftDedupe == ExcelDedupeMode.UNIQUE_ONLY) {
                            ExcelDedupeMode.NONE
                        } else {
                            ExcelDedupeMode.UNIQUE_ONLY
                        }
                    }
                )
                ExcelFilterPillChip(
                    icon = Icons.Filled.Edit,
                    label = "Custom",
                    selected = showCustomEditor && draftCustomOp != ExcelCustomFilterOp.NONE,
                    onClick = {
                        showCustomEditor = !showCustomEditor
                        if (showCustomEditor && draftCustomOp == ExcelCustomFilterOp.NONE) {
                            draftCustomOp = ExcelCustomFilterOp.CONTAINS
                        }
                    }
                )
            }

            // Custom filter rule editor
            if (showCustomEditor) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ExcelCustomFilterOp.entries.filter { it != ExcelCustomFilterOp.NONE }.forEach { op ->
                            val isChosen = draftCustomOp == op
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isChosen) ExcelAccentGreen.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, if (isChosen) ExcelAccentGreen else Color.Transparent),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { draftCustomOp = op }
                            ) {
                                Text(
                                    text = op.labelVi,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isChosen) ExcelAccentGreen else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                    if (draftCustomOp != ExcelCustomFilterOp.EMPTY && draftCustomOp != ExcelCustomFilterOp.NOT_EMPTY) {
                        OutlinedTextField(
                            value = draftCustomOperand,
                            onValueChange = { draftCustomOperand = it },
                            singleLine = true,
                            placeholder = { Text("Nhập giá trị điều kiện lọc...") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Search filter field
            OutlinedTextField(
                value = valueSearch,
                onValueChange = { valueSearch = it },
                singleLine = true,
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                },
                placeholder = { Text("Search filter") },
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )

            // Select All row + value list
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                draftSelected = if (isAllSelected) emptySet() else allDistinctSet
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Select all (${allDistinctSet.size})",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Checkbox(
                            checked = isAllSelected,
                            onCheckedChange = { checked ->
                                draftSelected = if (checked) allDistinctSet else emptySet()
                            },
                            colors = CheckboxDefaults.colors(checkedColor = ExcelAccentGreen)
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                    ) {
                        itemsIndexed(filteredDistinct) { _, (value, count) ->
                            val isChecked = value in draftSelected
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        draftSelected = if (isChecked) draftSelected - value else draftSelected + value
                                    }
                                    .padding(horizontal = 14.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (value.isEmpty()) "(Ô trống)" else value,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (value.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "($count)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        draftSelected = if (checked) draftSelected + value else draftSelected - value
                                    },
                                    colors = CheckboxDefaults.colors(checkedColor = ExcelAccentGreen)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExcelFilterPillChip(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val bg = when {
        selected -> ExcelAccentGreen.copy(alpha = 0.22f)
        !enabled -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val fg = when {
        selected -> ExcelAccentGreen
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(1.dp, if (selected) ExcelAccentGreen else Color.Transparent),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = fg
            )
        }
    }
}

/**
 * Smart All-Tools bottom sheet matching reference screenshot 3:
 * Tabs: File | View | Data (all actions 100% functional offline).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExcelAllToolsBottomSheet(
    columnStats: ExcelColumnStats,
    isDarkReader: Boolean,
    isCardView: Boolean,
    highlightCrosshair: Boolean,
    hasHeaderRow: Boolean,
    isFilterActive: Boolean,
    onExportPdf: () -> Unit,
    onExportPng: () -> Unit,
    onExportCsv: () -> Unit,
    onShare: () -> Unit,
    onOpenExternal: () -> Unit,
    onShowDocumentInfo: () -> Unit,
    onToggleDarkReader: () -> Unit,
    onToggleCardView: () -> Unit,
    onToggleCrosshair: () -> Unit,
    onToggleHeaderRow: () -> Unit,
    onOpenFilter: () -> Unit,
    onResetFilter: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeTab by remember { mutableIntStateOf(0) } // 0 = File, 1 = View, 2 = Data
    val tabs = listOf("File", "View", "Data")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        SuppressForceDarkForReader(isDarkReader)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .testTag("excel_all_tools_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top tab row matching screenshot 3: File | View | Data
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { idx, label ->
                    val selected = idx == activeTab
                    Column(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { activeTab = idx }
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                            .testTag("excel_tools_tab_${label.lowercase()}"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (selected) ExcelAccentGreen else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .width(28.dp)
                                .height(2.5.dp)
                                .background(
                                    if (selected) ExcelAccentGreen else Color.Transparent,
                                    RoundedCornerShape(999.dp)
                                )
                        )
                    }
                }
            }

            when (activeTab) {
                0 -> {
                    // File tab (grouped cards matching screenshot 3)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Column {
                            ExcelToolActionRow(
                                icon = Icons.Filled.PictureAsPdf,
                                label = "Export to PDF",
                                subtitle = "Lưu trang tính hiện tại ra tệp .pdf",
                                onClick = {
                                    onDismiss()
                                    onExportPdf()
                                },
                                testTag = "excel_tool_export_pdf"
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            ExcelToolActionRow(
                                icon = Icons.Filled.Image,
                                label = "Export as image",
                                subtitle = "Xuất bảng dữ liệu thành ảnh .png nét cao",
                                onClick = {
                                    onDismiss()
                                    onExportPng()
                                },
                                testTag = "excel_tool_export_png"
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            ExcelToolActionRow(
                                icon = Icons.Filled.SaveAs,
                                label = "Save as CSV",
                                subtitle = "Xuất bảng đã lọc sang tệp .csv",
                                onClick = {
                                    onDismiss()
                                    onExportCsv()
                                },
                                testTag = "excel_tool_export_csv"
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Column {
                            ExcelToolActionRow(
                                icon = Icons.Filled.Share,
                                label = "Share",
                                onClick = {
                                    onDismiss()
                                    onShare()
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            ExcelToolActionRow(
                                icon = Icons.AutoMirrored.Filled.OpenInNew,
                                label = "Open with",
                                onClick = {
                                    onDismiss()
                                    onOpenExternal()
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            ExcelToolActionRow(
                                icon = Icons.Filled.Info,
                                label = "Document info",
                                onClick = {
                                    onDismiss()
                                    onShowDocumentInfo()
                                },
                                testTag = "excel_tool_doc_info"
                            )
                        }
                    }
                }

                1 -> {
                    // View tab
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Column {
                            ExcelToolToggleRow(
                                icon = if (isDarkReader) Icons.Filled.DarkMode else Icons.Filled.LightMode,
                                label = "Chế độ đọc tối",
                                checked = isDarkReader,
                                onCheckedChange = { onToggleDarkReader() }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            ExcelToolToggleRow(
                                icon = Icons.Filled.ViewAgenda,
                                label = "Hiển thị dạng thẻ (Card view)",
                                checked = isCardView,
                                onCheckedChange = { onToggleCardView() }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            ExcelToolToggleRow(
                                icon = Icons.Filled.GridOn,
                                label = "Làm sáng hàng & cột đang chọn",
                                checked = highlightCrosshair,
                                onCheckedChange = { onToggleCrosshair() }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            ExcelToolToggleRow(
                                icon = Icons.Filled.TableRows,
                                label = "Dòng 1 là tiêu đề cột",
                                checked = hasHeaderRow,
                                onCheckedChange = { onToggleHeaderRow() }
                            )
                        }
                    }
                }

                2 -> {
                    // Data tab: live column analytics + filter shortcuts
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Thống kê nhanh • Cột ${columnStats.columnName}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = ExcelAccentGreen
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                ExcelStatBadge("Tổng dòng", columnStats.totalCount.toString())
                                ExcelStatBadge("Có dữ liệu", columnStats.nonEmptyCount.toString())
                                ExcelStatBadge("Duy nhất", columnStats.uniqueCount.toString())
                                ExcelStatBadge("Trùng lặp", columnStats.duplicateRowCount.toString())
                            }
                            if (columnStats.numericCount > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    ExcelStatBadge("Tổng (SUM)", ExcelSmartTools.formatStatNumber(columnStats.sum))
                                    ExcelStatBadge("TB (AVG)", ExcelSmartTools.formatStatNumber(columnStats.average))
                                    ExcelStatBadge("Min", ExcelSmartTools.formatStatNumber(columnStats.min))
                                    ExcelStatBadge("Max", ExcelSmartTools.formatStatNumber(columnStats.max))
                                }
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Column {
                            ExcelToolActionRow(
                                icon = Icons.Filled.FilterAlt,
                                label = "Lọc & Sắp xếp cột ${columnStats.columnName}",
                                subtitle = "Tăng/giảm dần, lọc trùng, trích duy nhất, điều kiện tùy chỉnh",
                                onClick = {
                                    onDismiss()
                                    onOpenFilter()
                                }
                            )
                            if (isFilterActive) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                ExcelToolActionRow(
                                    icon = Icons.Filled.Refresh,
                                    label = "Đặt lại bộ lọc & sắp xếp",
                                    onClick = {
                                        onResetFilter()
                                        onDismiss()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExcelToolActionRow(
    icon: ImageVector,
    label: String,
    subtitle: String? = null,
    onClick: () -> Unit,
    testTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ExcelToolToggleRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ExcelStatBadge(
    label: String,
    value: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold
            ),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
