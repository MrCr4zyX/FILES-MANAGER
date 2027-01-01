package com.example.ui

import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.FileItem
import com.example.model.TabKind
import com.example.model.WorkspaceTab
import com.example.nextgen.TransferJournal
import com.example.ui.components.AppearanceSettingsDialog
import com.example.ui.components.ArchiveExtractDialog
import com.example.ui.components.BatchRenameDialog
import com.example.ui.components.CreateFolderDialog
import com.example.ui.components.CreateTextFileDialog
import com.example.ui.components.CreateZipDialog
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.EmptyTrashConfirmDialog
import com.example.ui.components.FileDetailsDialog
import com.example.ui.components.FileOperationProgressDialog
import com.example.ui.components.InAppMediaViewerDialog
import com.example.ui.components.MultiFilePropertiesDialog
import com.example.ui.components.PasteConflictDialog
import com.example.ui.components.RenameDialog
import com.example.ui.components.TabSwitcherBottomSheet
import com.example.ui.components.VaultSecurityDialog
import com.example.ui.components.ViewAndSortDialog
import com.example.ui.components.WallpaperCropDialog
import com.example.util.ArchiveDestinationPolicy
import com.example.util.FileIntents
import com.example.util.ShareMode
import com.example.viewmodel.FileManagerViewModel
import com.example.viewmodel.SelectionUiState
import com.example.viewmodel.WorkspaceUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.File

