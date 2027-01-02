package com.example.ui

import com.example.viewmodel.openCloudFileLocation
import com.example.viewmodel.deleteCloudFile
import com.example.viewmodel.renameCloudFile
import com.example.viewmodel.downloadCloudFile
import com.example.viewmodel.setCloudUploadMinimized
import com.example.viewmodel.dismissCloudUploadTask
import com.example.viewmodel.cancelCloudUpload
import com.example.viewmodel.resumeCloudUpload
import com.example.viewmodel.pauseCloudUpload
import com.example.viewmodel.uploadUriToCloud
import com.example.viewmodel.createCloudFolder
import com.example.viewmodel.navigateCloudUp
import com.example.viewmodel.navigateCloudBreadcrumb
import com.example.viewmodel.loadCloudTextPreview
import com.example.viewmodel.openCloudFolder
import com.example.viewmodel.searchCloudDrive
import com.example.viewmodel.loadMoreCloudFiles
import com.example.viewmodel.refreshCloudDrive
import com.example.viewmodel.disconnectCloudAccount
import com.example.viewmodel.selectCloudAccount
import com.example.viewmodel.handleCloudOAuthRedirect
import com.example.viewmodel.dismissCloudSetupGuidance
import com.example.viewmodel.cancelCloudAuthentication
import com.example.viewmodel.setCloudAuthenticating
import com.example.viewmodel.connectCloudProvider
import com.example.viewmodel.isCloudProviderConfigured
import com.example.viewmodel.openCloudDriveTab
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items as staggeredItems
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.cloud.CloudProvider
import com.example.model.ArchiveSubFilter
import com.example.model.DocumentSubFilter
import com.example.model.FileItem
import com.example.model.FolderColorPreset
import com.example.model.QuickFilter
import com.example.model.SortDirection
import com.example.model.SortOption
import com.example.model.TabKind
import com.example.model.ThemeMode
import com.example.model.ViewDensity
import com.example.model.ViewPreset
import com.example.model.ViewStyle
import com.example.model.WorkspaceTab
import com.example.ui.components.ArchiveFilterBar
import com.example.ui.components.CleanerScreen
import com.example.ui.components.CloudDriveScreen
import com.example.ui.components.DocumentFilterHeader
import com.example.ui.components.EmptyDirectoryState
import com.example.ui.components.FileGalleryGridTile
import com.example.ui.components.FileGridTileByPreset
import com.example.ui.components.FileModernListRow
import com.example.ui.components.FileRowByPreset
import com.example.ui.components.FileWaterfallCard
import com.example.ui.components.InstalledAppsScreen
import com.example.ui.components.MediaActiveGroupHeader
import com.example.ui.components.MediaFolderChipBar
import com.example.ui.components.MediaFolderGroupsGrid
import com.example.ui.components.OverviewScreen
import com.example.ui.components.StorageAnalyzerScreen
import com.example.ui.components.VaultLockGateOverlay
import com.example.ui.components.ViewOnPcScreen
import com.example.ui.components.buildMediaFolderGroups
import com.example.util.WallpaperImageOptimizer
import com.example.viewmodel.FileManagerViewModel
import com.example.viewmodel.SelectionUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.random.Random

internal data class ShellAppearanceSlice(
    val themeMode: ThemeMode,
    val atmosphericBackground: Boolean,
    val panelBlur: Float,
    val customWallpaperPath: String?,
    val backgroundBlurDp: Float,
    val folderColor: FolderColorPreset,
    val isVaultLockedEnabled: Boolean,
    val isVaultUnlocked: Boolean
)

internal data class PreviewFlagsSlice(
    val isAudioPreviewOpen: Boolean,
    val hasPreviewOrDetails: Boolean
)

internal data class CloudViewPrefsSlice(
    val viewPreset: ViewPreset,
    val sortOption: SortOption,
    val sortDirection: SortDirection
)

internal data class BrowserPrefsSlice(
    val viewPreset: ViewPreset,
    val favoritePaths: Set<String>,
    val recentMediaFolderPaths: List<String>,
    val isVaultLockedEnabled: Boolean,
    val vaultPinHash: String?,
    val vaultBiometricEnabled: Boolean,
    val isVaultUnlocked: Boolean
)

internal data class PreviewPrefsSlice(
    val favoritePaths: Set<String>,
    val videoAutoPlayNext: Boolean
)

internal data class BrowserOverviewSlice(
    val personalSpacePath: String,
    val storageUsedPercent: Int
)

