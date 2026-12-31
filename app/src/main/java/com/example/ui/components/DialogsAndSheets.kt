@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FileCopy
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Subject
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewComfy
import androidx.compose.material.icons.filled.ViewHeadline
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.automirrored.filled.ViewQuilt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.R
import com.example.model.FileItem
import com.example.util.ImageCacheManager
import com.example.util.ImageExifInfo
import com.example.util.ImageExifUtils
import com.example.util.MultiFileStats
import com.example.util.MultiFileStatsUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.example.model.FolderColorPreset
import com.example.model.SortDirection
import com.example.model.SortOption
import androidx.compose.material.icons.filled.Android
import com.example.model.TabKind
import com.example.model.ThemeMode
import com.example.model.UserPreferences
import com.example.model.ViewPreset
import com.example.model.WorkspaceTab
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.util.Formatters

/**
 * Hộp thoại "Xem" & "Sắp xếp" giống Hình 3 trong yêu cầu.
 */
@Composable
fun ViewAndSortDialog(
    preferences: UserPreferences,
    onDismiss: () -> Unit,
    onSelectPreset: (ViewPreset) -> Unit,
    onSelectSort: (SortOption, SortDirection) -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("view_and_sort_dialog"),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Xem",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                val presetRows = listOf(
                    listOf(ViewPreset.GALLERY_GRID, ViewPreset.WATERFALL, ViewPreset.MODERN_LIST),
                    listOf(ViewPreset.ICON_LARGE, ViewPreset.ICON_MEDIUM, ViewPreset.ICON_SMALL),
                    listOf(ViewPreset.LIST_LARGE, ViewPreset.LIST_MEDIUM, ViewPreset.LIST_SMALL),
                    listOf(ViewPreset.DETAIL_LARGE, ViewPreset.DETAIL_MEDIUM, ViewPreset.DETAIL_SMALL)
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    presetRows.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            row.forEach { preset ->
                                val selected = preferences.viewPreset == preset
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable {
                                            onSelectPreset(preset)
                                            onDismiss()
                                        }
                                        .testTag("view_preset_${preset.name.lowercase()}"),
                                    shape = RoundedCornerShape(4.dp),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                    } else {
                                        Color.Transparent
                                    },
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    border = if (selected) {
                                        BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary)
                                    } else {
                                        null
                                    }
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 4.dp, vertical = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = presetIcon(preset),
                                            contentDescription = preset.labelVi,
                                            tint = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            modifier = Modifier.size(26.dp)
                                        )
                                        Text(
                                            text = preset.labelVi,
                                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = "Sắp xếp",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    SortOption.entries.forEach { option ->
                        Text(
                            text = option.labelVi,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = if (preferences.sortOption == option) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (preferences.sortOption == option) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                SortDirection.entries.forEach { direction ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SortOption.entries.forEach { option ->
                            val isSelected = preferences.sortOption == option &&
                                preferences.sortDirection == direction
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable {
                                        onSelectSort(option, direction)
                                        onDismiss()
                                    }
                                    .testTag("sort_${option.name.lowercase()}_${direction.name.lowercase()}"),
                                shape = RoundedCornerShape(4.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                } else {
                                    Color.Transparent
                                },
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                border = if (isSelected) {
                                    BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary)
                                } else {
                                    null
                                }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = sortOptionIcon(option),
                                        contentDescription = "${option.labelVi} ${direction.labelVi}",
                                        tint = if (isSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Icon(
                                        imageVector = if (direction == SortDirection.ASCENDING) {
                                            Icons.Filled.ArrowUpward
                                        } else {
                                            Icons.Filled.ArrowDownward
                                        },
                                        contentDescription = null,
                                        tint = if (isSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        modifier = Modifier.size(15.dp)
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

private fun presetIcon(preset: ViewPreset): ImageVector = when (preset) {
    ViewPreset.GALLERY_GRID -> Icons.Filled.PhotoLibrary
    ViewPreset.WATERFALL -> Icons.AutoMirrored.Filled.ViewQuilt
    ViewPreset.MODERN_LIST -> Icons.Filled.ViewAgenda
    ViewPreset.ICON_LARGE -> Icons.Filled.CheckBoxOutlineBlank
    ViewPreset.ICON_MEDIUM -> Icons.Filled.GridView
    ViewPreset.ICON_SMALL -> Icons.Filled.Apps
    ViewPreset.LIST_LARGE -> Icons.Filled.ViewStream
    ViewPreset.LIST_MEDIUM -> Icons.AutoMirrored.Filled.ViewList
    ViewPreset.LIST_SMALL -> Icons.AutoMirrored.Filled.FormatListBulleted
    ViewPreset.DETAIL_LARGE -> Icons.Filled.ViewHeadline
    ViewPreset.DETAIL_MEDIUM -> Icons.Filled.Subject
    ViewPreset.DETAIL_SMALL -> Icons.Filled.ViewComfy
}

private fun sortOptionIcon(option: SortOption): ImageVector = when (option) {
    SortOption.NAME -> Icons.Filled.SortByAlpha
    SortOption.TYPE -> Icons.AutoMirrored.Filled.Sort
    SortOption.SIZE -> Icons.Filled.Straighten
    SortOption.DATE -> Icons.Filled.Schedule
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabSwitcherBottomSheet(
    tabs: List<WorkspaceTab>,
    activeTabIndex: Int,
    onDismiss: () -> Unit,
    onSelectTab: (Int) -> Unit,
    onCloseTab: (Int) -> Unit,
    onOpenNewStorageTab: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Cửa sổ đang mở (${tabs.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenNewStorageTab()
                    },
                    modifier = Modifier.testTag("window_new_tab_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Tab mới")
                }
            }

            LazyColumn(
                modifier = Modifier.heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(tabs, key = { _, tab -> tab.id }) { index, tab ->
                    val isActive = index == activeTabIndex
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onSelectTab(index)
                                onDismiss()
                            }
                            .testTag("window_tab_item_$index"),
                        shape = RoundedCornerShape(14.dp),
                        color = if (isActive) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        },
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = if (isActive) {
                            BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            null
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = when (tab.kind) {
                                    TabKind.HOMEPAGE -> Icons.Filled.Home
                                    TabKind.RECYCLE_BIN -> Icons.Filled.Delete
                                    TabKind.ANALYZER -> Icons.Filled.Tab
                                    TabKind.CLEANER -> Icons.Filled.CleaningServices
                                    TabKind.APP_MANAGER -> Icons.Filled.Android
                                    else -> Icons.Filled.Folder
                                },
                                contentDescription = null,
                                tint = if (isActive) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tab.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = tab.currentPath.ifBlank { "Trang chính" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (tab.isClosable) {
                                IconButton(
                                    onClick = { onCloseTab(index) },
                                    modifier = Modifier.testTag("window_close_tab_$index")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.action_close),
                                        modifier = Modifier.size(20.dp)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileActionsBottomSheet(
    item: FileItem,
    isFavorite: Boolean,
    onDismiss: () -> Unit,
    onOpenInNewTab: () -> Unit,
    onOpenExternal: () -> Unit,
    onPreview: () -> Unit,
    onShare: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRename: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onCompressZip: () -> Unit,
    onDetails: () -> Unit,
    onDelete: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                .padding(bottom = 16.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (item.isDirectory) {
                        if (item.childCount >= 0) {
                            "Thư mục • ${item.childCount} mục • ${item.permissionsLabel}"
                        } else {
                            "Thư mục • ${item.permissionsLabel}"
                        }
                    } else {
                        "${Formatters.formatFileSize(item.sizeBytes)} • ${item.mimeType}"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            if (item.isDirectory) {
                SheetActionRow(
                    icon = Icons.AutoMirrored.Filled.OpenInNew,
                    label = stringResource(R.string.action_open_new_tab),
                    onClick = { onDismiss(); onOpenInNewTab() }
                )
            } else {
                if (item.isInAppPreviewable) {
                    SheetActionRow(
                        icon = Icons.Filled.Visibility,
                        label = if (item.isZipPreviewable) "Xem / Giải nén" else "Xem / Phát trong app",
                        onClick = { onDismiss(); onPreview() }
                    )
                }
                SheetActionRow(
                    icon = Icons.AutoMirrored.Filled.OpenInNew,
                    label = if (item.isInstallablePackage) "Cài đặt ứng dụng" else stringResource(R.string.action_open_external),
                    onClick = { onDismiss(); onOpenExternal() }
                )
                SheetActionRow(
                    icon = Icons.Filled.Share,
                    label = stringResource(R.string.action_share),
                    onClick = { onDismiss(); onShare() }
                )
            }

            SheetActionRow(
                icon = if (isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                label = stringResource(if (isFavorite) R.string.action_unfavorite else R.string.action_favorite),
                onClick = { onDismiss(); onToggleFavorite() }
            )
            SheetActionRow(
                icon = Icons.Filled.DriveFileRenameOutline,
                label = stringResource(R.string.action_rename),
                onClick = { onDismiss(); onRename() }
            )
            SheetActionRow(
                icon = Icons.Filled.ContentCopy,
                label = stringResource(R.string.action_copy),
                onClick = { onDismiss(); onCopy() }
            )
            SheetActionRow(
                icon = Icons.AutoMirrored.Filled.DriveFileMove,
                label = stringResource(R.string.action_move),
                onClick = { onDismiss(); onMove() }
            )
            if (!item.isZipPreviewable) {
                SheetActionRow(
                    icon = Icons.Filled.FolderZip,
                    label = "Nén thành tệp .zip",
                    onClick = { onDismiss(); onCompressZip() }
                )
            }
            SheetActionRow(
                icon = Icons.Filled.Info,
                label = stringResource(R.string.action_details),
                onClick = { onDismiss(); onDetails() }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

            SheetActionRow(
                icon = Icons.Filled.Delete,
                label = stringResource(R.string.action_delete),
                tint = MaterialTheme.colorScheme.error,
                onClick = { onDismiss(); onDelete() }
            )
        }
    }
}

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = tint
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceSettingsDialog(
    preferences: UserPreferences,
    onDismiss: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onShowHiddenChange: (Boolean) -> Unit,
    onAtmosphericBgChange: (Boolean) -> Unit,
    onPickWallpaper: () -> Unit,
    onEditWallpaper: () -> Unit,
    onClearWallpaper: () -> Unit,
    onBlurChange: (Float) -> Unit,
    onPanelBlurChange: (Float) -> Unit = {},
    onFolderColorChange: (FolderColorPreset) -> Unit,
    onImageCacheLimitChange: (Int) -> Unit = {},
    onClearImageCache: () -> Unit = {},
    onOpenCopyQueue: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isDraggingBlur by remember { mutableStateOf(false) }
    var localBlurDp by remember { mutableFloatStateOf(preferences.backgroundBlurDp) }
    var cacheSizeBytes by remember { mutableLongStateOf(0L) }
    var shareMode by remember { mutableStateOf(com.example.util.FileIntents.readShareMode(context)) }

    LaunchedEffect(preferences.imageCacheLimitMb) {
        cacheSizeBytes = withContext(Dispatchers.IO) {
            ImageCacheManager.getDiskCacheSizeBytes(context)
        }
    }

    LaunchedEffect(preferences.backgroundBlurDp) {
        if (!isDraggingBlur) {
            localBlurDp = preferences.backgroundBlurDp
        }
    }

    val dismissWithCommit = {
        isDraggingBlur = false
        val rounded = kotlin.math.round(localBlurDp).coerceIn(0f, 10f)
        if (kotlin.math.abs(rounded - preferences.backgroundBlurDp) > 0.25f) {
            onBlurChange(rounded)
        }
        onDismiss()
    }

    Dialog(onDismissRequest = dismissWithCommit) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("appearance_settings_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Cài đặt",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = dismissWithCommit) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 520.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // 1. Theme mode
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Chế độ màu",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = preferences.themeMode == mode,
                                    onClick = { onThemeModeChange(mode) },
                                    label = {
                                        Text(
                                            text = when (mode) {
                                                ThemeMode.SYSTEM -> "Hệ thống"
                                                ThemeMode.LIGHT -> "Sáng"
                                                ThemeMode.DARK -> "Tối"
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("theme_chip_${mode.name.lowercase()}")
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // 2. Custom wallpaper + blur
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Hình nền ứng dụng",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        val wallpaperMeta by produceState<Pair<File, Long>?>(
                            initialValue = null,
                            key1 = preferences.customWallpaperPath
                        ) {
                            value = withContext(Dispatchers.IO) {
                                preferences.customWallpaperPath
                                    ?.let { File(it) }
                                    ?.takeIf { it.exists() }
                                    ?.let { it to it.lastModified() }
                            }
                        }
                        val hasCustomWallpaper = wallpaperMeta != null

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val activeWallpaperMeta = wallpaperMeta
                                    if (activeWallpaperMeta != null) {
                                        val (activeWallpaperFile, activeWallpaperMtime) = activeWallpaperMeta
                                        val previewContext = androidx.compose.ui.platform.LocalContext.current
                                        val previewReq = remember(activeWallpaperFile.absolutePath, activeWallpaperMtime) {
                                            coil.request.ImageRequest.Builder(previewContext)
                                                .data(activeWallpaperFile)
                                                .size(160, 160)
                                                .crossfade(false)
                                                .build()
                                        }
                                        AsyncImage(
                                            model = previewReq,
                                            contentDescription = "Xem trước hình nền",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        if (localBlurDp > 0.5f) {
                                            val previewScrimAlpha = (localBlurDp / 10f * 0.30f).coerceIn(0f, 0.30f)
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(
                                                        MaterialTheme.colorScheme.surface.copy(alpha = previewScrimAlpha)
                                                    )
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.Wallpaper,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (hasCustomWallpaper) "Đang dùng ảnh nền riêng" else "Hình nền mặc định",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (hasCustomWallpaper) {
                                            "Tự động phủ lớp tối giúp chữ luôn rõ nét"
                                        } else {
                                            "Chọn ảnh từ thư viện máy để làm nền"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onPickWallpaper,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("pick_wallpaper_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Wallpaper,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Chọn ảnh nền", softWrap = true)
                            }
                            if (hasCustomWallpaper) {
                                ResponsiveActionGroup(minItemWidth = 108.dp) {
                                    OutlinedButton(
                                        onClick = onEditWallpaper,
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("edit_wallpaper_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Crop,
                                            contentDescription = "Sửa góc hình nền",
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Sửa góc", softWrap = true)
                                    }
                                    OutlinedButton(
                                        onClick = onClearWallpaper,
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("clear_wallpaper_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "Xóa ảnh nền",
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Xóa")
                                    }
                                }
                            }
                        }

                        // Blur slider
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Độ mờ nền (Blur)",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${localBlurDp.toInt()} dp",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = localBlurDp,
                                onValueChange = {
                                    isDraggingBlur = true
                                    localBlurDp = kotlin.math.round(it).coerceIn(0f, 10f)
                                },
                                onValueChangeFinished = {
                                    isDraggingBlur = false
                                    val committed = kotlin.math.round(localBlurDp).coerceIn(0f, 10f)
                                    localBlurDp = committed
                                    onBlurChange(committed)
                                },
                                valueRange = 0f..10f,
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("background_blur_slider")
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // 3. Folder color presets
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Màu thư mục",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val rows = FolderColorPreset.entries.chunked(4)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            rows.forEach { rowPresets ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowPresets.forEach { preset ->
                                        val isSelected = preferences.folderColor == preset
                                        val swatchColor = Color(preset.colorHex)
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .minimumInteractiveComponentSize()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    if (isSelected) {
                                                        swatchColor.copy(alpha = 0.16f)
                                                    } else {
                                                        Color.Transparent
                                                    }
                                                )
                                                .border(
                                                    width = if (isSelected) 1.5.dp else 1.dp,
                                                    color = if (isSelected) {
                                                        swatchColor
                                                    } else {
                                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                                    },
                                                    shape = RoundedCornerShape(12.dp)
                                                )
                                                .clickable { onFolderColorChange(preset) }
                                                .padding(vertical = 8.dp, horizontal = 4.dp)
                                                .testTag("folder_color_${preset.name.lowercase()}"),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(CircleShape)
                                                    .background(swatchColor.copy(alpha = 0.22f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Folder,
                                                    contentDescription = preset.labelVi,
                                                    tint = swatchColor,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                                if (isSelected) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Check,
                                                        contentDescription = null,
                                                        tint = if (swatchColor.luminance() > 0.45f) Color(0xFF0F172A) else Color.White,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = preset.labelVi,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                ),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    var glassLevel by androidx.compose.runtime.remember(preferences.panelBlur) {
                        androidx.compose.runtime.mutableFloatStateOf(preferences.panelBlur)
                    }
                    Column {
                        Text(
                            text = "Kính mờ của khung: ${glassLevel.toInt()}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        androidx.compose.material3.Slider(
                            value = glassLevel,
                            onValueChange = { glassLevel = kotlin.math.round(it) },
                            onValueChangeFinished = { onPanelBlurChange(glassLevel) },
                            valueRange = 1f..10f,
                            modifier = Modifier.testTag("panel_blur_slider")
                        )
                    }

                    // 4. Toggles
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Nền bầu trời đêm",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Hiệu ứng sao nhẹ khi dùng nền tối mặc định",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = preferences.atmosphericBackground,
                            onCheckedChange = onAtmosphericBgChange
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Hiển thị tệp ẩn",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Tệp và thư mục bắt đầu bằng dấu chấm (.)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = preferences.showHiddenFiles,
                            onCheckedChange = onShowHiddenChange,
                            modifier = Modifier.testTag("show_hidden_switch")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text("Phương thức chia sẻ tệp", style = MaterialTheme.typography.titleSmall)
                    com.example.util.ShareMode.entries.forEach { mode ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.RadioButton(
                                selected = shareMode == mode,
                                onClick = {
                                    shareMode = mode
                                    com.example.util.FileIntents.saveShareMode(context, mode)
                                }
                            )
                            Text(mode.label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    OutlinedButton(onClick = onOpenCopyQueue) { Text("Hàng đợi sao chép / Khôi phục") }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    MediaDeleteDiagnosticSettings()
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    // 5. Image cache limit (default 50 MB)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Giới hạn bộ nhớ đệm ảnh",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Đang dùng: ${Formatters.formatFileSize(cacheSizeBytes)} / ${preferences.imageCacheLimitMb} MB",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("image_cache_usage_text")
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        cacheSizeBytes = withContext(Dispatchers.IO) {
                                            ImageCacheManager.clearCache(context)
                                            ImageCacheManager.getDiskCacheSizeBytes(context)
                                        }
                                        onClearImageCache()
                                    }
                                },
                                modifier = Modifier.testTag("clear_image_cache_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Xóa cache")
                            }
                        }
                        Text(
                            text = "Tự động xóa ảnh cũ nhất khi đầy. Video không lưu cache xuống máy.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ImageCacheManager.PRESET_LIMITS_MB.forEach { limitMb ->
                                val selected = preferences.imageCacheLimitMb == limitMb
                                FilterChip(
                                    selected = selected,
                                    onClick = { onImageCacheLimitChange(limitMb) },
                                    label = {
                                        Text(
                                            text = "$limitMb MB",
                                            maxLines = 1
                                        )
                                    },
                                    modifier = Modifier.testTag("cache_limit_chip_$limitMb")
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.action_close))
                    }
                }
            }
        }
    }
}

@Composable
fun CreateFolderDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit
) {
    var folderName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        title = { Text(stringResource(R.string.action_new_folder)) },
        text = {
            OutlinedTextField(
                value = folderName,
                onValueChange = { folderName = it },
                label = { Text("Tên thư mục") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("create_folder_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onCreate(folderName); onDismiss() },
                enabled = folderName.trim().isNotEmpty(),
                modifier = Modifier.testTag("create_folder_confirm_button")
            ) {
                Text("Tạo")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun CreateTextFileDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String) -> Unit
) {
    var fileName by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        title = { Text(stringResource(R.string.action_new_text_file)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text("Tên tệp (ví dụ: ghichu.txt)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_file_name_input")
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Nội dung ban đầu") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_file_content_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(fileName, content); onDismiss() },
                enabled = fileName.trim().isNotEmpty(),
                modifier = Modifier.testTag("create_file_confirm_button")
            ) {
                Text("Lưu tệp")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun RenameDialog(
    item: FileItem,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit
) {
    var newName by remember(item.path) { mutableStateOf(item.name) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        title = { Text(stringResource(R.string.action_rename)) },
        text = {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                label = { Text("Tên mới") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rename_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onRename(newName); onDismiss() },
                enabled = newName.trim().isNotEmpty() && newName.trim() != item.name,
                modifier = Modifier.testTag("rename_confirm_button")
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun EmptyTrashConfirmDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Dọn sạch Thùng rác?") },
        text = {
            Text("Bạn có muốn xóa vĩnh viễn tất cả tệp và thư mục trong Thùng rác không? Thao tác này không thể hoàn tác.")
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("empty_trash_confirm_button")
            ) { Text("Dọn sạch") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("empty_trash_cancel_button")) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun DeleteConfirmDialog(
    count: Int,
    singleItemName: String?,
    isInRecycleBin: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (permanent: Boolean) -> Unit
) {
    var deletePermanently by remember { mutableStateOf(isInRecycleBin) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        title = { Text(if (deletePermanently) "Xác nhận xóa vĩnh viễn" else "Xóa mục đã chọn") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (count == 1 && singleItemName != null) {
                        "Bạn muốn xử lý \"$singleItemName\" như thế nào?"
                    } else {
                        "Bạn muốn xử lý $count mục đã chọn như thế nào?"
                    },
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!isInRecycleBin) {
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
                            text = "Xóa vĩnh viễn (không đưa vào Recycle Bin)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(deletePermanently); onDismiss() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("delete_confirm_button")
            ) {
                Text(if (deletePermanently) "Xóa vĩnh viễn" else "Chuyển vào Thùng rác")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun FileDetailsDialog(
    item: FileItem,
    onDismiss: () -> Unit
) {
    var exifInfo by remember(item.path) { mutableStateOf<ImageExifInfo?>(null) }
    var folderStats by remember(item.path) { mutableStateOf<MultiFileStats?>(null) }

    LaunchedEffect(item.path, item.isImagePreviewable, item.isDirectory) {
        if (item.isImagePreviewable) {
            exifInfo = withContext(Dispatchers.IO) {
                ImageExifUtils.readExifInfo(File(item.path))
            }
        }
        if (item.isDirectory) {
            folderStats = withContext(Dispatchers.IO) {
                MultiFileStatsUtils.computeStats(listOf(item.path))
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        title = { Text("Thuộc tính tệp") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DetailRow("Tên", item.name)
                DetailRow("Loại", if (item.isDirectory) "Thư mục" else item.mimeType)
                val sizeLabel = if (item.isDirectory) {
                    val computed = folderStats
                    when {
                        computed != null && item.childCount >= 0 ->
                            "${item.childCount} mục con • ${Formatters.formatDetailedFileSize(computed.totalSizeBytes)}"
                        computed != null ->
                            "${computed.fileCount + computed.folderCount} mục • ${Formatters.formatDetailedFileSize(computed.totalSizeBytes)}"
                        item.childCount >= 0 -> "${item.childCount} mục con"
                        else -> "Đang tính..."
                    }
                } else {
                    Formatters.formatDetailedFileSize(item.sizeBytes)
                }
                DetailRow("Kích thước", sizeLabel)
                if (!item.isDirectory) {
                    val allocated = MultiFileStatsUtils.allocatedSizeForFile(item.sizeBytes)
                    DetailRow("Đã dùng", Formatters.formatDetailedFileSize(allocated))
                }
                exifInfo?.let { info ->
                    info.resolutionLabel?.let { DetailRow("Độ phân giải", it) }
                    val cameraSpecs = listOfNotNull(info.aperture, info.exposureTime, info.iso)
                    if (cameraSpecs.isNotEmpty()) {
                        DetailRow("Thông số chụp", cameraSpecs.joinToString(" • "))
                    }
                    info.cameraModel?.let { DetailRow("Thiết bị", it) }
                    info.dateTaken?.let { DetailRow("Ngày chụp (EXIF)", it) }
                }
                DetailRow("Sửa đổi lần cuối", Formatters.formatDateTime(item.lastModified))
                DetailRow("Quyền", "${item.permissionsLabel} (${if (item.canWrite) "Đọc & Ghi" else "Chỉ đọc"})")
                DetailRow("Đường dẫn", item.path, monospace = true)
                if (!item.isDirectory) {
                    Spacer(modifier = Modifier.height(4.dp))
                    FileChecksumSection(filePath = item.path)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}

@Composable
private fun DetailRow(
    label: String,
    value: String,
    monospace: Boolean = false
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = if (monospace) {
                MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily)
            } else {
                MaterialTheme.typography.bodyMedium
            },
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun MultiFilePropertiesDialog(
    items: List<FileItem>,
    onAnalyzeFolder: () -> Unit,
    onDismiss: () -> Unit
) {
    var stats by remember(items) { mutableStateOf<MultiFileStats?>(null) }

    LaunchedEffect(items) {
        stats = withContext(Dispatchers.IO) {
            MultiFileStatsUtils.computeStats(items.map { it.path })
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("multi_properties_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Thuộc tính",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.primary
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.FileCopy,
                        contentDescription = "Nhiều tập tin",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(46.dp)
                    )
                    Text(
                        text = "Nhiều tập tin",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(16.dp))

                val currentStats = stats
                if (currentStats == null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Đang tính toán...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MultiPropRow("Đường dẫn:", "N/A")
                        MultiPropRow("Chứa:", "${currentStats.fileCount} Tập tin, ${currentStats.folderCount} Thư mục")
                        MultiPropRow(
                            "Kích thước:",
                            Formatters.formatDetailedFileSize(currentStats.totalSizeBytes)
                        )
                        MultiPropRow(
                            "Đã dùng:",
                            Formatters.formatDetailedFileSize(currentStats.allocatedBytes)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                TextButton(
                    onClick = {
                        onDismiss()
                        onAnalyzeFolder()
                    },
                    modifier = Modifier.testTag("multi_properties_analyze_button")
                ) {
                    Text(
                        text = "Phân tích thư mục",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("multi_properties_cancel_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun MultiPropRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.40f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.60f)
        )
    }
}
