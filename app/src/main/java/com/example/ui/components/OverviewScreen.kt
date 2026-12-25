package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CategoryCounts
import com.example.model.FileItem
import com.example.model.QuickFilter
import com.example.model.StorageSummary
import com.example.ui.theme.CategoryApkColor
import com.example.ui.theme.CategoryAudioColor
import com.example.ui.theme.CategoryDocumentColor
import com.example.ui.theme.CategoryImageColor
import com.example.ui.theme.CategoryVideoColor
import com.example.util.Formatters
import java.io.File

@Composable
fun OverviewScreen(
    storageSummary: StorageSummary?,
    categoryCounts: CategoryCounts,
    hasAllFilesPermission: Boolean,
    primaryRootPath: String,
    favorites: List<FileItem>,
    onRequestAllFilesPermission: () -> Unit,
    onOpenStorageTab: () -> Unit,
    onOpenPersonalSpaceTab: () -> Unit,
    onOpenCategoryTab: (QuickFilter) -> Unit,
    onOpenDirectoryTab: (String, String) -> Unit,
    onOpenRecycleBinTab: () -> Unit,
    onOpenAnalyzerTab: () -> Unit,
    onOpenCleanerTab: () -> Unit,
    onCreateNoteClick: () -> Unit,
    onOpenAppearanceSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var toolsExpanded by rememberSaveable { mutableStateOf(true) }
    var bookmarksExpanded by rememberSaveable { mutableStateOf(true) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "top_category_strip") {
                TopCategoryCounterStrip(
                    counts = categoryCounts,
                    onCategoryClick = onOpenCategoryTab
                )
            }

            item(key = "storage_bar_card") {
                EsStyleStorageCard(
                    summary = storageSummary,
                    hasAllFilesPermission = hasAllFilesPermission,
                    onClick = onOpenStorageTab
                )
            }

            if (!hasAllFilesPermission) {
                item(key = "permission_prompt_card") {
                    PermissionSetupCard(
                        onGrantClick = onRequestAllFilesPermission,
                        onPersonalSpaceClick = onOpenPersonalSpaceTab
                    )
                }
            }

            item(key = "tools_section_card") {
                CollapsibleSectionCard(
                    title = "Công cụ",
                    expanded = toolsExpanded,
                    onToggleExpand = { toolsExpanded = !toolsExpanded }
                ) {
                    val tools = listOf(
                        ToolActionItem(
                            icon = Icons.Filled.CleaningServices,
                            label = "Cleaner",
                            tint = CategoryImageColor,
                            onClick = onOpenCleanerTab
                        ),
                        ToolActionItem(
                            icon = Icons.Filled.Analytics,
                            label = "Phân tích bộ nhớ",
                            tint = MaterialTheme.colorScheme.primary,
                            onClick = onOpenAnalyzerTab
                        ),
                        ToolActionItem(
                            icon = Icons.Filled.DeleteOutline,
                            label = "Recycle Bin",
                            tint = CategoryAudioColor,
                            onClick = onOpenRecycleBinTab
                        ),
                        ToolActionItem(
                            icon = Icons.Filled.Android,
                            label = "Trình quản lý APP",
                            tint = CategoryApkColor,
                            onClick = { onOpenCategoryTab(QuickFilter.APPS) }
                        ),
                        ToolActionItem(
                            icon = Icons.Filled.FolderSpecial,
                            label = "Kho cá nhân",
                            tint = CategoryDocumentColor,
                            onClick = onOpenPersonalSpaceTab
                        ),
                        ToolActionItem(
                            icon = Icons.Filled.Palette,
                            label = "Giao diện & Nền",
                            tint = MaterialTheme.colorScheme.tertiary,
                            onClick = onOpenAppearanceSettings
                        )
                    )
                    ToolGrid(items = tools, columns = 3)
                }
            }

            item(key = "bookmarks_section_card") {
                CollapsibleSectionCard(
                    title = "Dấu trang",
                    expanded = bookmarksExpanded,
                    onToggleExpand = { bookmarksExpanded = !bookmarksExpanded }
                ) {
                    val builtInBookmarks = buildList {
                        add(
                            ToolActionItem(
                                icon = Icons.Filled.Download,
                                label = "Tải xuống",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                onClick = {
                                    val dl = File(primaryRootPath, "Download")
                                    if (dl.exists()) {
                                        onOpenDirectoryTab(dl.absolutePath, "Download")
                                    } else {
                                        onOpenStorageTab()
                                    }
                                }
                            )
                        )
                        add(
                            ToolActionItem(
                                icon = Icons.Filled.Description,
                                label = "Sách",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                onClick = { onOpenCategoryTab(QuickFilter.DOCUMENTS) }
                            )
                        )
                        add(
                            ToolActionItem(
                                icon = Icons.Filled.Movie,
                                label = "Phim",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                onClick = { onOpenCategoryTab(QuickFilter.VIDEOS) }
                            )
                        )
                        add(
                            ToolActionItem(
                                icon = Icons.Filled.Android,
                                label = "APP",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                onClick = { onOpenCategoryTab(QuickFilter.APPS) }
                            )
                        )
                        add(
                            ToolActionItem(
                                icon = Icons.Filled.MusicNote,
                                label = "Nhạc",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                onClick = { onOpenCategoryTab(QuickFilter.AUDIO) }
                            )
                        )
                        add(
                            ToolActionItem(
                                icon = Icons.Filled.PhotoLibrary,
                                label = "Hình",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                onClick = { onOpenCategoryTab(QuickFilter.IMAGES) }
                            )
                        )
                        add(
                            ToolActionItem(
                                icon = Icons.Filled.FolderZip,
                                label = "Archives",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                onClick = { onOpenCategoryTab(QuickFilter.ARCHIVES) }
                            )
                        )
                        favorites.forEach { fav ->
                            add(
                                ToolActionItem(
                                    icon = Icons.Filled.Star,
                                    label = fav.name,
                                    tint = CategoryDocumentColor,
                                    onClick = {
                                        if (fav.isDirectory) {
                                            onOpenDirectoryTab(fav.path, fav.name)
                                        } else {
                                            val parent = File(fav.path).parentFile
                                            if (parent != null) {
                                                onOpenDirectoryTab(parent.absolutePath, parent.name)
                                            }
                                        }
                                    }
                                )
                            )
                        }
                    }
                    ToolGrid(items = builtInBookmarks, columns = 3)
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(72.dp))
            }
        }
    }
}

