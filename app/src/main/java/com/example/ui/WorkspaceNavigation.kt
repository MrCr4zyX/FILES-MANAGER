package com.example.ui

import androidx.compose.material.icons.filled.FolderOpen
import com.example.viewmodel.setCloudUploadMinimized
import com.example.viewmodel.openCloudDriveTab
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.ClipboardOperation
import com.example.model.ClipboardState
import com.example.model.FileItem
import com.example.model.QuickFilter
import com.example.model.TabKind
import com.example.model.WorkspaceTab
import com.example.viewmodel.FileManagerViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Composable
internal fun WorkspaceNavigationRail(
    activeTabKind: TabKind,
    onSelectHomepage: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenCloudDrive: () -> Unit,
    onOpenInstalledApps: () -> Unit,
    onOpenAnalyzer: () -> Unit,
    onOpenCleaner: () -> Unit,
    onOpenViewOnPc: () -> Unit
) {
    Row(modifier = Modifier.fillMaxHeight()) {
        NavigationRail(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f * com.example.ui.theme.LocalPanelOpacity.current),
            modifier = Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .testTag("workspace_navigation_rail")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                NavigationRailItem(
                    selected = activeTabKind == TabKind.HOMEPAGE,
                    onClick = onSelectHomepage,
                    icon = { Icon(Icons.Filled.Home, contentDescription = "Homepage") },
                    label = { Text("Trang chủ", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                NavigationRailItem(
                    selected = activeTabKind == TabKind.DIRECTORY,
                    onClick = onOpenStorage,
                    icon = { Icon(Icons.Filled.SdStorage, contentDescription = "Bộ nhớ") },
                    label = { Text("Bộ nhớ", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                NavigationRailItem(
                    selected = activeTabKind == TabKind.CLOUD_DRIVE,
                    onClick = onOpenCloudDrive,
                    icon = { Icon(Icons.Filled.Cloud, contentDescription = "Cloud Drive") },
                    label = { Text("Cloud", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                NavigationRailItem(
                    selected = activeTabKind == TabKind.APP_MANAGER,
                    onClick = onOpenInstalledApps,
                    icon = { Icon(Icons.Filled.Android, contentDescription = "Trình quản lý APP") },
                    label = { Text("Ứng dụng", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                NavigationRailItem(
                    selected = activeTabKind == TabKind.ANALYZER,
                    onClick = onOpenAnalyzer,
                    icon = { Icon(Icons.Filled.Analytics, contentDescription = "Phân tích") },
                    label = { Text("Phân tích", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                NavigationRailItem(
                    selected = activeTabKind == TabKind.CLEANER,
                    onClick = onOpenCleaner,
                    icon = { Icon(Icons.Filled.CleaningServices, contentDescription = "Cleaner") },
                    label = { Text("Dọn rác", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                NavigationRailItem(
                    selected = activeTabKind == TabKind.VIEW_ON_PC,
                    onClick = onOpenViewOnPc,
                    icon = { Icon(Icons.Filled.Computer, contentDescription = "Xem trên PC") },
                    label = { Text("PC Wi-Fi", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
        }
        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }
}

@Composable
internal fun ClipboardBarHost(
    viewModel: FileManagerViewModel,
    canPasteHere: Boolean,
    activeTabTitle: String
) {
    val clipboardFlow = remember(viewModel) {
        viewModel.fileOpsState
            .map { it.clipboard }
            .distinctUntilChanged()
    }
    val clipboard by clipboardFlow.collectAsStateWithLifecycle(
        initialValue = remember(viewModel) { viewModel.fileOpsState.value.clipboard }
    )
    AnimatedVisibility(
        visible = clipboard != null,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut()
    ) {
        clipboard?.let { clip ->
            LinkedClipboardBar(
                clipboard = clip,
                canPasteHere = canPasteHere,
                activeTabTitle = activeTabTitle,
                onPaste = { viewModel.pasteClipboardHere() },
                onCancel = { viewModel.clearClipboard() }
            )
        }
    }
}

@Composable
internal fun BackgroundCloudUploadBarHost(
    viewModel: FileManagerViewModel,
    isOnCloudDriveTab: Boolean
) {
    val summary by viewModel.backgroundUploadSummaryState.collectAsStateWithLifecycle()
    AnimatedVisibility(
        visible = !isOnCloudDriveTab && summary != null,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut()
    ) {
        summary?.let { info ->
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable {
                        viewModel.openCloudDriveTab()
                        viewModel.setCloudUploadMinimized(false)
                    }
                    .testTag("background_cloud_upload_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudUpload,
                        contentDescription = "Tiến trình tải lên nền",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (info.runningCount > 0) {
                                "Đang tải lên Drive (${info.totalCount} tệp) • ${info.avgPercent}%"
                            } else {
                                "Tạm dừng tải lên Drive (${info.totalCount} tệp)"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = info.primaryFileName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "Mở Drive",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
internal fun LinkedClipboardBar(
    clipboard: ClipboardState,
    canPasteHere: Boolean,
    activeTabTitle: String,
    onPaste: () -> Unit,
    onCancel: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Filled.ContentPaste,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                val verb = if (clipboard.operation == ClipboardOperation.COPY) "Sao chép" else "Di chuyển"
                Text(
                    text = if (canPasteHere) {
                        "$verb ${clipboard.sourcePaths.size} mục → $activeTabTitle"
                    } else {
                        "$verb ${clipboard.sourcePaths.size} mục (vuốt sang tab thư mục để dán)"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.action_cancel))
            }
            if (canPasteHere) {
                Button(
                    onClick = onPaste,
                    modifier = Modifier.testTag("clipboard_paste_button")
                ) {
                    Text(stringResource(R.string.action_paste))
                }
            }
        }
    }
}

@Composable
internal fun NormalBottomBar(
    activeTab: WorkspaceTab,
    isVaultPinEnabled: Boolean,
    isVaultUnlocked: Boolean,
    showCreateMenu: Boolean,
    showMoreMenu: Boolean,
    onToggleCreateMenu: (Boolean) -> Unit,
    onToggleMoreMenu: (Boolean) -> Unit,
    onNewFolder: () -> Unit,
    onNewTextFile: () -> Unit,
    onSearch: () -> Unit,
    onRefresh: () -> Unit,
    onOpenViewAndSort: () -> Unit,
    onOpenWindows: () -> Unit,
    onEnterSelectionMode: () -> Unit,
    onSelectAll: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenVaultSecurity: () -> Unit,
    onLockVault: () -> Unit,
    onEmptyTrash: () -> Unit
) {
    val canSelectItemsInTab = (activeTab.kind == TabKind.DIRECTORY ||
        activeTab.kind == TabKind.CATEGORY ||
        activeTab.kind == TabKind.RECYCLE_BIN) && !activeTab.isShowingMediaGroupGrid

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.weight(1f)) {
            BottomActionButton(
                icon = Icons.Filled.Add,
                label = stringResource(R.string.action_new),
                onClick = { onToggleCreateMenu(true) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bottom_action_new")
            )
            DropdownMenu(
                expanded = showCreateMenu,
                onDismissRequest = { onToggleCreateMenu(false) },
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_new_folder), color = MaterialTheme.colorScheme.onSurface) },
                    leadingIcon = { Icon(Icons.Filled.CreateNewFolder, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) },
                    onClick = { onToggleCreateMenu(false); onNewFolder() },
                    modifier = Modifier.testTag("fab_new_folder_item")
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_new_text_file), color = MaterialTheme.colorScheme.onSurface) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.NoteAdd, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) },
                    onClick = { onToggleCreateMenu(false); onNewTextFile() },
                    modifier = Modifier.testTag("fab_new_file_item")
                )
            }
        }

        BottomActionButton(
            icon = Icons.Filled.Search,
            label = stringResource(R.string.action_search),
            onClick = onSearch,
            modifier = Modifier
                .weight(1f)
                .testTag("bottom_action_search")
        )

        BottomActionButton(
            icon = Icons.Filled.Refresh,
            label = stringResource(R.string.action_refresh),
            onClick = onRefresh,
            modifier = Modifier
                .weight(1f)
                .testTag("bottom_action_refresh")
        )

        if (activeTab.kind == TabKind.HOMEPAGE) {
            BottomActionButton(
                icon = Icons.Filled.Tab,
                label = stringResource(R.string.action_windows),
                onClick = onOpenWindows,
                modifier = Modifier
                    .weight(1f)
                    .testTag("bottom_action_windows")
            )
        } else {
            BottomActionButton(
                icon = Icons.Filled.GridView,
                label = stringResource(R.string.action_view),
                onClick = onOpenViewAndSort,
                modifier = Modifier
                    .weight(1f)
                    .testTag("bottom_action_view")
            )

            Box(modifier = Modifier.weight(1f)) {
                BottomActionButton(
                    icon = Icons.Filled.MoreVert,
                    label = stringResource(R.string.action_more),
                    onClick = { onToggleMoreMenu(true) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bottom_action_more")
                )
                DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { onToggleMoreMenu(false) },
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    if (canSelectItemsInTab) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_select_items), color = MaterialTheme.colorScheme.onSurface) },
                            leadingIcon = { Icon(Icons.Filled.CheckBox, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) },
                            onClick = { onToggleMoreMenu(false); onEnterSelectionMode() },
                            modifier = Modifier.testTag("more_menu_select_items")
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_select_all), color = MaterialTheme.colorScheme.onSurface) },
                            leadingIcon = { Icon(Icons.Filled.SelectAll, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) },
                            onClick = { onToggleMoreMenu(false); onSelectAll() },
                            modifier = Modifier.testTag("more_menu_select_all")
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_windows), color = MaterialTheme.colorScheme.onSurface) },
                        leadingIcon = { Icon(Icons.Filled.Tab, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) },
                        onClick = { onToggleMoreMenu(false); onOpenWindows() }
                    )
                    if (activeTab.kind == TabKind.RECYCLE_BIN) {
                        DropdownMenuItem(
                            text = { Text("Dọn sạch Recycle Bin", color = MaterialTheme.colorScheme.onSurface) },
                            leadingIcon = { Icon(Icons.Filled.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) },
                            onClick = { onToggleMoreMenu(false); onEmptyTrash() },
                            modifier = Modifier.testTag("more_menu_empty_trash")
                        )
                    }
                    if (isVaultPinEnabled && isVaultUnlocked) {
                        DropdownMenuItem(
                            text = { Text("Khóa lại Kho riêng", color = MaterialTheme.colorScheme.onSurface) },
                            leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) },
                            onClick = { onToggleMoreMenu(false); onLockVault() }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Bảo mật Kho riêng (PIN)", color = MaterialTheme.colorScheme.onSurface) },
                        leadingIcon = { Icon(Icons.Filled.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) },
                        onClick = { onToggleMoreMenu(false); onOpenVaultSecurity() }
                    )
                    DropdownMenuItem(
                        text = { Text("Giao diện & Hình nền", color = MaterialTheme.colorScheme.onSurface) },
                        leadingIcon = { Icon(Icons.Filled.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) },
                        onClick = { onToggleMoreMenu(false); onOpenAppearance() }
                    )
                }
            }
        }
    }
}

@Composable
internal fun SelectionBottomBar(
    selectedCount: Int,
    selectedSingleFile: FileItem?,
    canExtract: Boolean,
    onExtract: (FileItem) -> Unit,
    hasSelectedAudio: Boolean,
    showMoreMenu: Boolean,
    onToggleMoreMenu: (Boolean) -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit,
    onBatchRename: () -> Unit,
    onOpenExternal: (FileItem) -> Unit,
    onOpenLocation: (() -> Unit)? = null,
    onPlayAudio: () -> Unit,
    onAddAudioToNowPlaying: () -> Unit,
    onCompressZip: () -> Unit,
    onShare: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onDetails: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRestoreTrash: (() -> Unit)? = null
) {
    val hasSelection = selectedCount > 0
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onRestoreTrash != null) {
            BottomActionButton(
                icon = Icons.Filled.Refresh,
                label = "Khôi phục",
                enabled = hasSelection,
                onClick = onRestoreTrash,
                modifier = Modifier.weight(1f).testTag("selection_restore_trash")
            )
        } else {
        BottomActionButton(
            icon = Icons.Filled.ContentCopy,
            label = stringResource(R.string.action_copy),
            enabled = hasSelection,
            onClick = onCopy,
            modifier = Modifier
                .weight(1f)
                .testTag("selection_copy_button")
        )
        }
        BottomActionButton(
            icon = Icons.AutoMirrored.Filled.DriveFileMove,
            label = stringResource(R.string.action_move),
            enabled = hasSelection,
            onClick = onMove,
            modifier = Modifier
                .weight(1f)
                .testTag("selection_move_button")
        )
        BottomActionButton(
            icon = Icons.Filled.Delete,
            label = stringResource(R.string.action_delete),
            enabled = hasSelection,
            onClick = onDelete,
            modifier = Modifier
                .weight(1f)
                .testTag("selection_delete_button")
        )
        if (onRestoreTrash == null && canExtract && selectedSingleFile != null) {
            BottomActionButton(
                icon = Icons.Filled.Unarchive,
                label = "Giải nén",
                onClick = { onExtract(selectedSingleFile) },
                modifier = Modifier.weight(1f).testTag("selection_extract_button")
            )
        } else if (onRestoreTrash == null && selectedCount == 1) {
            BottomActionButton(
                icon = Icons.Filled.DriveFileRenameOutline,
                label = stringResource(R.string.action_rename),
                onClick = onRename,
                modifier = Modifier
                    .weight(1f)
                    .testTag("selection_rename_button")
            )
        } else if (onRestoreTrash == null && selectedCount >= 2) {
            BottomActionButton(
                icon = Icons.Filled.DriveFileRenameOutline,
                label = "Đổi tên loạt",
                onClick = onBatchRename,
                modifier = Modifier
                    .weight(1f)
                    .testTag("selection_batch_rename_button")
            )
        }
        Box(modifier = Modifier.weight(1f)) {
            BottomActionButton(
                icon = Icons.Filled.MoreVert,
                label = stringResource(R.string.action_more),
                onClick = { onToggleMoreMenu(true) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("selection_more_button")
            )
            DropdownMenu(
                expanded = showMoreMenu,
                onDismissRequest = { onToggleMoreMenu(false) },
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                if (hasSelection) {
                    if (hasSelectedAudio) {
                        DropdownMenuItem(
                            text = { Text("Phát", color = MaterialTheme.colorScheme.onSurface) },
                            leadingIcon = { Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                            onClick = { onToggleMoreMenu(false); onPlayAudio() },
                            modifier = Modifier.testTag("selection_play_audio_menu")
                        )
                        DropdownMenuItem(
                            text = { Text("Thêm vào đang phát", color = MaterialTheme.colorScheme.onSurface) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) },
                            onClick = { onToggleMoreMenu(false); onAddAudioToNowPlaying() },
                            modifier = Modifier.testTag("selection_add_to_queue_menu")
                        )
                    }
                    if (selectedSingleFile != null) {
                        DropdownMenuItem(
                            text = { Text(if (selectedSingleFile.isInstallablePackage) "Cài đặt ứng dụng" else stringResource(R.string.action_open_external), color = MaterialTheme.colorScheme.onSurface) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) },
                            onClick = { onToggleMoreMenu(false); onOpenExternal(selectedSingleFile) },
                            modifier = Modifier.testTag("selection_open_external_menu")
                        )
                    }
                    if (canExtract && selectedSingleFile != null) {
                        DropdownMenuItem(
                            text = { Text("Giải nén đến… (Extract to)") },
                            leadingIcon = { Icon(Icons.Filled.Unarchive, contentDescription = null) },
                            onClick = { onToggleMoreMenu(false); onExtract(selectedSingleFile) },
                            modifier = Modifier.testTag("selection_extract_to_menu")
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_rename)) },
                            leadingIcon = { Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = null) },
                            onClick = { onToggleMoreMenu(false); onRename() },
                            modifier = Modifier.testTag("selection_rename_menu")
                        )
                    }
                    if (onOpenLocation != null) {
                        DropdownMenuItem(
                            text = { Text("Mở vị trí tệp", color = MaterialTheme.colorScheme.onSurface) },
                            leadingIcon = { Icon(Icons.Filled.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) },
                            onClick = { onToggleMoreMenu(false); onOpenLocation() },
                            modifier = Modifier.testTag("selection_open_location_menu")
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Nén thành .zip", color = MaterialTheme.colorScheme.onSurface) },
                        leadingIcon = { Icon(Icons.Filled.FolderZip, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) },
                        onClick = { onToggleMoreMenu(false); onCompressZip() },
                        modifier = Modifier.testTag("selection_compress_zip_menu")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_share), color = MaterialTheme.colorScheme.onSurface) },
                        leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) },
                        onClick = { onToggleMoreMenu(false); onShare() }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Filled.StarBorder, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) },
                        text = { Text(stringResource(R.string.action_favorite), color = MaterialTheme.colorScheme.onSurface) },
                        onClick = { onToggleMoreMenu(false); onToggleFavorite() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_details), color = MaterialTheme.colorScheme.onSurface) },
                        leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) },
                        onClick = { onToggleMoreMenu(false); onDetails() },
                        modifier = Modifier.testTag("selection_details_menu")
                    )
                }
                if (hasSelection) {
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Filled.CheckBoxOutlineBlank, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) },
                        text = {
                            Text(
                                text = stringResource(R.string.action_clear_selection),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        },
                        onClick = { onToggleMoreMenu(false); onClearSelection() },
                        modifier = Modifier.testTag("selection_clear_menu")
                    )
                } else {
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Filled.SelectAll, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) },
                        text = {
                            Text(
                                text = stringResource(R.string.action_select_all),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        },
                        onClick = { onToggleMoreMenu(false); onToggleSelectAll() },
                        modifier = Modifier.testTag("selection_select_all_menu")
                    )
                }
            }
        }
    }
}

