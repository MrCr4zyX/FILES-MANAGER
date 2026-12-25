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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import com.example.util.DocumentParsers
import com.example.util.Formatters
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
    var isSearchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var matchCursor by remember { mutableIntStateOf(0) }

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

    val matchingCells = remember(activeSheet, searchQuery) {
        val sheet = activeSheet ?: return@remember emptyList<Pair<Int, Int>>()
        val q = searchQuery.trim()
        if (q.isEmpty()) return@remember emptyList()
        val matches = mutableListOf<Pair<Int, Int>>()
        sheet.rows.forEachIndexed { rIdx, row ->
            row.forEachIndexed { cIdx, value ->
                if (value.contains(q, ignoreCase = true)) {
                    matches.add(rIdx to cIdx)
                }
            }
        }
        matches
    }

    LaunchedEffect(matchingCells) {
        matchCursor = 0
        matchingCells.firstOrNull()?.let { (r, c) ->
            selectedCell = r to c
            listState.animateScrollToItem(r)
        }
    }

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
                        "${workbook?.sheets?.size ?: 1} trang tính • ${activeSheet.rows.size} dòng • ${Formatters.formatFileSize(item.sizeBytes)}"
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
                    onClick = { highlightCrosshair = !highlightCrosshair },
                    modifier = Modifier.testTag("excel_crosshair_toggle")
                ) {
                    Icon(
                        imageVector = Icons.Filled.GridOn,
                        contentDescription = if (highlightCrosshair) "Tắt làm sáng hàng & cột" else "Bật làm sáng hàng & cột",
                        tint = if (highlightCrosshair) Color(0xFFFBC02D) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = {
                        isSearchVisible = !isSearchVisible
                        if (!isSearchVisible) searchQuery = ""
                    },
                    modifier = Modifier.testTag("excel_search_toggle")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = "Tìm ô dữ liệu",
                        tint = if (isSearchVisible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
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
                                scope.launch { listState.animateScrollToItem(r) }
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

            HorizontalDivider()

            // Formula / Selected Cell Inspector Bar
            if (activeSheet != null && activeSheet.rows.isNotEmpty()) {
                val (selRow, selCol) = selectedCell ?: (0 to 0)
                val cellRef = "${DocumentParsers.columnIndexToName(selCol)}${selRow + 1}"
                val cellText = activeSheet.rows.getOrNull(selRow)?.getOrNull(selCol).orEmpty()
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

            // Spreadsheet Grid Area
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
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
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
                                            Text(
                                                text = DocumentParsers.columnIndexToName(colIdx),
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = if (isColHighlighted && !isDarkSurface) Color(0xFF1F2937) else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }

                            // Data Rows
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.weight(1f)
                            ) {
                                itemsIndexed(activeSheet.rows) { rowIdx, row ->
                                    val isRowHighlighted = highlightCrosshair && selectedRowIdx == rowIdx
                                    val rowBg = when {
                                        isRowHighlighted -> pastelYellowBand
                                        rowIdx == 0 -> firstRowBg
                                        rowIdx % 2 == 1 -> zebraBg
                                        else -> Color.Transparent
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(rowBg)
                                    ) {
                                        // Sticky Row Number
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
                                                    selectedCell = rowIdx to (selectedColIdx ?: 0)
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = (rowIdx + 1).toString(),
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
                                                val isSelected = selectedCell == (rowIdx to colIdx)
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
                                                        .clickable { selectedCell = rowIdx to colIdx }
                                                        .padding(horizontal = 8.dp, vertical = 7.dp),
                                                    contentAlignment = Alignment.CenterStart
                                                ) {
                                                    Text(
                                                        text = value.ifEmpty { " " },
                                                        style = MaterialTheme.typography.bodySmall.copy(
                                                            fontWeight = if (rowIdx == 0 || isSelected) FontWeight.SemiBold else FontWeight.Normal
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

            // Bottom Sheet Tabs Bar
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
        }
    }
}