@Composable
private fun TopCategoryCounterStrip(
    counts: CategoryCounts,
    onCategoryClick: (QuickFilter) -> Unit
) {
    val entries = listOf(
        QuickFilter.IMAGES to counts.images,
        QuickFilter.AUDIO to counts.audio,
        QuickFilter.VIDEOS to counts.videos,
        QuickFilter.DOCUMENTS to counts.books,
        QuickFilter.APPS to counts.apps
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            entries.forEach { (filter, count) ->
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onCategoryClick(filter) }
                        .padding(vertical = 4.dp)
                        .testTag("home_cat_${filter.name.lowercase()}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MinimalCategoryLineIcon(
                        filter = filter,
                        contentDescriptionText = filter.labelVi,
                        size = 34.dp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = filter.labelVi,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Text(
                        text = if (counts.isScanning && count == 0) "..." else count.toString(),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun EsStyleStorageCard(
    summary: StorageSummary?,
    hasAllFilesPermission: Boolean,
    onClick: () -> Unit
) {
    val progress by animateFloatAsState(
        targetValue = summary?.usedFraction ?: 0f,
        animationSpec = spring(stiffness = 220f),
        label = "storage_bar_progress"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("hero_browse_storage_button"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .border(2.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.SdStorage,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(24.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = summary?.rootLabel?.ifBlank { "Local Data" } ?: "Local Data",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${Formatters.formatFileSize(summary?.usedBytes ?: 0L)}/${
                            Formatters.formatFileSize(summary?.totalBytes ?: 0L)
                        }",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f),
                    strokeCap = StrokeCap.Round
                )
            }
        }
    }
}

@Composable
private fun PermissionSetupCard(
    onGrantClick: () -> Unit,
    onPersonalSpaceClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.LockOpen,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Cấp quyền quản lý toàn bộ bộ nhớ",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "Cho phép MANAGE_EXTERNAL_STORAGE để mở tab Nội bộ với toàn bộ thư mục Download, DCIM, Documents.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onGrantClick,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("grant_storage_permission_button")
                ) {
                    Text("Cấp quyền ngay", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onPersonalSpaceClick,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("open_personal_space_button")
                ) {
                    Text("Kho riêng")
                }
            }
        }
    }
}

@Composable
private fun CollapsibleSectionCard(
    title: String,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Icon(
                    imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (expanded) "Thu gọn" else "Mở rộng",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Box(modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 12.dp)) {
                    content()
                }
            }
        }
    }
}

private data class ToolActionItem(
    val icon: ImageVector,
    val label: String,
    val tint: Color,
    val onClick: () -> Unit
)

@Composable
private fun ToolGrid(
    items: List<ToolActionItem>,
    columns: Int
) {
    val rows = items.chunked(columns)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowItems.forEach { tool ->
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = tool.onClick)
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = tool.icon,
                            contentDescription = tool.label,
                            tint = tool.tint,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = tool.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            modifier = Modifier
                                .weight(1f)
                                .basicMarquee(
                                    iterations = Int.MAX_VALUE,
                                    initialDelayMillis = 1200,
                                    repeatDelayMillis = 1800,
                                    velocity = 28.dp
                                )
                        )
                    }
                }
                repeat(columns - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
