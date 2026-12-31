package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.QuickFilter
import com.example.model.SearchFilterConfig
import com.example.model.TabKind
import com.example.model.WorkspaceTab
import com.example.ui.components.AdvancedSearchFilterBar
import com.example.util.Formatters
import com.example.util.SelectionRangeUtils
import com.example.viewmodel.SelectionUiState
import com.example.viewmodel.WorkspaceUiState

@Composable
internal fun EsStyleTopWorkspaceHeader(
    workspaceState: WorkspaceUiState,
    selectionState: SelectionUiState,
    canUseDualPane: Boolean,
    onOpenDrawer: () -> Unit,
    onSelectTab: (Int) -> Unit,
    onCloseCurrentTab: () -> Unit,
    onOpenTabSwitcher: () -> Unit,
    onToggleDualPane: () -> Unit,
    onBreadcrumbClick: (String) -> Unit,
    onCloseSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onRefreshSearchDirect: () -> Unit,
    onUpdateSearchFilter: (SearchFilterConfig) -> Unit,
    onClearSearchFilters: () -> Unit,
    onClearSelection: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onTriggerRangeSelect: () -> Unit
) {
    val activeTab = workspaceState.activeTab
    val tabStripState = rememberLazyListState()

    LaunchedEffect(workspaceState.activeTabIndex, workspaceState.tabs.size) {
        if (workspaceState.tabs.isNotEmpty()) {
            val target = workspaceState.activeTabIndex.coerceIn(0, workspaceState.tabs.lastIndex)
            tabStripState.animateScrollToItem(target)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (selectionState.isSelectionMode) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.96f * com.example.ui.theme.LocalPanelOpacity.current)
                }
            )
            .statusBarsPadding()
    ) {
        if (!selectionState.isSelectionMode) {
            LazyRow(
                state = tabStripState,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                contentPadding = PaddingValues(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                itemsIndexed(workspaceState.tabs, key = { _, tab -> tab.id }) { index, tab ->
                    val isActive = index == workspaceState.activeTabIndex
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isActive) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                } else {
                                    Color.Transparent
                                }
                            )
                            .clickable { onSelectTab(index) }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .testTag("top_tab_pill_$index"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = tabSmallIcon(tab),
                            contentDescription = tab.title,
                            tint = if (isActive) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                            },
                            modifier = Modifier.size(16.dp)
                        )
                        if (isActive) {
                            Text(
                                text = tab.title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        when {
            selectionState.isSelectionMode -> {
                val visiblePaths = activeTab.displayedItems.map { it.path }
                val totalVisible = visiblePaths.size
                val allSelected = SelectionRangeUtils.isAllVisibleSelected(
                    visiblePaths = visiblePaths,
                    currentSelected = selectionState.selectedPaths
                )
                val barContentColor = MaterialTheme.colorScheme.onPrimary

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onClearSelection,
                        modifier = Modifier.testTag("selection_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.action_clear_selection),
                            tint = barContentColor
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp)
                    ) {
                        Text(
                            text = "${selectionState.selectedPaths.size}/$totalVisible",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = barContentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("selection_count_text")
                        )
                        if (selectionState.isRangeSelectMode) {
                            Text(
                                text = if (selectionState.rangeAnchorPath != null) {
                                    "Chạm tệp đích để chọn đoạn"
                                } else {
                                    "Chạm tệp đầu & cuối để chọn đoạn"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = barContentColor.copy(alpha = 0.88f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    val toggleAllDescription = if (allSelected) {
                        "Bỏ chọn tất cả"
                    } else {
                        stringResource(R.string.action_select_all)
                    }
                    IconButton(
                        onClick = onToggleSelectAll,
                        modifier = Modifier
                            .semantics { contentDescription = toggleAllDescription }
                            .testTag("selection_toggle_all_button")
                    ) {
                        SelectionToggleAllIcon(
                            allSelected = allSelected,
                            tint = barContentColor,
                            checkCutoutColor = MaterialTheme.colorScheme.primary
                        )
                    }

                    IconButton(
                        onClick = onTriggerRangeSelect,
                        modifier = Modifier
                            .semantics { contentDescription = "Chọn theo đoạn" }
                            .testTag("selection_range_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (selectionState.isRangeSelectMode) {
                                        barContentColor.copy(alpha = 0.24f)
                                    } else {
                                        Color.Transparent
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            RangeSelectIcon(tint = barContentColor)
                        }
                    }
                }
            }

            activeTab.isSearchActive -> {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onCloseSearch) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        TextField(
                            value = activeTab.searchQuery,
                            onValueChange = onSearchQueryChange,
                            placeholder = {
                                Text(
                                    text = if (activeTab.searchFilter.searchInContent) {
                                        "Tìm tên hoặc nội dung tệp..."
                                    } else {
                                        "Tìm kiếm trong ${activeTab.title}..."
                                    },
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            singleLine = true,
                            colors = TextFieldDefaults.colors(
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                                cursorColor = MaterialTheme.colorScheme.primary,
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("search_text_field")
                        )
                        if (activeTab.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.action_close),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        IconButton(
                            onClick = onRefreshSearchDirect,
                            modifier = Modifier.testTag("search_direct_refresh_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.action_refresh_search_direct),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    AdvancedSearchFilterBar(
                        config = activeTab.searchFilter,
                        onUpdateConfig = onUpdateSearchFilter,
                        onClearFilters = onClearSearchFilters
                    )
                }
            }

            else -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onOpenDrawer,
                        modifier = Modifier.testTag("top_bar_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Menu,
                            contentDescription = "Menu",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (activeTab.kind == TabKind.DIRECTORY && activeTab.currentPath.isNotBlank()) {
                            val segments = remember(activeTab.currentPath, activeTab.rootPath, activeTab.rootLabel) {
                                Formatters.buildBreadcrumbs(
                                    currentPath = activeTab.currentPath,
                                    rootPath = activeTab.rootPath,
                                    rootLabel = activeTab.rootLabel
                                )
                            }
                            val breadcrumbState = rememberLazyListState()
                            LaunchedEffect(segments.size, activeTab.currentPath) {
                                if (segments.isNotEmpty()) {
                                    breadcrumbState.animateScrollToItem(segments.lastIndex)
                                }
                            }
                            LazyRow(
                                state = breadcrumbState,
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                itemsIndexed(
                                    items = segments,
                                    key = { _, segment -> segment.fullPath }
                                ) { index, segment ->
                                    val isLast = index == segments.lastIndex
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { onBreadcrumbClick(segment.fullPath) }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = segment.label,
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Normal
                                            ),
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (!isLast) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        } else {
                            val headerTitle = if (activeTab.supportsFolderGrouping && activeTab.selectedFolderGroupPath == null) {
                                "${activeTab.rootLabel} • ${activeTab.title}"
                            } else {
                                activeTab.title
                            }
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = headerTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (canUseDualPane) {
                        IconButton(
                            onClick = onToggleDualPane,
                            modifier = Modifier.testTag("dual_pane_toggle_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ViewColumn,
                                contentDescription = stringResource(R.string.action_dual_pane),
                                tint = if (workspaceState.isDualPaneEnabled) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }

                    if (activeTab.isClosable) {
                        IconButton(
                            onClick = onCloseCurrentTab,
                            modifier = Modifier.testTag("top_bar_close_tab_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_close),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    } else {
                        IconButton(
                            onClick = onOpenTabSwitcher,
                            modifier = Modifier.testTag("top_bar_windows_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Tab,
                                contentDescription = stringResource(R.string.action_windows),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }
}

internal fun tabSmallIcon(tab: WorkspaceTab): ImageVector = when (tab.kind) {
    TabKind.HOMEPAGE -> Icons.Filled.Home
    TabKind.DIRECTORY -> Icons.Filled.SdStorage
    TabKind.RECYCLE_BIN -> Icons.Filled.Delete
    TabKind.ANALYZER -> Icons.Filled.Analytics
    TabKind.CLEANER -> Icons.Filled.CleaningServices
    TabKind.VIEW_ON_PC -> Icons.Filled.Computer
    TabKind.CLOUD_DRIVE -> Icons.Filled.Cloud
    TabKind.APP_MANAGER -> Icons.Filled.Android
    TabKind.CATEGORY -> when (tab.quickFilter) {
        QuickFilter.IMAGES -> Icons.Filled.Image
        QuickFilter.AUDIO -> Icons.Filled.MusicNote
        QuickFilter.VIDEOS -> Icons.Filled.Movie
        QuickFilter.DOCUMENTS -> Icons.Filled.Description
        QuickFilter.APPS -> Icons.Filled.Android
        QuickFilter.ARCHIVES -> Icons.Filled.FolderZip
        else -> Icons.Filled.Folder
    }
}

@Composable
internal fun SelectionToggleAllIcon(
    allSelected: Boolean,
    tint: Color,
    checkCutoutColor: Color
) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val strokePx = 2.dp.toPx()
        val inset = strokePx / 2f
        val rectSize = Size(size.width - strokePx, size.height - strokePx)
        val corner = CornerRadius(3.5.dp.toPx(), 3.5.dp.toPx())
        if (allSelected) {
            drawRoundRect(
                color = tint,
                topLeft = Offset(inset, inset),
                size = rectSize,
                cornerRadius = corner
            )
        } else {
            drawRoundRect(
                color = tint,
                topLeft = Offset(inset, inset),
                size = rectSize,
                cornerRadius = corner,
                style = Stroke(width = strokePx)
            )
        }
        val checkPath = Path().apply {
            moveTo(size.width * 0.27f, size.height * 0.52f)
            lineTo(size.width * 0.44f, size.height * 0.69f)
            lineTo(size.width * 0.74f, size.height * 0.34f)
        }
        drawPath(
            path = checkPath,
            color = if (allSelected) checkCutoutColor else tint,
            style = Stroke(
                width = 2.1.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

@Composable
internal fun RangeSelectIcon(tint: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val strokePx = 1.9.dp.toPx()
        val inset = strokePx / 2f
        val dash = 3.2.dp.toPx()
        val gap = 2.6.dp.toPx()
        drawRoundRect(
            color = tint,
            topLeft = Offset(inset, inset),
            size = Size(size.width - strokePx, size.height - strokePx),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            style = Stroke(
                width = strokePx,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, gap), 0f)
            )
        )
        val cy = size.height * 0.5f
        val leftX = size.width * 0.24f
        val rightX = size.width * 0.76f
        val head = size.width * 0.14f
        val arrowPath = Path().apply {
            moveTo(leftX, cy)
            lineTo(rightX, cy)
            moveTo(leftX + head, cy - head)
            lineTo(leftX, cy)
            lineTo(leftX + head, cy + head)
            moveTo(rightX - head, cy - head)
            lineTo(rightX, cy)
            lineTo(rightX - head, cy + head)
        }
        drawPath(
            path = arrowPath,
            color = tint,
            style = Stroke(
                width = 1.9.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}