@Composable
internal fun BottomActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val contentTint = if (enabled) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentTint,
            modifier = Modifier.size(21.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
            color = contentTint,
            softWrap = true,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun AppNavigationDrawerContent(
    activeTabKind: TabKind,
    onSelectHomepage: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenPersonalSpace: () -> Unit,
    onOpenCategory: (QuickFilter) -> Unit,
    onOpenInstalledApps: () -> Unit,
    onOpenRecycleBin: () -> Unit,
    onOpenAnalyzer: () -> Unit,
    onOpenCleaner: () -> Unit,
    onOpenViewOnPc: () -> Unit,
    onOpenCloudDrive: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenVaultSecurity: () -> Unit
) {
    ModalDrawerSheet(
        drawerContainerColor = MaterialTheme.colorScheme.surface,
        drawerContentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(vertical = 12.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.app_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

            NavigationDrawerItem(
                label = { Text("Homepage") },
                selected = activeTabKind == TabKind.HOMEPAGE,
                onClick = onSelectHomepage,
                icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            NavigationDrawerItem(
                label = { Text("Mở tab Bộ nhớ trong") },
                selected = activeTabKind == TabKind.DIRECTORY,
                onClick = onOpenStorage,
                icon = { Icon(Icons.Filled.SdStorage, contentDescription = null) },
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            NavigationDrawerItem(
                label = { Text("Không gian cá nhân") },
                selected = false,
                onClick = onOpenPersonalSpace,
                icon = { Icon(Icons.Filled.FolderSpecial, contentDescription = null) },
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            NavigationDrawerItem(
                label = { Text("Bảo mật Kho riêng (PIN)") },
                selected = false,
                onClick = onOpenVaultSecurity,
                icon = { Icon(Icons.Filled.Shield, contentDescription = null) },
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            Text(
                text = "Thư viện",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
            listOf(
                QuickFilter.IMAGES to Icons.Filled.Image,
                QuickFilter.AUDIO to Icons.Filled.MusicNote,
                QuickFilter.VIDEOS to Icons.Filled.Movie,
                QuickFilter.DOCUMENTS to Icons.Filled.Description,
                QuickFilter.ARCHIVES to Icons.Filled.FolderZip,
                QuickFilter.APPS to Icons.Filled.Android
            ).forEach { (filter, icon) ->
                NavigationDrawerItem(
                    label = { Text(filter.labelVi) },
                    selected = false,
                    onClick = { onOpenCategory(filter) },
                    icon = { Icon(icon, contentDescription = null) },
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            NavigationDrawerItem(
                label = { Text("Trình quản lý APP") },
                selected = activeTabKind == TabKind.APP_MANAGER,
                onClick = onOpenInstalledApps,
                icon = { Icon(Icons.Filled.Android, contentDescription = null) },
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .testTag("drawer_installed_apps_item")
            )
            NavigationDrawerItem(
                label = { Text("Xem trên PC (Wi-Fi)") },
                selected = activeTabKind == TabKind.VIEW_ON_PC,
                onClick = onOpenViewOnPc,
                icon = { Icon(Icons.Filled.Computer, contentDescription = null) },
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            NavigationDrawerItem(
                label = { Text("Cloud Drive (Google Drive)") },
                selected = activeTabKind == TabKind.CLOUD_DRIVE,
                onClick = onOpenCloudDrive,
                icon = { Icon(Icons.Filled.Cloud, contentDescription = null) },
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            NavigationDrawerItem(
                label = { Text("Cleaner (Dọn rác)") },
                selected = activeTabKind == TabKind.CLEANER,
                onClick = onOpenCleaner,
                icon = { Icon(Icons.Filled.CleaningServices, contentDescription = null) },
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            NavigationDrawerItem(
                label = { Text("Phân tích bộ nhớ") },
                selected = activeTabKind == TabKind.ANALYZER,
                onClick = onOpenAnalyzer,
                icon = { Icon(Icons.Filled.Analytics, contentDescription = null) },
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            NavigationDrawerItem(
                label = { Text("Recycle Bin") },
                selected = activeTabKind == TabKind.RECYCLE_BIN,
                onClick = onOpenRecycleBin,
                icon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            NavigationDrawerItem(
                label = { Text("Giao diện & Hiển thị") },
                selected = false,
                onClick = onOpenAppearance,
                icon = { Icon(Icons.Filled.Palette, contentDescription = null) },
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }
    }
}