@Composable
internal fun WorkspaceTabPageContent(
    tab: WorkspaceTab,
    pageIndex: Int,
    folderTint: Color,
    isWideScreen: Boolean,
    isInteractiveSelectionPane: Boolean,
    viewModel: FileManagerViewModel,
    onRequestAllFilesPermission: () -> Unit,
    onShowCreateFolder: () -> Unit,
    onShowCreateTextFile: () -> Unit,
    onShowAppearance: () -> Unit,
    onPaneItemClick: (FileItem) -> Unit,
    onPaneItemLongClick: (FileItem) -> Unit
) {
    when (tab.kind) {
        TabKind.HOMEPAGE -> {
            val overviewState by viewModel.overviewState.collectAsStateWithLifecycle()
            val hasRecordedRecentHistoryFlow = remember(viewModel) {
                viewModel.settingsState
                    .map { it.preferences.recentFilePaths.isNotEmpty() }
                    .distinctUntilChanged()
            }
            val hasRecordedRecentHistory by hasRecordedRecentHistoryFlow.collectAsStateWithLifecycle(
                initialValue = remember(viewModel) {
                    viewModel.settingsState.value.preferences.recentFilePaths.isNotEmpty()
                }
            )
            val storageBreakdownFlow = remember(viewModel) {
                viewModel.analyzerState
                    .map { it.comprehensiveAnalysis?.overview }
                    .distinctUntilChanged()
            }
            val storageBreakdown by storageBreakdownFlow.collectAsStateWithLifecycle(
                initialValue = remember(viewModel) {
                    viewModel.analyzerState.value.comprehensiveAnalysis?.overview
                }
            )
            OverviewScreen(
                storageSummary = overviewState.storageSummary,
                categoryCounts = overviewState.categoryCounts,
                hasAllFilesPermission = overviewState.hasAllFilesPermission,
                primaryRootPath = overviewState.primaryRootPath,
                favorites = overviewState.favorites,
                recentFiles = overviewState.recentFiles,
                hasRecordedRecentHistory = hasRecordedRecentHistory,
                onRequestAllFilesPermission = onRequestAllFilesPermission,
                onOpenStorageTab = { viewModel.openStorageInNewTab() },
                onOpenPersonalSpaceTab = { viewModel.openPersonalSpaceTab() },
                onOpenCategoryTab = { viewModel.openCategoryInNewTab(it) },
                onOpenDirectoryTab = { path, label ->
                    viewModel.openStorageInNewTab(path = path, label = label)
                },
                onOpenFileOrFolder = { viewModel.openRecentOrFavoriteItem(it) },
                onRemoveBookmark = { viewModel.toggleFavorite(it) },
                onClearRecentHistory = { viewModel.clearRecentFilesHistory() },
                onOpenRecycleBinTab = { viewModel.openRecycleBinTab() },
                onOpenAnalyzerTab = { viewModel.openAnalyzerTab() },
                onOpenCleanerTab = { viewModel.openCleanerTab() },
                onOpenViewOnPcTab = { viewModel.openViewOnPcTab() },
                onOpenCloudDriveTab = { viewModel.openCloudDriveTab() },
                onOpenInstalledAppsTab = { viewModel.openInstalledAppsTab() },
                onCreateNoteClick = onShowCreateTextFile,
                onOpenAppearanceSettings = onShowAppearance,
                storageBreakdown = storageBreakdown
            )
        }

        TabKind.APP_MANAGER -> {
            val appState = viewModel.installedAppsTabState?.takeIf { it.tabId == tab.id } ?: return
            val workspace by viewModel.workspaceState.collectAsStateWithLifecycle()
            InstalledAppsScreen(
                state = appState,
                isActive = workspace.activeTab.id == tab.id,
                onActivate = { viewModel.selectTab(pageIndex) },
                onOpenApkFiles = { viewModel.openCategoryInNewTab(QuickFilter.APPS) }
            )
        }

        TabKind.VIEW_ON_PC -> {
            val viewOnPcState by viewModel.viewOnPcState.collectAsStateWithLifecycle()
            val primaryRootPathFlow = remember(viewModel) {
                viewModel.overviewState
                    .map { it.primaryRootPath }
                    .distinctUntilChanged()
            }
            val primaryRootPath by primaryRootPathFlow.collectAsStateWithLifecycle(
                initialValue = remember(viewModel) { viewModel.overviewState.value.primaryRootPath }
            )
            ViewOnPcScreen(
                settings = viewOnPcState.viewOnPcSettings,
                runtimeState = viewOnPcState.viewOnPcRuntime,
                defaultRootPath = primaryRootPath,
                onToggleServer = { viewModel.toggleViewOnPcServer() },
                onUpdateSettings = { viewModel.updateViewOnPcSettings(it) },
                onClearHistory = { viewModel.clearViewOnPcHistory() },
                onShowMessage = { msg -> viewModel.showTransientMessage(msg) }
            )
        }

        TabKind.CLOUD_DRIVE -> {
            val cloudDriveState by viewModel.cloudDriveState.collectAsStateWithLifecycle()
            val cloudPrefsFlow = remember(viewModel) {
                viewModel.settingsState
                    .map {
                        CloudViewPrefsSlice(
                            viewPreset = it.preferences.viewPreset,
                            sortOption = it.preferences.sortOption,
                            sortDirection = it.preferences.sortDirection
                        )
                    }
                    .distinctUntilChanged()
            }
            val cloudPrefs by cloudPrefsFlow.collectAsStateWithLifecycle(
                initialValue = remember(viewModel) {
                    val p = viewModel.settingsState.value.preferences
                    CloudViewPrefsSlice(
                        viewPreset = p.viewPreset,
                        sortOption = p.sortOption,
                        sortDirection = p.sortDirection
                    )
                }
            )
            CloudDriveScreen(
                state = cloudDriveState,
                isGoogleConfigured = viewModel.isCloudProviderConfigured(CloudProvider.GOOGLE_DRIVE),
                viewPreset = cloudPrefs.viewPreset,
                sortOption = cloudPrefs.sortOption,
                sortDirection = cloudPrefs.sortDirection,
                onSelectViewPreset = { viewModel.setViewPreset(it) },
                onConnectProvider = { provider, openUrl -> viewModel.connectCloudProvider(provider, openUrl) },
                onSelectAccount = { viewModel.selectCloudAccount(it) },
                onDisconnectAccount = { viewModel.disconnectCloudAccount(it) },
                onRefresh = { viewModel.refreshCloudDrive() },
                onLoadMore = { viewModel.loadMoreCloudFiles() },
                onSearchQueryChange = { viewModel.searchCloudDrive(it) },
                onOpenFolder = { viewModel.openCloudFolder(it) },
                onNavigateBreadcrumb = { viewModel.navigateCloudBreadcrumb(it) },
                onNavigateUp = { viewModel.navigateCloudUp() },
                onCreateFolder = { viewModel.createCloudFolder(it) },
                onUploadUri = { viewModel.uploadUriToCloud(it) },
                onPauseUpload = { viewModel.pauseCloudUpload(it) },
                onResumeUpload = { viewModel.resumeCloudUpload(it) },
                onCancelUpload = { viewModel.cancelCloudUpload(it) },
                onDismissUploadTask = { viewModel.dismissCloudUploadTask(it) },
                onSetUploadMinimized = { viewModel.setCloudUploadMinimized(it) },
                onDownloadFile = { viewModel.downloadCloudFile(it) },
                onResumePendingDownload = { viewModel.resumePendingDriveDownload(it) },
                onDiscardPendingDownload = { viewModel.discardPendingDriveDownload(it) },
                onRenameFile = { item, newName -> viewModel.renameCloudFile(item, newName) },
                onDeleteFile = { viewModel.deleteCloudFile(it) },
                onOpenLocation = { viewModel.openCloudFileLocation(it) },
                onNativeGoogleSignInSuccess = { email, token -> viewModel.completeNativeGoogleDriveSignIn(email, token) },
                onNativeGoogleSignInError = { msg, showSha1 -> viewModel.onNativeGoogleSignInError(msg, showSha1) },
                onOAuthRedirectUri = { uri -> viewModel.handleCloudOAuthRedirect(uri) },
                onSetAuthenticating = { viewModel.setCloudAuthenticating(it) },
                onCancelAuthentication = { viewModel.cancelCloudAuthentication() },
                onDismissGoogleSha1Dialog = { viewModel.dismissGoogleSha1Dialog() },
                onDismissSetupGuidance = { viewModel.dismissCloudSetupGuidance() },
                onLoadTextPreview = { item -> viewModel.loadCloudTextPreview(item) }
            )
        }

        TabKind.CLEANER -> {
            val cleanerState by viewModel.cleanerState.collectAsStateWithLifecycle()
            CleanerScreen(
                cleanerState = cleanerState,
                onRescan = { viewModel.scanJunkFiles() },
                onToggleGroup = { viewModel.toggleCleanerGroup(it) },
                onToggleDuplicateCluster = { viewModel.toggleDuplicateCluster(it) },
                onToggleItem = { viewModel.toggleCleanerItem(it) },
                onSelectAll = { viewModel.selectAllCleanerItems() },
                onClearSelection = { viewModel.clearCleanerSelection() },
                onCleanConfirmed = { viewModel.cleanSelectedJunk() },
                onOpenItemLocation = { item ->
                    viewModel.openStorageInNewTab(path = item.parentPath)
                },
                onViewCleanerItem = { item ->
                    viewModel.openCleanerItem(item)
                },
                onCleanerItemDetails = { item ->
                    viewModel.showCleanerItemDetails(item)
                }
            )
        }

        TabKind.ANALYZER -> {
            val analyzerState by viewModel.analyzerState.collectAsStateWithLifecycle()
            StorageAnalyzerScreen(
                analysis = analyzerState.comprehensiveAnalysis,
                activeFilter = analyzerState.analyzeFilter,
                isLoading = analyzerState.isAnalyzerLoading,
                folderTint = folderTint,
                onSelectFilter = { viewModel.setAnalyzeFilter(it) },
                onFolderClick = { stat ->
                    val file = File(stat.path)
                    if (file.isDirectory) {
                        viewModel.openStorageInNewTab(stat.path, stat.name)
                    }
                },
                onFileClick = { fileItem -> viewModel.onItemClick(fileItem) },
                onDeleteItems = { paths, permanent ->
                    viewModel.deletePaths(paths, permanent)
                },
                onOpenDuplicatePath = { path ->
                    val parent = File(path).parentFile
                    if (parent != null && parent.exists()) {
                        viewModel.openStorageInNewTab(parent.absolutePath, parent.name)
                    }
                },
                onRefreshAnalysis = { viewModel.refreshAnalyzer() }
            )
        }

        TabKind.DIRECTORY, TabKind.CATEGORY, TabKind.RECYCLE_BIN -> {
            val browserOverviewFlow = remember(viewModel) {
                viewModel.overviewState
                    .map {
                        BrowserOverviewSlice(
                            personalSpacePath = it.personalSpacePath,
                            storageUsedPercent = ((it.storageSummary?.usedFraction ?: 0f) * 100f)
                                .toInt()
                                .coerceIn(0, 100)
                        )
                    }
                    .distinctUntilChanged()
            }
            val browserOverview by browserOverviewFlow.collectAsStateWithLifecycle(
                initialValue = remember(viewModel) {
                    val o = viewModel.overviewState.value
                    BrowserOverviewSlice(
                        personalSpacePath = o.personalSpacePath,
                        storageUsedPercent = ((o.storageSummary?.usedFraction ?: 0f) * 100f)
                            .toInt()
                            .coerceIn(0, 100)
                    )
                }
            )
            val browserPrefsFlow = remember(viewModel) {
                viewModel.settingsState
                    .map {
                        BrowserPrefsSlice(
                            viewPreset = it.preferences.viewPreset,
                            favoritePaths = it.preferences.favoritePaths,
                            recentMediaFolderPaths = it.preferences.recentMediaFolderPaths,
                            isVaultLockedEnabled = it.preferences.isVaultLockedEnabled,
                            vaultPinHash = it.preferences.vaultPinHash,
                            vaultBiometricEnabled = it.preferences.vaultBiometricEnabled,
                            isVaultUnlocked = it.isVaultUnlocked
                        )
                    }
                    .distinctUntilChanged()
            }
            val browserPrefs by browserPrefsFlow.collectAsStateWithLifecycle(
                initialValue = remember(viewModel) {
                    val s = viewModel.settingsState.value
                    BrowserPrefsSlice(
                        viewPreset = s.preferences.viewPreset,
                        favoritePaths = s.preferences.favoritePaths,
                        recentMediaFolderPaths = s.preferences.recentMediaFolderPaths,
                        isVaultLockedEnabled = s.preferences.isVaultLockedEnabled,
                        vaultPinHash = s.preferences.vaultPinHash,
                        vaultBiometricEnabled = s.preferences.vaultBiometricEnabled,
                        isVaultUnlocked = s.isVaultUnlocked
                    )
                }
            )
            val isVaultLockedHere = isVaultDirectoryTab(tab, browserOverview.personalSpacePath) &&
                browserPrefs.isVaultLockedEnabled &&
                !browserPrefs.isVaultUnlocked

            if (isVaultLockedHere) {
                VaultLockGateOverlay(
                    storedPinHash = browserPrefs.vaultPinHash.orEmpty(),
                    biometricEnabled = browserPrefs.vaultBiometricEnabled,
                    onUnlockSuccess = { viewModel.unlockVault() },
                    onExitTab = {
                        if (tab.isClosable) {
                            viewModel.closeTab(pageIndex)
                        } else {
                            viewModel.selectTab(0)
                        }
                    }
                )
            } else {
                val selectionState = if (isInteractiveSelectionPane) {
                    viewModel.selectionState.collectAsStateWithLifecycle()
                } else remember { mutableStateOf(SelectionUiState()) }
                TabFileBrowserContent(
                    tab = tab,
                    viewPreset = browserPrefs.viewPreset,
                    selectionState = selectionState,
                    favoritePaths = browserPrefs.favoritePaths,
                    recentMediaFolderPaths = browserPrefs.recentMediaFolderPaths,
                    folderTint = folderTint,
                    storageUsedPercent = browserOverview.storageUsedPercent,
                    isWideScreen = isWideScreen,
                    onItemClick = onPaneItemClick,
                    onItemLongClick = onPaneItemLongClick,
                    onCreateFolderClick = onShowCreateFolder,
                    onLoadDirectoryPage = { all -> viewModel.loadMoreDirectory(tab.id, all) },
                    onSelectFolderGroup = { folderPath ->
                        viewModel.selectMediaFolderGroup(tab.id, folderPath)
                    },
                    onSelectDocumentSubFilter = { docFilter ->
                        viewModel.selectDocumentSubFilter(tab.id, docFilter)
                    },
                    onSelectArchiveSubFilter = { archiveFilter ->
                        viewModel.selectArchiveSubFilter(tab.id, archiveFilter)
                    },
                    onOpenSourceFolder = { path, label ->
                        viewModel.openStorageInNewTab(path = path, label = label)
                    }
                )
            }
        }
    }
}

