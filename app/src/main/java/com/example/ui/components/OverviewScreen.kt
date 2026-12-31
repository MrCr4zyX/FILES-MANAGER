@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.material.icons.filled.History
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.Canvas
import com.example.model.AnalyzeOverviewBreakdown
import com.example.model.CategoryCounts
import com.example.model.FileCategory
import com.example.model.FileItem
import com.example.model.QuickFilter
import com.example.model.StorageSummary
import com.example.ui.theme.CategoryApkColor
import com.example.ui.theme.CategoryAudioColor
import com.example.ui.theme.CategoryDocumentColor
import com.example.ui.theme.CategoryImageColor
import com.example.ui.theme.CategoryOtherColor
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
    recentFiles: List<FileItem> = emptyList(),
    hasRecordedRecentHistory: Boolean = false,
    onRequestAllFilesPermission: () -> Unit,
    onOpenStorageTab: () -> Unit,
    onOpenPersonalSpaceTab: () -> Unit,
    onOpenCategoryTab: (QuickFilter) -> Unit,
    onOpenDirectoryTab: (String, String) -> Unit,
    onOpenFileOrFolder: (FileItem) -> Unit = { item ->
        if (item.isDirectory) {
            onOpenDirectoryTab(item.path, item.name)
        } else {
            val parent = File(item.path).parentFile
            if (parent != null) onOpenDirectoryTab(parent.absolutePath, parent.name)
        }
    },
    onRemoveBookmark: (String) -> Unit = {},
    onClearRecentHistory: () -> Unit = {},
    onOpenRecycleBinTab: () -> Unit,
    onOpenAnalyzerTab: () -> Unit,
    onOpenCleanerTab: () -> Unit,
    onOpenViewOnPcTab: () -> Unit = {},
    onOpenCloudDriveTab: () -> Unit = {},
    onOpenInstalledAppsTab: () -> Unit,
    onCreateNoteClick: () -> Unit,
    onOpenAppearanceSettings: () -> Unit,
    storageBreakdown: AnalyzeOverviewBreakdown? = null,
    modifier: Modifier = Modifier
) {
    var toolsExpanded by rememberSaveable { mutableStateOf(true) }
    var bookmarksExpanded by rememberSaveable { mutableStateOf(true) }
    var recentExpanded by rememberSaveable { mutableStateOf(true) }
    var isEditingBookmarks by rememberSaveable { mutableStateOf(false) }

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
                    storageBreakdown = storageBreakdown,
                    hasAllFilesPermission = hasAllFilesPermission,
                    onClick = onOpenStorageTab,
                    onAnalyzeClick = onOpenAnalyzerTab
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
                            icon = Icons.Filled.Computer,
                            label = "Xem trên PC",
                            tint = MaterialTheme.colorScheme.primary,
                            onClick = onOpenViewOnPcTab
                        ),
                        ToolActionItem(
                            icon = Icons.Filled.Cloud,
                            label = "Cloud Drive",
                            tint = CategoryVideoColor,
                            onClick = onOpenCloudDriveTab
                        ),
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
                            onClick = onOpenInstalledAppsTab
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
                        ),
                        ToolActionItem(
                            icon = Icons.AutoMirrored.Filled.NoteAdd,
                            label = "Ghi chú",
                            tint = MaterialTheme.colorScheme.primary,
                            onClick = onCreateNoteClick
                        )
                    )
                    ToolGrid(items = tools, columns = 2, showCardStyle = true)
                }
            }

            item(key = "bookmarks_section_card") {
                CollapsibleSectionCard(
                    title = "Bookmarks",
                    expanded = bookmarksExpanded,
                    onToggleExpand = { bookmarksExpanded = !bookmarksExpanded },
                    headerAction = if (favorites.isNotEmpty()) {
                        {
                            TextButton(
                                onClick = { isEditingBookmarks = !isEditingBookmarks },
                                modifier = Modifier.testTag("bookmarks_manage_toggle")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isEditingBookmarks) "Xong" else "Quản lý",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    } else {
                        null
                    }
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
                                label = QuickFilter.APPS.labelVi,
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
                                    removable = isEditingBookmarks,
                                    onRemove = { onRemoveBookmark(fav.path) },
                                    onClick = { onOpenFileOrFolder(fav) }
                                )
                            )
                        }
                    }
                    ToolGrid(
                        items = builtInBookmarks,
                        columns = 2,
                        showCardStyle = true,
                        wrapLabel = true
                    )
                }
            }

            item(key = "recent_files_section_card") {
                CollapsibleSectionCard(
                    title = if (recentFiles.isNotEmpty()) "Tệp gần đây (${recentFiles.size})" else "Tệp gần đây",
                    expanded = recentExpanded,
                    onToggleExpand = { recentExpanded = !recentExpanded },
                    headerAction = if (recentFiles.isNotEmpty()) {
                        {
                            TextButton(
                                onClick = onClearRecentHistory,
                                modifier = Modifier.testTag("recent_files_clear_button")
                            ) {
                                Text("Xóa lịch sử", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    } else {
                        null
                    },
                    cardTag = "recent_files_section_card"
                ) {
                    if (recentFiles.isNotEmpty()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) {
                            items(recentFiles, key = { it.path }) { item ->
                                RecentFileChipCard(
                                    item = item,
                                    onClick = { onOpenFileOrFolder(item) }
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f * com.example.ui.theme.LocalPanelOpacity.current)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (hasRecordedRecentHistory) "Chưa có tệp gần đây khả dụng" else "Chưa có lịch sử mở tệp",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Ảnh, video hoặc tài liệu vừa mở sẽ xuất hiện tại đây.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(72.dp))
            }
        }
    }
}

@Composable
private fun RecentFileChipCard(
    item: FileItem,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val imageRequest = remember(item.path, item.lastModified) {
        if (item.isImagePreviewable) {
            ImageRequest.Builder(context)
                .data(File(item.path))
                .size(120, 120)
                .crossfade(!item.isGifImage)
                .build()
        } else {
            null
        }
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f * com.example.ui.theme.LocalPanelOpacity.current),
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        modifier = Modifier
            .width(164.dp)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("recent_file_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                if (imageRequest != null) {
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    val (icon, tint) = when (item.category) {
                        FileCategory.VIDEO -> Icons.Filled.Movie to CategoryVideoColor
                        FileCategory.AUDIO -> Icons.Filled.AudioFile to CategoryAudioColor
                        FileCategory.DOCUMENT -> Icons.Filled.Description to CategoryDocumentColor
                        FileCategory.ARCHIVE -> Icons.Filled.FolderZip to Color(0xFFF59E0B)
                        FileCategory.CODE -> Icons.Filled.Code to MaterialTheme.colorScheme.primary
                        FileCategory.APK -> Icons.Filled.Android to CategoryApkColor
                        else -> Icons.AutoMirrored.Filled.InsertDriveFile to MaterialTheme.colorScheme.primary
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = Formatters.formatFileSize(item.sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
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
        modifier = Modifier.fillMaxWidth().frostedGlass(RoundedCornerShape(14.dp)),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f * com.example.ui.theme.LocalPanelOpacity.current),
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
                        softWrap = true,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Text(
                        text = if (counts.isScanning && count == 0) "..." else count.toString(),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        softWrap = true,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun EsStyleStorageCard(
    summary: StorageSummary?,
    storageBreakdown: AnalyzeOverviewBreakdown?,
    hasAllFilesPermission: Boolean,
    onClick: () -> Unit,
    onAnalyzeClick: () -> Unit
) {
    val progress by animateFloatAsState(
        targetValue = summary?.usedFraction ?: 0f,
        animationSpec = spring(stiffness = 220f),
        label = "storage_bar_progress"
    )
    val segments = remember(storageBreakdown, summary) {
        val total = storageBreakdown?.totalStorageBytes?.takeIf { it > 0L } ?: summary?.totalBytes ?: 0L
        if (storageBreakdown == null || total <= 0L) {
            emptyList()
        } else {
            listOf(
                Triple("Ảnh", storageBreakdown.imagesBytes, CategoryImageColor),
                Triple("Video", storageBreakdown.videosBytes, CategoryVideoColor),
                Triple("Nhạc", storageBreakdown.audioBytes, CategoryAudioColor),
                Triple("Tài liệu", storageBreakdown.documentsBytes, CategoryDocumentColor),
                Triple("APK", storageBreakdown.appsBytes, CategoryApkColor),
                Triple("Khác", storageBreakdown.othersBytes, CategoryOtherColor)
            ).filter { it.second > 0L }.map { (label, bytes, color) ->
                Triple(label, (bytes.toFloat() / total.toFloat()).coerceIn(0f, 1f), color)
            }
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("hero_browse_storage_button")
            .frostedGlass(RoundedCornerShape(14.dp)),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f * com.example.ui.theme.LocalPanelOpacity.current),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = summary?.rootLabel?.ifBlank { "Local Data" } ?: "Local Data",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${Formatters.formatFileSize(summary?.usedBytes ?: 0L)}/${
                                Formatters.formatFileSize(summary?.totalBytes ?: 0L)
                            }",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (segments.isNotEmpty()) {
                        val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                        ) {
                            drawRoundRect(
                                color = trackColor,
                                cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                            )
                            var cursorX = 0f
                            segments.forEach { (_, fraction, segColor) ->
                                val segW = (size.width * fraction).coerceAtLeast(2.dp.toPx())
                                val clampedW = segW.coerceAtMost((size.width - cursorX).coerceAtLeast(0f))
                                if (clampedW > 0f) {
                                    drawRect(
                                        color = segColor,
                                        topLeft = Offset(cursorX, 0f),
                                        size = Size(clampedW, size.height)
                                    )
                                    cursorX += clampedW
                                }
                            }
                        }
                    } else {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f),
                            strokeCap = StrokeCap.Round
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (segments.isNotEmpty()) {
                    Row(
                        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        segments.forEach { (label, _, segColor) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(segColor)
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                } else {
                    if (hasAllFilesPermission) {
                        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                    } else {
                        Text(
                            text = "Cấp quyền để xem đầy đủ",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onAnalyzeClick)
                        .testTag("overview_storage_analyze_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Analytics,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Phân tích",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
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
            ResponsiveActionGroup(minItemWidth = 120.dp) {
                Button(
                    onClick = onGrantClick,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("grant_storage_permission_button")
                ) {
                    Text("Cấp quyền ngay", softWrap = true)
                }
                OutlinedButton(
                    onClick = onPersonalSpaceClick,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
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
    headerAction: (@Composable () -> Unit)? = null,
    cardTag: String? = null,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (cardTag != null) Modifier.testTag(cardTag) else Modifier)
            .frostedGlass(RoundedCornerShape(14.dp)),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f * com.example.ui.theme.LocalPanelOpacity.current),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                headerAction?.invoke()
                IconButton(onClick = onToggleExpand) {
                    Icon(
                        imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        contentDescription = if (expanded) "Thu gọn" else "Mở rộng",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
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
    val removable: Boolean = false,
    val onRemove: (() -> Unit)? = null,
    val onClick: () -> Unit
)

@Composable
private fun ToolGrid(
    items: List<ToolActionItem>,
    columns: Int,
    showCardStyle: Boolean = false,
    wrapLabel: Boolean = showCardStyle
) {
    val rows = items.chunked(columns)
    val spacing = if (showCardStyle) 8.dp else 6.dp
    Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing),
                verticalAlignment = Alignment.CenterVertically
            ) {
                rowItems.forEach { tool ->
                    Box(modifier = Modifier.weight(1f)) {
                        val itemShape = RoundedCornerShape(10.dp)
                        val rowModifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(itemShape)
                            .then(
                                if (showCardStyle) {
                                    Modifier
                                        .frostedGlass(itemShape, strong = true)
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                        .border(
                                            width = 0.6.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                                            shape = itemShape
                                        )
                                } else {
                                    Modifier
                                }
                            )
                            .clickable {
                                if (tool.removable && tool.onRemove != null) {
                                    tool.onRemove.invoke()
                                } else {
                                    tool.onClick()
                                }
                            }
                            .padding(
                                horizontal = if (showCardStyle) 10.dp else 6.dp,
                                vertical = if (showCardStyle) 10.dp else 9.dp
                            )
                        Row(
                            modifier = rowModifier,
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (showCardStyle) 10.dp else 8.dp)
                        ) {
                            if (showCardStyle) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(tool.tint.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (tool.removable) Icons.Filled.Close else tool.icon,
                                        contentDescription = if (tool.removable) "Gỡ dấu trang ${tool.label}" else tool.label,
                                        tint = if (tool.removable) MaterialTheme.colorScheme.error else tool.tint,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = if (tool.removable) Icons.Filled.Close else tool.icon,
                                    contentDescription = if (tool.removable) "Gỡ dấu trang ${tool.label}" else tool.label,
                                    tint = if (tool.removable) MaterialTheme.colorScheme.error else tool.tint,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                text = tool.label,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = if (showCardStyle) 13.5.sp else 14.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = if (showCardStyle) FontWeight.Medium else FontWeight.Normal
                                ),
                                color = if (tool.removable) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                maxLines = if (wrapLabel) 3 else 1,
                                softWrap = wrapLabel,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                repeat(columns - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
