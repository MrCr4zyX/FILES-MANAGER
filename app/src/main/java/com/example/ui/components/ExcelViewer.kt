package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.FileItem
import com.example.ui.theme.readerColorScheme
import com.example.util.DocumentParsers
import com.example.util.ExcelColumnFilterConfig
import com.example.util.ExcelSmartTools
import com.example.util.Formatters
import com.example.util.IndexedExcelRow
import com.example.util.SpreadsheetWorkbook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

@Composable
fun BuiltInExcelViewer(
    item: FileItem,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit
) {
    var workbook by remember(item.path) { mutableStateOf<SpreadsheetWorkbook?>(null) }
    var isLoading by remember(item.path) { mutableStateOf(true) }
    var errorMessage by remember(item.path) { mutableStateOf<String?>(null) }
    var activeSheetIndex by remember(item.path) { mutableIntStateOf(0) }
    var selectedCell by remember(item.path) { mutableStateOf<Pair<Int, Int>?>(null) }
    var highlightCrosshair by remember { mutableStateOf(true) }
    var hasHeaderRow by remember(item.path) { mutableStateOf(true) }
    var isCardView by remember(item.path) { mutableStateOf(false) }
    var isSearchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var matchCursor by remember { mutableIntStateOf(0) }
    var filterConfig by remember(item.path, activeSheetIndex) { mutableStateOf(ExcelColumnFilterConfig()) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var showAllToolsSheet by remember { mutableStateOf(false) }
    var showDetailsDialog by remember { mutableStateOf(false) }
    var exportBannerMessage by remember { mutableStateOf<String?>(null) }

    val initialIsDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    var isDarkReader by remember { mutableStateOf(initialIsDark) }

    val listState = rememberLazyListState()
    val horizontalScroll = rememberScrollState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(item.path) {
        isLoading = true
        errorMessage = null
        val parsed = withContext(Dispatchers.IO) {
            runCatching { DocumentParsers.parseSpreadsheetDocument(File(item.path)) }
        }
        parsed.fold(
            onSuccess = {
                workbook = it
                activeSheetIndex = 0
                selectedCell = if (it.sheets.firstOrNull()?.rows?.isNotEmpty() == true) 0 to 0 else null
                isLoading = false
            },
            onFailure = { err ->
                errorMessage = err.message ?: "Không thể đọc bảng tính này."
                isLoading = false
            }
        )
    }

    val activeSheet = workbook?.sheets?.getOrNull(activeSheetIndex)

    val displayedRows: List<IndexedExcelRow> = remember(activeSheet, filterConfig, hasHeaderRow) {
        val sheet = activeSheet ?: return@remember emptyList()
        ExcelSmartTools.applyFilterAndSort(sheet.rows, filterConfig, hasHeaderRow)
    }

    val activeColumnStats = remember(displayedRows, selectedCell, filterConfig.columnIndex, hasHeaderRow) {
        val targetCol = selectedCell?.second ?: filterConfig.columnIndex
        ExcelSmartTools.computeColumnStats(displayedRows, targetCol, hasHeaderRow)
    }

    val columnWidths = remember(activeSheet) {
        if (activeSheet == null || activeSheet.maxCols == 0) {
            emptyList()
        } else {
            val sampleRows = activeSheet.rows.take(150)
            List(activeSheet.maxCols) { colIdx ->
                var maxLen = 4
                for (r in sampleRows) {
                    val len = r.getOrNull(colIdx)?.length ?: 0
                    if (len > maxLen) maxLen = len
                }
                val widthDp = (maxLen * 9 + 24).coerceIn(82, 220)
                widthDp.dp
            }
        }
    }

    val matchingCells = remember(displayedRows, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) return@remember emptyList<Pair<Int, Int>>()
        val matches = mutableListOf<Pair<Int, Int>>()
        displayedRows.forEachIndexed { displayIdx, row ->
            row.cells.forEachIndexed { cIdx, value ->
                if (value.contains(q, ignoreCase = true)) {
                    matches.add(displayIdx to cIdx)
                }
            }
        }
        matches
    }

    LaunchedEffect(matchingCells) {
        matchCursor = 0
        matchingCells.firstOrNull()?.let { (displayIdx, colIdx) ->
            selectedCell = displayIdx to colIdx
            if (!isCardView) {
                listState.animateScrollToItem(displayIdx)
            }
        }
    }

    val activeColorScheme = readerColorScheme(isDarkReader)
    val accentGreen = Color(0xFF22C55E)

    MaterialTheme(colorScheme = activeColorScheme) {
        CompositionLocalProvider(LocalContentColor provides activeColorScheme.onSurface) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(8.dp)
                    .testTag("built_in_excel_viewer"),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 4.dp
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Top Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_close),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subtitle = if (activeSheet != null) {
                                val rowInfo = if (filterConfig.isActive) {
                                    "${displayedRows.size}/${activeSheet.rows.size} dòng"
                                } else {
                                    "${activeSheet.rows.size} dòng"
                                }
                                "${workbook?.sheets?.size ?: 1} trang • $rowInfo • ${Formatters.formatFileSize(item.sizeBytes)}"
                            } else {
                                Formatters.formatFileSize(item.sizeBytes)
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { isDarkReader = !isDarkReader },
                            modifier = Modifier.testTag("excel_theme_mode_button")
                        ) {
                            Icon(
                                imageVector = if (isDarkReader) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                contentDescription = if (isDarkReader) "Chế độ đọc sáng" else "Chế độ đọc tối",
                                tint = if (isDarkReader) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(onClick = onShare) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = stringResource(R.string.action_share),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(onClick = onOpenExternal) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = stringResource(R.string.action_open_external),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // Search Bar
                    AnimatedVisibility(visible = isSearchVisible) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                placeholder = { Text("Tìm giá trị trong bảng...") },
                                modifier = Modifier.weight(1f)
                            )
                            if (matchingCells.isNotEmpty()) {
                                Text(
                                    text = "${matchCursor + 1}/${matchingCells.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                IconButton(
                                    onClick = {
                                        val next = (matchCursor + 1) % matchingCells.size
                                        matchCursor = next
                                        val (r, c) = matchingCells[next]
                                        selectedCell = r to c
                                        if (!isCardView) {
                                            scope.launch { listState.animateScrollToItem(r) }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Search,
                                        contentDescription = "Ô khớp tiếp theo",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    // Active Filter Banner
                    AnimatedVisibility(visible = filterConfig.isActive && activeSheet != null) {
                        Surface(
                            color = accentGreen.copy(alpha = 0.14f),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FilterAlt,
                                    contentDescription = null,
                                    tint = accentGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Đang lọc cột ${DocumentParsers.columnIndexToName(filterConfig.columnIndex)} • ${displayedRows.size}/${activeSheet?.rows?.size ?: 0} dòng",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = { filterConfig = ExcelColumnFilterConfig() },
                                    modifier = Modifier.testTag("excel_filter_banner_reset")
                                ) {
                                    Text("Đặt lại", color = accentGreen, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    // Export Feedback Banner
                    AnimatedVisibility(visible = exportBannerMessage != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = exportBannerMessage.orEmpty(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { exportBannerMessage = null }) {
                                    Text("Đóng")
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    // Formula / Selected Cell Inspector Bar (hidden in Card View)
                    if (!isCardView && displayedRows.isNotEmpty()) {
                        val safeDisplayRowIdx = (selectedCell?.first ?: 0).coerceIn(0, displayedRows.lastIndex)
                        val selCol = (selectedCell?.second ?: 0).coerceAtLeast(0)
                        val activeRowObj = displayedRows[safeDisplayRowIdx]
                        val cellRef = "${DocumentParsers.columnIndexToName(selCol)}${activeRowObj.originalRowIndex + 1}"
                        val cellText = activeRowObj.cells.getOrNull(selCol).orEmpty()
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                    contentColor = MaterialTheme.colorScheme.primary
                                ) {
                                    Text(
                                        text = cellRef,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                SelectionContainer(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = cellText.ifEmpty { "(Ô trống)" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (cellText.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        HorizontalDivider()
                    }

                    // Main Spreadsheet / Card View Content Area
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        val wb = workbook
                        when {
                            isLoading -> CircularProgressIndicator()
                            errorMessage != null || wb == null -> {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = errorMessage ?: "Không thể hiển thị bảng tính.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        textAlign = TextAlign.Center
                                    )
                                    OutlinedButton(onClick = onOpenExternal) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.OpenInNew,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(stringResource(R.string.action_open_external))
                                    }
                                }
                            }

                            activeSheet == null || activeSheet.rows.isEmpty() || activeSheet.maxCols == 0 -> {
                                Text(
                                    text = "Trang tính này chưa có dữ liệu.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            isCardView -> {
                                val selectedOrigRow = selectedCell?.first
                                    ?.let { displayedRows.getOrNull(it)?.originalRowIndex }
                                Box(modifier = Modifier.fillMaxSize()) {
                                    ExcelCardViewList(
                                        rows = displayedRows,
                                        headerRow = activeSheet.rows.firstOrNull().orEmpty(),
                                        hasHeaderRow = hasHeaderRow,
                                        selectedRowOriginalIndex = selectedOrigRow,
                                        onSelectRow = { origIdx ->
                                            val displayIdx = displayedRows.indexOfFirst { it.originalRowIndex == origIdx }
                                            if (displayIdx >= 0) {
                                                selectedCell = displayIdx to (selectedCell?.second ?: 0)
                                            }
                                        }
                                    )
                                }
                            }

                            else -> {
                                val isDarkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.5f
                                val gridBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                val headerBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                                val firstRowBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                val zebraBg = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.03f)
                                val pastelYellowBand = if (isDarkSurface) {
                                    Color(0xFFFFF59D).copy(alpha = 0.24f)
                                } else {
                                    Color(0xFFFFF59D).copy(alpha = 0.72f)
                                }
                                val pastelYellowHeader = if (isDarkSurface) {
                                    Color(0xFFFFF176).copy(alpha = 0.34f)
                                } else {
                                    Color(0xFFFFF176).copy(alpha = 0.88f)
                                }
                                val pastelYellowActiveCell = if (isDarkSurface) {
                                    Color(0xFFFFEE58).copy(alpha = 0.42f)
                                } else {
                                    Color(0xFFFFEE58).copy(alpha = 0.92f)
                                }
                                val activeCellBorder = Color(0xFFFBC02D)
                                val selectedRowIdx = selectedCell?.first
                                val selectedColIdx = selectedCell?.second
                                val queryTrimmed = searchQuery.trim()
                                val rowNumColWidth = 48.dp

                                Column(modifier = Modifier.fillMaxSize()) {
                                    if (!wb.warningMessage.isNullOrBlank()) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                            contentColor = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = wb.warningMessage,
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(8.dp)
                                            )
                                        }
                                    }

                                    // Sticky Column Header Row (A, B, C...)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(headerBg)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(rowNumColWidth)
                                                .heightIn(min = 36.dp)
                                                .border(0.5.dp, gridBorder),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "#",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .horizontalScroll(horizontalScroll)
                                        ) {
                                            columnWidths.forEachIndexed { colIdx, colWidth ->
                                                val isColHighlighted = highlightCrosshair && selectedColIdx == colIdx
                                                val isColFiltered = filterConfig.isActive && filterConfig.columnIndex == colIdx
                                                Box(
                                                    modifier = Modifier
                                                        .width(colWidth)
                                                        .heightIn(min = 36.dp)
                                                        .background(if (isColHighlighted) pastelYellowHeader else Color.Transparent)
                                                        .border(
                                                            width = if (isColHighlighted) 1.dp else 0.5.dp,
                                                            color = if (isColHighlighted) activeCellBorder else gridBorder
                                                        )
                                                        .clickable {
                                                            selectedCell = (selectedRowIdx ?: 0) to colIdx
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Text(
                                                            text = DocumentParsers.columnIndexToName(colIdx),
                                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                            color = if (isColHighlighted && !isDarkSurface) Color(0xFF1F2937) else MaterialTheme.colorScheme.onSurface
                                                        )
                                                        if (isColFiltered) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(6.dp)
                                                                    .clip(CircleShape)
                                                                    .background(accentGreen)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Data Rows
                                    LazyColumn(
                                        state = listState,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        itemsIndexed(
                                            items = displayedRows,
                                            key = { idx, row -> "${row.originalRowIndex}_$idx" }
                                        ) { displayIdx, indexedRow ->
                                            val row = indexedRow.cells
                                            val isHeaderRow = hasHeaderRow && indexedRow.originalRowIndex == 0
                                            val isRowHighlighted = highlightCrosshair && selectedRowIdx == displayIdx
                                            val rowBg = when {
                                                isRowHighlighted -> pastelYellowBand
                                                isHeaderRow -> firstRowBg
                                                displayIdx % 2 == 1 -> zebraBg
                                                else -> Color.Transparent
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(rowBg)
                                            ) {
                                                // Sticky Row Number (original Excel row index)
                                                Box(
                                                    modifier = Modifier
                                                        .width(rowNumColWidth)
                                                        .heightIn(min = 48.dp)
                                                        .background(if (isRowHighlighted) pastelYellowHeader else headerBg.copy(alpha = 0.5f))
                                                        .border(
                                                            width = if (isRowHighlighted) 1.dp else 0.5.dp,
                                                            color = if (isRowHighlighted) activeCellBorder else gridBorder
                                                        )
                                                        .clickable {
                                                            selectedCell = displayIdx to (selectedColIdx ?: 0)
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = (indexedRow.originalRowIndex + 1).toString(),
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontWeight = if (isRowHighlighted) FontWeight.Bold else FontWeight.Medium
                                                        ),
                                                        color = if (isRowHighlighted && !isDarkSurface) {
                                                            Color(0xFF1F2937)
                                                        } else if (isRowHighlighted) {
                                                            MaterialTheme.colorScheme.onSurface
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        }
                                                    )
                                                }

                                                // Horizontal-synced cells
                                                Row(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .horizontalScroll(horizontalScroll)
                                                ) {
                                                    val colsCount = max(columnWidths.size, row.size)
                                                    for (colIdx in 0 until colsCount) {
                                                        val colWidth: Dp = columnWidths.getOrElse(colIdx) { 110.dp }
                                                        val value = row.getOrNull(colIdx).orEmpty()
                                                        val isSelected = selectedCell == (displayIdx to colIdx)
                                                        val isColHighlighted = highlightCrosshair && selectedColIdx == colIdx
                                                        val isMatch = queryTrimmed.isNotEmpty() &&
                                                            value.contains(queryTrimmed, ignoreCase = true)

                                                        val cellBg = when {
                                                            isMatch -> Color(0xFFFFA726).copy(alpha = 0.36f)
                                                            isSelected && highlightCrosshair -> pastelYellowActiveCell
                                                            isSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                                            isColHighlighted && !isRowHighlighted -> pastelYellowBand
                                                            else -> Color.Transparent
                                                        }
                                                        val cellBorderColor = when {
                                                            isSelected && highlightCrosshair -> activeCellBorder
                                                            isSelected -> MaterialTheme.colorScheme.primary
                                                            else -> gridBorder
                                                        }
                                                        val cellTextColor = if ((isSelected || isRowHighlighted || isColHighlighted) && !isDarkSurface) {
                                                            Color(0xFF111827)
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurface
                                                        }

                                                        Box(
                                                            modifier = Modifier
                                                                .width(colWidth)
                                                                .heightIn(min = 48.dp)
                                                                .background(cellBg)
                                                                .border(if (isSelected) 2.dp else 0.5.dp, cellBorderColor)
                                                                .clickable { selectedCell = displayIdx to colIdx }
                                                                .padding(horizontal = 8.dp, vertical = 7.dp),
                                                            contentAlignment = Alignment.CenterStart
                                                        ) {
                                                            Text(
                                                                text = value.ifEmpty { " " },
                                                                style = MaterialTheme.typography.bodySmall.copy(
                                                                    fontWeight = if (isHeaderRow || isSelected) FontWeight.SemiBold else FontWeight.Normal
                                                                ),
                                                                color = cellTextColor,
                                                                maxLines = 2,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Sheet Tabs Bar
                    val sheets = workbook?.sheets.orEmpty()
                    if (sheets.isNotEmpty()) {
                        HorizontalDivider()
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                .testTag("excel_sheet_tabs_row"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            itemsIndexed(sheets) { idx, sheet ->
                                val isActive = idx == activeSheetIndex
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isActive) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    },
                                    contentColor = if (isActive) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            activeSheetIndex = idx
                                            selectedCell = if (sheet.rows.isNotEmpty()) 0 to 0 else null
                                            scope.launch { listState.scrollToItem(0) }
                                        }
                                        .testTag("excel_sheet_tab_$idx")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.TableChart,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = sheet.name,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Bottom Smart Action Bar: Card view | Find | Filter | All tools
                    if (activeSheet != null && activeSheet.rows.isNotEmpty()) {
                        HorizontalDivider()
                        ExcelBottomSmartBar(
                            isCardView = isCardView,
                            isSearchVisible = isSearchVisible,
                            isFilterActive = filterConfig.isActive,
                            onToggleCardView = { isCardView = !isCardView },
                            onToggleFind = {
                                isSearchVisible = !isSearchVisible
                                if (!isSearchVisible) searchQuery = ""
                            },
                            onOpenFilter = {
                                val targetCol = selectedCell?.second ?: filterConfig.columnIndex
                                if (!filterConfig.isActive) {
                                    filterConfig = filterConfig.copy(columnIndex = targetCol)
                                }
                                showFilterSheet = true
                            },
                            onOpenAllTools = { showAllToolsSheet = true }
                        )
                    }
                }
            }

            // Smart Filter Bottom Sheet
            if (showFilterSheet && activeSheet != null) {
                ExcelFilterBottomSheet(
                    rawRows = activeSheet.rows,
                    maxCols = activeSheet.maxCols,
                    hasHeaderRow = hasHeaderRow,
                    initialConfig = filterConfig,
                    onApply = { applied ->
                        filterConfig = applied
                        showFilterSheet = false
                        scope.launch { listState.scrollToItem(0) }
                    },
                    onDismiss = { showFilterSheet = false }
                )
            }

            // Smart All Tools Bottom Sheet (File | View | Data)
            if (showAllToolsSheet && activeSheet != null) {
                ExcelAllToolsBottomSheet(
                    columnStats = activeColumnStats,
                    isDarkReader = isDarkReader,
                    isCardView = isCardView,
                    highlightCrosshair = highlightCrosshair,
                    hasHeaderRow = hasHeaderRow,
                    isFilterActive = filterConfig.isActive,
                    onExportPdf = {
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                ExcelSmartTools.exportToPdf(
                                    sourceFile = File(item.path),
                                    sheetName = activeSheet.name,
                                    rows = displayedRows,
                                    maxCols = activeSheet.maxCols
                                )
                            }
                            exportBannerMessage = result.fold(
                                onSuccess = { "Đã xuất PDF: ${it.name}" },
                                onFailure = { "Không thể xuất PDF: ${it.message ?: "Lỗi"}" }
                            )
                        }
                    },
                    onExportPng = {
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                ExcelSmartTools.exportToPng(
                                    sourceFile = File(item.path),
                                    sheetName = activeSheet.name,
                                    rows = displayedRows,
                                    maxCols = activeSheet.maxCols
                                )
                            }
                            exportBannerMessage = result.fold(
                                onSuccess = { "Đã xuất ảnh PNG: ${it.name}" },
                                onFailure = { "Không thể xuất ảnh: ${it.message ?: "Lỗi"}" }
                            )
                        }
                    },
                    onExportCsv = {
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                ExcelSmartTools.exportToCsv(
                                    sourceFile = File(item.path),
                                    sheetName = activeSheet.name,
                                    rows = displayedRows
                                )
                            }
                            exportBannerMessage = result.fold(
                                onSuccess = { "Đã lưu CSV: ${it.name}" },
                                onFailure = { "Không thể xuất CSV: ${it.message ?: "Lỗi"}" }
                            )
                        }
                    },
                    onShare = onShare,
                    onOpenExternal = onOpenExternal,
                    onShowDocumentInfo = { showDetailsDialog = true },
                    onToggleDarkReader = { isDarkReader = !isDarkReader },
                    onToggleCardView = { isCardView = !isCardView },
                    onToggleCrosshair = { highlightCrosshair = !highlightCrosshair },
                    onToggleHeaderRow = { hasHeaderRow = !hasHeaderRow },
                    onOpenFilter = { showFilterSheet = true },
                    onResetFilter = { filterConfig = ExcelColumnFilterConfig() },
                    onDismiss = { showAllToolsSheet = false }
                )
            }

            if (showDetailsDialog) {
                FileDetailsDialog(
                    item = item,
                    onDismiss = { showDetailsDialog = false }
                )
            }
        }
    }
}