internal fun isVaultDirectoryTab(tab: WorkspaceTab, personalSpacePath: String): Boolean {
    if (tab.kind != TabKind.DIRECTORY || personalSpacePath.isBlank()) return false
    return tab.currentPath == personalSpacePath ||
        tab.currentPath.startsWith("$personalSpacePath${File.separator}")
}

@Composable
internal fun AtmosphericBackdrop(
    isDark: Boolean,
    enableStars: Boolean,
    customWallpaperPath: String?,
    blurDp: Float
) {
    val wallpaperMeta by produceState<Pair<File, Long>?>(
        initialValue = null,
        key1 = customWallpaperPath
    ) {
        value = withContext(Dispatchers.IO) {
            customWallpaperPath
                ?.let { File(it) }
                ?.takeIf { it.exists() }
                ?.let { it to it.lastModified() }
        }
    }

    if (wallpaperMeta != null) {
        val (wallpaperFile, lastModified) = wallpaperMeta!!
        val blurBucket = (blurDp * 2f).toInt() / 2f
        val backdropBitmap by produceState<ImageBitmap?>(
            initialValue = null,
            key1 = wallpaperFile.absolutePath,
            key2 = lastModified,
            key3 = blurBucket
        ) {
            value = withContext(Dispatchers.IO) {
                WallpaperImageOptimizer.loadBackdropBitmap(wallpaperFile, blurBucket)?.asImageBitmap()
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            backdropBitmap?.let { bmp ->
                Image(
                    bitmap = bmp,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            val scrimColor = if (isDark) {
                val alpha = (0.48f + (blurDp / 10f) * 0.12f).coerceIn(0.48f, 0.60f)
                Color(0xFF0A2038).copy(alpha = alpha)
            } else {
                val alpha = (0.80f + (blurDp / 10f) * 0.06f).coerceIn(0.80f, 0.86f)
                Color(0xFFF1F5F9).copy(alpha = alpha)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scrimColor)
            )
        }
        return
    }

    if (!isDark) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        )
        return
    }

    val stars = remember {
        val rng = Random(2026)
        List(75) {
            Triple(rng.nextFloat(), rng.nextFloat(), rng.nextFloat() * 1.6f + 0.6f)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawWithCache {
                val bgBrush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF081D33),
                        Color(0xFF0F2C4C),
                        Color(0xFF071A2E)
                    )
                )
                val glowCenter = Offset(size.width * 0.72f, size.height * 0.24f)
                val glowRadius = size.maxDimension * 0.55f
                val glowBrush = Brush.radialGradient(
                    colors = listOf(Color(0x2229B6F6), Color.Transparent),
                    center = glowCenter,
                    radius = glowRadius
                )
                val softStarFactor = (blurDp / 10f).coerceIn(0f, 1f)
                val starHaloScale = 1.6f + softStarFactor * 1.4f
                val starCoreAlpha = 0.24f - softStarFactor * 0.06f
                onDrawBehind {
                    drawRect(brush = bgBrush)
                    drawCircle(brush = glowBrush, center = glowCenter, radius = glowRadius)
                    if (enableStars) {
                        stars.forEach { (xf, yf, radius) ->
                            val center = Offset(size.width * xf, size.height * yf)
                            if (softStarFactor > 0.05f) {
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.07f),
                                    radius = radius * starHaloScale,
                                    center = center
                                )
                            }
                            drawCircle(
                                color = Color.White.copy(alpha = starCoreAlpha),
                                radius = radius,
                                center = center
                            )
                        }
                    }
                }
            }
    )
}