@Composable
internal fun WorkspaceAuxiliaryDialogsHost(
    viewModel: FileManagerViewModel,
    workspaceState: WorkspaceUiState,
    selectionState: State<SelectionUiState>,
    activeTab: WorkspaceTab,
    personalSpacePath: String,
    shellAppearance: ShellAppearanceSlice,
    folderTint: Color,
    showViewAndSortDialog: Boolean,
    onDismissViewAndSort: () -> Unit,
    showTabSwitcherSheet: Boolean,
    onDismissTabSwitcher: () -> Unit,
    showAppearanceDialog: Boolean,
    onDismissAppearance: () -> Unit,
    onPickWallpaper: () -> Unit,
    showCopyQueue: Boolean,
    onOpenCopyQueue: () -> Unit,
    onDismissCopyQueue: () -> Unit,
    pendingWallpaperUri: Uri?,
    pendingWallpaperFile: File?,
    isSavingWallpaper: Boolean,
    onOpenEditableWallpaper: (File) -> Unit,
    onClearPendingWallpaper: () -> Unit,
    onSetSavingWallpaper: (Boolean) -> Unit,
    showCreateFolderDialog: Boolean,
    onDismissCreateFolder: () -> Unit,
    showCreateTextFileDialog: Boolean,
    onDismissCreateTextFile: () -> Unit,
    renameTarget: FileItem?,
    onDismissRename: () -> Unit,
    batchRenameTargets: List<FileItem>?,
    onDismissBatchRename: () -> Unit,
    extractTarget: FileItem?,
    onDismissExtract: () -> Unit,
    zipTargets: List<String>?,
    onDismissZip: () -> Unit,
    showVaultSecurityDialog: Boolean,
    onDismissVaultSecurity: () -> Unit,
    deleteTargets: List<String>?,
    onDismissDelete: () -> Unit,
    showEmptyTrashConfirm: Boolean,
    onDismissEmptyTrash: () -> Unit
) {
    val context = LocalContext.current

    if (showViewAndSortDialog) {
        val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()
        ViewAndSortDialog(
            preferences = settingsState.preferences,
            onDismiss = onDismissViewAndSort,
            onSelectPreset = { viewModel.setViewPreset(it) },
            onSelectSort = { opt, dir -> viewModel.setSort(opt, dir) }
        )
    }

    if (showTabSwitcherSheet) {
        TabSwitcherBottomSheet(
            tabs = workspaceState.tabs,
            activeTabIndex = workspaceState.activeTabIndex,
            onDismiss = onDismissTabSwitcher,
            onSelectTab = { viewModel.selectTab(it) },
            onCloseTab = { viewModel.closeTab(it) },
            onOpenNewStorageTab = { viewModel.openStorageInNewTab() }
        )
    }

    val isWallpaperCropperOpen = pendingWallpaperUri != null || pendingWallpaperFile != null
    if (showAppearanceDialog && !isWallpaperCropperOpen) {
        val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()
        AppearanceSettingsDialog(
            preferences = settingsState.preferences,
            onDismiss = onDismissAppearance,
            onThemeModeChange = { viewModel.setThemeMode(it) },
            onShowHiddenChange = { viewModel.setShowHiddenFiles(it) },
            onAtmosphericBgChange = { viewModel.setAtmosphericBackground(it) },
            onPickWallpaper = onPickWallpaper,
            onEditWallpaper = {
                viewModel.getEditableWallpaperFile()?.let { file ->
                    onOpenEditableWallpaper(file)
                }
            },
            onClearWallpaper = { viewModel.clearCustomWallpaper() },
            onBlurChange = { viewModel.setBackgroundBlurDp(it) },
            onPanelBlurChange = { viewModel.setPanelBlur(it) },
            onFolderColorChange = { viewModel.setFolderColor(it) },
            onImageCacheLimitChange = { viewModel.setImageCacheLimitMb(it) },
            onClearImageCache = { viewModel.clearImageCache(context) },
            onOpenCopyQueue = onOpenCopyQueue
        )
    }

    if (showCopyQueue) {
        var tasks by remember { mutableStateOf<List<TransferJournal.Task>?>(null) }
        var loadError by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(Unit) {
            try {
                tasks = viewModel.pendingLocalCopies()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                loadError = e.message ?: "Không đọc được hàng đợi."
            }
        }
        AlertDialog(
            onDismissRequest = onDismissCopyQueue,
            title = { Text("Hàng đợi sao chép") },
            text = {
                Column {
                    Text(
                        loadError ?: when {
                            tasks == null -> "Đang tải..."
                            tasks?.isEmpty() == true -> "Không có tác vụ chờ."
                            else -> "Tác vụ bị gián đoạn có thể tiếp tục. Tệp đích đã tồn tại sẽ không bị ghi đè."
                        }
                    )
                    LazyColumn(Modifier.heightIn(max = 280.dp)) {
                        items(tasks.orEmpty(), key = { it.id }) { task ->
                            Text(File(task.source).name, maxLines = 1)
                            Text(
                                "${task.bytes} / ${task.size} byte · ${task.state}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = tasks?.isNotEmpty() == true,
                    onClick = {
                        onDismissCopyQueue()
                        viewModel.resumeLocalCopies()
                    }
                ) { Text("Tiếp tục") }
            },
            dismissButton = {
                Row {
                    TextButton(
                        enabled = tasks?.isNotEmpty() == true,
                        onClick = {
                            onDismissCopyQueue()
                            viewModel.discardLocalCopies()
                        }
                    ) { Text("Bỏ hàng đợi") }
                    TextButton(onClick = onDismissCopyQueue) { Text("Đóng") }
                }
            }
        )
    }

    if (isWallpaperCropperOpen) {
        val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()
        WallpaperCropDialog(
            sourceUri = pendingWallpaperUri,
            sourceFile = pendingWallpaperFile,
            initialBlurDp = settingsState.preferences.backgroundBlurDp,
            isSaving = isSavingWallpaper,
            onDismiss = {
                if (!isSavingWallpaper) {
                    onClearPendingWallpaper()
                }
            },
            onApply = { sourceBitmap, frameAspect, zoom, panX, panY ->
                onSetSavingWallpaper(true)
                viewModel.saveCroppedWallpaper(
                    sourceBitmap = sourceBitmap,
                    frameAspect = frameAspect,
                    zoom = zoom,
                    panXFraction = panX,
                    panYFraction = panY,
                    persistAsSource = pendingWallpaperUri != null,
                    onComplete = { _ ->
                        onSetSavingWallpaper(false)
                        onClearPendingWallpaper()
                    }
                )
            }
        )
    }

    if (showCreateFolderDialog) {
        CreateFolderDialog(
            onDismiss = onDismissCreateFolder,
            onCreate = { viewModel.createFolder(it) }
        )
    }

    if (showCreateTextFileDialog) {
        CreateTextFileDialog(
            onDismiss = onDismissCreateTextFile,
            onCreate = { name, content -> viewModel.createTextFile(name, content) }
        )
    }

    renameTarget?.let { target ->
        RenameDialog(
            item = target,
            onDismiss = onDismissRename,
            onRename = { newName -> viewModel.renameItem(target, newName) }
        )
    }

    batchRenameTargets?.let { items ->
        BatchRenameDialog(
            items = items,
            onDismiss = onDismissBatchRename,
            onConfirm = { pairs -> viewModel.batchRename(pairs) }
        )
    }

    extractTarget?.let { target ->
        val canShow = activeTab.kind in setOf(TabKind.DIRECTORY, TabKind.CATEGORY) &&
            selectionState.value.selectedPaths == setOf(target.path) &&
            personalSpacePath.isNotBlank()
        if (canShow) {
            val policy = remember(target.path, activeTab.rootPath, personalSpacePath) {
                runCatching {
                    ArchiveDestinationPolicy(
                        File(target.path),
                        File(activeTab.rootPath.ifBlank { File(target.path).parent.orEmpty() }),
                        File(personalSpacePath)
                    )
                }.getOrNull()
            }
            if (policy != null &&
                (!policy.sourceInVault || !shellAppearance.isVaultLockedEnabled || shellAppearance.isVaultUnlocked)
            ) {
                ArchiveExtractDialog(
                    item = target,
                    policy = policy,
                    onDismiss = onDismissExtract,
                    onExtract = { destination, password ->
                        onDismissExtract()
                        viewModel.extractZipFile(target, false, password = password, destinationOverride = destination)
                    }
                )
            } else {
                LaunchedEffect(target.path) { onDismissExtract() }
            }
        } else {
            LaunchedEffect(target.path) { onDismissExtract() }
        }
    }

    zipTargets?.let { paths ->
        val defaultName = if (paths.size == 1) {
            "${File(paths.first()).nameWithoutExtension.ifBlank { File(paths.first()).name }}.zip"
        } else {
            "Archive_${paths.size}_items.zip"
        }
        CreateZipDialog(
            selectedCount = paths.size,
            defaultZipName = defaultName,
            onDismiss = onDismissZip,
            onConfirm = { zipName -> viewModel.compressItemsToZip(paths, zipName) }
        )
    }

    if (showVaultSecurityDialog) {
        val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()
        VaultSecurityDialog(
            isPinEnabled = settingsState.preferences.isVaultLockedEnabled,
            isBiometricEnabled = settingsState.preferences.vaultBiometricEnabled,
            onDismiss = onDismissVaultSecurity,
            onSetPin = { newPin -> viewModel.setVaultPin(newPin) },
            onDisablePin = { viewModel.setVaultPin(null) },
            onToggleBiometric = { enabled -> viewModel.setVaultBiometric(enabled) }
        )
    }

    if (showEmptyTrashConfirm) {
        EmptyTrashConfirmDialog(
            onDismiss = onDismissEmptyTrash,
            onConfirm = {
                onDismissEmptyTrash()
                viewModel.emptyRecycleBin()
            }
        )
    }

    deleteTargets?.let { paths ->
        val singleName = if (paths.size == 1) File(paths.first()).name else null
        DeleteConfirmDialog(
            count = paths.size,
            singleItemName = singleName,
            isInRecycleBin = activeTab.kind == TabKind.RECYCLE_BIN,
            onDismiss = onDismissDelete,
            onConfirm = { permanent -> viewModel.deletePaths(paths, permanent) }
        )
    }

    PreviewAndDetailsDialogsHost(
        viewModel = viewModel,
        folderTint = folderTint
    )

    FileOpsDialogsHost(viewModel = viewModel)
}

@Composable
internal fun PreviewAndDetailsDialogsHost(
    viewModel: FileManagerViewModel,
    folderTint: Color
) {
    val context = LocalContext.current
    val previewState by viewModel.previewState.collectAsStateWithLifecycle()
    val previewPrefsFlow = remember(viewModel) {
        viewModel.settingsState
            .map {
                PreviewPrefsSlice(
                    favoritePaths = it.preferences.favoritePaths,
                    videoAutoPlayNext = it.preferences.videoAutoPlayNext
                )
            }
            .distinctUntilChanged()
    }
    val previewPrefs by previewPrefsFlow.collectAsStateWithLifecycle(
        initialValue = remember(viewModel) {
            val s = viewModel.settingsState.value
            PreviewPrefsSlice(
                favoritePaths = s.preferences.favoritePaths,
                videoAutoPlayNext = s.preferences.videoAutoPlayNext
            )
        }
    )

    previewState.detailsFile?.let { file ->
        FileDetailsDialog(
            item = file,
            onDismiss = { viewModel.closeDetails() }
        )
    }

    if (previewState.multiDetailsItems.isNotEmpty()) {
        MultiFilePropertiesDialog(
            items = previewState.multiDetailsItems,
            onAnalyzeFolder = { viewModel.openAnalyzerTab() },
            onDismiss = { viewModel.closeMultiDetails() }
        )
    }

    previewState.previewFile?.let { previewItem ->
        InAppMediaViewerDialog(
            item = previewItem,
            playlist = previewState.previewPlaylist,
            textContent = previewState.previewTextContent,
            isLoading = previewState.isPreviewLoading,
            folderTint = folderTint,
            favoritePaths = previewPrefs.favoritePaths,
            videoPositions = previewState.videoPositions,
            videoAutoPlayNext = previewPrefs.videoAutoPlayNext,
            onSetVideoAutoPlayNext = { enabled -> viewModel.setVideoAutoPlayNext(enabled) },
            onSaveVideoPosition = { path, pos -> viewModel.saveVideoPosition(path, pos) },
            onPlayVideoAsBackgroundAudio = { videoItem, pos ->
                viewModel.playVideoAsBackgroundAudio(
                    context = context,
                    videoItem = videoItem,
                    startPositionMs = pos,
                    playlist = previewState.previewPlaylist,
                    autoAdvance = previewPrefs.videoAutoPlayNext
                )
            },
            onSaveRotatedImage = { img, deg, onDone -> viewModel.saveRotatedImage(img, deg, onDone) },
            audioAutoAdvance = previewState.previewAudioAutoAdvance,
            savedPlaylists = previewState.savedPlaylists,
            onLoadAllAudioSongs = { viewModel.loadAllAudioTracks() },
            onResolvePlaylistItems = { paths -> viewModel.resolvePlaylistItems(paths) },
            onSaveAudioPlaylist = { name, paths, existingId ->
                viewModel.saveAudioPlaylist(name, paths, existingId)
            },
            onDeleteAudioPlaylist = { id -> viewModel.deleteSavedAudioPlaylist(id) },
            onAddTrackToAudioPlaylist = { id, path -> viewModel.addTrackToSavedPlaylist(id, path) },
            onRemoveTrackFromSavedPlaylist = { id, path -> viewModel.removeTrackFromSavedPlaylist(id, path) },
            onUpdateSavedPlaylistOrder = { id, orderedPaths ->
                viewModel.updateSavedPlaylistOrder(id, orderedPaths)
            },
            onDeleteAudioFile = { audioItem -> viewModel.deletePaths(listOf(audioItem.path), permanent = false) },
            onToggleFavorite = { path -> viewModel.toggleFavorite(path) },
            onDeleteImage = { img -> viewModel.deletePreviewImage(img) },
            onRenameImage = { img, newName -> viewModel.renameItem(img, newName) },
            onLoadImageAlbums = { imgPath -> viewModel.loadImageAlbumFolders(imgPath) },
            onAddImageToAlbum = { img, folder, newName, moveInstead ->
                viewModel.addImageToAlbum(img, folder, newName, moveInstead)
            },
            onDismiss = { viewModel.closePreview() },
            onSelectItem = { viewModel.selectPreviewItem(it) },
            onOpenExternal = { viewModel.openExternally(it) },
            onShare = {
                if (FileIntents.readShareMode(context) == ShareMode.COMPATIBILITY) {
                    viewModel.closePreview()
                }
                viewModel.shareItems(listOf(it.path))
            },
            onSaveText = { updated -> viewModel.savePreviewText(updated) },
            onExtractZip = { item, createSubfolder, password -> viewModel.extractZipFile(item, createSubfolder, password = password) },
            onExtractSelectedZipEntries = { item, selectedEntries, createSubfolder, password ->
                viewModel.extractZipFile(item, createSubfolder, selectedEntries, password)
            },
            onPreviewZipEntry = { zipItem, entryName, password ->
                viewModel.previewZipEntry(zipItem, entryName, password)
            }
        )
    }
}

@Composable
internal fun FileOpsDialogsHost(
    viewModel: FileManagerViewModel
) {
    val fileOpsState by viewModel.fileOpsState.collectAsStateWithLifecycle()

    fileOpsState.pendingPasteConflict?.let { conflict ->
        PasteConflictDialog(
            conflictState = conflict,
            onResolve = { resolution, applyToAll ->
                viewModel.resolvePasteConflict(resolution, applyToAll)
            },
            onDismiss = { viewModel.dismissPasteConflict() }
        )
    }

    fileOpsState.operationProgress?.let { progress ->
        FileOperationProgressDialog(
            progress = progress,
            onCancel = { viewModel.cancelActiveOperation() },
            onTogglePause = { viewModel.toggleTransferPause() }
        )
    }
}
