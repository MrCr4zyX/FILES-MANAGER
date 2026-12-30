package com.example.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items as staggeredItems
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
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
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.audio.AudioPlaybackController
import com.example.model.ArchiveSubFilter
import com.example.model.ClipboardOperation
import com.example.model.ClipboardState
import com.example.model.DocumentSubFilter
import com.example.model.FileItem
import com.example.model.QuickFilter
import com.example.model.SearchFilterConfig
import com.example.model.TabKind
import com.example.model.ThemeMode
import com.example.model.ViewDensity
import com.example.model.ViewPreset
import com.example.model.ViewStyle
import com.example.model.WorkspaceTab
import com.example.ui.components.AdvancedSearchFilterBar
import com.example.ui.components.AppearanceSettingsDialog
import com.example.ui.components.ArchiveFilterBar
import com.example.ui.components.ArchiveExtractDialog
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Computer
import com.example.cloud.CloudProvider
import com.example.ui.components.BatchRenameDialog
import com.example.ui.components.CleanerScreen
import com.example.ui.components.InstalledAppsScreen
import com.example.ui.components.CloudDriveScreen
import com.example.ui.components.CreateFolderDialog
import com.example.ui.components.CreateTextFileDialog
import com.example.ui.components.CreateZipDialog
import com.example.ui.components.CrossPaneTransferBar
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.DocumentFilterHeader
import com.example.ui.components.DualPaneHeaderBar
import com.example.ui.components.EmptyDirectoryState
import com.example.ui.components.FileDetailsDialog
import com.example.ui.components.FileGalleryGridTile
import com.example.ui.components.FileGridTileByPreset
import com.example.ui.components.FileModernListRow
import com.example.ui.components.FileOperationProgressDialog
import com.example.ui.components.FileRowByPreset
import com.example.ui.components.FileWaterfallCard
import com.example.ui.components.InAppMediaViewerDialog
import com.example.ui.components.MediaActiveGroupHeader
import com.example.ui.components.MediaFolderChipBar
import com.example.ui.components.MediaFolderGroupsGrid
import com.example.ui.components.MiniAudioPlayerBar
import com.example.ui.components.toMiniBarInfo
import com.example.ui.components.MultiFilePropertiesDialog
import com.example.ui.components.OverviewScreen
import com.example.ui.components.PasteConflictDialog
import com.example.ui.components.RenameDialog
import com.example.ui.components.StorageAnalyzerScreen
import com.example.ui.components.TabSwitcherBottomSheet
import com.example.ui.components.VaultLockGateOverlay
import com.example.ui.components.VaultSecurityDialog
import com.example.ui.components.ViewAndSortDialog
import com.example.ui.components.ViewOnPcScreen
import com.example.ui.components.WallpaperCropDialog
import com.example.ui.components.buildMediaFolderGroups
import com.example.util.ArchiveDestinationPolicy
import com.example.util.FileIntents
import com.example.util.Formatters
import com.example.util.SelectionRangeUtils
import com.example.model.FolderColorPreset
import com.example.model.SortDirection
import com.example.model.SortOption
import com.example.viewmodel.FileManagerEvent
import com.example.viewmodel.FileManagerViewModel
import com.example.viewmodel.SelectionUiState
import com.example.viewmodel.WorkspaceUiState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.example.util.WallpaperImageOptimizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.random.Random

private data class ShellAppearanceSlice(
    val themeMode: ThemeMode,
    val atmosphericBackground: Boolean,
    val customWallpaperPath: String?,
    val backgroundBlurDp: Float,
    val folderColor: FolderColorPreset,
    val isVaultLockedEnabled: Boolean,
    val isVaultUnlocked: Boolean
)

private data class PreviewFlagsSlice(
    val isAudioPreviewOpen: Boolean,
    val hasPreviewOrDetails: Boolean
)

private data class CloudViewPrefsSlice(
    val viewPreset: ViewPreset,
    val sortOption: SortOption,
    val sortDirection: SortDirection
)

private data class BrowserPrefsSlice(
    val viewPreset: ViewPreset,
    val favoritePaths: Set<String>,
    val recentMediaFolderPaths: List<String>,
    val isVaultLockedEnabled: Boolean,
    val vaultPinHash: String?,
    val vaultBiometricEnabled: Boolean,
    val isVaultUnlocked: Boolean
)

private data class PreviewPrefsSlice(
    val favoritePaths: Set<String>,
    val videoAutoPlayNext: Boolean
)

private data class BrowserOverviewSlice(
    val personalSpacePath: String,
    val storageUsedPercent: Int
)

