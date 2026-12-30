@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.CleanerItem
import com.example.model.DuplicateCluster
import com.example.model.DuplicateKeepRule
import com.example.model.DuplicateMediaFilter
import com.example.model.DuplicateSortOption
import com.example.ui.theme.CategoryApkColor
import com.example.ui.theme.CategoryCodeColor
import com.example.ui.theme.readableAccentText
import com.example.util.DuplicateAnalyzerUtils
import com.example.util.Formatters
import java.util.Locale

@Composable
fun DuplicateAnalyzerPane(
    clusters: List<DuplicateCluster>,
    onDeleteItems: (paths: Collection<String>, permanent: Boolean) -> Unit,
    onOpenPath: (String) -> Unit
) {
    var activeRule by remember { mutableStateOf(DuplicateKeepRule.OLDEST) }
    var mediaFilter by remember { mutableStateOf(DuplicateMediaFilter.ALL) }
    var sortOption by remember { mutableStateOf(DuplicateSortOption.RECLAIMABLE_DESC) }
    var searchQuery by remember { mutableStateOf("") }
    val allItemsByPath = remember(clusters) {
        buildMap<String, CleanerItem> {
            clusters.forEach { cluster ->
                cluster.items.forEach { put(it.path, it) }
            }
        }
    }
    var protectedPaths by remember { mutableStateOf(emptySet<String>()) }
    var selectedPaths by remember {
        mutableStateOf(
            DuplicateAnalyzerUtils.computeAutoSelectedPaths(
                clusters = clusters,
                rule = activeRule,
                protectedPaths = emptySet()
            )
        )
    }
    var lastAutoRule by remember { mutableStateOf(activeRule) }
    var wasEmptyClusters by remember { mutableStateOf(clusters.isEmpty()) }

    // Preserve locks & manual selections on surviving files when clusters are pruned after deletion.
    LaunchedEffect(allItemsByPath, activeRule) {
        val survivingProtected = protectedPaths.filterTo(LinkedHashSet()) { it in allItemsByPath }
        if (survivingProtected != protectedPaths) {
            protectedPaths = survivingProtected
        }
        val shouldAutoSelect = activeRule != lastAutoRule || (wasEmptyClusters && clusters.isNotEmpty())
        lastAutoRule = activeRule
        wasEmptyClusters = clusters.isEmpty()
        selectedPaths = if (shouldAutoSelect) {
            DuplicateAnalyzerUtils.computeAutoSelectedPaths(
                clusters = clusters,
                rule = activeRule,
                protectedPaths = survivingProtected
            )
        } else {
            selectedPaths.filterTo(LinkedHashSet()) { it in allItemsByPath && it !in survivingProtected }
        }
    }

    var showRuleMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showSearchField by remember { mutableStateOf(false) }
    var showConfirmDelete by remember { mutableStateOf(false) }
    var deletePermanently by remember { mutableStateOf(false) }
    var compareCluster by remember { mutableStateOf<DuplicateCluster?>(null) }

    val filteredClusters = remember(clusters, mediaFilter, searchQuery, sortOption) {
        DuplicateAnalyzerUtils.filterAndSortClusters(
            clusters = clusters,
            mediaFilter = mediaFilter,
            query = searchQuery,
            sortOption = sortOption
        )
    }
    val selectedBytes = remember(selectedPaths, allItemsByPath) {
        selectedPaths.sumOf { allItemsByPath[it]?.sizeBytes ?: 0L }
    }
    val totalReclaimable = remember(filteredClusters) {
        filteredClusters.sumOf { it.reclaimableBytes }
    }

    val isLightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val accentBlue = readableAccentText(CategoryCodeColor, isLightSurface)
    val accentGreen = readableAccentText(CategoryApkColor, isLightSurface)

    Column(modifier = Modifier.fillMaxSize()) {
        // Compact Controls Header (maximizes vertical space for duplicate cards)
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${filteredClusters.size} nhóm • Dư ${Formatters.formatFileSize(totalReclaimable)}",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            if (showSearchField) {
                                searchQuery = ""
                                showSearchField = false
                            } else {
                                showSearchField = true
                            }
                        }
                    ) {
                        Icon(
                            imageVector = if (showSearchField) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = if (showSearchField) "Đóng tìm kiếm" else "Tìm kiếm tệp trùng",
                            tint = if (showSearchField || searchQuery.isNotEmpty()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    TextButton(
                        onClick = {
                            selectedPaths = if (selectedPaths.isNotEmpty()) {
                                emptySet()
                            } else {
                                DuplicateAnalyzerUtils.computeAutoSelectedPaths(
                                    clusters = filteredClusters,
                                    rule = activeRule,
                                    protectedPaths = protectedPaths
                                )
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (selectedPaths.isNotEmpty()) "Bỏ chọn" else "Chọn tự động",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1
                        )
                    }
                }

                // Compact Media Filter Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DuplicateMediaFilter.entries.forEach { filter ->
                        val isSelected = mediaFilter == filter
                        val chipShape = RoundedCornerShape(8.dp)
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(chipShape)
                                .background(
                                    if (isSelected) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                    }
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = chipShape
                                )
                                .clickable { mediaFilter = filter }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                .testTag("dup_filter_${filter.name.lowercase(Locale.ROOT)}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = filter.labelVi,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = showSearchField || searchQuery.isNotEmpty()) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Tìm tên tệp, thư mục, SHA-256...") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Xóa tìm kiếm")
                                }
                            }
                        } else {
                            null
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dup_search_input")
                    )
                }

                // Slim Rule & Sort Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(modifier = Modifier.weight(1.2f)) {
                        val ruleShape = RoundedCornerShape(8.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(ruleShape)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, ruleShape)
                                .clickable { showRuleMenu = true }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .testTag("dup_keep_rule_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = activeRule.labelVi,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        DropdownMenu(
                            expanded = showRuleMenu,
                            onDismissRequest = { showRuleMenu = false },
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            DuplicateKeepRule.entries.forEach { rule ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = rule.labelVi,
                                            color = if (rule == activeRule) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            fontWeight = if (rule == activeRule) FontWeight.SemiBold else FontWeight.Normal
                                        )
                                    },
                                    trailingIcon = if (rule == activeRule) {
                                        {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        showRuleMenu = false
                                        activeRule = rule
                                        selectedPaths = DuplicateAnalyzerUtils.computeAutoSelectedPaths(
                                            clusters = clusters,
                                            rule = rule,
                                            protectedPaths = protectedPaths
                                        )
                                    }
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        val sortShape = RoundedCornerShape(8.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(sortShape)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, sortShape)
                                .clickable { showSortMenu = true }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .testTag("dup_sort_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = sortOption.labelVi,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            DuplicateSortOption.entries.forEach { opt ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = opt.labelVi,
                                            color = if (opt == sortOption) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            fontWeight = if (opt == sortOption) FontWeight.SemiBold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        showSortMenu = false
                                        sortOption = opt
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (filteredClusters.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                EmptyDirectoryState(
                    title = "Không tìm thấy tệp trùng lặp",
                    subtitle = if (clusters.isEmpty()) {
                        "Bộ nhớ hiện sạch sẽ — không phát hiện bản sao trùng 100% nội dung (hỗ trợ cả tệp lớn > 50 MB)."
                    } else {
                        "Hãy thử xóa từ khóa tìm kiếm hoặc chọn bộ lọc loại tệp khác."
                    }
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("dup_analyzer_clusters_list"),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(
                    items = filteredClusters,
                    key = { _, cluster -> cluster.id }
                ) { index, cluster ->
                    val recommendedKeeper = remember(cluster, activeRule) {
                        DuplicateAnalyzerUtils.chooseKeeper(cluster.items, activeRule)
                    }
                    DuplicateClusterCard(
                        index = index,
                        cluster = cluster,
                        keeperPath = recommendedKeeper.path,
                        selectedPaths = selectedPaths,
                        protectedPaths = protectedPaths,
                        accentBlue = accentBlue,
                        accentGreen = accentGreen,
                        onToggleItem = { path ->
                            if (path in protectedPaths) return@DuplicateClusterCard
                            selectedPaths = if (path in selectedPaths) {
                                selectedPaths - path
                            } else {
                                selectedPaths + path
                            }
                        },
                        onToggleProtect = { path ->
                            val nowProtected = path !in protectedPaths
                            protectedPaths = if (nowProtected) protectedPaths + path else protectedPaths - path
                            if (nowProtected) {
                                selectedPaths = selectedPaths - path
                            }
                        },
                        onCompare = { compareCluster = cluster },
                        onOpenPath = onOpenPath
                    )
                }
            }
        }

        // Safe bottom action bar
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            ResponsiveActionGroup(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), minItemWidth = 136.dp) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (selectedPaths.isEmpty()) "Chưa chọn bản sao" else "Đã chọn ${selectedPaths.size} bản sao",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        softWrap = true
                    )
                    Text(
                        text = "Giải phóng: ${Formatters.formatFileSize(selectedBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        softWrap = true
                    )
                }
                Button(
                    onClick = {
                        deletePermanently = false
                        showConfirmDelete = true
                    },
                    enabled = selectedPaths.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("dup_clean_action_button")
                ) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Dọn bản sao", softWrap = true)
                }
            }
        }
    }

    val activeCompare = compareCluster
    if (activeCompare != null) {
        DuplicateSideBySideDialog(
            cluster = activeCompare,
            selectedPaths = selectedPaths,
            protectedPaths = protectedPaths,
            onDismiss = { compareCluster = null },
            onKeepOnly = { keepPath ->
                val nextSelected = selectedPaths.toMutableSet()
                val nextProtected = protectedPaths.toMutableSet()
                activeCompare.items.forEach { item ->
                    if (item.path == keepPath) {
                        nextSelected.remove(item.path)
                        nextProtected.add(item.path)
                    } else if (item.path !in nextProtected) {
                        nextSelected.add(item.path)
                    }
                }
                protectedPaths = nextProtected
                selectedPaths = nextSelected
                compareCluster = null
            }
        )
    }

    if (showConfirmDelete) {
        AlertDialog(
            onDismissRequest = { showConfirmDelete = false },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            title = { Text("Xử lý ${selectedPaths.size} bản sao trùng lặp") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Bạn sắp giải phóng ${Formatters.formatFileSize(selectedBytes)}. Mặc định tệp sẽ được chuyển vào Thùng rác để có thể khôi phục khi cần.",
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { deletePermanently = !deletePermanently },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = deletePermanently,
                            onCheckedChange = { deletePermanently = it }
                        )
                        Text(
                            text = "Xóa vĩnh viễn (không qua Thùng rác)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val toDelete = selectedPaths.toList()
                        showConfirmDelete = false
                        onDeleteItems(toDelete, deletePermanently)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(if (deletePermanently) "Xóa vĩnh viễn" else "Đưa vào Thùng rác")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDelete = false }) {
                    Text("Hủy")
                }
            }
        )
    }
}