@Composable
internal fun TabFileBrowserContent(
    tab: WorkspaceTab,
    viewPreset: ViewPreset,
    selectionState: State<SelectionUiState>,
    favoritePaths: Set<String>,
    recentMediaFolderPaths: List<String>,
    folderTint: Color,
    storageUsedPercent: Int,
    isWideScreen: Boolean,
    onItemClick: (FileItem) -> Unit,
    onItemLongClick: (FileItem) -> Unit,
    onCreateFolderClick: () -> Unit,
    onLoadDirectoryPage: (Boolean) -> Unit,
    onSelectFolderGroup: (String?) -> Unit,
    onSelectDocumentSubFilter: (DocumentSubFilter?) -> Unit,
    onSelectArchiveSubFilter: (ArchiveSubFilter?) -> Unit,
    onOpenSourceFolder: (folderPath: String, label: String) -> Unit
) {
    val isSelectionMode by remember(selectionState) {
        derivedStateOf(structuralEqualityPolicy()) { selectionState.value.isSelectionMode }
    }
    val folderGroups = remember(
        tab.items,
        tab.rootLabel,
        tab.supportsFolderGrouping,
        recentMediaFolderPaths
    ) {
        if (tab.supportsFolderGrouping) {
            buildMediaFolderGroups(
                items = tab.items,
                fallbackRootLabel = tab.rootLabel.ifBlank { "Local Data" },
                recentFolderPaths = recentMediaFolderPaths
            )
        } else {
            emptyList()
        }
    }
    val visibleItems = remember(
        tab.items,
        tab.selectedFolderGroupPath,
        tab.supportsFolderGrouping,
        tab.selectedDocumentSubFilter,
        tab.supportsDocumentSubFilters,
        tab.selectedArchiveSubFilter,
        tab.supportsArchiveSubFilters
    ) {
        tab.displayedItems
    }

    val directoryTotal = tab.directoryPageTotal?.takeIf { !tab.isSearchActive }
    val renderedItems = visibleItems
    val canAutoLoadMore = directoryTotal != null && renderedItems.size < directoryTotal && !tab.isLoading

    val activeGroupPath = tab.selectedFolderGroupPath
    val activeGroup = remember(folderGroups, activeGroupPath) {
        if (activeGroupPath == null || activeGroupPath == WorkspaceTab.ALL_MEDIA_GROUP_KEY) {
            null
        } else {
            folderGroups.firstOrNull { it.folderPath == activeGroupPath }
        }
    }
    val allPreviewCovers = remember(folderGroups, tab.items) {
        if (folderGroups.size >= 4) {
            folderGroups.take(4).map { it.coverItem }
        } else {
            tab.items.take(1)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (directoryTotal != null && visibleItems.size < directoryTotal) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Đã tải ${visibleItems.size}/$directoryTotal", modifier = Modifier.weight(1f))
                    TextButton(enabled = !tab.isLoading, onClick = { onLoadDirectoryPage(false) }) { Text("Tải thêm") }
                    TextButton(enabled = !tab.isLoading, onClick = { onLoadDirectoryPage(true) }) { Text(if (directoryTotal - visibleItems.size > 3_000) "Tải 3.000" else "Tất cả") }
                }
                if (isSelectionMode) {
                    Text(
                        "Chọn tất cả chỉ áp dụng các mục đã tải.",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
        if (tab.isLoading && tab.items.isEmpty()) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (tab.supportsFolderGrouping && !tab.isSearchActive && tab.items.isNotEmpty()) {
            if (activeGroupPath != null) {
                MediaActiveGroupHeader(
                    selectedFolderPath = activeGroupPath,
                    activeGroup = activeGroup,
                    totalCount = tab.items.size,
                    folderTint = folderTint,
                    rootPath = tab.rootPath,
                    onBackToGroups = { onSelectFolderGroup(null) },
                    onOpenSourceFolder = onOpenSourceFolder
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            }
            MediaFolderChipBar(
                quickFilter = tab.quickFilter ?: QuickFilter.IMAGES,
                totalCount = tab.items.size,
                groups = folderGroups,
                selectedFolderPath = activeGroupPath,
                onSelectGroup = { key -> onSelectFolderGroup(key) }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        }

        if (tab.supportsDocumentSubFilters && !tab.isSearchActive) {
            DocumentFilterHeader(
                allItems = tab.items,
                selectedSubFilter = tab.selectedDocumentSubFilter,
                storageUsedPercent = storageUsedPercent,
                onSelectSubFilter = onSelectDocumentSubFilter
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        }

        if (tab.supportsArchiveSubFilters && !tab.isSearchActive) {
            ArchiveFilterBar(
                totalCount = tab.items.size,
                filteredCount = visibleItems.size,
                selectedSubFilter = tab.selectedArchiveSubFilter,
                onSelectSubFilter = onSelectArchiveSubFilter
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        }

        Box(modifier = Modifier.fillMaxSize()) {
        when {
            tab.errorMessage != null -> {
                EmptyDirectoryState(
                    title = "Không thể mở mục này",
                    subtitle = tab.errorMessage
                )
            }

            !tab.isLoading && tab.items.isEmpty() -> {
                EmptyDirectoryState(
                    title = when {
                        tab.isSearchActive -> "Không tìm thấy kết quả"
                        tab.kind == TabKind.RECYCLE_BIN -> "Recycle Bin đang trống"
                        tab.kind == TabKind.CATEGORY -> "Chưa có tệp ${tab.title.lowercase()}"
                        else -> "Thư mục đang trống"
                    },
                    subtitle = when {
                        tab.isSearchActive -> "Thử từ khóa khác hoặc bật hiển thị tệp ẩn."
                        tab.kind == TabKind.RECYCLE_BIN -> "Các tệp đã xóa sẽ tạm nằm ở đây trước khi xóa vĩnh viễn."
                        tab.kind == TabKind.DIRECTORY -> "Nhấn Mới ở thanh dưới để tạo thư mục hoặc ghi chú."
                        else -> "Không có tệp nào phù hợp trong bộ nhớ."
                    },
                    actionLabel = if (tab.kind == TabKind.DIRECTORY && !tab.isSearchActive) {
                        stringResource(R.string.action_new_folder)
                    } else {
                        null
                    },
                    onActionClick = onCreateFolderClick
                )
            }

            tab.isShowingMediaGroupGrid -> {
                MediaFolderGroupsGrid(
                    quickFilter = tab.quickFilter ?: QuickFilter.IMAGES,
                    totalCount = tab.items.size,
                    allPreviewCovers = allPreviewCovers,
                    groups = folderGroups,
                    isWideScreen = isWideScreen,
                    onSelectGroup = { key -> onSelectFolderGroup(key) }
                )
            }

            !tab.isLoading && visibleItems.isEmpty() -> {
                val activeDocFilter = tab.selectedDocumentSubFilter
                val activeArchiveFilter = tab.selectedArchiveSubFilter
                EmptyDirectoryState(
                    title = when {
                        tab.isSearchActive -> "Không tìm thấy kết quả"
                        activeDocFilter != null -> "Chưa có tệp ${activeDocFilter.badgeLabel}"
                        activeArchiveFilter != null -> "Chưa có tệp ${activeArchiveFilter.label}"
                        else -> "Nhóm đang trống"
                    },
                    subtitle = when {
                        tab.isSearchActive -> "Thử từ khóa khác hoặc bật hiển thị tệp ẩn."
                        activeDocFilter != null -> "Chọn loại tài liệu khác ở các thẻ phía trên hoặc bấm Tất cả."
                        activeArchiveFilter != null -> "Chọn định dạng nén khác hoặc bấm All để xem toàn bộ tệp nén."
                        else -> "Không còn tệp nào trong thư mục này."
                    },
                    actionLabel = when {
                        activeDocFilter != null -> "Xem tất cả tài liệu"
                        activeArchiveFilter != null -> "Xem tất cả tệp nén"
                        tab.supportsFolderGrouping && activeGroupPath != null -> "Quay lại nhóm"
                        else -> null
                    },
                    onActionClick = {
                        when {
                            activeDocFilter != null -> onSelectDocumentSubFilter(null)
                            activeArchiveFilter != null -> onSelectArchiveSubFilter(null)
                            else -> onSelectFolderGroup(null)
                        }
                    }
                )
            }

            viewPreset.style == ViewStyle.GALLERY_GRID -> {
                val columns = if (isWideScreen) 6 else 4
                val gridState = rememberLazyGridState()
                com.example.ui.components.FastScrollbar(renderedItems.size, { gridState.firstVisibleItemIndex }) { gridState.scrollToItem(it) }
                com.example.ui.components.ScrollToFocused(renderedItems) { gridState.scrollToItem(it) }
                LaunchedEffect(gridState, canAutoLoadMore, renderedItems.size) {
                    if (!canAutoLoadMore) return@LaunchedEffect
                    snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
                        .distinctUntilChanged()
                        .collect { lastVisible ->
                            if (lastVisible >= renderedItems.lastIndex - 6) {
                                onLoadDirectoryPage(false)
                            }
                        }
                }
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(columns),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("gallery_grid_view"),
                    contentPadding = PaddingValues(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(
                        items = renderedItems,
                        key = { it.path },
                        contentType = { if (it.isDirectory) "dir" else it.category.name }
                    ) { item ->
                        FileSelectionInteraction(selectionState, item.path) { itemSelected, selectionMode ->
                            FileGalleryGridTile(
                                item = item,
                                isSelected = itemSelected,
                                isSelectionMode = selectionMode,
                                isFavorite = favoritePaths.contains(item.path),
                                folderTint = folderTint,
                                onClick = { onItemClick(item) },
                                onLongClick = { onItemLongClick(item) }
                            )
                        }
                    }
                }
            }

            viewPreset.style == ViewStyle.WATERFALL -> {
                val columns = if (isWideScreen) 3 else 2
                val staggeredState = rememberLazyStaggeredGridState()
                com.example.ui.components.FastScrollbar(renderedItems.size, { staggeredState.firstVisibleItemIndex }) { staggeredState.scrollToItem(it) }
                com.example.ui.components.ScrollToFocused(renderedItems) { staggeredState.scrollToItem(it) }
                LaunchedEffect(staggeredState, canAutoLoadMore, renderedItems.size) {
                    if (!canAutoLoadMore) return@LaunchedEffect
                    snapshotFlow { staggeredState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
                        .distinctUntilChanged()
                        .collect { lastVisible ->
                            if (lastVisible >= renderedItems.lastIndex - 6) {
                                onLoadDirectoryPage(false)
                            }
                        }
                }
                LazyVerticalStaggeredGrid(
                    state = staggeredState,
                    columns = StaggeredGridCells.Fixed(columns),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("waterfall_view"),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalItemSpacing = 8.dp
                ) {
                    staggeredItems(
                        items = renderedItems,
                        key = { it.path },
                        contentType = { if (it.isDirectory) "dir" else it.category.name }
                    ) { item ->
                        FileSelectionInteraction(selectionState, item.path) { itemSelected, selectionMode ->
                            FileWaterfallCard(
                                item = item,
                                isSelected = itemSelected,
                                isSelectionMode = selectionMode,
                                isFavorite = favoritePaths.contains(item.path),
                                folderTint = folderTint,
                                onClick = { onItemClick(item) },
                                onLongClick = { onItemLongClick(item) }
                            )
                        }
                    }
                }
            }

            viewPreset.style == ViewStyle.MODERN_LIST -> {
                val listState = rememberLazyListState()
                com.example.ui.components.FastScrollbar(renderedItems.size, { listState.firstVisibleItemIndex }) { listState.scrollToItem(it) }
                com.example.ui.components.ScrollToFocused(renderedItems) { listState.scrollToItem(it) }
                LaunchedEffect(listState, canAutoLoadMore, renderedItems.size) {
                    if (!canAutoLoadMore) return@LaunchedEffect
                    snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
                        .distinctUntilChanged()
                        .collect { lastVisible ->
                            if (lastVisible >= renderedItems.lastIndex - 6) {
                                onLoadDirectoryPage(false)
                            }
                        }
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("modern_list_view"),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(
                        items = renderedItems,
                        key = { it.path },
                        contentType = { if (it.isDirectory) "dir" else it.category.name }
                    ) { item ->
                        FileSelectionInteraction(selectionState, item.path) { itemSelected, selectionMode ->
                            FileModernListRow(
                                item = item,
                                isSelected = itemSelected,
                                isSelectionMode = selectionMode,
                                isFavorite = favoritePaths.contains(item.path),
                                folderTint = folderTint,
                                onClick = { onItemClick(item) },
                                onLongClick = { onItemLongClick(item) }
                            )
                        }
                    }
                }
            }

            viewPreset.style == ViewStyle.ICON_GRID -> {
                val baseCols = when (viewPreset.density) {
                    ViewDensity.LARGE -> 3
                    ViewDensity.MEDIUM -> 4
                    ViewDensity.SMALL -> 5
                }
                val columns = if (isWideScreen) baseCols + 2 else baseCols
                val gridState = rememberLazyGridState()
                com.example.ui.components.FastScrollbar(renderedItems.size, { gridState.firstVisibleItemIndex }) { gridState.scrollToItem(it) }
                com.example.ui.components.ScrollToFocused(renderedItems) { gridState.scrollToItem(it) }
                LaunchedEffect(gridState, canAutoLoadMore, renderedItems.size) {
                    if (!canAutoLoadMore) return@LaunchedEffect
                    snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
                        .distinctUntilChanged()
                        .collect { lastVisible ->
                            if (lastVisible >= renderedItems.lastIndex - 6) {
                                onLoadDirectoryPage(false)
                            }
                        }
                }
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(columns),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(
                        items = renderedItems,
                        key = { it.path },
                        contentType = { if (it.isDirectory) "dir" else it.category.name }
                    ) { item ->
                        FileSelectionInteraction(selectionState, item.path) { itemSelected, selectionMode ->
                            FileGridTileByPreset(
                                item = item,
                                preset = viewPreset,
                                isSelected = itemSelected,
                                isSelectionMode = selectionMode,
                                isFavorite = favoritePaths.contains(item.path),
                                folderTint = folderTint,
                                onClick = { onItemClick(item) },
                                onLongClick = { onItemLongClick(item) }
                            )
                        }
                    }
                }
            }

            else -> {
                val listState = rememberLazyListState()
                com.example.ui.components.FastScrollbar(renderedItems.size, { listState.firstVisibleItemIndex }) { listState.scrollToItem(it) }
                com.example.ui.components.ScrollToFocused(renderedItems) { listState.scrollToItem(it) }
                LaunchedEffect(listState, canAutoLoadMore, renderedItems.size) {
                    if (!canAutoLoadMore) return@LaunchedEffect
                    snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
                        .distinctUntilChanged()
                        .collect { lastVisible ->
                            if (lastVisible >= renderedItems.lastIndex - 6) {
                                onLoadDirectoryPage(false)
                            }
                        }
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(
                        items = renderedItems,
                        key = { it.path },
                        contentType = { if (it.isDirectory) "dir" else it.category.name }
                    ) { item ->
                        FileSelectionInteraction(selectionState, item.path) { itemSelected, selectionMode ->
                            FileRowByPreset(
                                item = item,
                                preset = viewPreset,
                                isSelected = itemSelected,
                                isSelectionMode = selectionMode,
                                isFavorite = favoritePaths.contains(item.path),
                                folderTint = folderTint,
                                onClick = { onItemClick(item) },
                                onLongClick = { onItemLongClick(item) }
                            )
                        }
                    }
                }
            }
        }
        // Keep list geometry fixed while a nonempty directory refreshes.
        if (tab.isLoading && tab.items.isNotEmpty()) {
            LinearProgressIndicator(modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth())
        }
        }
    }
}