@Composable
fun FileManagerApp(
    viewModel: FileManagerViewModel
) {
    val workspaceState by viewModel.workspaceState.collectAsStateWithLifecycle()
    val selectionState by viewModel.selectionState.collectAsStateWithLifecycle()
    val shellAppearanceFlow = remember(viewModel) {
        viewModel.settingsState
            .map {
                ShellAppearanceSlice(
                    themeMode = it.preferences.themeMode,
                    atmosphericBackground = it.preferences.atmosphericBackground,
                    customWallpaperPath = it.preferences.customWallpaperPath,
                    backgroundBlurDp = it.preferences.backgroundBlurDp,
                    folderColor = it.preferences.folderColor,
                    isVaultLockedEnabled = it.preferences.isVaultLockedEnabled,
                    isVaultUnlocked = it.isVaultUnlocked
                )
            }
            .distinctUntilChanged()
    }
    val shellAppearance by shellAppearanceFlow.collectAsStateWithLifecycle(
        initialValue = remember(viewModel) {
            val s = viewModel.settingsState.value
            ShellAppearanceSlice(
                themeMode = s.preferences.themeMode,
                atmosphericBackground = s.preferences.atmosphericBackground,
                customWallpaperPath = s.preferences.customWallpaperPath,
                backgroundBlurDp = s.preferences.backgroundBlurDp,
                folderColor = s.preferences.folderColor,
                isVaultLockedEnabled = s.preferences.isVaultLockedEnabled,
                isVaultUnlocked = s.isVaultUnlocked
            )
        }
    )
    val personalSpacePathFlow = remember(viewModel) {
        viewModel.overviewState
            .map { it.personalSpacePath }
            .distinctUntilChanged()
    }
    val personalSpacePath by personalSpacePathFlow.collectAsStateWithLifecycle(
        initialValue = remember(viewModel) { viewModel.overviewState.value.personalSpacePath }
    )
    val previewFlagsFlow = remember(viewModel) {
        viewModel.previewState
            .map {
                PreviewFlagsSlice(
                    isAudioPreviewOpen = it.previewFile?.isAudioPreviewable == true,
                    hasPreviewOrDetails = it.previewFile != null || it.detailsFile != null
                )
            }
            .distinctUntilChanged()
    }
    val previewFlags by previewFlagsFlow.collectAsStateWithLifecycle(
        initialValue = remember(viewModel) {
            val p = viewModel.previewState.value
            PreviewFlagsSlice(
                isAudioPreviewOpen = p.previewFile?.isAudioPreviewable == true,
                hasPreviewOrDetails = p.previewFile != null || p.detailsFile != null
            )
        }
    )
    val miniAudioInfoFlow = remember {
        AudioPlaybackController.state
            .map { it.toMiniBarInfo() }
            .distinctUntilChanged()
    }
    val miniAudioInfo by miniAudioInfoFlow.collectAsStateWithLifecycle(
        initialValue = remember { AudioPlaybackController.state.value.toMiniBarInfo() }
    )
    val audioPositionFlow = remember {
        AudioPlaybackController.state
            .map { it.positionMs }
            .distinctUntilChanged()
    }
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    var renameTarget by remember { mutableStateOf<FileItem?>(null) }
    var batchRenameTargets by remember { mutableStateOf<List<FileItem>?>(null) }
    var zipTargets by remember { mutableStateOf<List<String>?>(null) }
    var extractTarget by remember { mutableStateOf<FileItem?>(null) }
    var deleteTargets by remember { mutableStateOf<List<String>?>(null) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showCreateTextFileDialog by remember { mutableStateOf(false) }
    var showCreateMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showViewAndSortDialog by remember { mutableStateOf(false) }
    var showTabSwitcherSheet by remember { mutableStateOf(false) }
    var showAppearanceDialog by remember { mutableStateOf(false) }
    var showCopyQueue by remember { mutableStateOf(false) }
    var showVaultSecurityDialog by remember { mutableStateOf(false) }
    var pendingWallpaperUri by remember { mutableStateOf<Uri?>(null) }
    var pendingWallpaperFile by remember { mutableStateOf<File?>(null) }
    var isSavingWallpaper by remember { mutableStateOf(false) }

    val wallpaperPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingWallpaperFile = null
            pendingWallpaperUri = uri
        }
    }

    val folderTint = Color(shellAppearance.folderColor.colorHex)

    val pagerState = rememberPagerState(
        initialPage = workspaceState.activeTabIndex,
        pageCount = { workspaceState.tabs.size }
    )

    LaunchedEffect(workspaceState.activeTabIndex, workspaceState.tabs.size) {
        val target = workspaceState.activeTabIndex.coerceIn(0, (workspaceState.tabs.size - 1).coerceAtLeast(0))
        if (pagerState.currentPage != target) {
            pagerState.animateScrollToPage(target)
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { settled ->
                viewModel.selectTab(settled)
            }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshAfterResume()
    }

    val watchedTab = workspaceState.activeTab
    val watchedPath = watchedTab.currentPath.takeIf { watchedTab.kind == TabKind.DIRECTORY }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(viewModel, watchedPath, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            com.example.data.FileChangeObserver.observe(context, watchedPath)
                .collect { change ->
                    viewModel.onObservedFileChange(change.directory, change.mediaChanged)
                }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is FileManagerEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is FileManagerEvent.OpenExternal -> {
                    FileIntents.openFileExternally(context, event.file).onFailure { err ->
                        snackbarHostState.showSnackbar(
                            err.message ?: "Không thể mở tệp bằng ứng dụng ngoài."
                        )
                    }
                }

                is FileManagerEvent.ShareFiles -> {
                    val prepared = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        FileIntents.prepareSharePayload(context, event.files)
                    }
                    prepared.fold(
                        onSuccess = { items ->
                            FileIntents.launchPreparedShare(context, items).onFailure { err ->
                                snackbarHostState.showSnackbar(
                                    err.message ?: "Không thể chia sẻ tệp đã chọn."
                                )
                            }
                        },
                        onFailure = { err ->
                            snackbarHostState.showSnackbar(
                                err.message ?: "Không thể chia sẻ tệp đã chọn."
                            )
                        }
                    )
                }
            }
        }
    }

    val activeTab = workspaceState.activeTab
    val shouldInterceptBack = drawerState.isOpen ||
        previewFlags.hasPreviewOrDetails ||
        selectionState.isSelectionMode ||
        activeTab.isSearchActive ||
        (activeTab.supportsFolderGrouping && activeTab.selectedFolderGroupPath != null) ||
        (activeTab.supportsDocumentSubFilters && activeTab.selectedDocumentSubFilter != null) ||
        (activeTab.supportsArchiveSubFilters && activeTab.selectedArchiveSubFilter != null) ||
        activeTab.canNavigateUp ||
        activeTab.isClosable

    BackHandler(enabled = shouldInterceptBack) {
        if (drawerState.isOpen) {
            scope.launch { drawerState.close() }
        } else {
            viewModel.navigateUp()
        }
    }

    val launchManageAllFilesSettings = {
        runCatching {
            context.startActivity(FileIntents.buildManageAllFilesIntent(context))
        }.onFailure {
            runCatching {
                context.startActivity(FileIntents.buildFallbackManageAllFilesIntent())
            }
        }
    }

    val isDarkEffective = when (shellAppearance.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            AppNavigationDrawerContent(
                activeTabKind = activeTab.kind,
                onSelectHomepage = {
                    scope.launch { drawerState.close() }
                    viewModel.selectTab(0)
                },
                onOpenStorage = {
                    scope.launch { drawerState.close() }
                    viewModel.openStorageInNewTab()
                },
                onOpenPersonalSpace = {
                    scope.launch { drawerState.close() }
                    viewModel.openPersonalSpaceTab()
                },
                onOpenCategory = { filter ->
                    scope.launch { drawerState.close() }
                    viewModel.openCategoryInNewTab(filter)
                },
                onOpenRecycleBin = {
                    scope.launch { drawerState.close() }
                    viewModel.openRecycleBinTab()
                },
                onOpenAnalyzer = {
                    scope.launch { drawerState.close() }
                    viewModel.openAnalyzerTab()
                },
                onOpenCleaner = {
                    scope.launch { drawerState.close() }
                    viewModel.openCleanerTab()
                },
                onOpenViewOnPc = {
                    scope.launch { drawerState.close() }
                    viewModel.openViewOnPcTab()
                },
                onOpenCloudDrive = {
                    scope.launch { drawerState.close() }
                    viewModel.openCloudDriveTab()
                },
                onOpenAppearance = {
                    scope.launch { drawerState.close() }
                    showAppearanceDialog = true
                },
                onOpenVaultSecurity = {
                    scope.launch { drawerState.close() }
                    showVaultSecurityDialog = true
                }
            )
        }
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideScreen = maxWidth >= 600.dp
            val canUseDualPane = maxWidth >= 680.dp

            AtmosphericBackdrop(
                isDark = isDarkEffective,
                enableStars = shellAppearance.atmosphericBackground,
                customWallpaperPath = shellAppearance.customWallpaperPath,
                blurDp = shellAppearance.backgroundBlurDp
            )

            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                Scaffold(
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    EsStyleTopWorkspaceHeader(
                        workspaceState = workspaceState,
                        selectionState = selectionState,
                        canUseDualPane = canUseDualPane,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onSelectTab = { viewModel.selectTab(it) },
                        onCloseCurrentTab = { viewModel.closeTab(workspaceState.activeTabIndex) },
                        onOpenTabSwitcher = { showTabSwitcherSheet = true },
                        onToggleDualPane = { viewModel.toggleDualPane() },
                        onBreadcrumbClick = { viewModel.navigateDirectoryInActiveTab(it) },
                        onCloseSearch = { viewModel.closeSearchInActiveTab() },
                        onSearchQueryChange = { viewModel.onSearchQueryChanged(it) },
                        onRefreshSearchDirect = { viewModel.refreshSearchDirectly() },
                        onUpdateSearchFilter = { viewModel.updateSearchFilter(it) },
                        onClearSearchFilters = { viewModel.clearSearchFilters() },
                        onClearSelection = { viewModel.clearSelection() },
                        onToggleSelectAll = { viewModel.toggleSelectAllVisible() },
                        onTriggerRangeSelect = { viewModel.triggerRangeSelect() }
                    )
                },
                bottomBar = {
                    val activeIsVaultLocked = isVaultDirectoryTab(activeTab, personalSpacePath) &&
                        shellAppearance.isVaultLockedEnabled &&
                        !shellAppearance.isVaultUnlocked
                    if (!activeIsVaultLocked) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f))
                                .navigationBarsPadding()
                        ) {
                            AnimatedVisibility(
                                visible = miniAudioInfo.isActive && !previewFlags.isAudioPreviewOpen,
                                enter = slideInVertically { it } + fadeIn(),
                                exit = slideOutVertically { it } + fadeOut()
                            ) {
                                MiniAudioPlayerBar(
                                    info = miniAudioInfo,
                                    positionMsFlow = audioPositionFlow,
                                    initialPositionMs = { AudioPlaybackController.state.value.positionMs },
                                    onOpenFullPlayer = { viewModel.reopenActiveAudioPlayer() },
                                    onPrev = { AudioPlaybackController.playPrevious(context) },
                                    onTogglePlayPause = { AudioPlaybackController.togglePlayPause(context) },
                                    onNext = { AudioPlaybackController.playNext(context) },
                                    onStopClose = { AudioPlaybackController.stopAndClear(context) }
                                )
                            }

                            ClipboardBarHost(
                                viewModel = viewModel,
                                canPasteHere = activeTab.kind == TabKind.DIRECTORY,
                                activeTabTitle = activeTab.title
                            )

                            BackgroundCloudUploadBarHost(
                                viewModel = viewModel,
                                isOnCloudDriveTab = activeTab.kind == TabKind.CLOUD_DRIVE
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                            if (selectionState.isSelectionMode) {
                                val selectedPaths = selectionState.selectedPaths
                                val selectedItems = activeTab.displayedItems.filter { it.path in selectedPaths }
                                val selectedAudioItems = selectedItems.filter { it.isAudioPreviewable }
                                val singleSelectedFile = if (selectedPaths.size == 1) {
                                    val path = selectedPaths.first()
                                    activeTab.items.firstOrNull { it.path == path && !it.isDirectory }
                                } else {
                                    null
                                }
                                SelectionBottomBar(
                                    selectedCount = selectedPaths.size,
                                    selectedSingleFile = singleSelectedFile,
                                    canExtract = activeTab.kind in setOf(TabKind.DIRECTORY, TabKind.CATEGORY) &&
                                        singleSelectedFile?.isZipPreviewable == true && singleSelectedFile.canRead,
                                    onExtract = { item -> extractTarget = item },
                                    hasSelectedAudio = selectedAudioItems.isNotEmpty(),
                                    showMoreMenu = showMoreMenu,
                                    onToggleMoreMenu = { showMoreMenu = it },
                                    onCopy = {
                                        viewModel.stageClipboard(selectedPaths, ClipboardOperation.COPY)
                                    },
                                    onMove = {
                                        viewModel.stageClipboard(selectedPaths, ClipboardOperation.MOVE)
                                    },
                                    onDelete = { deleteTargets = selectedPaths.toList() },
                                    onRename = {
                                        if (selectedPaths.size == 1) {
                                            val path = selectedPaths.first()
                                            renameTarget = activeTab.items.firstOrNull { it.path == path }
                                        }
                                    },
                                    onBatchRename = {
                                        if (selectedItems.size >= 2) {
                                            batchRenameTargets = selectedItems
                                        }
                                    },
                                    onOpenExternal = { fileItem ->
                                        viewModel.openExternally(fileItem)
                                    },
                                    onPlayAudio = {
                                        viewModel.playAudioSelection(context, selectedAudioItems)
                                    },
                                    onAddAudioToNowPlaying = {
                                        viewModel.addAudioSelectionToNowPlaying(context, selectedAudioItems)
                                    },
                                    onCompressZip = {
                                        if (selectedPaths.isNotEmpty()) {
                                            zipTargets = selectedPaths.toList()
                                        }
                                    },
                                    onShare = { viewModel.shareItems(selectedPaths) },
                                    onToggleSelectAll = { viewModel.toggleSelectAllVisible() },
                                    onClearSelection = { viewModel.clearSelectedItemsKeepingMode() },
                                    onDetails = {
                                        val targets = activeTab.items.filter { it.path in selectedPaths }
                                        if (targets.size == 1) {
                                            viewModel.showDetails(targets.first())
                                        } else if (targets.size > 1) {
                                            viewModel.showMultiDetails(targets)
                                        }
                                    },
                                    onToggleFavorite = {
                                        selectedPaths.forEach { viewModel.toggleFavorite(it) }
                                    }
                                )
                            } else if (activeTab.kind != TabKind.APP_MANAGER) {
                                NormalBottomBar(
                                    activeTab = activeTab,
                                    isVaultPinEnabled = shellAppearance.isVaultLockedEnabled,
                                    isVaultUnlocked = shellAppearance.isVaultUnlocked,
                                    showCreateMenu = showCreateMenu,
                                    showMoreMenu = showMoreMenu,
                                    onToggleCreateMenu = { showCreateMenu = it },
                                    onToggleMoreMenu = { showMoreMenu = it },
                                    onNewFolder = { showCreateFolderDialog = true },
                                    onNewTextFile = { showCreateTextFileDialog = true },
                                    onSearch = { viewModel.openSearchInActiveTab() },
                                    onRefresh = { viewModel.refreshActiveTab() },
                                    onOpenViewAndSort = { showViewAndSortDialog = true },
                                    onOpenWindows = { showTabSwitcherSheet = true },
                                    onEnterSelectionMode = { viewModel.enterSelectionMode() },
                                    onSelectAll = { viewModel.selectAllVisible() },
                                    onOpenAppearance = { showAppearanceDialog = true },
                                    onOpenVaultSecurity = { showVaultSecurityDialog = true },
                                    onLockVault = { viewModel.lockVault() },
                                    onEmptyTrash = { viewModel.emptyRecycleBin() }
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    val secondaryTab = workspaceState.secondaryTab
                    val secondaryIndex = workspaceState.resolvedSecondaryTabIndex
                    if (workspaceState.isDualPaneEnabled && canUseDualPane && secondaryTab != null && secondaryIndex != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("dual_pane_workspace")
                        ) {
                            if (selectionState.isSelectionMode && selectionState.selectedPaths.isNotEmpty() && secondaryTab.kind == TabKind.DIRECTORY) {
                                CrossPaneTransferBar(
                                    selectedCount = selectionState.selectedPaths.size,
                                    targetPaneTitle = secondaryTab.title,
                                    onCopyToOtherPane = {
                                        viewModel.transferSelectionToTab(secondaryTab.id, ClipboardOperation.COPY)
                                    },
                                    onMoveToOtherPane = {
                                        viewModel.transferSelectionToTab(secondaryTab.id, ClipboardOperation.MOVE)
                                    }
                                )
                            }

                            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                                    DualPaneHeaderBar(
                                        paneLabel = "left",
                                        tab = activeTab,
                                        allTabs = workspaceState.tabs,
                                        isFocused = true,
                                        onFocusPane = {},
                                        onNavigateUp = { viewModel.navigateUp() },
                                        onSelectTabForPane = { viewModel.selectTab(it) }
                                    )
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                        WorkspaceTabPageContent(
                                            tab = activeTab,
                                            pageIndex = workspaceState.activeTabIndex,
                                            folderTint = folderTint,
                                            isWideScreen = false,
                                            isInteractiveSelectionPane = true,
                                            viewModel = viewModel,
                                            onRequestAllFilesPermission = { launchManageAllFilesSettings() },
                                            onShowCreateFolder = { showCreateFolderDialog = true },
                                            onShowCreateTextFile = { showCreateTextFileDialog = true },
                                            onShowAppearance = { showAppearanceDialog = true },
                                            onPaneItemClick = { item -> viewModel.onItemClick(item) },
                                            onPaneItemLongClick = { item -> viewModel.onItemLongClick(item) }
                                        )
                                    }
                                }

                                VerticalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                                )

                                Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                                    DualPaneHeaderBar(
                                        paneLabel = "right",
                                        tab = secondaryTab,
                                        allTabs = workspaceState.tabs,
                                        isFocused = false,
                                        onFocusPane = { viewModel.selectTab(secondaryIndex) },
                                        onNavigateUp = {
                                            val parent = File(secondaryTab.currentPath).parentFile
                                            val target = if (parent != null && parent.absolutePath.startsWith(secondaryTab.rootPath)) {
                                                parent.absolutePath
                                            } else {
                                                secondaryTab.rootPath
                                            }
                                            viewModel.navigateDirectoryInTab(secondaryTab.id, target)
                                        },
                                        onSelectTabForPane = { viewModel.selectSecondaryTab(it) }
                                    )
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                        WorkspaceTabPageContent(
                                            tab = secondaryTab,
                                            pageIndex = secondaryIndex,
                                            folderTint = folderTint,
                                            isWideScreen = false,
                                            isInteractiveSelectionPane = false,
                                            viewModel = viewModel,
                                            onRequestAllFilesPermission = { launchManageAllFilesSettings() },
                                            onShowCreateFolder = {
                                                viewModel.selectTab(secondaryIndex)
                                                showCreateFolderDialog = true
                                            },
                                            onShowCreateTextFile = {
                                                viewModel.selectTab(secondaryIndex)
                                                showCreateTextFileDialog = true
                                            },
                                            onShowAppearance = { showAppearanceDialog = true },
                                            onPaneItemClick = { item ->
                                                if (item.isDirectory && secondaryTab.kind == TabKind.DIRECTORY) {
                                                    viewModel.navigateDirectoryInTab(secondaryTab.id, item.path)
                                                } else {
                                                    viewModel.selectTab(secondaryIndex)
                                                    viewModel.onItemClick(item)
                                                }
                                            },
                                            onPaneItemLongClick = { item ->
                                                viewModel.selectTab(secondaryIndex)
                                                viewModel.onItemLongClick(item)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        HorizontalPager(
                            state = pagerState,
                            key = { page -> workspaceState.tabs.getOrNull(page)?.id ?: page },
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("tabs_horizontal_pager")
                        ) { pageIndex ->
                            val tab = workspaceState.tabs.getOrNull(pageIndex) ?: return@HorizontalPager
                            WorkspaceTabPageContent(
                                tab = tab,
                                pageIndex = pageIndex,
                                folderTint = folderTint,
                                isWideScreen = isWideScreen,
                                isInteractiveSelectionPane = true,
                                viewModel = viewModel,
                                onRequestAllFilesPermission = { launchManageAllFilesSettings() },
                                onShowCreateFolder = { showCreateFolderDialog = true },
                                onShowCreateTextFile = { showCreateTextFileDialog = true },
                                onShowAppearance = { showAppearanceDialog = true },
                                onPaneItemClick = { item -> viewModel.onItemClick(item) },
                                onPaneItemLongClick = { item -> viewModel.onItemLongClick(item) }
                            )
                        }
                    }
                }
            }
            }
        }
    }

    if (showViewAndSortDialog) {
        val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()
        ViewAndSortDialog(
            preferences = settingsState.preferences,
            onDismiss = { showViewAndSortDialog = false },
            onSelectPreset = { viewModel.setViewPreset(it) },
            onSelectSort = { opt, dir -> viewModel.setSort(opt, dir) }
        )
    }

    if (showTabSwitcherSheet) {
        TabSwitcherBottomSheet(
            tabs = workspaceState.tabs,
            activeTabIndex = workspaceState.activeTabIndex,
            onDismiss = { showTabSwitcherSheet = false },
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
            onDismiss = { showAppearanceDialog = false },
            onThemeModeChange = { viewModel.setThemeMode(it) },
            onShowHiddenChange = { viewModel.setShowHiddenFiles(it) },
            onAtmosphericBgChange = { viewModel.setAtmosphericBackground(it) },
            onPickWallpaper = {
                wallpaperPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onEditWallpaper = {
                viewModel.getEditableWallpaperFile()?.let { file ->
                    pendingWallpaperUri = null
                    pendingWallpaperFile = file
                }
            },
            onClearWallpaper = { viewModel.clearCustomWallpaper() },
            onBlurChange = { viewModel.setBackgroundBlurDp(it) },
            onFolderColorChange = { viewModel.setFolderColor(it) },
            onImageCacheLimitChange = { viewModel.setImageCacheLimitMb(it) },
            onClearImageCache = { viewModel.clearImageCache(context) },
            onOpenCopyQueue = { showAppearanceDialog = false; showCopyQueue = true }
        )
    }

    if (showCopyQueue) {
        var tasks by remember { mutableStateOf<List<com.example.nextgen.TransferJournal.Task>?>(null) }
        var loadError by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(Unit) {
            try { tasks = viewModel.pendingLocalCopies() }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { loadError = e.message ?: "Không đọc được hàng đợi." }
        }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showCopyQueue = false },
            title = { Text("Hàng đợi sao chép") },
            text = {
                Column {
                    Text(loadError ?: when {
                        tasks == null -> "Đang tải..."
                        tasks?.isEmpty() == true -> "Không có tác vụ chờ."
                        else -> "Tác vụ bị gián đoạn có thể tiếp tục. Tệp đích đã tồn tại sẽ không bị ghi đè."
                    })
                    LazyColumn(Modifier.heightIn(max = 280.dp)) {
                        items(tasks.orEmpty(), key = { it.id }) { task ->
                            Text(File(task.source).name, maxLines = 1)
                            Text("${task.bytes} / ${task.size} byte · ${task.state}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = { TextButton(enabled = tasks?.isNotEmpty() == true, onClick = {
                showCopyQueue = false; viewModel.resumeLocalCopies()
            }) { Text("Tiếp tục") } },
            dismissButton = {
                Row {
                    TextButton(enabled = tasks?.isNotEmpty() == true, onClick = {
                        showCopyQueue = false; viewModel.discardLocalCopies()
                    }) { Text("Bỏ hàng đợi") }
                    TextButton(onClick = { showCopyQueue = false }) { Text("Đóng") }
                }
            }
        )
    }

    if (isWallpaperCropperOpen) {
        val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()
        val editingUri = pendingWallpaperUri
        val editingFile = pendingWallpaperFile
        WallpaperCropDialog(
            sourceUri = editingUri,
            sourceFile = editingFile,
            initialBlurDp = settingsState.preferences.backgroundBlurDp,
            isSaving = isSavingWallpaper,
            onDismiss = {
                if (!isSavingWallpaper) {
                    pendingWallpaperUri = null
                    pendingWallpaperFile = null
                }
            },
            onApply = { sourceBitmap, frameAspect, zoom, panX, panY ->
                isSavingWallpaper = true
                viewModel.saveCroppedWallpaper(
                    sourceBitmap = sourceBitmap,
                    frameAspect = frameAspect,
                    zoom = zoom,
                    panXFraction = panX,
                    panYFraction = panY,
                    persistAsSource = editingUri != null,
                    onComplete = { _ ->
                        isSavingWallpaper = false
                        pendingWallpaperUri = null
                        pendingWallpaperFile = null
                    }
                )
            }
        )
    }

    if (showCreateFolderDialog) {
        CreateFolderDialog(
            onDismiss = { showCreateFolderDialog = false },
            onCreate = { viewModel.createFolder(it) }
        )
    }

    if (showCreateTextFileDialog) {
        CreateTextFileDialog(
            onDismiss = { showCreateTextFileDialog = false },
            onCreate = { name, content -> viewModel.createTextFile(name, content) }
        )
    }

    renameTarget?.let { target ->
        RenameDialog(
            item = target,
            onDismiss = { renameTarget = null },
            onRename = { newName -> viewModel.renameItem(target, newName) }
        )
    }

    batchRenameTargets?.let { items ->
        BatchRenameDialog(
            items = items,
            onDismiss = { batchRenameTargets = null },
            onConfirm = { pairs -> viewModel.batchRename(pairs) }
        )
    }

    extractTarget?.let { target ->
        val canShow = activeTab.kind in setOf(TabKind.DIRECTORY, TabKind.CATEGORY) &&
            selectionState.selectedPaths == setOf(target.path) &&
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
                    onDismiss = { extractTarget = null },
                    onExtract = { destination, password ->
                        extractTarget = null
                        viewModel.extractZipFile(target, false, password = password, destinationOverride = destination)
                    }
                )
            } else {
                LaunchedEffect(target.path) { extractTarget = null }
            }
        } else {
            LaunchedEffect(target.path) { extractTarget = null }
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
            onDismiss = { zipTargets = null },
            onConfirm = { zipName -> viewModel.compressItemsToZip(paths, zipName) }
        )
    }

    if (showVaultSecurityDialog) {
        val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()
        VaultSecurityDialog(
            isPinEnabled = settingsState.preferences.isVaultLockedEnabled,
            isBiometricEnabled = settingsState.preferences.vaultBiometricEnabled,
            onDismiss = { showVaultSecurityDialog = false },
            onSetPin = { newPin -> viewModel.setVaultPin(newPin) },
            onDisablePin = { viewModel.setVaultPin(null) },
            onToggleBiometric = { enabled -> viewModel.setVaultBiometric(enabled) }
        )
    }

    deleteTargets?.let { paths ->
        val singleName = if (paths.size == 1) File(paths.first()).name else null
        DeleteConfirmDialog(
            count = paths.size,
            singleItemName = singleName,
            isInRecycleBin = activeTab.kind == TabKind.RECYCLE_BIN,
            onDismiss = { deleteTargets = null },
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
private fun ClipboardBarHost(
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
private fun BackgroundCloudUploadBarHost(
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
private fun PreviewAndDetailsDialogsHost(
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
                // In compatibility mode, launch from the main UI rather than a full-screen viewer Dialog.
                if (com.example.util.FileIntents.readShareMode(context) == com.example.util.ShareMode.COMPATIBILITY) {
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
private fun FileOpsDialogsHost(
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

@Composable
private fun WorkspaceTabPageContent(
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
                onOpenAppearanceSettings = onShowAppearance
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
                onRenameFile = { item, newName -> viewModel.renameCloudFile(item, newName) },
                onDeleteFile = { viewModel.deleteCloudFile(it) },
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
                }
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
                val selectionState by viewModel.selectionState.collectAsStateWithLifecycle()
                TabFileBrowserContent(
                    tab = tab,
                    viewPreset = browserPrefs.viewPreset,
                    selectedPaths = if (isInteractiveSelectionPane) selectionState.selectedPaths else emptySet(),
                    favoritePaths = browserPrefs.favoritePaths,
                    recentMediaFolderPaths = browserPrefs.recentMediaFolderPaths,
                    folderTint = folderTint,
                    storageUsedPercent = browserOverview.storageUsedPercent,
                    isSelectionMode = isInteractiveSelectionPane && selectionState.isSelectionMode,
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

private fun isVaultDirectoryTab(tab: WorkspaceTab, personalSpacePath: String): Boolean {
    if (tab.kind != TabKind.DIRECTORY || personalSpacePath.isBlank()) return false
    return tab.currentPath == personalSpacePath ||
        tab.currentPath.startsWith("$personalSpacePath${File.separator}")
}

@Composable
private fun AtmosphericBackdrop(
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
                val alpha = (0.48f + (blurDp / 24f) * 0.24f).coerceIn(0.48f, 0.74f)
                Color(0xFF070A10).copy(alpha = alpha)
            } else {
                val alpha = (0.80f + (blurDp / 24f) * 0.12f).coerceIn(0.80f, 0.92f)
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
                        Color(0xFF0A0F1A),
                        Color(0xFF10192A),
                        Color(0xFF0B0E15)
                    )
                )
                val glowCenter = Offset(size.width * 0.72f, size.height * 0.24f)
                val glowRadius = size.maxDimension * 0.55f
                val glowBrush = Brush.radialGradient(
                    colors = listOf(Color(0x2229B6F6), Color.Transparent),
                    center = glowCenter,
                    radius = glowRadius
                )
                val softStarFactor = (blurDp / 24f).coerceIn(0f, 1f)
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
private fun EsStyleTopWorkspaceHeader(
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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (selectionState.isSelectionMode) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                }
            )
            .statusBarsPadding()
    ) {
        if (!selectionState.isSelectionMode) {
            // Mini Tab Indicator Strip (giống thanh tab nhỏ trên cùng ở Hình 1 & Hình 2)
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                contentPadding = PaddingValues(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                itemsIndexed(workspaceState.tabs, key = { _, tab -> tab.id }) { index, tab ->
                    val isActive = index == workspaceState.activeTabIndex
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectTab(index) }
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                            .testTag("top_tab_pill_$index"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = tabSmallIcon(tab),
                            contentDescription = tab.title,
                            tint = if (isActive) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                            },
                            modifier = Modifier.size(15.dp)
                        )
                        if (isActive) {
                            Text(
                                text = tab.title,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Main Header Bar (≡ | Title / Breadcrumb | ✕)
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
                        .height(54.dp)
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

                    // Left button: Toggle Select All / Deselect All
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

                    // Right button: Contiguous Range Select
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
                            .height(52.dp)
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
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                        .height(50.dp)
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
                        contentAlignment = Alignment.Center
                    ) {
                        if (activeTab.kind == TabKind.DIRECTORY && activeTab.currentPath.isNotBlank()) {
                            val segments = remember(activeTab.currentPath, activeTab.rootPath, activeTab.rootLabel) {
                                Formatters.buildBreadcrumbs(
                                    currentPath = activeTab.currentPath,
                                    rootPath = activeTab.rootPath,
                                    rootLabel = activeTab.rootLabel
                                )
                            }
                            LazyRow(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                itemsIndexed(
                                    items = segments,
                                    key = { _, segment -> segment.fullPath }
                                ) { index, segment ->
                                    val isLast = index == segments.lastIndex
                                    Text(
                                        text = segment.label,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Normal
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { onBreadcrumbClick(segment.fullPath) }
                                            .padding(horizontal = 6.dp, vertical = 6.dp)
                                    )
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
                            Text(
                                text = headerTitle,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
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

private fun tabSmallIcon(tab: WorkspaceTab): ImageVector = when (tab.kind) {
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
private fun TabFileBrowserContent(
    tab: WorkspaceTab,
    viewPreset: ViewPreset,
    selectedPaths: Set<String>,
    favoritePaths: Set<String>,
    recentMediaFolderPaths: List<String>,
    folderTint: Color,
    storageUsedPercent: Int,
    isSelectionMode: Boolean,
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
                    TextButton(enabled = !tab.isLoading, onClick = { onLoadDirectoryPage(true) }) { Text("Tất cả") }
                }
                if (isSelectionMode) Text("Chọn tất cả chỉ áp dụng các mục đã tải.",
                    style = MaterialTheme.typography.labelSmall)
            }
        }
        if (tab.isLoading) {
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
                LazyVerticalGrid(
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
                        FileGalleryGridTile(
                            item = item,
                            isSelected = selectedPaths.contains(item.path),
                            isSelectionMode = isSelectionMode,
                            isFavorite = favoritePaths.contains(item.path),
                            folderTint = folderTint,
                            onClick = { onItemClick(item) },
                            onLongClick = { onItemLongClick(item) }
                        )
                    }
                }
            }

            viewPreset.style == ViewStyle.WATERFALL -> {
                val columns = if (isWideScreen) 3 else 2
                LazyVerticalStaggeredGrid(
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
                        FileWaterfallCard(
                            item = item,
                            isSelected = selectedPaths.contains(item.path),
                            isSelectionMode = isSelectionMode,
                            isFavorite = favoritePaths.contains(item.path),
                            folderTint = folderTint,
                            onClick = { onItemClick(item) },
                            onLongClick = { onItemLongClick(item) }
                        )
                    }
                }
            }

            viewPreset.style == ViewStyle.MODERN_LIST -> {
                LazyColumn(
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
                        FileModernListRow(
                            item = item,
                            isSelected = selectedPaths.contains(item.path),
                            isSelectionMode = isSelectionMode,
                            isFavorite = favoritePaths.contains(item.path),
                            folderTint = folderTint,
                            onClick = { onItemClick(item) },
                            onLongClick = { onItemLongClick(item) }
                        )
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
                LazyVerticalGrid(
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
                        FileGridTileByPreset(
                            item = item,
                            preset = viewPreset,
                            isSelected = selectedPaths.contains(item.path),
                            isSelectionMode = isSelectionMode,
                            isFavorite = favoritePaths.contains(item.path),
                            folderTint = folderTint,
                            onClick = { onItemClick(item) },
                            onLongClick = { onItemLongClick(item) }
                        )
                    }
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(
                        items = renderedItems,
                        key = { it.path },
                        contentType = { if (it.isDirectory) "dir" else it.category.name }
                    ) { item ->
                        FileRowByPreset(
                            item = item,
                            preset = viewPreset,
                            isSelected = selectedPaths.contains(item.path),
                            isSelectionMode = isSelectionMode,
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
}

@Composable
private fun LinkedClipboardBar(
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
private fun NormalBottomBar(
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
            .height(58.dp),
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
                            onClick = { onToggleMoreMenu(false); onEmptyTrash() }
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
private fun SelectionToggleAllIcon(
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
private fun RangeSelectIcon(tint: Color) {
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

@Composable
private fun SelectionBottomBar(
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
    onPlayAudio: () -> Unit,
    onAddAudioToNowPlaying: () -> Unit,
    onCompressZip: () -> Unit,
    onShare: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onDetails: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val hasSelection = selectedCount > 0
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        BottomActionButton(
            icon = Icons.Filled.ContentCopy,
            label = stringResource(R.string.action_copy),
            enabled = hasSelection,
            onClick = onCopy,
            modifier = Modifier
                .weight(1f)
                .testTag("selection_copy_button")
        )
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
        if (canExtract && selectedSingleFile != null) {
            BottomActionButton(
                icon = Icons.Filled.Unarchive,
                label = "Giải nén",
                onClick = { onExtract(selectedSingleFile) },
                modifier = Modifier.weight(1f).testTag("selection_extract_button")
            )
        } else if (selectedCount == 1) {
            BottomActionButton(
                icon = Icons.Filled.DriveFileRenameOutline,
                label = stringResource(R.string.action_rename),
                onClick = onRename,
                modifier = Modifier
                    .weight(1f)
                    .testTag("selection_rename_button")
            )
        } else if (selectedCount >= 2) {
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
                            text = { Text(stringResource(R.string.action_open_external), color = MaterialTheme.colorScheme.onSurface) },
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
private fun BottomActionButton(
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
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun AppNavigationDrawerContent(
    activeTabKind: TabKind,
    onSelectHomepage: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenPersonalSpace: () -> Unit,
    onOpenCategory: (QuickFilter) -> Unit,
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
                selected = false,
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
                selected = false,
                onClick = onOpenAnalyzer,
                icon = { Icon(Icons.Filled.Analytics, contentDescription = null) },
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            NavigationDrawerItem(
                label = { Text("Recycle Bin") },
                selected = false,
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
