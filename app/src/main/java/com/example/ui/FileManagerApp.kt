package com.example.ui

import com.example.viewmodel.openCloudDriveTab
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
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
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.audio.AudioPlaybackController
import com.example.data.FileChangeObserver
import com.example.model.ClipboardOperation
import com.example.model.FileItem
import com.example.model.TabKind
import com.example.model.ThemeMode
import com.example.ui.components.LocalNoticeLiveBackdrop
import com.example.ui.components.captureNoticeSource
import com.example.ui.components.rememberNoticeLiveBackdrop
import com.example.ui.components.CrossPaneTransferBar
import com.example.ui.components.DualPaneHeaderBar
import com.example.ui.components.MiniAudioPlayerBar
import com.example.ui.components.toMiniBarInfo
import com.example.util.FileIntents
import com.example.viewmodel.FileManagerEvent
import com.example.viewmodel.FileManagerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun FileManagerApp(
    viewModel: FileManagerViewModel
) {
    val workspaceState by viewModel.workspaceState.collectAsStateWithLifecycle()
    val selectionSnapshot = viewModel.selectionState.collectAsStateWithLifecycle()
    // BackHandler needs only the mode flag, not every selected path.
    val isSelectionMode by remember(selectionSnapshot) {
        derivedStateOf(structuralEqualityPolicy()) { selectionSnapshot.value.isSelectionMode }
    }
    val shellAppearanceFlow = remember(viewModel) {
        viewModel.settingsState
            .map {
                ShellAppearanceSlice(
                    themeMode = it.preferences.themeMode,
                    atmosphericBackground = it.preferences.atmosphericBackground,
                    panelBlur = it.preferences.panelBlur,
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
                panelBlur = s.preferences.panelBlur,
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
    var showEmptyTrashConfirm by remember { mutableStateOf(false) }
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
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel, watchedPath, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            FileChangeObserver.observe(context, watchedPath)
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
                    val prepared = withContext(Dispatchers.IO) {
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
        isSelectionMode ||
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
                onOpenInstalledApps = {
                    scope.launch { drawerState.close() }
                    viewModel.openInstalledAppsTab()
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
            val useNavigationRail = maxWidth >= 840.dp

            val noticeBackdrop = rememberNoticeLiveBackdrop()
            Box(
                Modifier.fillMaxSize()
                    .captureNoticeSource(noticeBackdrop, noticeBackdrop?.wallpaper)
            ) {
                AtmosphericBackdrop(
                    isDark = isDarkEffective,
                    enableStars = shellAppearance.atmosphericBackground,
                    customWallpaperPath = shellAppearance.customWallpaperPath,
                    blurDp = shellAppearance.backgroundBlurDp
                )
            }

            val frostedGlass = com.example.ui.components.rememberFrostedGlass(
                path = shellAppearance.customWallpaperPath,
                isDark = isDarkEffective,
                backgroundBlur = shellAppearance.backgroundBlurDp,
                glassBlur = shellAppearance.panelBlur
            )
            com.example.ui.components.FrostedGlassBounds(frostedGlass)

            CompositionLocalProvider(
                com.example.ui.components.LocalFrostedGlass provides frostedGlass,
                LocalNoticeLiveBackdrop provides noticeBackdrop
            ) {
            com.example.ui.theme.TranslucentPanels(shellAppearance.panelBlur) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (useNavigationRail) {
                        WorkspaceNavigationRail(
                            activeTabKind = activeTab.kind,
                            onSelectHomepage = { viewModel.selectTab(0) },
                            onOpenStorage = { viewModel.openStorageInNewTab() },
                            onOpenCloudDrive = { viewModel.openCloudDriveTab() },
                            onOpenInstalledApps = { viewModel.openInstalledAppsTab() },
                            onOpenAnalyzer = { viewModel.openAnalyzerTab() },
                            onOpenCleaner = { viewModel.openCleanerTab() },
                            onOpenViewOnPc = { viewModel.openViewOnPcTab() }
                        )
                    }

                    Scaffold(
                        modifier = Modifier.weight(1f),
                        containerColor = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onBackground,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        snackbarHost = {
                            Column {
                                com.example.ui.components.UndoDeleteBar(viewModel)
                                SnackbarHost(hostState = snackbarHostState) { com.example.ui.components.FrostedSnackbar(it) }
                            }
                        },
                        topBar = {
                            EsStyleTopWorkspaceHeader(
                                workspaceState = workspaceState,
                                selectionState = selectionSnapshot.value,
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
                                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f * com.example.ui.theme.LocalPanelOpacity.current))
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

                                    val selectionState = selectionSnapshot.value
                                    if (selectionState.isSelectionMode) {
                                        val selectedPaths = selectionState.selectedPaths
                                        val visibleItems = remember(activeTab) { activeTab.displayedItems }
                                        val selectedItems = remember(visibleItems, selectedPaths) {
                                            when (selectedPaths.size) {
                                                0 -> emptyList()
                                                1 -> listOfNotNull(visibleItems.firstOrNull { it.path == selectedPaths.first() })
                                                else -> visibleItems.filter { it.path in selectedPaths }
                                            }
                                        }
                                        val selectedAudioItems = remember(selectedItems) { selectedItems.filter { it.isAudioPreviewable } }
                                        val singleSelectedFile = selectedItems.singleOrNull()?.takeIf {
                                            selectedPaths.size == 1 && !it.isDirectory
                                        }
                                        SelectionBottomBar(
                                            selectedCount = selectedPaths.size,
                                            onRestoreTrash = if (activeTab.kind == TabKind.RECYCLE_BIN) {
                                                { viewModel.restoreSelectedTrash(selectedPaths) }
                                            } else null,
                                            selectedSingleFile = singleSelectedFile,
                                            canExtract = activeTab.kind in setOf(TabKind.DIRECTORY, TabKind.CATEGORY) &&
                                                singleSelectedFile?.isZipPreviewable == true && singleSelectedFile.canRead,
                                            onExtract = { item -> extractTarget = item },
                                            hasSelectedAudio = selectedAudioItems.isNotEmpty(),
                                            showMoreMenu = showMoreMenu,
                                            onToggleMoreMenu = { showMoreMenu = it },
                                            onOpenLocation = if (selectedPaths.size == 1) {
                                                { viewModel.openFileLocation(selectedPaths.first()) }
                                            } else null,
                                            onCopy = { viewModel.stageClipboard(selectedPaths, ClipboardOperation.COPY) },
                                            onMove = { viewModel.stageClipboard(selectedPaths, ClipboardOperation.MOVE) },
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
                                            onOpenExternal = { fileItem -> viewModel.openExternally(fileItem) },
                                            onPlayAudio = { viewModel.playAudioSelection(context, selectedAudioItems) },
                                            onAddAudioToNowPlaying = { viewModel.addAudioSelectionToNowPlaying(context, selectedAudioItems) },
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
                                            onToggleFavorite = { selectedPaths.forEach { viewModel.toggleFavorite(it) } }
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
                                            onEmptyTrash = { showEmptyTrashConfirm = true }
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
                                .captureNoticeSource(noticeBackdrop, noticeBackdrop?.workspace)
                        ) {
                            val secondaryTab = workspaceState.secondaryTab
                            val secondaryIndex = workspaceState.resolvedSecondaryTabIndex
                            if (workspaceState.isDualPaneEnabled && canUseDualPane && secondaryTab != null && secondaryIndex != null) {
                                var dropBounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
                                var dropHover by remember { mutableStateOf(false) }
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .testTag("dual_pane_workspace")
                                ) {
                                    val selectionState = selectionSnapshot.value
                                    if (selectionState.isSelectionMode && selectionState.selectedPaths.isNotEmpty() && secondaryTab.kind == TabKind.DIRECTORY) {
                                        CrossPaneTransferBar(
                                            selectedCount = selectionState.selectedPaths.size,
                                            targetPaneTitle = secondaryTab.title,
                                            onCopyToOtherPane = {
                                                viewModel.transferSelectionToTab(secondaryTab.id, ClipboardOperation.COPY)
                                            },
                                            onMoveToOtherPane = {
                                                viewModel.transferSelectionToTab(secondaryTab.id, ClipboardOperation.MOVE)
                                            },
                                            isOverTarget = { dropBounds.contains(it) },
                                            onHoverTarget = { dropHover = it }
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

                                        Column(modifier = Modifier.weight(1f).fillMaxSize()
                                            .onGloballyPositioned { dropBounds = it.boundsInRoot() }
                                            .background(if (dropHover) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else Color.Transparent)) {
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
            }
        }
    }

    WorkspaceAuxiliaryDialogsHost(
        viewModel = viewModel,
        workspaceState = workspaceState,
        selectionState = selectionSnapshot,
        activeTab = activeTab,
        personalSpacePath = personalSpacePath,
        shellAppearance = shellAppearance,
        folderTint = folderTint,
        showViewAndSortDialog = showViewAndSortDialog,
        onDismissViewAndSort = { showViewAndSortDialog = false },
        showTabSwitcherSheet = showTabSwitcherSheet,
        onDismissTabSwitcher = { showTabSwitcherSheet = false },
        showAppearanceDialog = showAppearanceDialog,
        onDismissAppearance = { showAppearanceDialog = false },
        onPickWallpaper = {
            wallpaperPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        },
        showCopyQueue = showCopyQueue,
        onOpenCopyQueue = { showAppearanceDialog = false; showCopyQueue = true },
        onDismissCopyQueue = { showCopyQueue = false },
        pendingWallpaperUri = pendingWallpaperUri,
        pendingWallpaperFile = pendingWallpaperFile,
        isSavingWallpaper = isSavingWallpaper,
        onOpenEditableWallpaper = { file ->
            pendingWallpaperUri = null
            pendingWallpaperFile = file
        },
        onClearPendingWallpaper = {
            pendingWallpaperUri = null
            pendingWallpaperFile = null
        },
        onSetSavingWallpaper = { isSavingWallpaper = it },
        showCreateFolderDialog = showCreateFolderDialog,
        onDismissCreateFolder = { showCreateFolderDialog = false },
        showCreateTextFileDialog = showCreateTextFileDialog,
        onDismissCreateTextFile = { showCreateTextFileDialog = false },
        renameTarget = renameTarget,
        onDismissRename = { renameTarget = null },
        batchRenameTargets = batchRenameTargets,
        onDismissBatchRename = { batchRenameTargets = null },
        extractTarget = extractTarget,
        onDismissExtract = { extractTarget = null },
        zipTargets = zipTargets,
        onDismissZip = { zipTargets = null },
        showVaultSecurityDialog = showVaultSecurityDialog,
        onDismissVaultSecurity = { showVaultSecurityDialog = false },
        deleteTargets = deleteTargets,
        onDismissDelete = { deleteTargets = null },
        showEmptyTrashConfirm = showEmptyTrashConfirm,
        onDismissEmptyTrash = { showEmptyTrashConfirm = false }
    )
}
