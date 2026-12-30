package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioPlaybackController
import com.example.audio.PLAYLIST_ID_UNSAVED
import com.example.audio.PLAYLIST_LABEL_UNSAVED
import com.example.audio.SavedAudioPlaylist
import com.example.cloud.CloudAccount
import com.example.cloud.CloudBreadcrumb
import com.example.cloud.CloudDriveRepository
import com.example.cloud.CloudDriveUiState
import com.example.cloud.CloudFileItem
import com.example.cloud.CloudProvider
import com.example.cloud.CloudUploadStatus
import com.example.cloud.CloudUploadTask
import com.example.cloud.GoogleDriveClient
import com.example.data.DirectoryCache
import com.example.data.DirectoryPageEngine
import com.example.data.FileRepository
import com.example.data.PreferencesRepository
import com.example.network.ViewOnPcSettings
import com.example.service.LocalTransferController
import com.example.service.ViewOnPcRuntimeState
import com.example.service.ViewOnPcServerController
import com.example.util.ImageExifUtils
import com.example.model.AnalyzeFilter
import com.example.model.ArchiveSubFilter
import com.example.model.CategoryCounts
import com.example.model.CleanerCategory
import com.example.model.CleanerItem
import com.example.model.CleanerState
import com.example.model.ClipboardOperation
import com.example.model.ClipboardState
import com.example.model.ComprehensiveStorageAnalysis
import com.example.model.ConflictResolution
import com.example.model.DocumentSubFilter
import com.example.model.FileItem
import com.example.model.FileOperationProgress
import com.example.model.FolderColorPreset
import com.example.model.PendingPasteConflict
import com.example.model.QuickFilter
import com.example.model.SearchFilterConfig
import com.example.model.SortDirection
import com.example.model.SortOption
import com.example.model.StorageFolderStat
import com.example.model.StorageSummary
import com.example.model.TabKind
import com.example.model.ThemeMode
import com.example.model.UserPreferences
import com.example.model.ViewPreset
import com.example.model.WorkspaceTab
import com.example.util.ArchiveDestinationPolicy
import com.example.util.DuplicateAnalyzerUtils
import com.example.util.Formatters
import com.example.util.SelectionRangeUtils
import com.example.util.VaultSecurityUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class FileManagerUiState(
    val hasAllFilesPermission: Boolean = false,
    val primaryRootPath: String = "",
    val primaryRootLabel: String = "Local Data",
    val personalSpacePath: String = "",
    val storageSummary: StorageSummary? = null,
    val categoryCounts: CategoryCounts = CategoryCounts(),
    val analyzerStats: List<StorageFolderStat> = emptyList(),
    val analyzeFilter: AnalyzeFilter = AnalyzeFilter.INTERNAL,
    val comprehensiveAnalysis: ComprehensiveStorageAnalysis? = null,
    val isAnalyzerLoading: Boolean = false,
    val cleanerState: CleanerState = CleanerState(),
    val quickDirectories: List<FileItem> = emptyList(),
    val favorites: List<FileItem> = emptyList(),
    val recentFiles: List<FileItem> = emptyList(),
    val tabs: List<WorkspaceTab> = listOf(
        WorkspaceTab(
            id = "tab_homepage",
            kind = TabKind.HOMEPAGE,
            title = "Homepage"
        )
    ),
    val activeTabIndex: Int = 0,
    val isDualPaneEnabled: Boolean = false,
    val secondaryTabIndex: Int? = null,
    val selectedPaths: Set<String> = emptySet(),
    val isExplicitSelectionMode: Boolean = false,
    val isRangeSelectMode: Boolean = false,
    val rangeAnchorPath: String? = null,
    val clipboard: ClipboardState? = null,
    val pendingPasteConflict: PendingPasteConflict? = null,
    val operationProgress: FileOperationProgress? = null,
    val preferences: UserPreferences = UserPreferences(),
    val isVaultUnlocked: Boolean = false,
    val previewFile: FileItem? = null,
    val previewPlaylist: List<FileItem> = emptyList(),
    val previewAudioAutoAdvance: Boolean = false,
    val previewTextContent: String? = null,
    val isPreviewLoading: Boolean = false,
    val detailsFile: FileItem? = null,
    val multiDetailsItems: List<FileItem> = emptyList(),
    val savedPlaylists: List<SavedAudioPlaylist> = emptyList(),
    val videoPositions: Map<String, Int> = emptyMap(),
    val viewOnPcSettings: ViewOnPcSettings = ViewOnPcSettings(),
    val viewOnPcRuntime: ViewOnPcRuntimeState = ViewOnPcRuntimeState(),
    val cloudDriveState: CloudDriveUiState = CloudDriveUiState()
) {
    val activeTab: WorkspaceTab
        get() = tabs.getOrElse(activeTabIndex) { tabs.first() }

    val secondaryTab: WorkspaceTab?
        get() {
            if (!isDualPaneEnabled || tabs.size < 2) return null
            val idx = secondaryTabIndex?.takeIf { it in tabs.indices && it != activeTabIndex }
                ?: tabs.indices.firstOrNull { it != activeTabIndex }
            return idx?.let { tabs[it] }
        }

    val resolvedSecondaryTabIndex: Int?
        get() {
            if (!isDualPaneEnabled || tabs.size < 2) return null
            return secondaryTabIndex?.takeIf { it in tabs.indices && it != activeTabIndex }
                ?: tabs.indices.firstOrNull { it != activeTabIndex }
        }

    val isSelectionMode: Boolean get() = isExplicitSelectionMode || selectedPaths.isNotEmpty()

    fun withClearedSelection(): FileManagerUiState = copy(
        selectedPaths = emptySet(),
        isExplicitSelectionMode = false,
        isRangeSelectMode = false,
        rangeAnchorPath = null
    )
}

sealed interface FileManagerEvent {
    data class ShowMessage(val message: String) : FileManagerEvent
    data class OpenExternal(val file: File) : FileManagerEvent
    data class ShareFiles(val files: List<File>) : FileManagerEvent
}

class FileManagerViewModel(
    private val appContext: Context,
    private val fileRepository: FileRepository,
    private val preferencesRepository: PreferencesRepository,
    private val cloudDriveRepository: CloudDriveRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(FileManagerUiState())
    val uiState: StateFlow<FileManagerUiState> = _uiState.asStateFlow()

    val overviewState: StateFlow<OverviewUiState> = _uiState
        .map { it.toOverviewUiState() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, _uiState.value.toOverviewUiState())

    val workspaceState: StateFlow<WorkspaceUiState> = _uiState
        .map { it.toWorkspaceUiState() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, _uiState.value.toWorkspaceUiState())

    val selectionState: StateFlow<SelectionUiState> = _uiState
        .map { it.toSelectionUiState() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, _uiState.value.toSelectionUiState())

    val fileOpsState: StateFlow<FileOpsUiState> = _uiState
        .map { it.toFileOpsUiState() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, _uiState.value.toFileOpsUiState())

    val previewState: StateFlow<PreviewUiState> = _uiState
        .map { it.toPreviewUiState() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, _uiState.value.toPreviewUiState())

    val analyzerState: StateFlow<AnalyzerUiState> = _uiState
        .map { it.toAnalyzerUiState() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, _uiState.value.toAnalyzerUiState())

    val cleanerState: StateFlow<CleanerState> = _uiState
        .map { it.cleanerState }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, _uiState.value.cleanerState)

    val viewOnPcState: StateFlow<ViewOnPcUiState> = _uiState
        .map { it.toViewOnPcUiState() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, _uiState.value.toViewOnPcUiState())

    val settingsState: StateFlow<SettingsUiState> = _uiState
        .map { it.toSettingsUiState() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, _uiState.value.toSettingsUiState())

    val cloudDriveState: StateFlow<CloudDriveUiState> = _uiState
        .map { it.cloudDriveState }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, _uiState.value.cloudDriveState)

    val backgroundUploadSummaryState: StateFlow<BackgroundUploadSummary?> = cloudDriveState
        .map { it.toBackgroundUploadSummary() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, _uiState.value.cloudDriveState.toBackgroundUploadSummary())

    val themeModeState: StateFlow<ThemeMode> = _uiState
        .map { it.preferences.themeMode }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, _uiState.value.preferences.themeMode)

    val closeViewOnPcOnExitState: StateFlow<Boolean> = _uiState
        .map { it.viewOnPcSettings.closeOnExit }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, _uiState.value.viewOnPcSettings.closeOnExit)

    private val _events = MutableSharedFlow<FileManagerEvent>()
    val events: SharedFlow<FileManagerEvent> = _events.asSharedFlow()

    internal var installedAppsTabState: InstalledAppsTabState? = null
        private set

    private val tabJobs = mutableMapOf<String, Job>()
    private val directorySnapshots = mutableMapOf<String, DirectoryPageEngine.Snapshot>()
    private val tabLoadVersions = mutableMapOf<String, Long>()
    private var searchJob: Job? = null
    private var searchVersion: Long = 0L
    private var countsJob: Job? = null
    private var cleanerJob: Job? = null
    private var analyzerJob: Job? = null
    private var analyzerOverviewJob: Job? = null
    private var activeTransferJob: Job? = null
    private val copyJournal by lazy { com.example.nextgen.TransferJournal(File(appContext.filesDir, "copy_queue_v21")) }
    private val copyRecovery by lazy { com.example.nextgen.LocalCopyRecovery(copyJournal) }

    suspend fun pendingLocalCopies(): List<com.example.nextgen.TransferJournal.Task> =
        withContext(Dispatchers.IO) { copyJournal.list().filter { it.state != "COMPLETED" } }

    fun resumeLocalCopies() {
        if (activeTransferJob?.isCompleted == false || LocalTransferController.state.value.running) { emitMessage("Đang có tác vụ khác."); return }
        transferPaused.value = false
        activeTransferJob = viewModelScope.launch {
            try {
                val run = LocalTransferController.start(appContext)
                if (run != null) {
                    LocalTransferController.state.first { it.runId == run && !it.running }
                    return@launch
                }
                val tasks = pendingLocalCopies()
                var completed = 0
                var failed = 0
                for (task in tasks) {
                    try { runRecoveredCopies(listOf(task)); completed++ }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { failed++ }
                }
                emitMessage("Hoàn tất $completed bản sao; $failed tác vụ chưa xong (không ghi đè đích).")
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { emitMessage(e.message ?: "Không thể tiếp tục sao chép.") }
            finally { _uiState.update { it.copy(operationProgress = null) }; reloadAllContentTabs(); refreshStorageAndCounts() }
        }
    }

    fun discardLocalCopies() {
        if (activeTransferJob?.isCompleted == false || LocalTransferController.state.value.running) { emitMessage("Hãy dừng tác vụ đang chạy trước."); return }
        activeTransferJob = viewModelScope.launch {
            try { pendingLocalCopies().forEach { copyRecovery.discard(it.id) }; emitMessage("Đã bỏ hàng đợi. Không xóa tệp đích.") }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { emitMessage(e.message ?: "Không thể bỏ hàng đợi.") }
        }
    }

    private suspend fun runRecoveredCopies(tasks: List<com.example.nextgen.TransferJournal.Task>) {
        for ((index, task) in tasks.withIndex()) {
            _uiState.update { it.copy(operationProgress = FileOperationProgress(
                title = "Sao chép có thể khôi phục", currentItemName = File(task.source).name,
                processedItems = index, totalItems = tasks.size, bytesProcessed = task.bytes,
                totalBytes = task.size, canPause = true, isPaused = transferPaused.value)) }
            val target = copyRecovery.execute(task.id, checkpoint = {
                while (transferPaused.value) delay(100)
            }, progress = { done, total ->
                _uiState.update { state ->
                    state.copy(operationProgress = FileOperationProgress(
                        title = "Sao chép có thể khôi phục", currentItemName = File(task.source).name,
                        processedItems = index, totalItems = tasks.size, bytesProcessed = done,
                        totalBytes = total, canPause = true, isPaused = transferPaused.value))
                }
            })
            withContext(Dispatchers.IO) {
                target.parentFile?.let {
                    com.example.data.DirectoryCache.invalidateDirectory(it.absolutePath)
                    fileRepository.fileIndexRepository.markCoveringRootsIncomplete(it)
                }
                fileRepository.fileIndexRepository.upsertFile(target)
                com.example.util.MediaMutationSync.changed(appContext, target)
                copyJournal.remove(task.id)
            }
        }
    }

    private val transferPaused = kotlinx.coroutines.flow.MutableStateFlow(false)

    fun toggleTransferPause() {
        if (LocalTransferController.state.value.running) {
            LocalTransferController.togglePause()
            return
        }
        val progress = _uiState.value.operationProgress ?: return
        if (!progress.canPause) return
        val paused = !transferPaused.value
        transferPaused.value = paused
        _uiState.update { state ->
            state.copy(operationProgress = state.operationProgress?.copy(isPaused = paused))
        }
    }
    internal var cloudDownloadJob: Job? = null
    private var recentFilesJob: Job? = null
    private var favoritesJob: Job? = null
    private var detailsJob: Job? = null
    private var indexJob: Job? = null
    private var lastIndexedRootPath: String = ""
    private var lastIndexedAtMs: Long = 0L
    private var lastFavoritePaths: Set<String>? = null
    private var lastRecentQueryKey: Triple<List<String>, Boolean, Boolean>? = null

    internal var cloudFileDownloader: suspend (CloudAccount, CloudFileItem, File, (Float) -> Unit) -> Result<File> =
        { account, item, destinationDir, onProgress ->
            cloudDriveRepository.downloadFile(account, item, destinationDir, onProgress)
        }

    internal var mediaStoreSyncRunner: (Context, File, String?) -> android.net.Uri? =
        { ctx, file, mime ->
            com.example.util.MediaStoreSync.syncDownloadedFileToMediaStore(ctx, file, mime, allowPublicCopyFallback = false)
        }

    init {
        observePreferences()
        viewModelScope.launch {
            var seenRunning = false
            LocalTransferController.state.collect { state ->
                if (state.running) {
                    seenRunning = true
                    _uiState.update { it.copy(operationProgress = state.progress) }
                } else if (seenRunning) {
                    seenRunning = false
                    _uiState.update { it.copy(operationProgress = null) }
                    reloadAllContentTabs()
                    refreshStorageAndCounts()
                    state.message?.let { emitMessage(it) }
                }
            }
        }
        refreshStorageState()
    }

    private fun observePreferences() {
        viewModelScope.launch {
            preferencesRepository.preferencesFlow.collect { prefs ->
                val previous = _uiState.value.preferences
                _uiState.update { it.copy(preferences = prefs) }
                if (prefs.favoritePaths != lastFavoritePaths) {
                    lastFavoritePaths = prefs.favoritePaths
                    refreshFavorites(prefs.favoritePaths)
                }
                val recentKey = Triple(
                    prefs.recentFilePaths,
                    prefs.showHiddenFiles,
                    prefs.recentHistoryCleared
                )
                if (recentKey != lastRecentQueryKey) {
                    lastRecentQueryKey = recentKey
                    refreshRecentFiles(
                        recordedPaths = prefs.recentFilePaths,
                        historyCleared = prefs.recentHistoryCleared
                    )
                }

                val sortChanged = previous.sortOption != prefs.sortOption ||
                    previous.sortDirection != prefs.sortDirection
                val hiddenChanged = previous.showHiddenFiles != prefs.showHiddenFiles

                if (hiddenChanged) {
                    reloadAllContentTabs()
                    refreshCategoryCounts()
                } else if (sortChanged) {
                    resortOpenTabsInMemory(prefs.sortOption, prefs.sortDirection)
                }
            }
        }
        viewModelScope.launch {
            preferencesRepository.savedPlaylistsFlow.collect { playlists ->
                _uiState.update { it.copy(savedPlaylists = playlists) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.videoPositionsFlow.collect { positions ->
                _uiState.update { it.copy(videoPositions = positions) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.viewOnPcSettingsFlow.collect { pcSettings ->
                _uiState.update { it.copy(viewOnPcSettings = pcSettings) }
            }
        }
        viewModelScope.launch {
            ViewOnPcServerController.state.collect { runtime ->
                _uiState.update { it.copy(viewOnPcRuntime = runtime) }
            }
        }
        viewModelScope.launch {
            cloudDriveRepository.accounts.collect { accounts ->
                _uiState.update { state ->
                    val currentActive = state.cloudDriveState.activeAccountId
                    val nextActive = currentActive?.takeIf { id -> accounts.any { it.id == id } }
                        ?: accounts.firstOrNull()?.id
                    state.copy(
                        cloudDriveState = state.cloudDriveState.copy(
                            accounts = accounts,
                            activeAccountId = nextActive
                        )
                    )
                }
            }
        }
    }

    private var storageRefreshJob: Job? = null
    private var observerRefreshJob: Job? = null
    private val dirtyObservedPaths = linkedSetOf<String>()
    private var observedMediaDirty = false

    fun onObservedFileChange(directory: String?, mediaChanged: Boolean) {
        directory?.let { dirtyObservedPaths.add(it); DirectoryCache.invalidateDirectory(it); DirectoryPageEngine.invalidate(it) }
        observedMediaDirty = observedMediaDirty || mediaChanged
        observerRefreshJob?.cancel()
        observerRefreshJob = viewModelScope.launch {
            delay(350L)
            val paths = dirtyObservedPaths.toSet()
            val media = observedMediaDirty
            // Keep pending changes until all invalidation work completes.
            withContext(Dispatchers.IO) {
                paths.forEach { path ->
                    val dir = File(path)
                    fileRepository.markIndexIncompleteFor(dir)
                    // Never add private-vault paths to the public index via the observer.
                    if (!com.example.util.MediaStoreSync.isInAppPrivateStorage(appContext, dir)) {
                        try { fileRepository.fileIndexRepository.reconcileObservedDirectory(dir) }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { /* keep index incomplete; live search remains available */ }
                    }
                }
            }
            dirtyObservedPaths.removeAll(paths)
            if (media) observedMediaDirty = false
            val active = _uiState.value.activeTab
            if ((active.kind == TabKind.DIRECTORY && active.currentPath in paths) ||
                (active.kind == TabKind.CATEGORY && media)) {
                reloadTabById(active.id, forceRefresh = true)
            }
            if (media && active.kind == TabKind.HOMEPAGE) refreshCategoryCounts()
        }
    }

    private var lastResumeRefresh = 0L

    fun refreshAfterResume() {
        val now = android.os.SystemClock.elapsedRealtime()
        if (lastResumeRefresh != 0L && now - lastResumeRefresh < 2000L &&
            _uiState.value.hasAllFilesPermission == fileRepository.hasAllFilesAccess()) return
        lastResumeRefresh = now
        refreshStorageState()
    }

    fun refreshStorageState() {
        if (storageRefreshJob?.isActive == true) return
        storageRefreshJob = viewModelScope.launch {
            fileRepository.seedEmulatorSamplesIfNeeded()
            val hasFullAccess = fileRepository.hasAllFilesAccess()
            val primaryRoot = fileRepository.getPrimaryRoot()
            val summary = fileRepository.getStorageSummary(primaryRoot, hasFullAccess)
            val quickDirs = fileRepository.getQuickDirectories(primaryRoot)
            val rootLabel = fileRepository.getRootLabel(hasFullAccess)

            val prev = _uiState.value
            val permissionChanged = prev.hasAllFilesPermission != hasFullAccess

            _uiState.update { state ->
                val updatedTabs = if (permissionChanged) {
                    state.tabs.map { tab ->
                        if (tab.kind == TabKind.DIRECTORY && !tab.currentPath.startsWith(fileRepository.getPersonalSpaceRoot().absolutePath)) {
                            tab.copy(
                                rootPath = primaryRoot.absolutePath,
                                rootLabel = rootLabel,
                                currentPath = primaryRoot.absolutePath,
                                title = rootLabel
                            )
                        } else {
                            tab
                        }
                    }
                } else {
                    state.tabs
                }

                state.copy(
                    hasAllFilesPermission = hasFullAccess,
                    primaryRootPath = primaryRoot.absolutePath,
                    primaryRootLabel = rootLabel,
                    personalSpacePath = fileRepository.getPersonalSpaceRoot().absolutePath,
                    storageSummary = summary,
                    quickDirectories = quickDirs,
                    tabs = updatedTabs
                )
            }

            refreshCategoryCounts()
            reloadTabById(_uiState.value.activeTab.id)
            refreshFavorites(_uiState.value.preferences.favoritePaths)
            val currentPrefs = _uiState.value.preferences
            refreshRecentFiles(
                recordedPaths = currentPrefs.recentFilePaths,
                historyCleared = currentPrefs.recentHistoryCleared
            )
            scheduleBackgroundIndexing(primaryRoot, force = permissionChanged)
        }
    }

    private fun scheduleBackgroundIndexing(root: File, force: Boolean = false) {
        val now = System.currentTimeMillis()
        val path = root.absolutePath
        if (!force && path == lastIndexedRootPath && (now - lastIndexedAtMs) < 10L * 60_000L) {
            return
        }
        if (!force && indexJob?.isActive == true && path == lastIndexedRootPath) {
            return
        }
        indexJob?.cancel()
        lastIndexedRootPath = path
        lastIndexedAtMs = now
        indexJob = viewModelScope.launch(Dispatchers.IO) {
            delay(1_200L)
            if (force || !fileRepository.fileIndexRepository.isIndexCompleteAndFresh(root)) {
                fileRepository.indexStorageRoot(root)
            }
        }
    }

    private fun refreshCategoryCounts() {
        countsJob?.cancel()
        countsJob = viewModelScope.launch {
            _uiState.update { it.copy(categoryCounts = it.categoryCounts.copy(isScanning = true)) }
            val root = File(
                _uiState.value.primaryRootPath.ifBlank { fileRepository.getPrimaryRoot().absolutePath }
            )
            val counts = fileRepository.computeCategoryCounts(
                root = root,
                showHidden = _uiState.value.preferences.showHiddenFiles
            )
            _uiState.update { it.copy(categoryCounts = counts) }
        }
    }

    fun selectTab(index: Int) {
        val state = _uiState.value
        if (index !in state.tabs.indices || index == state.activeTabIndex) return
        _uiState.update { current ->
            val nextSecondary = if (current.isDualPaneEnabled && current.secondaryTabIndex == index) {
                current.activeTabIndex.takeIf { it in current.tabs.indices && it != index }
            } else {
                current.secondaryTabIndex
            }
            current.withClearedSelection().copy(
                activeTabIndex = index,
                secondaryTabIndex = nextSecondary
            )
        }
    }

    fun closeTab(index: Int) {
        val state = _uiState.value
        if (index !in state.tabs.indices) return
        val tab = state.tabs[index]
        if (!tab.isClosable) return
        if (tab.kind == TabKind.APP_MANAGER) {
            if (installedAppsTabState?.busy == true) {
                emitMessage("Đang sao lưu ứng dụng. Hãy hoàn tất hoặc dừng sao lưu trước khi đóng tab.")
                return
            }
            installedAppsTabState?.dispose()
            installedAppsTabState = null
        }

        tabJobs.remove(tab.id)?.cancel()
        directorySnapshots.remove(tab.id)?.close()
        val newTabs = state.tabs.toMutableList().apply { removeAt(index) }
        val newIndex = when {
            state.activeTabIndex > index -> state.activeTabIndex - 1
            state.activeTabIndex == index -> (index - 1).coerceAtLeast(0)
            else -> state.activeTabIndex
        }.coerceIn(0, newTabs.lastIndex)

        val adjustedSecondary = state.secondaryTabIndex?.let { sec ->
            when {
                sec > index -> sec - 1
                sec == index -> newTabs.indices.firstOrNull { it != newIndex }
                else -> sec
            }
        }?.takeIf { it in newTabs.indices && it != newIndex }

        _uiState.update {
            it.withClearedSelection().copy(
                tabs = newTabs,
                activeTabIndex = newIndex,
                secondaryTabIndex = adjustedSecondary,
                isDualPaneEnabled = it.isDualPaneEnabled && newTabs.size >= 2
            )
        }
    }

    fun toggleDualPane() {
        val current = _uiState.value
        if (current.isDualPaneEnabled) {
            _uiState.update { it.copy(isDualPaneEnabled = false, secondaryTabIndex = null) }
            return
        }
        val primaryRoot = fileRepository.getPrimaryRoot()
        val rootLabel = fileRepository.getRootLabel(current.hasAllFilesPermission)
        if (current.tabs.size < 2) {
            val secondTab = WorkspaceTab(
                id = "dir_${UUID.randomUUID()}",
                kind = TabKind.DIRECTORY,
                title = rootLabel,
                rootPath = primaryRoot.absolutePath,
                rootLabel = rootLabel,
                currentPath = primaryRoot.absolutePath,
                isLoading = true
            )
            val prevActive = current.activeTabIndex
            val updatedTabs = current.tabs + secondTab
            val newActiveIdx = if (current.activeTab.kind == TabKind.HOMEPAGE) {
                updatedTabs.lastIndex
            } else {
                prevActive
            }
            val secIdx = updatedTabs.indices.firstOrNull { it != newActiveIdx }
            _uiState.update {
                it.withClearedSelection().copy(
                    tabs = updatedTabs,
                    activeTabIndex = newActiveIdx,
                    secondaryTabIndex = secIdx,
                    isDualPaneEnabled = true
                )
            }
            loadTabContent(secondTab.id)
        } else {
            val secIdx = current.secondaryTabIndex
                ?.takeIf { it in current.tabs.indices && it != current.activeTabIndex }
                ?: current.tabs.indices.lastOrNull { it != current.activeTabIndex }
            _uiState.update {
                it.copy(
                    isDualPaneEnabled = true,
                    secondaryTabIndex = secIdx
                )
            }
        }
    }

    fun selectSecondaryTab(index: Int) {
        val state = _uiState.value
        if (index !in state.tabs.indices) return
        if (index == state.activeTabIndex) {
            val swapped = state.resolvedSecondaryTabIndex ?: return
            _uiState.update {
                it.withClearedSelection().copy(
                    activeTabIndex = swapped,
                    secondaryTabIndex = index
                )
            }
            return
        }
        _uiState.update { it.copy(secondaryTabIndex = index) }
    }

    fun navigateDirectoryInTab(tabId: String, path: String) {
        val targetTab = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
        if (targetTab.kind != TabKind.DIRECTORY) {
            openStorageInNewTab(path)
            return
        }
        val dir = File(path)
        if (!dir.exists() || !dir.isDirectory) {
            emitMessage("Thư mục không còn tồn tại.")
            return
        }
        val nextTitle = if (dir.absolutePath == targetTab.rootPath) targetTab.rootLabel else dir.name
        updateTab(tabId) {
            it.copy(
                currentPath = dir.absolutePath,
                items = emptyList(),
                directoryPageTotal = null,
                title = nextTitle,
                isSearchActive = false,
                searchQuery = "",
                searchFilter = SearchFilterConfig(),
                errorMessage = null
            )
        }
        if (_uiState.value.activeTab.id == tabId) {
            _uiState.update { it.withClearedSelection() }
        }
        loadTabContent(tabId)
    }

    fun transferSelectionToTab(targetTabId: String, operation: ClipboardOperation) {
        val selected = _uiState.value.selectedPaths
        if (selected.isEmpty()) return
        val targetTab = _uiState.value.tabs.firstOrNull { it.id == targetTabId } ?: return
        if (targetTab.kind != TabKind.DIRECTORY || targetTab.currentPath.isBlank()) {
            emitMessage("Khung đích phải là một thư mục để thực hiện thao tác.")
            return
        }
        clearSelection()
        initiatePaste(
            sourcePaths = selected,
            destinationDir = File(targetTab.currentPath),
            destinationLabel = targetTab.title,
            operation = operation,
            clearClipboardOnFinish = false
        )
    }

    fun openStorageInNewTab(path: String? = null, label: String? = null) {
        val primaryRoot = fileRepository.getPrimaryRoot()
        val targetPath = path ?: primaryRoot.absolutePath
        val targetFile = File(targetPath)
        if (!targetFile.exists() || !targetFile.isDirectory) {
            emitMessage("Thư mục không tồn tại.")
            return
        }

        val isPersonal = targetFile.absolutePath.startsWith(fileRepository.getPersonalSpaceRoot().absolutePath)
        val rootPath = if (isPersonal) fileRepository.getPersonalSpaceRoot().absolutePath else primaryRoot.absolutePath
        val rootLabel = if (isPersonal) "Kho riêng" else fileRepository.getRootLabel(_uiState.value.hasAllFilesPermission)
        val tabTitle = label ?: if (targetFile.absolutePath == rootPath) rootLabel else targetFile.name

        val newTab = WorkspaceTab(
            id = "dir_${UUID.randomUUID()}",
            kind = TabKind.DIRECTORY,
            title = tabTitle,
            rootPath = rootPath,
            rootLabel = rootLabel,
            currentPath = targetFile.absolutePath,
            isLoading = true
        )
        appendAndFocusTab(newTab)
        loadTabContent(newTab.id)
    }

    fun openPersonalSpaceTab() {
        val personal = fileRepository.getPersonalSpaceRoot()
        openStorageInNewTab(path = personal.absolutePath, label = "Kho riêng")
    }

    fun openCategoryInNewTab(filter: QuickFilter) {
        val root = _uiState.value.primaryRootPath.ifBlank { fileRepository.getPrimaryRoot().absolutePath }
        val newTab = WorkspaceTab(
            id = "cat_${filter.name}_${UUID.randomUUID()}",
            kind = TabKind.CATEGORY,
            title = filter.labelVi,
            rootPath = root,
            rootLabel = _uiState.value.primaryRootLabel,
            quickFilter = filter,
            isLoading = true
        )
        appendAndFocusTab(newTab)
        loadTabContent(newTab.id)
    }

    fun selectMediaFolderGroup(tabId: String, folderPath: String?) {
        updateTab(tabId) { tab ->
            if (tab.selectedFolderGroupPath == folderPath) tab
            else tab.copy(selectedFolderGroupPath = folderPath)
        }
        _uiState.update { it.withClearedSelection() }
        if (!folderPath.isNullOrBlank() && folderPath != WorkspaceTab.ALL_MEDIA_GROUP_KEY) {
            viewModelScope.launch {
                preferencesRepository.recordRecentMediaFolder(folderPath)
            }
        }
    }

    fun selectDocumentSubFilter(tabId: String, subFilter: DocumentSubFilter?) {
        updateTab(tabId) { tab ->
            val next = if (tab.selectedDocumentSubFilter == subFilter) null else subFilter
            tab.copy(selectedDocumentSubFilter = next)
        }
        _uiState.update { it.withClearedSelection() }
    }

    fun selectArchiveSubFilter(tabId: String, subFilter: ArchiveSubFilter?) {
        updateTab(tabId) { tab ->
            tab.copy(selectedArchiveSubFilter = subFilter)
        }
        _uiState.update { it.withClearedSelection() }
    }

    fun openRecycleBinTab() {
        val existingIndex = _uiState.value.tabs.indexOfFirst { it.kind == TabKind.RECYCLE_BIN }
        if (existingIndex >= 0) {
            selectTab(existingIndex)
            reloadTabById(_uiState.value.tabs[existingIndex].id)
            return
        }
        val trashDir = fileRepository.getTrashDirectory()
        val newTab = WorkspaceTab(
            id = "trash_${UUID.randomUUID()}",
            kind = TabKind.RECYCLE_BIN,
            title = "Recycle Bin",
            rootPath = trashDir.absolutePath,
            rootLabel = "Thùng rác",
            currentPath = trashDir.absolutePath,
            isLoading = true
        )
        appendAndFocusTab(newTab)
        loadTabContent(newTab.id)
    }

    fun openAnalyzerTab() {
        val existingIndex = _uiState.value.tabs.indexOfFirst { it.kind == TabKind.ANALYZER }
        if (existingIndex >= 0) {
            selectTab(existingIndex)
            loadAnalyzerData()
            return
        }
        val newTab = WorkspaceTab(
            id = "analyzer_${UUID.randomUUID()}",
            kind = TabKind.ANALYZER,
            title = "Phân tích bộ nhớ"
        )
        appendAndFocusTab(newTab)
        loadAnalyzerData()
    }

    fun openCleanerTab() {
        val existingIndex = _uiState.value.tabs.indexOfFirst { it.kind == TabKind.CLEANER }
        if (existingIndex >= 0) {
            selectTab(existingIndex)
            if (!_uiState.value.cleanerState.isScanning) {
                scanJunkFiles()
            }
            return
        }
        val newTab = WorkspaceTab(
            id = "cleaner_${UUID.randomUUID()}",
            kind = TabKind.CLEANER,
            title = "Cleaner"
        )
        appendAndFocusTab(newTab)
        scanJunkFiles()
    }

    fun openViewOnPcTab() {
        val existingIndex = _uiState.value.tabs.indexOfFirst { it.kind == TabKind.VIEW_ON_PC }
        if (existingIndex >= 0) {
            selectTab(existingIndex)
            return
        }
        val newTab = WorkspaceTab(
            id = "view_on_pc_${UUID.randomUUID()}",
            kind = TabKind.VIEW_ON_PC,
            title = "Xem trên PC"
        )
        appendAndFocusTab(newTab)
    }

    fun openInstalledAppsTab() {
        val existingIndex = _uiState.value.tabs.indexOfFirst { it.kind == TabKind.APP_MANAGER }
        if (existingIndex >= 0) {
            selectTab(existingIndex)
            return
        }
        val tabId = "app_manager_${UUID.randomUUID()}"
        installedAppsTabState = InstalledAppsTabState(tabId, appContext, viewModelScope).also { it.refresh() }
        appendAndFocusTab(WorkspaceTab(
            id = tabId,
            kind = TabKind.APP_MANAGER,
            title = "Quản lý APP"
        ))
    }

    fun openCloudDriveTab() {
        val existingIndex = _uiState.value.tabs.indexOfFirst { it.kind == TabKind.CLOUD_DRIVE }
        if (existingIndex >= 0) {
            selectTab(existingIndex)
            if (_uiState.value.cloudDriveState.activeAccount != null && _uiState.value.cloudDriveState.items.isEmpty()) {
                refreshCloudDrive()
            }
            return
        }
        val newTab = WorkspaceTab(
            id = "cloud_drive_${UUID.randomUUID()}",
            kind = TabKind.CLOUD_DRIVE,
            title = "Cloud Drive"
        )
        appendAndFocusTab(newTab)
        if (_uiState.value.cloudDriveState.activeAccount != null) {
            refreshCloudDrive()
        }
    }

    fun toggleViewOnPcServer() {
        val state = _uiState.value
        if (state.viewOnPcRuntime.isTransitioning) return
        viewModelScope.launch {
            if (state.viewOnPcRuntime.isRunning) {
                ViewOnPcServerController.stopServerAsync(appContext)
                emitMessage("Đã tắt máy chủ Xem trên PC")
                return@launch
            }
            val fallbackRoot = File(state.primaryRootPath.ifBlank { fileRepository.getPrimaryRoot().absolutePath })
            val result = ViewOnPcServerController.startServer(
                context = appContext,
                settings = state.viewOnPcSettings,
                fallbackRootDir = fallbackRoot
            )
            result.fold(
                onSuccess = { started ->
                    emitMessage("Đã bật máy chủ: ${started.ftpAddress ?: ""}")
                },
                onFailure = { err ->
                    emitMessage(err.message ?: "Không thể khởi chạy máy chủ Wi-Fi.")
                }
            )
        }
    }

    fun updateViewOnPcSettings(settings: ViewOnPcSettings) {
        viewModelScope.launch {
            preferencesRepository.saveViewOnPcSettings(settings)
        }
    }

    fun clearViewOnPcHistory() {
        ViewOnPcServerController.clearHistory()
    }

    fun isCloudProviderConfigured(provider: CloudProvider): Boolean =
        cloudDriveRepository.isProviderConfigured(provider)

    fun connectCloudProvider(provider: CloudProvider, openAuthUrl: (String) -> Unit) {
        if (!cloudDriveRepository.isProviderConfigured(provider)) {
            _uiState.update { state ->
                state.copy(
                    cloudDriveState = state.cloudDriveState.copy(
                        setupGuidanceProvider = provider,
                        errorMessage = null
                    )
                )
            }
            return
        }
        cloudDriveRepository.startOAuth(provider).fold(
            onSuccess = { pending ->
                _uiState.update { state ->
                    state.copy(
                        cloudDriveState = state.cloudDriveState.copy(
                            isAuthenticating = true,
                            errorMessage = null,
                            setupGuidanceProvider = null
                        )
                    )
                }
                openAuthUrl(pending.authorizationUrl)
            },
            onFailure = { err ->
                _uiState.update { state ->
                    state.copy(
                        cloudDriveState = state.cloudDriveState.copy(
                            isAuthenticating = false,
                            errorMessage = err.message ?: "Không thể khởi tạo đăng nhập ${provider.displayName}."
                        )
                    )
                }
            }
        )
    }

    fun setCloudAuthenticating(authenticating: Boolean) {
        _uiState.update { state ->
            state.copy(
                cloudDriveState = state.cloudDriveState.copy(
                    isAuthenticating = authenticating,
                    errorMessage = if (authenticating) null else state.cloudDriveState.errorMessage
                )
            )
        }
    }

    fun completeNativeGoogleDriveSignIn(email: String, accessToken: String) {
        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    cloudDriveState = state.cloudDriveState.copy(
                        isAuthenticating = true,
                        errorMessage = null,
                        showGoogleSha1Dialog = false
                    )
                )
            }
            cloudDriveRepository.completeNativeGoogleDriveSignIn(email, accessToken).fold(
                onSuccess = { account ->
                    _uiState.update { state ->
                        state.copy(
                            cloudDriveState = state.cloudDriveState.copy(
                                activeAccountId = account.id,
                                breadcrumbs = listOf(CloudBreadcrumb(account.provider.rootFolderId, account.provider.displayName)),
                                searchQuery = "",
                                isAuthenticating = false,
                                errorMessage = null,
                                showGoogleSha1Dialog = false
                            )
                        )
                    }
                    emitMessage("Đã kết nối Google Drive (${account.email.ifBlank { account.displayName }})")
                    refreshCloudDrive()
                },
                onFailure = { err ->
                    val showSetup = err is com.example.cloud.CloudApiForbiddenException && err.isApiDisabled
                    _uiState.update { state ->
                        state.copy(
                            cloudDriveState = state.cloudDriveState.copy(
                                isAuthenticating = false,
                                errorMessage = err.message ?: "Không thể tải thông tin tài khoản Google Drive.",
                                showGoogleSha1Dialog = showSetup
                            )
                        )
                    }
                }
            )
        }
    }

    fun cancelCloudAuthentication() {
        cloudDriveRepository.cancelPendingOAuth()
        _uiState.update { state ->
            state.copy(
                cloudDriveState = state.cloudDriveState.copy(
                    isAuthenticating = false,
                    errorMessage = null
                )
            )
        }
    }

    fun onNativeGoogleSignInError(message: String, showSha1Guidance: Boolean) {
        _uiState.update { state ->
            state.copy(
                cloudDriveState = state.cloudDriveState.copy(
                    isAuthenticating = false,
                    errorMessage = message,
                    showGoogleSha1Dialog = showSha1Guidance
                )
            )
        }
    }

    fun dismissGoogleSha1Dialog() {
        _uiState.update { state ->
            state.copy(cloudDriveState = state.cloudDriveState.copy(showGoogleSha1Dialog = false))
        }
    }

    fun dismissCloudSetupGuidance() {
        _uiState.update { state ->
            state.copy(cloudDriveState = state.cloudDriveState.copy(setupGuidanceProvider = null))
        }
    }

    fun handleCloudOAuthRedirect(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    cloudDriveState = state.cloudDriveState.copy(
                        isAuthenticating = true,
                        errorMessage = null
                    )
                )
            }
            cloudDriveRepository.completeOAuthRedirect(uri).fold(
                onSuccess = { account ->
                    _uiState.update { state ->
                        state.copy(
                            cloudDriveState = state.cloudDriveState.copy(
                                activeAccountId = account.id,
                                breadcrumbs = listOf(CloudBreadcrumb(account.provider.rootFolderId, account.provider.displayName)),
                                searchQuery = "",
                                isAuthenticating = false,
                                errorMessage = null
                            )
                        )
                    }
                    emitMessage("Đã kết nối ${account.provider.displayName} (${account.email.ifBlank { account.displayName }})")
                    refreshCloudDrive()
                },
                onFailure = { err ->
                    _uiState.update { state ->
                        state.copy(
                            cloudDriveState = state.cloudDriveState.copy(
                                isAuthenticating = false,
                                errorMessage = err.message ?: "Xác thực Cloud Drive thất bại."
                            )
                        )
                    }
                }
            )
        }
    }

    fun selectCloudAccount(accountId: String) {
        val account = _uiState.value.cloudDriveState.accounts.firstOrNull { it.id == accountId } ?: return
        _uiState.update { state ->
            state.copy(
                cloudDriveState = state.cloudDriveState.copy(
                    activeAccountId = account.id,
                    breadcrumbs = listOf(CloudBreadcrumb(account.provider.rootFolderId, account.provider.displayName)),
                    searchQuery = "",
                    items = emptyList(),
                    errorMessage = null
                )
            )
        }
        refreshCloudDrive()
    }

    fun disconnectCloudAccount(accountId: String) {
        viewModelScope.launch {
            cloudUploadControls.filterValues { it.account.id == accountId }.keys.toList().forEach(::cancelCloudUpload)
            if (_uiState.value.cloudDriveState.activeAccount?.id == accountId) {
                cloudDownloadJob?.cancel()
                cloudDownloadJob?.join()
            }
            driveQueue.downloads().filter { it.accountId == accountId }.forEach { driveQueue.discardDownload(it.key) }
            refreshPendingDownloads()
            cloudDriveRepository.disconnectAccount(accountId)
            withContext(Dispatchers.IO) {
                com.example.cloud.CloudMediaEngine.clearCache(appContext)
                // Clear revision-scoped thumbnails too when disconnecting an account.
                com.example.util.ImageCacheManager.clearCache(appContext)
            }
            val remaining = cloudDriveRepository.accounts.value
            val next = remaining.firstOrNull()
            _uiState.update { state ->
                state.copy(
                    cloudDriveState = state.cloudDriveState.copy(
                        accounts = remaining,
                        activeAccountId = next?.id,
                        breadcrumbs = if (next != null) {
                            listOf(CloudBreadcrumb(next.provider.rootFolderId, next.provider.displayName))
                        } else {
                            listOf(CloudBreadcrumb("root", "Thư mục gốc"))
                        },
                        items = emptyList(),
                        searchQuery = "",
                        isAuthenticating = false,
                        errorMessage = null,
                        activeAccessToken = null
                    )
                )
            }
            emitMessage("Đã ngắt kết nối tài khoản Cloud Drive")
            if (next != null) refreshCloudDrive()
        }
    }

    fun refreshCloudDrive() {
        val cloudState = _uiState.value.cloudDriveState
        val account = cloudState.activeAccount ?: return
        val folderId = cloudState.currentFolderId
        val query = cloudState.searchQuery
        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    cloudDriveState = state.cloudDriveState.copy(
                        isLoading = true,
                        isLoadingMore = false,
                        nextPageToken = null,
                        errorMessage = null
                    )
                )
            }
            cloudDriveRepository.listFilesPage(account, folderId, query, pageToken = null).fold(
                onSuccess = { page ->
                    val token = cloudDriveRepository.getValidAccessToken(account).getOrNull()
                    _uiState.update { state ->
                        if (state.cloudDriveState.activeAccount?.id != account.id ||
                            state.cloudDriveState.currentFolderId != folderId ||
                            state.cloudDriveState.searchQuery != query
                        ) {
                            return@update state
                        }
                        state.copy(
                            cloudDriveState = state.cloudDriveState.copy(
                                items = page.items,
                                nextPageToken = page.nextPageToken,
                                activeAccessToken = token,
                                isLoading = false,
                                isLoadingMore = false,
                                errorMessage = null
                            )
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { state ->
                        state.copy(
                            cloudDriveState = state.cloudDriveState.copy(
                                isLoading = false,
                                isLoadingMore = false,
                                errorMessage = err.message ?: "Không thể tải danh sách tệp đám mây."
                            )
                        )
                    }
                }
            )
        }
    }

    fun loadMoreCloudFiles() {
        val cloudState = _uiState.value.cloudDriveState
        val account = cloudState.activeAccount ?: return
        val pageToken = cloudState.nextPageToken?.takeIf { it.isNotBlank() } ?: return
        if (cloudState.isLoading || cloudState.isLoadingMore) return
        val folderId = cloudState.currentFolderId
        val query = cloudState.searchQuery
        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(cloudDriveState = state.cloudDriveState.copy(isLoadingMore = true))
            }
            cloudDriveRepository.listFilesPage(account, folderId, query, pageToken = pageToken).fold(
                onSuccess = { page ->
                    _uiState.update { state ->
                        val cur = state.cloudDriveState
                        if (cur.activeAccount?.id != account.id ||
                            cur.currentFolderId != folderId ||
                            cur.searchQuery != query
                        ) {
                            return@update state.copy(cloudDriveState = cur.copy(isLoadingMore = false))
                        }
                        val merged = (cur.items + page.items).distinctBy { it.id }
                        state.copy(
                            cloudDriveState = cur.copy(
                                items = merged,
                                nextPageToken = page.nextPageToken,
                                isLoadingMore = false
                            )
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { state ->
                        state.copy(cloudDriveState = state.cloudDriveState.copy(isLoadingMore = false))
                    }
                    emitMessage(err.message ?: "Không thể tải thêm tệp.")
                }
            )
        }
    }

    fun searchCloudDrive(query: String) {
        _uiState.update { state ->
            state.copy(cloudDriveState = state.cloudDriveState.copy(searchQuery = query, nextPageToken = null))
        }
        refreshCloudDrive()
    }

    fun openCloudFolder(item: CloudFileItem) {
        if (!item.effectiveIsFolder) return
        val targetFolderId = item.effectiveId
        _uiState.update { state ->
            state.copy(
                cloudDriveState = state.cloudDriveState.copy(
                    breadcrumbs = state.cloudDriveState.breadcrumbs + CloudBreadcrumb(targetFolderId, item.name),
                    searchQuery = "",
                    nextPageToken = null
                )
            )
        }
        refreshCloudDrive()
    }

    suspend fun loadCloudTextPreview(item: CloudFileItem): Result<String> {
        val account = _uiState.value.cloudDriveState.activeAccount
            ?: return Result.failure(IllegalStateException("Chưa chọn tài khoản Google Drive."))
        return cloudDriveRepository.fetchTextPreview(account, item)
    }

    fun navigateCloudBreadcrumb(index: Int) {
        val crumbs = _uiState.value.cloudDriveState.breadcrumbs
        if (index !in crumbs.indices) return
        _uiState.update { state ->
            state.copy(
                cloudDriveState = state.cloudDriveState.copy(
                    breadcrumbs = crumbs.take(index + 1),
                    searchQuery = "",
                    nextPageToken = null
                )
            )
        }
        refreshCloudDrive()
    }

    fun navigateCloudUp() {
        val crumbs = _uiState.value.cloudDriveState.breadcrumbs
        if (crumbs.size <= 1) return
        navigateCloudBreadcrumb(crumbs.lastIndex - 1)
    }

    fun createCloudFolder(folderName: String) {
        val cloudState = _uiState.value.cloudDriveState
        val account = cloudState.activeAccount ?: return
        val parentId = cloudState.currentFolderId
        viewModelScope.launch {
            _uiState.update { it.copy(cloudDriveState = it.cloudDriveState.copy(operationMessage = "Đang tạo thư mục...")) }
            cloudDriveRepository.createFolder(account, parentId, folderName).fold(
                onSuccess = {
                    _uiState.update { it.copy(cloudDriveState = it.cloudDriveState.copy(operationMessage = null)) }
                    emitMessage("Đã tạo thư mục \"$folderName\" trên ${account.provider.displayName}")
                    refreshCloudDrive()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            cloudDriveState = it.cloudDriveState.copy(
                                operationMessage = null,
                                errorMessage = err.message ?: "Tạo thư mục thất bại."
                            )
                        )
                    }
                }
            )
        }
    }

    private data class CloudUploadControl(
        val uri: Uri,
        val account: CloudAccount,
        val folderId: String,
        val fileName: String,
        val mimeType: String,
        val totalBytes: Long,
        var sessionUrl: String? = null,
        var job: Job? = null
    )

    private val cloudUploadControls = mutableMapOf<String, CloudUploadControl>()
    private val driveQueue = com.example.cloud.DriveQueueStore(appContext)

    init {
        val accounts = cloudDriveRepository.accounts.value
        val restored = driveQueue.records("up_").mapNotNull { (id, j) ->
            runCatching {
                val account = accounts.firstOrNull { it.id == j.getString("account") } ?: return@runCatching null
                val uri = Uri.parse(j.getString("uri"))
                val control = CloudUploadControl(uri, account, j.getString("folder"),
                    j.getString("name"), j.getString("mime"), j.getLong("size"),
                    j.optString("session").takeIf { it.isNotBlank() })
                cloudUploadControls[id] = control
                CloudUploadTask(id, account.id, control.folderId, control.fileName, control.totalBytes,
                    status = CloudUploadStatus.PAUSED, errorMessage = "Đã khôi phục; nhấn Tiếp tục.")
            }.getOrNull()
        }
        _uiState.update { state -> state.copy(cloudDriveState = state.cloudDriveState.copy(
            uploadTasks = restored, pendingDownloads = driveQueue.downloads())) }
    }

    private fun releaseDriveGrant(uri: Uri?) {
        if (uri == null || driveQueue.records("up_").any { it.second.optString("uri") == uri.toString() }) return
        runCatching { appContext.contentResolver.releasePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    private fun refreshPendingDownloads() {
        _uiState.update { it.copy(cloudDriveState = it.cloudDriveState.copy(pendingDownloads = driveQueue.downloads())) }
    }

    fun discardPendingDriveDownload(key: String) {
        if (cloudDownloadJob?.isActive == true) return
        runCatching { driveQueue.discardDownload(key); refreshPendingDownloads() }
            .onFailure { emitMessage("Không thể xóa hàng đợi Drive.") }
    }

    fun resumePendingDriveDownload(key: String) {
        val pending = driveQueue.downloads().firstOrNull { it.key == key } ?: return
        if (_uiState.value.cloudDriveState.activeAccount?.id != pending.accountId) {
            emitMessage("Hãy chọn đúng tài khoản Drive của tác vụ."); return
        }
        downloadCloudFile(pending.item)
    }


    fun uploadUriToCloud(uri: Uri) {
        val cloudState = _uiState.value.cloudDriveState
        val account = cloudState.activeAccount ?: return
        val parentId = cloudState.currentFolderId
        val meta = resolveUploadMetadata(uri)
        val taskId = "up_${java.util.UUID.randomUUID()}"
        val task = CloudUploadTask(
            id = taskId,
            accountId = account.id,
            folderId = parentId,
            fileName = meta.fileName,
            totalBytes = meta.sizeBytes,
            uploadedBytes = 0L,
            status = CloudUploadStatus.RUNNING
        )
        val control = CloudUploadControl(
            uri = uri,
            account = account,
            folderId = parentId,
            fileName = meta.fileName,
            mimeType = meta.mimeType,
            totalBytes = meta.sizeBytes
        )
        try {
            appContext.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            driveQueue.put(taskId, org.json.JSONObject().put("account", account.id)
                .put("uri", uri.toString()).put("folder", parentId).put("name", meta.fileName)
                .put("mime", meta.mimeType).put("size", meta.sizeBytes).put("created", System.currentTimeMillis()))
        } catch (_: Exception) {
            emitMessage("Không thể lưu quyền đọc lâu dài cho tệp này. Hãy chọn tệp từ bộ nhớ thiết bị.")
            return
        }
        cloudUploadControls[taskId] = control
        _uiState.update { state ->
            state.copy(
                cloudDriveState = state.cloudDriveState.copy(
                    uploadTasks = state.cloudDriveState.uploadTasks + task
                )
            )
        }
        launchCloudUploadTask(taskId, control)
    }

    fun pauseCloudUpload(taskId: String) {
        val control = cloudUploadControls[taskId] ?: return
        control.job?.cancel()
        // Retain the old job until it has fully stopped; resume must not race the same upload session.
        updateCloudUploadTask(taskId) { task ->
            if (task.status == CloudUploadStatus.RUNNING) {
                task.copy(status = CloudUploadStatus.PAUSED, errorMessage = null)
            } else {
                task
            }
        }
    }

    fun resumeCloudUpload(taskId: String) {
        val control = cloudUploadControls[taskId] ?: return
        val current = _uiState.value.cloudDriveState.uploadTasks.firstOrNull { it.id == taskId } ?: return
        if (cloudDriveRepository.accounts.value.none { it.id == control.account.id }) {
            emitMessage("Tài khoản Drive của tác vụ chưa kết nối."); return
        }
        if (current.status != CloudUploadStatus.PAUSED && current.status != CloudUploadStatus.FAILED) return
        updateCloudUploadTask(taskId) {
            it.copy(status = CloudUploadStatus.RUNNING, errorMessage = null)
        }
        launchCloudUploadTask(taskId, control)
    }

    fun cancelCloudUpload(taskId: String) {
        val control = cloudUploadControls[taskId]
        runCatching { driveQueue.remove(taskId) }.onFailure { emitMessage("Không thể xóa hàng đợi Drive."); return }
        cloudUploadControls.remove(taskId)
        control?.job?.cancel()
        releaseDriveGrant(control?.uri)
        _uiState.update { state ->
            state.copy(
                cloudDriveState = state.cloudDriveState.copy(
                    uploadTasks = state.cloudDriveState.uploadTasks.filterNot { it.id == taskId }
                )
            )
        }
    }

    fun dismissCloudUploadTask(taskId: String) {
        val task = _uiState.value.cloudDriveState.uploadTasks.firstOrNull { it.id == taskId } ?: return
        if (task.status == CloudUploadStatus.RUNNING) return
        val control = cloudUploadControls[taskId]
        runCatching { driveQueue.remove(taskId) }.onFailure { emitMessage("Không thể xóa hàng đợi Drive."); return }
        cloudUploadControls.remove(taskId)
        releaseDriveGrant(control?.uri)
        _uiState.update { state ->
            state.copy(
                cloudDriveState = state.cloudDriveState.copy(
                    uploadTasks = state.cloudDriveState.uploadTasks.filterNot { it.id == taskId }
                )
            )
        }
    }

    fun setCloudUploadMinimized(minimized: Boolean) {
        _uiState.update { state ->
            state.copy(
                cloudDriveState = state.cloudDriveState.copy(isUploadPanelMinimized = minimized)
            )
        }
    }

    private fun launchCloudUploadTask(taskId: String, control: CloudUploadControl) {
        val previous = control.job
        previous?.cancel()
        control.job = viewModelScope.launch {
            previous?.join()
            currentCoroutineContext().ensureActive()
            var lastProgressAt = 0L
            val result = try {
                val currentSize = withContext(Dispatchers.IO) { resolveUploadMetadata(control.uri).sizeBytes }
                require(control.totalBytes < 0 || currentSize == control.totalBytes) { "Kích thước tệp nguồn đã thay đổi; hãy chọn lại tệp." }
                cloudDriveRepository.uploadUriStream(
                account = control.account,
                parentId = control.folderId,
                uri = control.uri,
                fileName = control.fileName,
                mimeType = control.mimeType,
                totalBytes = control.totalBytes,
                existingSessionUrl = control.sessionUrl,
                onSessionCreated = { session -> driveQueue.updateSession(taskId, session); control.sessionUrl = session },
                onProgress = { uploaded, total ->
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (now - lastProgressAt >= 200L || (total > 0 && uploaded >= total)) {
                        lastProgressAt = now
                        updateCloudUploadTask(taskId) { task ->
                            if (task.status == CloudUploadStatus.RUNNING) task.copy(
                                uploadedBytes = uploaded,
                                totalBytes = if (total > 0L) total else task.totalBytes
                            ) else task
                        }
                    }
                }
            )
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { Result.failure(e) }
            currentCoroutineContext().ensureActive()
            result.fold(
                onSuccess = { uploadedItem ->
                    runCatching { driveQueue.remove(taskId) }.onFailure { emitMessage("Đã tải lên nhưng chưa thể xóa nhật ký.") }
                    cloudUploadControls.remove(taskId)
                    releaseDriveGrant(control.uri)
                    updateCloudUploadTask(taskId) { task ->
                        task.copy(
                            uploadedBytes = task.totalBytes.coerceAtLeast(uploadedItem.sizeBytes),
                            totalBytes = task.totalBytes.coerceAtLeast(uploadedItem.sizeBytes),
                            status = CloudUploadStatus.COMPLETED,
                            errorMessage = null
                        )
                    }
                    emitMessage("Đã tải lên Cloud: ${uploadedItem.name}")
                    val cur = _uiState.value.cloudDriveState
                    if (cur.activeAccount?.id == control.account.id &&
                        cur.currentFolderId == control.folderId
                    ) {
                        refreshCloudDrive()
                    }
                },
                onFailure = { err ->
                    if (err is CancellationException) return@fold
                    updateCloudUploadTask(taskId) { task ->
                        task.copy(
                            status = CloudUploadStatus.FAILED,
                            errorMessage = err.message ?: "Tải tệp lên thất bại."
                        )
                    }
                    emitMessage("Tải lên thất bại: ${control.fileName}")
                }
            )
        }
    }

    private fun updateCloudUploadTask(taskId: String, transform: (CloudUploadTask) -> CloudUploadTask) {
        _uiState.update { state ->
            state.copy(
                cloudDriveState = state.cloudDriveState.copy(
                    uploadTasks = state.cloudDriveState.uploadTasks.map {
                        if (it.id == taskId) transform(it) else it
                    }
                )
            )
        }
    }

    private data class UploadUriMetadata(
        val fileName: String,
        val sizeBytes: Long,
        val mimeType: String
    )

    private fun resolveUploadMetadata(uri: Uri): UploadUriMetadata {
        var name: String? = null
        var size = -1L
        runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
        }
        val safeName = GoogleDriveClient.sanitizeRemoteFileName(
            name?.takeIf { it.isNotBlank() }
                ?: uri.lastPathSegment
                ?: "upload_${System.currentTimeMillis()}"
        )
        val mime = appContext.contentResolver.getType(uri)
            ?: android.webkit.MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(safeName.substringAfterLast('.', "").lowercase())
            ?: "application/octet-stream"
        return UploadUriMetadata(
            fileName = safeName,
            sizeBytes = size,
            mimeType = mime
        )
    }

    fun downloadCloudFile(item: CloudFileItem) {
        val account = _uiState.value.cloudDriveState.activeAccount ?: return
        val currentCloud = _uiState.value.cloudDriveState
        val activeId = currentCloud.downloadingItemId
        if (cloudDownloadJob?.isActive == true || activeId != null) {
            val notice = if (activeId == item.id) {
                "Tệp \"${item.name}\" đang được tải xuống, vui lòng đợi hoàn tất."
            } else {
                "Đang có tệp khác đang tải xuống, vui lòng đợi hoàn tất."
            }
            emitMessage(notice)
            return
        }

        val queueKey = try { driveQueue.saveDownload(account, item) } catch (_: Exception) {
            emitMessage("Không thể lưu hàng đợi tải xuống."); return
        }
        refreshPendingDownloads()

        _uiState.update {
            it.copy(
                cloudDriveState = it.cloudDriveState.copy(
                    operationMessage = "Đang tải xuống ${item.name}...",
                    downloadingItemId = item.id,
                    downloadProgress = if (item.sizeBytes > 0L) 0f else null,
                    errorMessage = null
                )
            )
        }

        cloudDownloadJob = viewModelScope.launch {
            var pendingError: String? = null
            var downloadedSaved: File? = null
            var resolvedDestDirName: String? = null
            var mediaSyncSucceeded = false
            var downloadedIsMedia = false
            try {
                val destDir = withContext(Dispatchers.IO) {
                    val primaryRoot = File(
                        _uiState.value.primaryRootPath.ifBlank { fileRepository.getPrimaryRoot().absolutePath }
                    )
                    val top = when {
                        item.effectiveMimeType.startsWith("image/") -> "Pictures"
                        item.effectiveMimeType.startsWith("video/") -> "Movies"
                        item.effectiveMimeType.startsWith("audio/") -> "Music"
                        else -> "Download"
                    }
                    val preferredDir = File(primaryRoot, "$top/PRO_Files_Cloud")
                    if (preferredDir.exists() || preferredDir.mkdirs()) {
                        preferredDir
                    } else {
                        File(fileRepository.getPersonalSpaceRoot(), "CloudDownloads").apply { mkdirs() }
                    }
                }
                resolvedDestDirName = destDir.name

                var lastReportedPct = -1
                var lastReportMs = 0L
                val result = cloudFileDownloader(
                    account,
                    item,
                    destDir
                ) { fraction ->
                    val clamped = fraction.coerceIn(0f, 1f)
                    val pct = (clamped * 100f).toInt()
                    val now = System.currentTimeMillis()
                    if (pct != lastReportedPct && (pct == 100 || now - lastReportMs >= 80L)) {
                        lastReportedPct = pct
                        lastReportMs = now
                        _uiState.update { state ->
                            if (state.cloudDriveState.downloadingItemId != item.id) state
                            else state.copy(
                                cloudDriveState = state.cloudDriveState.copy(
                                    operationMessage = "Đang tải xuống ${item.name}... ($pct%)",
                                    downloadProgress = clamped
                                )
                            )
                        }
                    }
                }

                result.fold(
                    onSuccess = { saved ->
                        downloadedSaved = saved
                        // Transfer is complete even if index/gallery synchronization fails.
                        runCatching { driveQueue.discardDownload(queueKey) }.onFailure { emitMessage("Đã lưu tệp nhưng chưa thể xóa nhật ký.") }
                        refreshPendingDownloads()
                        withContext(Dispatchers.IO) {
                            DirectoryCache.invalidateDirectory((saved.parentFile ?: destDir).absolutePath)
                            fileRepository.markIndexIncompleteFor(saved.parentFile ?: destDir)
                            val mime = com.example.util.MediaStoreSync.resolveRealMimeType(saved, item.effectiveMimeType)
                            downloadedIsMedia = mime.startsWith("image/") || mime.startsWith("video/") || mime.startsWith("audio/")
                            mediaSyncSucceeded = mediaStoreSyncRunner(appContext, saved, mime) != null
                        }
                    },
                    onFailure = { err ->
                        if (err is CancellationException) throw err
                        pendingError = err.message ?: "Tải xuống thất bại."
                    }
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                pendingError = t.message ?: "Tải xuống thất bại."
            } finally {
                val thisJob = kotlin.coroutines.coroutineContext[Job]
                if (cloudDownloadJob === thisJob) {
                    cloudDownloadJob = null
                }
                _uiState.update { state ->
                    if (state.cloudDriveState.downloadingItemId != item.id) {
                        state
                    } else {
                        state.copy(
                            cloudDriveState = state.cloudDriveState.copy(
                                operationMessage = null,
                                downloadingItemId = null,
                                downloadProgress = null,
                                errorMessage = pendingError ?: state.cloudDriveState.errorMessage
                            )
                        )
                    }
                }
            }

            val savedFile = downloadedSaved
            if (savedFile != null) {
                val suffix = if (downloadedIsMedia && !mediaSyncSucceeded)
                    " – chưa đồng bộ thư viện ảnh" else ""
                emitMessage("Đã tải xuống: ${savedFile.name} (${resolvedDestDirName.orEmpty()})$suffix")
                refreshStorageAndCounts()
            }
        }
    }

    fun renameCloudFile(item: CloudFileItem, newName: String) {
        val account = _uiState.value.cloudDriveState.activeAccount ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(cloudDriveState = it.cloudDriveState.copy(operationMessage = "Đang đổi tên...")) }
            cloudDriveRepository.renameFile(account, item.id, newName).fold(
                onSuccess = {
                    _uiState.update { it.copy(cloudDriveState = it.cloudDriveState.copy(operationMessage = null)) }
                    emitMessage("Đã đổi tên thành \"$newName\"")
                    refreshCloudDrive()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            cloudDriveState = it.cloudDriveState.copy(
                                operationMessage = null,
                                errorMessage = err.message ?: "Đổi tên thất bại."
                            )
                        )
                    }
                }
            )
        }
    }

    fun deleteCloudFile(item: CloudFileItem) {
        val account = _uiState.value.cloudDriveState.activeAccount ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(cloudDriveState = it.cloudDriveState.copy(operationMessage = "Đang xóa ${item.name}...")) }
            cloudDriveRepository.deleteFile(account, item.id).fold(
                onSuccess = {
                    _uiState.update { it.copy(cloudDriveState = it.cloudDriveState.copy(operationMessage = null)) }
                    emitMessage("Đã xóa \"${item.name}\" trên ${account.provider.displayName}")
                    refreshCloudDrive()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            cloudDriveState = it.cloudDriveState.copy(
                                operationMessage = null,
                                errorMessage = err.message ?: "Xóa tệp thất bại."
                            )
                        )
                    }
                }
            )
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull() ?: uri.lastPathSegment
    }

    fun scanJunkFiles() {
        cleanerJob?.cancel()
        cleanerJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    cleanerState = it.cleanerState.copy(
                        isScanning = true,
                        scannedFilesCount = 0,
                        lastFreedBytes = 0L,
                        lastDeletedCount = 0
                    )
                )
            }
            val root = File(
                _uiState.value.primaryRootPath.ifBlank { fileRepository.getPrimaryRoot().absolutePath }
            )
            val result = fileRepository.scanJunkFiles(
                rootDirectory = root,
                onProgress = { count ->
                    _uiState.update {
                        it.copy(cleanerState = it.cleanerState.copy(scannedFilesCount = count))
                    }
                }
            )
            val defaultSelected = result.groups
                .filter { it.category.selectedByDefault }
                .flatMap { it.items }
                .map { it.path }
                .toSet()

            _uiState.update {
                it.copy(
                    cleanerState = CleanerState(
                        isScanning = false,
                        isCleaning = false,
                        hasScanned = true,
                        scannedFilesCount = result.scannedFilesCount,
                        groups = result.groups,
                        selectedPaths = defaultSelected
                    )
                )
            }
        }
    }

    fun toggleCleanerGroup(category: CleanerCategory) {
        _uiState.update { state ->
            val groupPaths = state.cleanerState.groups
                .firstOrNull { it.category == category }
                ?.items
                ?.map { it.path }
                ?.toSet()
                ?: return@update state

            val current = state.cleanerState.selectedPaths.toMutableSet()
            val allSelected = groupPaths.isNotEmpty() && groupPaths.all { it in current }
            if (allSelected) {
                current.removeAll(groupPaths)
            } else {
                current.addAll(groupPaths)
            }
            state.copy(cleanerState = state.cleanerState.copy(selectedPaths = current))
        }
    }

    fun toggleCleanerItem(path: String) {
        _uiState.update { state ->
            val current = state.cleanerState.selectedPaths.toMutableSet()
            if (!current.add(path)) {
                current.remove(path)
            }
            state.copy(cleanerState = state.cleanerState.copy(selectedPaths = current))
        }
    }

    fun toggleDuplicateCluster(clusterId: String) {
        _uiState.update { state ->
            val cluster = state.cleanerState.groups
                .firstOrNull { it.category == CleanerCategory.DUPLICATE_FILES }
                ?.duplicateClusters
                ?.firstOrNull { it.id == clusterId }
                ?: return@update state
            val redundantPaths = cluster.redundantItems.map { it.path }.toSet()
            if (redundantPaths.isEmpty()) return@update state
            val current = state.cleanerState.selectedPaths.toMutableSet()
            val allSelected = redundantPaths.all { it in current }
            if (allSelected) {
                current.removeAll(redundantPaths)
            } else {
                current.addAll(redundantPaths)
            }
            state.copy(cleanerState = state.cleanerState.copy(selectedPaths = current))
        }
    }

    fun selectAllCleanerItems() {
        _uiState.update { state ->
            val allPaths = state.cleanerState.groups
                .flatMap { it.items }
                .map { it.path }
                .toSet()
            state.copy(cleanerState = state.cleanerState.copy(selectedPaths = allPaths))
        }
    }

    fun clearCleanerSelection() {
        _uiState.update { state ->
            state.copy(cleanerState = state.cleanerState.copy(selectedPaths = emptySet()))
        }
    }

    fun cleanSelectedJunk() {
        val selected = _uiState.value.cleanerState.selectedPaths
        if (selected.isEmpty()) {
            emitMessage("Hãy chọn ít nhất một mục rác để dọn dẹp.")
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(cleanerState = it.cleanerState.copy(isCleaning = true))
            }
            fileRepository.cleanJunkPaths(selected).fold(
                onSuccess = { (deletedCount, freedBytes) ->
                    preferencesRepository.removeFavorites(selected)
                    preferencesRepository.removeRecentFiles(selected)
                    _uiState.update { state ->
                        val remainingGroups = DuplicateAnalyzerUtils.pruneCleanerGroups(
                            groups = state.cleanerState.groups,
                            deletedPaths = selected
                        )
                        val prunedAnalysis = state.comprehensiveAnalysis?.let { current ->
                            DuplicateAnalyzerUtils.pruneAnalysisAfterDeletion(
                                analysis = current,
                                deletedPaths = selected,
                                permanent = true
                            )
                        }
                        state.copy(
                            recentFiles = state.recentFiles.filterNot { it.path in selected },
                            cleanerState = state.cleanerState.copy(
                                isCleaning = false,
                                groups = remainingGroups,
                                selectedPaths = emptySet(),
                                lastFreedBytes = freedBytes,
                                lastDeletedCount = deletedCount
                            ),
                            comprehensiveAnalysis = prunedAnalysis,
                            analyzerStats = prunedAnalysis?.folderStats ?: state.analyzerStats
                        )
                    }
                    refreshAnalyzerOverviewInBackground()
                    reloadAllContentTabs()
                    refreshStorageAndCounts()
                    emitMessage(
                        "Đã dọn sạch $deletedCount mục, giải phóng ${Formatters.formatFileSize(freedBytes)}."
                    )
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(cleanerState = it.cleanerState.copy(isCleaning = false))
                    }
                    emitMessage(error.message ?: "Dọn rác thất bại.")
                }
            )
        }
    }

    fun openCleanerItem(cleanerItem: CleanerItem) {
        val fileItem = fileRepository.buildFileItem(cleanerItem.path)
        if (fileItem == null) {
            emitMessage("Tệp hoặc thư mục này không còn tồn tại.")
            return
        }
        if (fileItem.isDirectory) {
            openStorageInNewTab(path = fileItem.path, label = fileItem.name)
        } else if (fileItem.isInstallablePackage) {
            openExternally(fileItem)
        } else if (fileItem.isInAppPreviewable) {
            openPreview(fileItem)
        } else {
            openExternally(fileItem)
        }
    }

    fun showCleanerItemDetails(cleanerItem: CleanerItem) {
        val fileItem = fileRepository.buildFileItem(cleanerItem.path)
        if (fileItem == null) {
            emitMessage("Tệp hoặc thư mục này không còn tồn tại.")
            return
        }
        showDetails(fileItem)
    }

    fun setAnalyzeFilter(filter: AnalyzeFilter) {
        if (_uiState.value.analyzeFilter == filter && _uiState.value.comprehensiveAnalysis != null) return
        _uiState.update { it.copy(analyzeFilter = filter) }
        loadAnalyzerData(filter)
    }

    fun refreshAnalyzer() {
        loadAnalyzerData(_uiState.value.analyzeFilter)
    }

    private fun loadAnalyzerData(filter: AnalyzeFilter = _uiState.value.analyzeFilter) {
        analyzerJob?.cancel()
        analyzerJob = viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzerLoading = true) }
            val root = File(_uiState.value.primaryRootPath.ifBlank { fileRepository.getPrimaryRoot().absolutePath })
            val analysis = fileRepository.analyzeStorageComprehensive(
                root = root,
                filter = filter,
                showHidden = _uiState.value.preferences.showHiddenFiles
            )
            _uiState.update {
                it.copy(
                    analyzerStats = analysis.folderStats,
                    comprehensiveAnalysis = analysis,
                    isAnalyzerLoading = false
                )
            }
        }
    }

    private fun refreshAnalyzerOverviewInBackground() {
        val current = _uiState.value.comprehensiveAnalysis ?: return
        val filter = current.filter
        analyzerOverviewJob?.cancel()
        analyzerOverviewJob = viewModelScope.launch {
            val root = File(_uiState.value.primaryRootPath.ifBlank { fileRepository.getPrimaryRoot().absolutePath })
            val updatedOverview = fileRepository.refreshAnalyzerOverview(
                root = root,
                filter = filter,
                showHidden = _uiState.value.preferences.showHiddenFiles,
                current = _uiState.value.comprehensiveAnalysis ?: current
            )
            _uiState.update { state ->
                val latest = state.comprehensiveAnalysis ?: return@update state
                if (latest.filter != filter) return@update state
                state.copy(
                    comprehensiveAnalysis = latest.copy(overview = updatedOverview)
                )
            }
        }
    }

    private fun appendAndFocusTab(tab: WorkspaceTab) {
        _uiState.update { state ->
            val updated = state.tabs + tab
            state.withClearedSelection().copy(
                tabs = updated,
                activeTabIndex = updated.lastIndex
            )
        }
    }

    fun navigateDirectoryInActiveTab(path: String) {
        val active = _uiState.value.activeTab
        if (active.kind != TabKind.DIRECTORY) {
            openStorageInNewTab(path)
            return
        }
        val dir = File(path)
        if (!dir.exists() || !dir.isDirectory) {
            emitMessage("Thư mục không còn tồn tại.")
            return
        }
        val nextTitle = if (dir.absolutePath == active.rootPath) active.rootLabel else dir.name
        updateTab(active.id) {
            it.copy(
                currentPath = dir.absolutePath,
                items = emptyList(),
                directoryPageTotal = null,
                title = nextTitle,
                isSearchActive = false,
                searchQuery = "",
                errorMessage = null
            )
        }
        _uiState.update { it.withClearedSelection() }
        loadTabContent(active.id)
    }

    fun navigateUp(): Boolean {
        val state = _uiState.value
        if (state.previewFile != null) {
            closePreview()
            return true
        }
        if (state.detailsFile != null) {
            closeDetails()
            return true
        }
        if (state.isSelectionMode) {
            clearSelection()
            return true
        }
        val active = state.activeTab
        if (active.isSearchActive) {
            closeSearchInActiveTab()
            return true
        }
        if (active.supportsFolderGrouping && active.selectedFolderGroupPath != null) {
            selectMediaFolderGroup(active.id, null)
            return true
        }
        if (active.supportsDocumentSubFilters && active.selectedDocumentSubFilter != null) {
            selectDocumentSubFilter(active.id, null)
            return true
        }
        if (active.supportsArchiveSubFilters && active.selectedArchiveSubFilter != null) {
            selectArchiveSubFilter(active.id, null)
            return true
        }
        if (active.canNavigateUp) {
            val parent = File(active.currentPath).parentFile
            if (parent != null && parent.absolutePath.startsWith(active.rootPath)) {
                navigateDirectoryInActiveTab(parent.absolutePath)
                return true
            }
            navigateDirectoryInActiveTab(active.rootPath)
            return true
        }
        if (active.isClosable) {
            closeTab(state.activeTabIndex)
            return true
        }
        return false
    }

    fun openSearchInActiveTab() {
        val state = _uiState.value
        val active = state.activeTab
        if (active.kind == TabKind.APP_MANAGER) return
        if (active.kind == TabKind.HOMEPAGE ||
            active.kind == TabKind.ANALYZER ||
            active.kind == TabKind.CLEANER ||
            active.kind == TabKind.VIEW_ON_PC ||
            active.kind == TabKind.CLOUD_DRIVE
        ) {
            openStorageInNewTab()
            val newlyCreatedId = _uiState.value.activeTab.id
            updateTab(newlyCreatedId) { it.copy(isSearchActive = true, directoryPageTotal = null) }
            loadTabContent(newlyCreatedId)
            return
        }
        tabJobs.remove(active.id)?.cancel()
        directorySnapshots.remove(active.id)?.close()
        updateTab(active.id) { it.copy(isSearchActive = true, directoryPageTotal = null, isLoading = false) }
        _uiState.update { it.withClearedSelection() }
    }

    fun closeSearchInActiveTab() {
        searchJob?.cancel()
        val active = _uiState.value.activeTab
        updateTab(active.id) {
            it.copy(
                isSearchActive = false,
                searchQuery = "",
                searchFilter = SearchFilterConfig()
            )
        }
        loadTabContent(active.id)
    }

    fun updateSearchFilter(filterConfig: SearchFilterConfig) {
        val active = _uiState.value.activeTab
        updateTab(active.id) { it.copy(searchFilter = filterConfig) }
        runActiveTabSearch(active.id, active.searchQuery, filterConfig, debounceMs = 40L)
    }

    fun clearSearchFilters() {
        val active = _uiState.value.activeTab
        val empty = SearchFilterConfig()
        updateTab(active.id) { it.copy(searchFilter = empty) }
        runActiveTabSearch(active.id, active.searchQuery, empty, debounceMs = 40L)
    }

    fun onSearchQueryChanged(query: String) {
        val active = _uiState.value.activeTab
        updateTab(active.id) { it.copy(searchQuery = query) }
        runActiveTabSearch(active.id, query, active.searchFilter, debounceMs = 220L)
    }

    fun refreshSearchDirectly() {
        val active = _uiState.value.activeTab
        if (!active.isSearchActive) return
        if (active.searchQuery.isBlank() && !active.searchFilter.hasActiveFilter) {
            loadTabContent(active.id, forceRefresh = true)
            return
        }
        runActiveTabSearch(
            tabId = active.id,
            query = active.searchQuery,
            filterConfig = active.searchFilter,
            debounceMs = 0L,
            useIndex = false
        )
    }

    private fun runActiveTabSearch(
        tabId: String,
        query: String,
        filterConfig: SearchFilterConfig,
        debounceMs: Long,
        useIndex: Boolean = true
    ) {
        searchJob?.cancel()
        val requestVersion = ++searchVersion
        if (query.isBlank() && !filterConfig.hasActiveFilter) {
            loadTabContent(tabId, forceRefresh = !useIndex)
            return
        }
        val active = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
        val requestedPath = active.currentPath
        searchJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            if (requestVersion != searchVersion) return@launch
            updateTab(tabId) { it.copy(isLoading = true, errorMessage = null) }
            val prefs = _uiState.value.preferences
            val searchRoot = File(
                requestedPath.ifBlank {
                    active.rootPath.ifBlank { fileRepository.getPrimaryRoot().absolutePath }
                }
            )
            if (!useIndex) {
                fileRepository.markIndexIncompleteFor(searchRoot)
            }
            fileRepository.searchFiles(
                rootDirectory = searchRoot,
                query = query,
                showHidden = prefs.showHiddenFiles,
                sortOption = prefs.sortOption,
                sortDirection = prefs.sortDirection,
                filterConfig = filterConfig,
                useIndex = useIndex
            ).fold(
                onSuccess = { results ->
                    if (requestVersion != searchVersion) return@launch
                    updateTab(tabId) { currentTab ->
                        if (currentTab.currentPath != requestedPath) currentTab
                        else currentTab.copy(items = results, directoryPageTotal = null, isLoading = false, errorMessage = null)
                    }
                },
                onFailure = { error ->
                    if (error is CancellationException || requestVersion != searchVersion) return@launch
                    updateTab(tabId) {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "Tìm kiếm thất bại."
                        )
                    }
                }
            )
        }
    }

    fun onItemClick(item: FileItem) {
        if (_uiState.value.isSelectionMode) {
            toggleSelection(item.path)
            return
        }
        if (item.isDirectory) {
            navigateDirectoryInActiveTab(item.path)
        } else if (item.isInstallablePackage) {
            openExternally(item)
        } else if (item.isInAppPreviewable) {
            openPreview(item)
        } else {
            openExternally(item)
        }
    }

    fun onItemLongClick(item: FileItem) {
        val state = _uiState.value
        if (!state.isSelectionMode) {
            _uiState.update {
                it.copy(
                    selectedPaths = setOf(item.path),
                    isExplicitSelectionMode = true,
                    isRangeSelectMode = false,
                    rangeAnchorPath = item.path
                )
            }
        } else {
            toggleSelection(item.path)
        }
    }

    fun toggleSelection(path: String) {
        var feedbackMessage: String? = null
        _uiState.update { state ->
            val visiblePaths = state.activeTab.displayedItems.map { it.path }
            if (state.isRangeSelectMode) {
                val anchor = state.rangeAnchorPath?.takeIf { it in visiblePaths }
                if (anchor == null) {
                    feedbackMessage = "Đã chọn điểm đầu. Chạm tệp cuối để chọn cả đoạn."
                    state.copy(
                        selectedPaths = state.selectedPaths + path,
                        isExplicitSelectionMode = true,
                        isRangeSelectMode = true,
                        rangeAnchorPath = path
                    )
                } else {
                    val (updated, count) = SelectionRangeUtils.selectContiguousRange(
                        visiblePaths = visiblePaths,
                        currentSelected = state.selectedPaths,
                        anchorPath = anchor,
                        targetPath = path
                    )
                    feedbackMessage = "Đã chọn đoạn $count mục."
                    state.copy(
                        selectedPaths = updated,
                        isExplicitSelectionMode = true,
                        isRangeSelectMode = false,
                        rangeAnchorPath = path
                    )
                }
            } else {
                val updated = LinkedHashSet(state.selectedPaths)
                val added = updated.add(path)
                if (!added) {
                    updated.remove(path)
                }
                val nextAnchor = if (added) {
                    path
                } else {
                    state.rangeAnchorPath?.takeIf { it != path && it in updated } ?: updated.lastOrNull()
                }
                state.copy(
                    selectedPaths = updated,
                    isExplicitSelectionMode = true,
                    rangeAnchorPath = nextAnchor
                )
            }
        }
        feedbackMessage?.let { emitMessage(it) }
    }

    fun enterSelectionMode() {
        val active = _uiState.value.activeTab
        if (active.isShowingMediaGroupGrid) {
            emitMessage("Hãy mở một nhóm ảnh hoặc thư mục trước khi chọn mục.")
            return
        }
        if (active.displayedItems.isEmpty()) {
            emitMessage("Không có tệp hoặc thư mục nào để chọn.")
            return
        }
        _uiState.update {
            it.copy(
                isExplicitSelectionMode = true,
                isRangeSelectMode = false
            )
        }
    }

    fun selectAllVisible() {
        val active = _uiState.value.activeTab
        if (active.isShowingMediaGroupGrid) return
        val visible = active.displayedItems.map { it.path }.toCollection(LinkedHashSet())
        _uiState.update {
            it.copy(
                selectedPaths = visible,
                isExplicitSelectionMode = true,
                isRangeSelectMode = false,
                rangeAnchorPath = visible.lastOrNull()
            )
        }
    }

    fun toggleSelectAllVisible() {
        val active = _uiState.value.activeTab
        if (active.isShowingMediaGroupGrid) return
        val visiblePaths = active.displayedItems.map { it.path }
        _uiState.update { state ->
            val nextSelected = SelectionRangeUtils.toggleSelectAll(
                visiblePaths = visiblePaths,
                currentSelected = state.selectedPaths
            )
            state.copy(
                selectedPaths = nextSelected,
                isExplicitSelectionMode = true,
                isRangeSelectMode = false,
                rangeAnchorPath = nextSelected.lastOrNull()
            )
        }
    }

    fun triggerRangeSelect() {
        val active = _uiState.value.activeTab
        if (active.isShowingMediaGroupGrid) return
        val visiblePaths = active.displayedItems.map { it.path }
        if (visiblePaths.isEmpty()) return

        var feedbackMessage: String? = null
        _uiState.update { state ->
            val gapFill = SelectionRangeUtils.fillRangeBetweenSelectedOrNull(
                visiblePaths = visiblePaths,
                currentSelected = state.selectedPaths
            )
            if (gapFill != null) {
                val (updated, count) = gapFill
                feedbackMessage = "Đã chọn đoạn $count mục."
                state.copy(
                    selectedPaths = updated,
                    isExplicitSelectionMode = true,
                    isRangeSelectMode = false,
                    rangeAnchorPath = updated.lastOrNull()
                )
            } else if (state.isRangeSelectMode) {
                feedbackMessage = "Đã tắt chế độ chọn theo đoạn."
                state.copy(isRangeSelectMode = false)
            } else {
                val anchor = state.rangeAnchorPath?.takeIf { it in state.selectedPaths && it in visiblePaths }
                    ?: visiblePaths.lastOrNull { it in state.selectedPaths }
                feedbackMessage = if (anchor != null) {
                    "Chọn theo đoạn: chạm tệp đích để chọn cả đoạn."
                } else {
                    "Chọn theo đoạn: chạm tệp đầu rồi tệp cuối."
                }
                state.copy(
                    isExplicitSelectionMode = true,
                    isRangeSelectMode = true,
                    rangeAnchorPath = anchor
                )
            }
        }
        feedbackMessage?.let { emitMessage(it) }
    }

    fun clearSelection() {
        _uiState.update { it.withClearedSelection() }
    }

    fun clearSelectedItemsKeepingMode() {
        _uiState.update { state ->
            state.copy(
                selectedPaths = emptySet(),
                isExplicitSelectionMode = true,
                isRangeSelectMode = false,
                rangeAnchorPath = null
            )
        }
    }

    fun openExternally(item: FileItem) {
        if (item.isDirectory) {
            navigateDirectoryInActiveTab(item.path)
            return
        }
        recordOpenedFile(item.path)
        if (item.isAudioPreviewable) {
            AudioPlaybackController.pause()
        }
        viewModelScope.launch {
            _events.emit(FileManagerEvent.OpenExternal(File(item.path)))
        }
    }

    fun openRecentOrFavoriteItem(item: FileItem) {
        if (item.isDirectory) {
            openStorageInNewTab(path = item.path, label = item.name)
        } else if (item.isInstallablePackage) {
            openExternally(item)
        } else if (item.isInAppPreviewable) {
            openPreview(item)
        } else {
            openExternally(item)
        }
    }

    fun clearRecentFilesHistory() {
        recentFilesJob?.cancel()
        lastRecentQueryKey = Triple(
            emptyList(),
            _uiState.value.preferences.showHiddenFiles,
            true
        )
        _uiState.update { state ->
            state.copy(
                recentFiles = emptyList(),
                preferences = state.preferences.copy(
                    recentFilePaths = emptyList(),
                    recentHistoryCleared = true
                )
            )
        }
        viewModelScope.launch {
            preferencesRepository.clearRecentFiles()
            emitMessage("Đã xóa lịch sử tệp mở gần đây.")
        }
    }

    private fun recordOpenedFile(path: String) {
        viewModelScope.launch(Dispatchers.IO) {
            if (!File(path).exists()) return@launch
            preferencesRepository.recordRecentFile(path)
        }
    }

    fun shareItems(paths: Collection<String>) {
        val files = paths.map { File(it) }.filter { it.exists() && it.isFile }
        if (files.isEmpty()) {
            emitMessage("Vui lòng chọn ít nhất một tệp tin để chia sẻ.")
            return
        }
        viewModelScope.launch {
            _events.emit(FileManagerEvent.ShareFiles(files))
        }
    }

    fun openPreview(item: FileItem) {
        if (!item.isDirectory) {
            recordOpenedFile(item.path)
        }
        val currentItems = _uiState.value.activeTab.displayedItems
        val playlist = when {
            item.isImagePreviewable -> currentItems.filter { it.isImagePreviewable }
            item.isVideoPreviewable -> currentItems.filter { it.isVideoPreviewable }
            // Single audio tap: play only this song and stop automatically when it ends
            item.isAudioPreviewable -> listOf(item)
            else -> listOf(item)
        }.ifEmpty { listOf(item) }

        if (item.isImagePreviewable ||
            item.isVideoPreviewable ||
            item.isAudioPreviewable ||
            item.isPdfPreviewable ||
            item.isWordPreviewable ||
            item.isExcelPreviewable ||
            item.isPptPreviewable ||
            item.isEpubPreviewable ||
            item.isZipPreviewable
        ) {
            _uiState.update {
                it.copy(
                    previewFile = item,
                    previewPlaylist = playlist,
                    previewAudioAutoAdvance = false,
                    previewTextContent = null,
                    isPreviewLoading = false
                )
            }
            return
        }
        if (item.isTextPreviewable) {
            _uiState.update {
                it.copy(
                    previewFile = item,
                    previewPlaylist = listOf(item),
                    previewTextContent = null,
                    isPreviewLoading = true
                )
            }
            viewModelScope.launch {
                fileRepository.readTextPreview(File(item.path)).fold(
                    onSuccess = { text ->
                        _uiState.update { it.copy(previewTextContent = text, isPreviewLoading = false) }
                    },
                    onFailure = { error ->
                        _uiState.update { it.copy(previewFile = null, isPreviewLoading = false) }
                        emitMessage(error.message ?: "Không thể đọc nội dung tệp.")
                    }
                )
            }
        }
    }

    fun selectPreviewItem(item: FileItem) {
        _uiState.update {
            it.copy(
                previewFile = item,
                previewTextContent = null,
                isPreviewLoading = false
            )
        }
    }

    fun savePreviewText(newContent: String) {
        val target = _uiState.value.previewFile ?: return
        viewModelScope.launch {
            fileRepository.saveTextContent(File(target.path), newContent).fold(
                onSuccess = {
                    _uiState.update { it.copy(previewTextContent = newContent) }
                    reloadAllContentTabs()
                    emitMessage("Đã lưu thay đổi vào ${target.name}.")
                },
                onFailure = { err ->
                    emitMessage(err.message ?: "Lưu tệp thất bại.")
                }
            )
        }
    }

    fun closePreview() {
        _uiState.update {
            it.copy(
                previewFile = null,
                previewPlaylist = emptyList(),
                previewTextContent = null,
                isPreviewLoading = false
            )
        }
    }

    fun reopenActiveAudioPlayer() {
        val audioState = AudioPlaybackController.state.value
        val activeItem = audioState.currentItem ?: return
        val isVideo = activeItem.isVideoPreviewable
        val resumePosMs = audioState.positionMs.coerceAtLeast(0)
        if (isVideo) {
            saveVideoPosition(activeItem.path, resumePosMs)
            AudioPlaybackController.stopAndClear(appContext)
        }
        _uiState.update {
            val updatedPositions = if (isVideo) {
                it.videoPositions + (activeItem.path to resumePosMs)
            } else {
                it.videoPositions
            }
            it.copy(
                previewFile = activeItem,
                previewPlaylist = audioState.playlist.ifEmpty { listOf(activeItem) },
                previewAudioAutoAdvance = audioState.autoAdvance,
                previewTextContent = null,
                isPreviewLoading = false,
                videoPositions = updatedPositions
            )
        }
    }

    fun playAudioSelection(context: Context, items: List<FileItem>) {
        val audioItems = items.filter { it.isAudioPreviewable }
        if (audioItems.isEmpty()) return
        val first = audioItems.first()
        val autoAdvance = audioItems.size > 1
        AudioPlaybackController.playTrack(
            context = context,
            item = first,
            playlist = audioItems,
            forceRestart = true,
            autoAdvance = autoAdvance,
            playlistId = PLAYLIST_ID_UNSAVED,
            playlistLabel = PLAYLIST_LABEL_UNSAVED
        )
        clearSelection()
        _uiState.update {
            it.copy(
                previewFile = first,
                previewPlaylist = audioItems,
                previewAudioAutoAdvance = autoAdvance,
                previewTextContent = null,
                isPreviewLoading = false
            )
        }
    }

    fun addAudioSelectionToNowPlaying(context: Context, items: List<FileItem>) {
        val addedCount = AudioPlaybackController.appendToQueue(context, items)
        clearSelection()
        if (addedCount > 0) {
            emitMessage("Đã thêm $addedCount bài vào danh sách đang phát.")
        } else {
            emitMessage("Các bài hát này đã có trong danh sách đang phát.")
        }
    }

    suspend fun loadAllAudioTracks(): List<FileItem> {
        val prefs = _uiState.value.preferences
        val root = File(_uiState.value.primaryRootPath.ifBlank { fileRepository.getPrimaryRoot().absolutePath })
        return fileRepository.scanByCategory(
            rootDirectory = root,
            filter = QuickFilter.AUDIO,
            showHidden = prefs.showHiddenFiles,
            sortOption = SortOption.NAME,
            sortDirection = SortDirection.ASCENDING,
            maxResults = 1500
        ).getOrDefault(emptyList())
    }

    fun resolvePlaylistItems(trackPaths: List<String>): List<FileItem> {
        return trackPaths.mapNotNull { fileRepository.buildFileItem(it) }
    }

    fun saveAudioPlaylist(name: String, trackPaths: List<String>, existingId: String? = null) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            emitMessage("Vui lòng nhập tên danh sách phát.")
            return
        }
        if (trackPaths.isEmpty()) {
            emitMessage("Danh sách phát đang trống.")
            return
        }
        val playlistId = existingId?.takeIf {
            it.isNotBlank() && it != PLAYLIST_ID_UNSAVED
        } ?: UUID.randomUUID().toString()
        viewModelScope.launch {
            preferencesRepository.saveAudioPlaylist(
                SavedAudioPlaylist(
                    id = playlistId,
                    name = trimmed,
                    trackPaths = trackPaths.distinct()
                )
            )
            emitMessage("Đã lưu danh sách phát \"$trimmed\".")
        }
    }

    fun deleteSavedAudioPlaylist(playlistId: String) {
        viewModelScope.launch {
            preferencesRepository.deleteAudioPlaylist(playlistId)
            emitMessage("Đã xóa danh sách phát.")
        }
    }

    fun addTrackToSavedPlaylist(playlistId: String, trackPath: String) {
        viewModelScope.launch {
            preferencesRepository.addTracksToAudioPlaylist(playlistId, listOf(trackPath))
            val name = _uiState.value.savedPlaylists.firstOrNull { it.id == playlistId }?.name
            emitMessage(if (name != null) "Đã thêm vào \"$name\"." else "Đã thêm vào danh sách phát.")
        }
    }

    fun removeTrackFromSavedPlaylist(playlistId: String, trackPath: String) {
        viewModelScope.launch {
            preferencesRepository.removeTrackFromAudioPlaylist(playlistId, trackPath)
        }
    }

    fun updateSavedPlaylistOrder(playlistId: String, orderedPaths: List<String>) {
        val existing = _uiState.value.savedPlaylists.firstOrNull { it.id == playlistId } ?: return
        viewModelScope.launch {
            preferencesRepository.saveAudioPlaylist(existing.copy(trackPaths = orderedPaths))
        }
    }

    fun saveVideoPosition(path: String, positionMs: Int) {
        viewModelScope.launch {
            preferencesRepository.saveVideoPosition(path, positionMs)
        }
    }

    fun setVideoAutoPlayNext(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setVideoAutoPlayNext(enabled)
        }
    }

    fun setImageCacheLimitMb(limitMb: Int) {
        viewModelScope.launch {
            preferencesRepository.setImageCacheLimitMb(limitMb)
            emitMessage("Đã đặt giới hạn bộ nhớ đệm ảnh: ${com.example.util.ImageCacheManager.normalizeLimitMb(limitMb)} MB")
        }
    }

    fun clearImageCache(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            com.example.util.ImageCacheManager.clearCache(context)
            com.example.cloud.CloudMediaEngine.clearCache(context)
            emitMessage("Đã xóa bộ nhớ đệm ảnh và video Drive.")
        }
    }

    fun playVideoAsBackgroundAudio(
        context: Context,
        videoItem: FileItem,
        startPositionMs: Int,
        playlist: List<FileItem> = listOf(videoItem),
        autoAdvance: Boolean = playlist.size > 1
    ) {
        val normalizedPlaylist = playlist
            .filter { it.isVideoPreviewable || it.path == videoItem.path }
            .ifEmpty { listOf(videoItem) }
        val finalPlaylist = if (normalizedPlaylist.any { it.path == videoItem.path }) {
            normalizedPlaylist
        } else {
            listOf(videoItem) + normalizedPlaylist
        }
        AudioPlaybackController.playTrack(
            context = context,
            item = videoItem,
            playlist = finalPlaylist,
            forceRestart = true,
            autoAdvance = autoAdvance,
            playlistId = PLAYLIST_ID_UNSAVED,
            playlistLabel = PLAYLIST_LABEL_UNSAVED,
            startPositionMs = startPositionMs
        )
        closePreview()
        emitMessage("Đang phát nền: \"${videoItem.name}\"")
    }

    fun saveRotatedImage(item: FileItem, deltaDegrees: Int, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                ImageExifUtils.saveRotatedImage(File(item.path), deltaDegrees).onSuccess {
                    com.example.util.MediaMutationSync.changed(appContext, File(item.path))
                    File(item.path).parentFile?.let { com.example.data.DirectoryCache.invalidateDirectory(it.absolutePath) }
                }
            }
            result.fold(
                onSuccess = {
                    reloadAllContentTabs()
                    emitMessage("Đã lưu góc xoay cho \"${item.name}\".")
                    onDone(true)
                },
                onFailure = { err ->
                    emitMessage(err.message ?: "Không thể lưu ảnh đã xoay.")
                    onDone(false)
                }
            )
        }
    }

    fun showDetails(item: FileItem) {
        detailsJob?.cancel()
        _uiState.update { it.copy(detailsFile = item, multiDetailsItems = emptyList()) }
        if (item.isDirectory && item.childCount < 0) {
            val targetPath = item.path
            detailsJob = viewModelScope.launch(Dispatchers.IO) {
                val detailed = fileRepository.buildFileItem(targetPath, includeChildCount = true) ?: return@launch
                _uiState.update { state ->
                    if (state.detailsFile?.path == targetPath) {
                        state.copy(detailsFile = detailed)
                    } else {
                        state
                    }
                }
            }
        }
    }

    fun closeDetails() {
        detailsJob?.cancel()
        _uiState.update { it.copy(detailsFile = null) }
    }

    fun showMultiDetails(items: List<FileItem>) {
        if (items.size == 1) {
            showDetails(items.first())
        } else if (items.size > 1) {
            _uiState.update { it.copy(multiDetailsItems = items, detailsFile = null) }
        }
    }

    fun closeMultiDetails() {
        _uiState.update { it.copy(multiDetailsItems = emptyList()) }
    }

    fun createFolder(name: String) {
        val active = _uiState.value.activeTab
        val parentPath = if (active.kind == TabKind.DIRECTORY && active.currentPath.isNotBlank()) {
            active.currentPath
        } else {
            _uiState.value.primaryRootPath.ifBlank { fileRepository.getPrimaryRoot().absolutePath }
        }
        viewModelScope.launch {
            fileRepository.createFolder(File(parentPath), name).fold(
                onSuccess = { created ->
                    reloadAllContentTabs()
                    emitMessage("Đã tạo thư mục \"${created.name}\".")
                },
                onFailure = { error ->
                    emitMessage(error.message ?: "Không thể tạo thư mục.")
                }
            )
        }
    }

    fun createTextFile(name: String, content: String) {
        val active = _uiState.value.activeTab
        val parentPath = if (active.kind == TabKind.DIRECTORY && active.currentPath.isNotBlank()) {
            active.currentPath
        } else {
            _uiState.value.primaryRootPath.ifBlank { fileRepository.getPrimaryRoot().absolutePath }
        }
        val fromHomepage = active.kind == TabKind.HOMEPAGE
        viewModelScope.launch {
            val targetParent = if (fromHomepage) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        val root = File(parentPath).canonicalFile
                        val notes = File(root, "Pro Files Notes")
                        if ((!notes.exists() && !notes.mkdirs()) || !notes.isDirectory ||
                            notes.canonicalFile.parentFile != root || notes.canonicalFile != notes.absoluteFile) null else notes
                    }.getOrNull()
                } ?: run {
                    emitMessage("Không thể tạo thư mục Pro Files Notes.")
                    return@launch
                }
            } else File(parentPath)
            fileRepository.createTextFile(targetParent, name, content).fold(
                onSuccess = { created ->
                    reloadAllContentTabs()
                    refreshCategoryCounts()
                    emitMessage("Đã tạo tệp \"${created.name}\".")
                },
                onFailure = { error ->
                    emitMessage(error.message ?: "Không thể tạo tệp.")
                }
            )
        }
    }

    fun renameItem(item: FileItem, newName: String) {
        viewModelScope.launch {
            fileRepository.renameFile(File(item.path), newName).fold(
                onSuccess = { renamed ->
                    preferencesRepository.updateFavoritePath(item.path, renamed.absolutePath)
                    preferencesRepository.updateRecentFilePath(item.path, renamed.absolutePath)
                    val renamedItem = fileRepository.buildFileItem(renamed.absolutePath)
                    _uiState.update { state ->
                        val updatedPlaylist = state.previewPlaylist.map { existing ->
                            if (existing.path == item.path && renamedItem != null) renamedItem else existing
                        }
                        val updatedPreview = if (state.previewFile?.path == item.path && renamedItem != null) {
                            renamedItem
                        } else {
                            state.previewFile
                        }
                        val updatedRecent = state.recentFiles.map { existing ->
                            if (existing.path == item.path && renamedItem != null) renamedItem else existing
                        }
                        state.copy(
                            previewFile = updatedPreview,
                            previewPlaylist = updatedPlaylist,
                            recentFiles = updatedRecent
                        )
                    }
                    clearSelection()
                    reloadAllContentTabs()
                    emitMessage("Đã đổi tên thành \"${renamed.name}\".")
                },
                onFailure = { error ->
                    emitMessage(error.message ?: "Đổi tên thất bại.")
                }
            )
        }
    }

    fun deletePreviewImage(item: FileItem) {
        viewModelScope.launch {
            val isPermanent = _uiState.value.activeTab.kind == TabKind.RECYCLE_BIN
            val result = if (isPermanent) {
                fileRepository.deleteFilesPermanently(listOf(item.path))
            } else {
                fileRepository.moveToTrash(listOf(item.path))
            }
            result.fold(
                onSuccess = {
                    preferencesRepository.removeFavorites(listOf(item.path))
                    preferencesRepository.removeRecentFiles(listOf(item.path))
                    recentFilesJob?.cancel()
                    _uiState.update { state ->
                        val remaining = state.previewPlaylist.filterNot { it.path == item.path }
                        val oldIdx = state.previewPlaylist.indexOfFirst { it.path == item.path }.coerceAtLeast(0)
                        val nextPreview = if (remaining.isEmpty()) {
                            null
                        } else {
                            remaining[oldIdx.coerceIn(0, remaining.lastIndex)]
                        }
                        state.copy(
                            previewFile = nextPreview,
                            previewPlaylist = remaining,
                            recentFiles = state.recentFiles.filterNot { it.path == item.path }
                        )
                    }
                    val currentPrefs = _uiState.value.preferences
                    refreshRecentFiles(
                        recordedPaths = currentPrefs.recentFilePaths.filterNot { it == item.path },
                        historyCleared = currentPrefs.recentHistoryCleared
                    )
                    reloadAllContentTabs()
                    refreshStorageAndCounts()
                    emitMessage(if (isPermanent) "Đã xóa vĩnh viễn \"${item.name}\"." else "Đã chuyển \"${item.name}\" vào Thùng rác.")
                },
                onFailure = { err ->
                    emitMessage(err.message ?: "Xóa ảnh thất bại.")
                }
            )
        }
    }

    suspend fun loadImageAlbumFolders(currentImagePath: String): List<FileItem> {
        val root = File(_uiState.value.primaryRootPath.ifBlank { fileRepository.getPrimaryRoot().absolutePath })
        val candidateDirs = LinkedHashMap<String, File>()
        val picturesDir = File(root, "Pictures")
        val dcimDir = File(root, "DCIM")

        fun collectChildDirs(parent: File) {
            if (!parent.exists() || !parent.isDirectory || !parent.canRead()) return
            candidateDirs.putIfAbsent(parent.absolutePath, parent)
            parent.listFiles()?.forEach { child ->
                if (child.isDirectory && !child.name.startsWith(".") && child.canRead()) {
                    candidateDirs.putIfAbsent(child.absolutePath, child)
                }
            }
        }

        collectChildDirs(picturesDir)
        collectChildDirs(dcimDir)
        _uiState.value.preferences.recentMediaFolderPaths.forEach { recentPath ->
            val f = File(recentPath)
            if (f.exists() && f.isDirectory && f.canRead()) {
                candidateDirs.putIfAbsent(f.absolutePath, f)
            }
        }
        File(currentImagePath).parentFile?.let { parent ->
            if (parent.exists() && parent.isDirectory && parent.canRead()) {
                candidateDirs.putIfAbsent(parent.absolutePath, parent)
            }
        }
        return candidateDirs.values
            .mapNotNull { fileRepository.buildFileItem(it.absolutePath) }
            .sortedBy { it.name.lowercase() }
    }

    fun addImageToAlbum(
        item: FileItem,
        existingFolder: FileItem?,
        newAlbumName: String?,
        moveInsteadOfCopy: Boolean
    ) {
        viewModelScope.launch {
            val root = File(_uiState.value.primaryRootPath.ifBlank { fileRepository.getPrimaryRoot().absolutePath })
            val targetDir: File = if (!newAlbumName.isNullOrBlank()) {
                val baseParent = File(root, "Pictures").apply { mkdirs() }
                val created = File(baseParent, newAlbumName.trim())
                if (!created.exists() && !created.mkdirs()) {
                    emitMessage("Không thể tạo album \"${newAlbumName.trim()}\".")
                    return@launch
                }
                created
            } else if (existingFolder != null) {
                File(existingFolder.path)
            } else {
                emitMessage("Vui lòng chọn hoặc tạo một album.")
                return@launch
            }

            val op = if (moveInsteadOfCopy) ClipboardOperation.MOVE else ClipboardOperation.COPY
            fileRepository.pasteFiles(
                sourcePaths = listOf(item.path),
                destinationDir = targetDir,
                operation = op
            ).fold(
                onSuccess = { count ->
                    preferencesRepository.recordRecentMediaFolder(targetDir.absolutePath)
                    if (moveInsteadOfCopy && count > 0) {
                        val newFile = File(targetDir, item.name)
                        if (newFile.exists()) {
                            preferencesRepository.updateFavoritePath(item.path, newFile.absolutePath)
                            val updatedItem = fileRepository.buildFileItem(newFile.absolutePath)
                            if (updatedItem != null) {
                                _uiState.update { state ->
                                    state.copy(
                                        previewFile = if (state.previewFile?.path == item.path) updatedItem else state.previewFile,
                                        previewPlaylist = state.previewPlaylist.map {
                                            if (it.path == item.path) updatedItem else it
                                        }
                                    )
                                }
                            }
                        }
                    }
                    reloadAllContentTabs()
                    refreshCategoryCounts()
                    val verb = if (moveInsteadOfCopy) "Đã di chuyển" else "Đã thêm"
                    emitMessage("$verb \"${item.name}\" vào album \"${targetDir.name}\".")
                },
                onFailure = { err ->
                    emitMessage(err.message ?: "Không thể thêm ảnh vào album.")
                }
            )
        }
    }

    fun batchRename(renamePairs: List<Pair<String, String>>) {
        if (renamePairs.isEmpty()) return
        viewModelScope.launch {
            fileRepository.batchRenameFiles(renamePairs).fold(
                onSuccess = { count ->
                    renamePairs.forEach { (oldPath, newName) ->
                        val parent = File(oldPath).parentFile
                        if (parent != null) {
                            preferencesRepository.updateFavoritePath(oldPath, File(parent, newName).absolutePath)
                        }
                    }
                    clearSelection()
                    reloadAllContentTabs()
                    refreshCategoryCounts()
                    emitMessage("Đã đổi tên $count mục.")
                },
                onFailure = { error ->
                    emitMessage(error.message ?: "Đổi tên hàng loạt thất bại.")
                }
            )
        }
    }

    fun extractZipFile(
        item: FileItem,
        createSubfolder: Boolean,
        selectedEntryNames: Set<String>? = null,
        password: String? = null,
        destinationOverride: File? = null
    ) {
        val zipFile = File(item.path)
        val parentDir = zipFile.parentFile ?: File(
            _uiState.value.primaryRootPath.ifBlank { fileRepository.getPrimaryRoot().absolutePath }
        )
        val baseName = ArchiveDestinationPolicy.suggestedFolderName(item.name)
        val destinationDir = destinationOverride ?: if (createSubfolder) File(parentDir, baseName) else parentDir

        if (activeTransferJob?.isCompleted == false || LocalTransferController.state.value.running) {
            emitMessage("Đang có thao tác khác. Hãy đợi hoàn tất hoặc hủy trước.")
            return
        }
        activeTransferJob = viewModelScope.launch {
            try {
                if (destinationOverride != null) {
                    val state = _uiState.value
                    val valid = withContext(Dispatchers.IO) {
                        runCatching {
                            val policy = ArchiveDestinationPolicy(
                                zipFile,
                                File(state.activeTab.rootPath.ifBlank { fileRepository.getPrimaryRoot().absolutePath }),
                                fileRepository.getPersonalSpaceRoot()
                            )
                            val target = destinationDir.canonicalFile
                            val allowed = if (target.isDirectory) policy.destination(target, null)
                                else target.parentFile?.let { policy.destination(it, target.name) }
                            item.isZipPreviewable && zipFile.isFile && allowed == target &&
                                (!policy.sourceInVault || !state.preferences.isVaultLockedEnabled || state.isVaultUnlocked)
                        }.getOrDefault(false)
                    }
                    if (!valid) {
                        emitMessage("Tệp hoặc thư mục đích không hợp lệ / không có quyền ghi.")
                        return@launch
                    }
                }
                _uiState.update { it.copy(operationProgress = FileOperationProgress(
                    title = "Đang giải nén…", currentItemName = item.name, isIndeterminate = true
                )) }
                fileRepository.extractZip(
                    zipFile = zipFile,
                    destinationDir = destinationDir,
                    selectedEntryNames = selectedEntryNames,
                    onProgress = { progress ->
                        _uiState.update { it.copy(operationProgress = progress) }
                    },
                    password = password
                ).fold(
                    onSuccess = { count ->
                        _uiState.update { it.copy(operationProgress = null) }
                        if (destinationOverride != null) {
                            if (_uiState.value.selectedPaths == setOf(item.path)) clearSelection()
                        } else if (selectedEntryNames == null) {
                            closePreview()
                        }
                        reloadAllContentTabs()
                        refreshStorageAndCounts()
                        val folderNote = if (createSubfolder || destinationOverride != null) " vào thư mục \"${destinationDir.name}\"" else ""
                        emitMessage("Đã giải nén $count tệp$folderNote.")
                    },
                    onFailure = { error ->
                        _uiState.update { it.copy(operationProgress = null) }
                        if (error is CancellationException) {
                            reloadAllContentTabs()
                            emitMessage("Đã hủy giải nén.")
                        } else {
                            reloadAllContentTabs()
                            refreshStorageAndCounts()
                            emitMessage(error.message ?: "Giải nén thất bại. Kiểm tra định dạng, mật khẩu và dung lượng.")
                        }
                    }
                )
            } catch (_: CancellationException) {
                _uiState.update { it.copy(operationProgress = null) }
                reloadAllContentTabs()
                emitMessage("Đã hủy giải nén.")
            }
        }
    }

    fun previewZipEntry(zipItem: FileItem, entryName: String, password: String? = null) {
        viewModelScope.launch {
            fileRepository.extractZipEntryForPreview(File(zipItem.path), entryName, password).fold(
                onSuccess = { tempFile ->
                    val tempItem = fileRepository.buildFileItem(tempFile.absolutePath)
                    if (tempItem == null) {
                        emitMessage("Không thể mở tệp tạm để xem trước.")
                        return@fold
                    }
                    if (tempItem.isInAppPreviewable && !tempItem.isZipPreviewable) {
                        openPreview(tempItem)
                    } else {
                        openExternally(tempItem)
                    }
                },
                onFailure = { error ->
                    emitMessage(error.message ?: "Không thể mở xem trước tệp trong ZIP.")
                }
            )
        }
    }

    fun compressItemsToZip(paths: Collection<String>, zipName: String) {
        if (paths.isEmpty()) return
        val active = _uiState.value.activeTab
        val firstParent = File(paths.first()).parentFile
        val destDir = when {
            active.kind == TabKind.DIRECTORY && active.currentPath.isNotBlank() -> File(active.currentPath)
            firstParent != null && firstParent.exists() -> firstParent
            else -> File(_uiState.value.primaryRootPath.ifBlank { fileRepository.getPrimaryRoot().absolutePath })
        }
        if (activeTransferJob?.isCompleted == false || LocalTransferController.state.value.running) {
            emitMessage("Đang có thao tác khác. Hãy đợi hoàn tất hoặc hủy trước.")
            return
        }
        activeTransferJob = viewModelScope.launch {
            try {
                fileRepository.compressToZip(
                    sourcePaths = paths,
                    rawZipName = zipName,
                    destinationDir = destDir,
                    onProgress = { progress ->
                        _uiState.update { it.copy(operationProgress = progress) }
                    }
                ).fold(
                    onSuccess = { outZip ->
                        _uiState.update { it.copy(operationProgress = null) }
                        clearSelection()
                        reloadAllContentTabs()
                        refreshStorageAndCounts()
                        emitMessage("Đã nén thành \"${outZip.name}\".")
                    },
                    onFailure = { error ->
                        _uiState.update { it.copy(operationProgress = null) }
                        if (error is CancellationException) {
                            reloadAllContentTabs()
                            emitMessage("Đã hủy nén tệp ZIP.")
                        } else {
                            emitMessage(error.message ?: "Nén ZIP thất bại.")
                        }
                    }
                )
            } catch (_: CancellationException) {
                _uiState.update { it.copy(operationProgress = null) }
                reloadAllContentTabs()
                emitMessage("Đã hủy nén tệp ZIP.")
            }
        }
    }

    fun cancelActiveOperation() {
        if (LocalTransferController.state.value.running) {
            LocalTransferController.stop()
            return
        }
        val job = activeTransferJob ?: return
        transferPaused.value = false
        job.cancel()
        _uiState.update { it.copy(operationProgress = null) }
        reloadAllContentTabs()
        emitMessage("Đã hủy thao tác đang chạy.")
    }

    fun unlockVault() {
        _uiState.update { it.copy(isVaultUnlocked = true) }
    }

    fun lockVault() {
        _uiState.update { it.copy(isVaultUnlocked = false) }
    }

    fun setVaultPin(pin: String?) {
        viewModelScope.launch {
            if (pin == null) {
                preferencesRepository.setVaultPinHash(null)
                preferencesRepository.setVaultBiometricEnabled(false)
                _uiState.update { it.copy(isVaultUnlocked = false) }
                emitMessage("Đã tắt khóa Kho riêng.")
            } else {
                val hash = withContext(Dispatchers.Default) { VaultSecurityUtils.hashPin(pin) }
                preferencesRepository.setVaultPinHash(hash)
                _uiState.update { it.copy(isVaultUnlocked = true) }
                emitMessage("Đã bật mã PIN bảo vệ Kho riêng.")
            }
        }
    }

    fun setVaultBiometric(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setVaultBiometricEnabled(enabled)
            emitMessage(if (enabled) "Đã bật mở khóa bằng vân tay / khuôn mặt." else "Đã tắt mở khóa sinh trắc học.")
        }
    }

    fun deletePaths(paths: Collection<String>, permanent: Boolean) {
        if (paths.isEmpty()) return
        viewModelScope.launch {
            val result = if (permanent || _uiState.value.activeTab.kind == TabKind.RECYCLE_BIN) {
                fileRepository.deleteFilesPermanently(paths)
            } else {
                fileRepository.moveToTrash(paths)
            }
            result.fold(
                onSuccess = { count ->
                    // A batch can partially fail. Remove only paths that truly disappeared.
                    val deletedSet = withContext(Dispatchers.IO) { paths.filterNot { File(it).exists() }.toSet() }
                    val isPermanentDelete = permanent || _uiState.value.activeTab.kind == TabKind.RECYCLE_BIN
                    preferencesRepository.removeFavorites(deletedSet)
                    preferencesRepository.removeRecentFiles(deletedSet)
                    recentFilesJob?.cancel()
                    _uiState.update { state ->
                        val prunedAnalysis = state.comprehensiveAnalysis?.let { current ->
                            DuplicateAnalyzerUtils.pruneAnalysisAfterDeletion(
                                analysis = current,
                                deletedPaths = deletedSet,
                                permanent = isPermanentDelete
                            )
                        }
                        val prunedCleanerGroups = DuplicateAnalyzerUtils.pruneCleanerGroups(
                            groups = state.cleanerState.groups,
                            deletedPaths = deletedSet
                        )
                        state.copy(
                            tabs = state.tabs.map { tab ->
                                if (tab.kind == TabKind.CATEGORY && tab.quickFilter == QuickFilter.APPS) {
                                    tab.copy(items = tab.items.filterNot { item ->
                                        deletedSet.any { removed -> item.path == removed ||
                                            item.path.startsWith(removed.trimEnd(File.separatorChar) + File.separator) }
                                    })
                                } else tab
                            },
                            recentFiles = state.recentFiles.filterNot { it.path in deletedSet },
                            comprehensiveAnalysis = prunedAnalysis,
                            analyzerStats = prunedAnalysis?.folderStats ?: state.analyzerStats,
                            cleanerState = state.cleanerState.copy(
                                groups = prunedCleanerGroups,
                                selectedPaths = state.cleanerState.selectedPaths - deletedSet
                            )
                        )
                    }
                    val currentPrefs = _uiState.value.preferences
                    refreshRecentFiles(
                        recordedPaths = currentPrefs.recentFilePaths.filterNot { it in deletedSet },
                        historyCleared = currentPrefs.recentHistoryCleared
                    )
                    clearSelection()
                    reloadAllContentTabs()
                    refreshStorageAndCounts()
                    refreshAnalyzerOverviewInBackground()
                    val msg = if (isPermanentDelete) {
                        "Đã xóa vĩnh viễn $count mục."
                    } else {
                        "Đã chuyển $count mục vào Thùng rác."
                    }
                    emitMessage(msg)
                },
                onFailure = { error ->
                    emitMessage(error.message ?: "Xóa thất bại.")
                }
            )
        }
    }

    fun emptyRecycleBin() {
        viewModelScope.launch {
            fileRepository.emptyTrash().fold(
                onSuccess = { count ->
                    reloadAllContentTabs()
                    refreshStorageAndCounts()
                    emitMessage("Đã dọn sạch $count mục trong Thùng rác.")
                },
                onFailure = { error ->
                    emitMessage(error.message ?: "Không thể dọn Thùng rác.")
                }
            )
        }
    }

    fun stageClipboard(paths: Set<String>, operation: ClipboardOperation) {
        if (paths.isEmpty()) return
        val sourceTitle = _uiState.value.activeTab.title
        _uiState.update {
            it.withClearedSelection().copy(
                clipboard = ClipboardState(
                    sourcePaths = paths,
                    operation = operation,
                    sourceTabTitle = sourceTitle
                )
            )
        }
        val label = if (operation == ClipboardOperation.COPY) "sao chép" else "di chuyển"
        emitMessage("Đã lưu ${paths.size} mục để $label. Vuốt sang tab đích và nhấn Dán.")
    }

    fun clearClipboard() {
        _uiState.update { it.copy(clipboard = null) }
    }

    fun pasteClipboardHere() {
        val clipboard = _uiState.value.clipboard ?: return
        val active = _uiState.value.activeTab
        if (active.kind != TabKind.DIRECTORY || active.currentPath.isBlank()) {
            emitMessage("Hãy vuốt tới một tab thư mục để dán.")
            return
        }
        initiatePaste(
            sourcePaths = clipboard.sourcePaths,
            destinationDir = File(active.currentPath),
            destinationLabel = active.title,
            operation = clipboard.operation,
            clearClipboardOnFinish = true
        )
    }

    private fun initiatePaste(
        sourcePaths: Set<String>,
        destinationDir: File,
        destinationLabel: String,
        operation: ClipboardOperation,
        clearClipboardOnFinish: Boolean
    ) {
        viewModelScope.launch {
            val conflicts = fileRepository.detectPasteConflicts(sourcePaths, destinationDir, operation)
            if (conflicts.isNotEmpty()) {
                _uiState.update {
                    it.copy(
                        pendingPasteConflict = PendingPasteConflict(
                            sourcePaths = sourcePaths,
                            destinationDirPath = destinationDir.absolutePath,
                            destinationLabel = destinationLabel,
                            operation = operation,
                            conflicts = conflicts,
                            resolvedOverrides = emptyMap(),
                            currentConflictIndex = 0,
                            clearClipboardOnFinish = clearClipboardOnFinish
                        )
                    )
                }
            } else {
                executePasteOperation(
                    sourcePaths = sourcePaths,
                    destinationDir = destinationDir,
                    destinationLabel = destinationLabel,
                    operation = operation,
                    conflictOverrides = emptyMap(),
                    defaultResolution = ConflictResolution.KEEP_BOTH,
                    clearClipboardOnFinish = clearClipboardOnFinish
                )
            }
        }
    }

    fun resolvePasteConflict(resolution: ConflictResolution, applyToAll: Boolean) {
        val pending = _uiState.value.pendingPasteConflict ?: return
        val current = pending.currentConflict ?: run {
            dismissPasteConflict()
            return
        }
        if (applyToAll || pending.currentConflictIndex >= pending.conflicts.lastIndex) {
            val overrides = pending.resolvedOverrides.toMutableMap()
            for (i in pending.currentConflictIndex until pending.conflicts.size) {
                overrides[pending.conflicts[i].sourcePath] = resolution
            }
            _uiState.update { it.copy(pendingPasteConflict = null) }
            executePasteOperation(
                sourcePaths = pending.sourcePaths,
                destinationDir = File(pending.destinationDirPath),
                destinationLabel = pending.destinationLabel,
                operation = pending.operation,
                conflictOverrides = overrides,
                defaultResolution = resolution,
                clearClipboardOnFinish = pending.clearClipboardOnFinish
            )
        } else {
            val updatedOverrides = pending.resolvedOverrides + (current.sourcePath to resolution)
            _uiState.update {
                it.copy(
                    pendingPasteConflict = pending.copy(
                        resolvedOverrides = updatedOverrides,
                        currentConflictIndex = pending.currentConflictIndex + 1
                    )
                )
            }
        }
    }

    fun dismissPasteConflict() {
        _uiState.update { it.copy(pendingPasteConflict = null) }
    }

    private fun executePasteOperation(
        sourcePaths: Set<String>,
        destinationDir: File,
        destinationLabel: String,
        operation: ClipboardOperation,
        conflictOverrides: Map<String, ConflictResolution>,
        defaultResolution: ConflictResolution,
        clearClipboardOnFinish: Boolean
    ) {
        if (activeTransferJob?.isCompleted == false || LocalTransferController.state.value.running) {
            emitMessage("Đang có thao tác khác. Hãy đợi hoàn tất hoặc hủy trước.")
            return
        }
        transferPaused.value = false
        activeTransferJob = viewModelScope.launch {
            try {
                val plan = if (operation == ClipboardOperation.COPY) withContext(Dispatchers.IO) {
                    com.example.nextgen.LocalCopyPlan.build(sourcePaths, destinationDir) { file ->
                        !file.absolutePath.split('/').any { part -> part.startsWith(".") } &&
                            !com.example.util.MediaStoreSync.isInAppPrivateStorage(appContext, file)
                    }
                } else null
                if (plan != null) {
                    val tasks = withContext(Dispatchers.IO) {
                        // Create directories parent-first; no overwrite of pre-existing files/folders.
                        plan.folders.forEach { folder ->
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            check(folder.mkdir()) { "Không thể tạo thư mục đích: ${folder.name}" }
                        }
                        copyRecovery.enqueueBatch(plan.files)
                    }
                    if (tasks.isEmpty()) {
                        _uiState.update { it.copy(clipboard = if (clearClipboardOnFinish) null else it.clipboard) }
                        DirectoryCache.invalidateSubtree(destinationDir.absolutePath)
                        reloadAllContentTabs(); refreshStorageAndCounts()
                        emitMessage("Đã sao chép thư mục rỗng.")
                        return@launch
                    }
                    val serviceRun = LocalTransferController.start(appContext, tasks.map { it.id })
                    if (serviceRun != null) {
                        val end = LocalTransferController.state.first { it.runId == serviceRun && !it.running }
                        if (end.completed == tasks.size && clearClipboardOnFinish) {
                            _uiState.update { it.copy(clipboard = null) }
                        }
                        return@launch
                    }
                    runRecoveredCopies(tasks)
                    _uiState.update { it.copy(operationProgress = null, clipboard = if (clearClipboardOnFinish) null else it.clipboard) }
                    reloadAllContentTabs(); refreshStorageAndCounts()
                    emitMessage("Đã sao chép ${tasks.size} tệp vào $destinationLabel.")
                    return@launch
                }
                fileRepository.pasteFilesWithProgress(
                    sourcePaths = sourcePaths,
                    destinationDir = destinationDir,
                    operation = operation,
                    conflictOverrides = conflictOverrides,
                    defaultConflictResolution = defaultResolution,
                    onProgress = { progress ->
                        _uiState.update { it.copy(operationProgress = progress.copy(canPause = true, isPaused = transferPaused.value)) }
                    },
                    checkpoint = {
                        while (transferPaused.value) delay(100L)
                    }
                ).fold(
                    onSuccess = { result ->
                        if (operation == ClipboardOperation.MOVE) {
                            preferencesRepository.removeFavorites(sourcePaths)
                            preferencesRepository.removeRecentFiles(sourcePaths)
                        }
                        val movedSet = if (operation == ClipboardOperation.MOVE) sourcePaths.toSet() else emptySet()
                        _uiState.update { state ->
                            state.copy(
                                recentFiles = if (movedSet.isEmpty()) state.recentFiles else state.recentFiles.filterNot { it.path in movedSet },
                                operationProgress = null,
                                clipboard = if (clearClipboardOnFinish) null else state.clipboard
                            )
                        }
                        reloadAllContentTabs()
                        refreshStorageAndCounts()
                        val verb = if (operation == ClipboardOperation.COPY) "sao chép" else "di chuyển"
                        val skippedNote = if (result.skippedCount > 0) " (bỏ qua ${result.skippedCount} mục trùng)" else ""
                        emitMessage("Đã $verb ${result.processedCount} mục vào $destinationLabel$skippedNote.")
                    },
                    onFailure = { error ->
                        _uiState.update { it.copy(operationProgress = null) }
                        if (error is CancellationException) {
                            reloadAllContentTabs()
                            emitMessage("Đã hủy thao tác.")
                        } else {
                            emitMessage(error.message ?: "Thao tác dán thất bại.")
                        }
                    }
                )
            } catch (_: CancellationException) {
                _uiState.update { it.copy(operationProgress = null) }
                reloadAllContentTabs()
                emitMessage("Đã dừng thao tác. Bản sao có hàng đợi có thể tiếp tục trong Cài đặt.")
            } catch (e: Exception) {
                _uiState.update { it.copy(operationProgress = null) }
                reloadAllContentTabs(); refreshStorageAndCounts()
                emitMessage(e.message ?: "Không thể sao chép.")
            }
        }
    }

    fun toggleFavorite(path: String) {
        viewModelScope.launch {
            val added = preferencesRepository.toggleFavorite(path)
            emitMessage(if (added) "Đã thêm vào Dấu trang." else "Đã gỡ khỏi Dấu trang.")
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setViewPreset(preset: ViewPreset) {
        viewModelScope.launch { preferencesRepository.setViewPreset(preset) }
    }

    fun setSort(option: SortOption, direction: SortDirection) {
        viewModelScope.launch { preferencesRepository.setSort(option, direction) }
    }

    fun setShowHiddenFiles(show: Boolean) {
        viewModelScope.launch { preferencesRepository.setShowHiddenFiles(show) }
    }

    fun setAtmosphericBackground(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAtmosphericBackground(enabled) }
    }

    private var blurSaveJob: Job? = null

    fun setBackgroundBlurDp(blurDp: Float) {
        val rounded = kotlin.math.round(blurDp).coerceIn(0f, 24f)
        blurSaveJob?.cancel()
        blurSaveJob = viewModelScope.launch {
            preferencesRepository.setBackgroundBlurDp(rounded)
        }
    }

    fun setFolderColor(preset: FolderColorPreset) {
        viewModelScope.launch { preferencesRepository.setFolderColor(preset) }
    }

    fun getEditableWallpaperFile(): File? {
        return preferencesRepository.getEditableWallpaperFile(_uiState.value.preferences.customWallpaperPath)
    }

    fun saveCroppedWallpaper(
        sourceBitmap: Bitmap,
        frameAspect: Float,
        zoom: Float,
        panXFraction: Float,
        panYFraction: Float,
        persistAsSource: Boolean,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            preferencesRepository.saveOptimizedWallpaper(
                sourceBitmap = sourceBitmap,
                frameAspect = frameAspect,
                zoom = zoom,
                panXFraction = panXFraction,
                panYFraction = panYFraction,
                persistAsSource = persistAsSource
            ).fold(
                onSuccess = { saved ->
                    val sizeText = Formatters.formatFileSize(saved.fileSizeBytes)
                    emitMessage("Đã tối ưu & áp dụng nền (${saved.width}×${saved.height} • $sizeText).")
                    onComplete(true)
                },
                onFailure = { err ->
                    emitMessage(err.message ?: "Không thể lưu hình nền.")
                    onComplete(false)
                }
            )
        }
    }

    fun setCustomWallpaper(uri: Uri) {
        viewModelScope.launch {
            preferencesRepository.saveCustomWallpaper(uri).fold(
                onSuccess = { emitMessage("Đã cập nhật hình nền ứng dụng.") },
                onFailure = { err -> emitMessage(err.message ?: "Không thể đặt hình nền.") }
            )
        }
    }

    fun clearCustomWallpaper() {
        viewModelScope.launch {
            preferencesRepository.clearCustomWallpaper()
            emitMessage("Đã khôi phục nền mặc định.")
        }
    }

    fun refreshActiveTab() {
        val active = _uiState.value.activeTab
        when (active.kind) {
            TabKind.HOMEPAGE -> refreshStorageState()
            TabKind.ANALYZER -> loadAnalyzerData()
            TabKind.CLEANER -> scanJunkFiles()
            TabKind.CLOUD_DRIVE -> refreshCloudDrive()
            TabKind.VIEW_ON_PC -> Unit
            TabKind.APP_MANAGER -> installedAppsTabState?.refresh()
            else -> {
                reloadTabById(active.id, forceRefresh = true)
                if (active.kind == TabKind.CATEGORY && active.quickFilter == QuickFilter.APPS) refreshCategoryCounts()
            }
        }
    }

    private fun resortOpenTabsInMemory(sortOption: SortOption, sortDirection: SortDirection) {
        val directoryTabs = _uiState.value.tabs.filter { it.kind == TabKind.DIRECTORY && !it.isSearchActive }
        directoryTabs.forEach { loadTabContent(it.id, forceRefresh = true) }

        _uiState.update { state ->
            val resortedTabs = state.tabs.map { tab ->
                if (tab.items.size <= 1 ||
                    (tab.kind == TabKind.DIRECTORY && !tab.isSearchActive) ||
                    tab.kind == TabKind.HOMEPAGE ||
                    tab.kind == TabKind.ANALYZER ||
                    tab.kind == TabKind.CLEANER ||
                    tab.kind == TabKind.VIEW_ON_PC ||
                    tab.kind == TabKind.CLOUD_DRIVE ||
                    tab.kind == TabKind.APP_MANAGER
                ) {
                    tab
                } else {
                    tab.copy(items = fileRepository.sortItems(tab.items, sortOption, sortDirection))
                }
            }
            state.copy(tabs = resortedTabs)
        }
    }

    private fun reloadAllContentTabs() {
        _uiState.value.tabs.forEach { tab ->
            if (tab.kind != TabKind.HOMEPAGE &&
                tab.kind != TabKind.CLEANER &&
                tab.kind != TabKind.VIEW_ON_PC &&
                tab.kind != TabKind.CLOUD_DRIVE &&
                tab.kind != TabKind.APP_MANAGER
            ) {
                reloadTabById(tab.id, forceRefresh = false)
            }
        }
    }

    private fun reloadTabById(tabId: String, forceRefresh: Boolean = false) {
        val tab = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
        when (tab.kind) {
            TabKind.HOMEPAGE, TabKind.CLEANER, TabKind.VIEW_ON_PC, TabKind.CLOUD_DRIVE, TabKind.APP_MANAGER -> Unit
            TabKind.ANALYZER -> loadAnalyzerData()
            else -> {
                if (tab.isSearchActive && (tab.searchQuery.isNotBlank() || tab.searchFilter.hasActiveFilter)) {
                    runActiveTabSearch(
                        tabId = tab.id,
                        query = tab.searchQuery,
                        filterConfig = tab.searchFilter,
                        debounceMs = 0L,
                        useIndex = !forceRefresh
                    )
                } else {
                    loadTabContent(tab.id, forceRefresh = forceRefresh)
                }
            }
        }
    }

    fun loadMoreDirectory(tabId: String, all: Boolean = false) {
        val tab = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
        val total = tab.directoryPageTotal ?: return
        if (tab.isLoading || tab.isSearchActive || tab.items.size >= total) return
        val snapshot = directorySnapshots[tabId]
        if (snapshot == null) {
            if (_uiState.value.activeTab.id == tabId) clearSelection()
            loadTabContent(tabId, forceRefresh = true)
            return
        }
        val prefs = _uiState.value.preferences
        if (snapshot.option != prefs.sortOption || snapshot.direction != prefs.sortDirection ||
            snapshot.showHidden != prefs.showHiddenFiles) {
            if (_uiState.value.activeTab.id == tabId) clearSelection()
            loadTabContent(tabId, forceRefresh = true)
            return
        }
        val version = tabLoadVersions[tabId]
        val start = tab.items.size
        tabJobs[tabId] = viewModelScope.launch {
            updateTab(tabId) { it.copy(isLoading = true, errorMessage = null) }
            try {
                val page = fileRepository.readDirectoryPage(snapshot, start,
                    if (all) total - start else DirectoryPageEngine.PAGE_SIZE)
                if (tabLoadVersions[tabId] != version || directorySnapshots[tabId] !== snapshot) return@launch
                updateTab(tabId) { current ->
                    if (current.currentPath != tab.currentPath || current.isSearchActive) current
                    else current.copy(items = current.items + page, isLoading = false)
                }
                if (start + page.size >= total) directorySnapshots.remove(tabId)?.close()
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                if (_uiState.value.activeTab.id == tabId) {
                    clearSelection()
                    emitMessage("Thư mục đã thay đổi, đang tải lại danh sách.")
                }
                loadTabContent(tabId, forceRefresh = true)
            }
        }
    }

    private fun loadTabContent(tabId: String, forceRefresh: Boolean = false) {
        val tab = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
        if (tab.kind == TabKind.HOMEPAGE ||
            tab.kind == TabKind.ANALYZER ||
            tab.kind == TabKind.VIEW_ON_PC ||
            tab.kind == TabKind.CLOUD_DRIVE ||
            tab.kind == TabKind.APP_MANAGER
        ) return

        tabJobs[tabId]?.cancel()
        val requestVersion = (tabLoadVersions[tabId] ?: 0L) + 1L
        tabLoadVersions[tabId] = requestVersion
        val requestedPath = tab.currentPath
        val requestedKind = tab.kind
        val requestedFilter = tab.quickFilter ?: QuickFilter.IMAGES
        val requestedRoot = tab.rootPath.ifBlank { fileRepository.getPrimaryRoot().absolutePath }

        tabJobs[tabId] = viewModelScope.launch {
            updateTab(tabId) { it.copy(isLoading = true, errorMessage = null) }
            val prefs = _uiState.value.preferences
            directorySnapshots.remove(tabId)?.close()
            if (requestedKind == TabKind.DIRECTORY && !tab.isSearchActive) {
                try {
                    val snapshot = fileRepository.openDirectorySnapshot(File(requestedPath),
                        prefs.showHiddenFiles, prefs.sortOption, prefs.sortDirection, forceRefresh)
                    val items = fileRepository.readDirectoryPage(snapshot, 0, DirectoryPageEngine.PAGE_SIZE)
                    if (tabLoadVersions[tabId] != requestVersion) return@launch
                    val current = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return@launch
                    if (current.currentPath != requestedPath || current.isSearchActive) return@launch
                    if (snapshot.total > items.size) directorySnapshots[tabId] = snapshot else snapshot.close()
                    updateTab(tabId) { it.copy(items = items, directoryPageTotal = snapshot.total,
                        isLoading = false, errorMessage = null) }
                    if (_uiState.value.activeTab.id == tabId) {
                        val available = items.map { it.path }.toSet()
                        _uiState.update { state ->
                            if (state.activeTab.id != tabId) state
                            else state.copy(selectedPaths = state.selectedPaths.intersect(available),
                                rangeAnchorPath = state.rangeAnchorPath?.takeIf { it in available })
                        }
                    }
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) {
                    if (tabLoadVersions[tabId] == requestVersion) updateTab(tabId) {
                        it.copy(items = emptyList(), directoryPageTotal = null, isLoading = false,
                            errorMessage = e.message ?: "Không thể tải thư mục.")
                    }
                }
                return@launch
            }
            val result = when (requestedKind) {
                TabKind.DIRECTORY, TabKind.RECYCLE_BIN -> {
                    fileRepository.listDirectory(
                        directory = File(requestedPath),
                        showHidden = prefs.showHiddenFiles,
                        sortOption = prefs.sortOption,
                        sortDirection = prefs.sortDirection,
                        forceRefresh = forceRefresh
                    )
                }

                TabKind.CATEGORY -> {
                    fileRepository.scanByCategory(
                        rootDirectory = File(requestedRoot),
                        filter = requestedFilter,
                        showHidden = prefs.showHiddenFiles,
                        sortOption = prefs.sortOption,
                        sortDirection = prefs.sortDirection
                    )
                }

                else -> Result.success(emptyList())
            }

            if (tabLoadVersions[tabId] != requestVersion) return@launch
            result.fold(
                onSuccess = { list ->
                    updateTab(tabId) { currentTab ->
                        if (currentTab.kind != requestedKind || currentTab.currentPath != requestedPath) {
                            return@updateTab currentTab
                        }
                        val activeGroup = currentTab.selectedFolderGroupPath
                        val keepGroup = activeGroup == WorkspaceTab.ALL_MEDIA_GROUP_KEY ||
                            (activeGroup != null && list.any { File(it.path).parent == activeGroup })
                        currentTab.copy(
                            items = list,
                            directoryPageTotal = null,
                            selectedFolderGroupPath = if (keepGroup) activeGroup else null,
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                },
                onFailure = { error ->
                    if (error is CancellationException || tabLoadVersions[tabId] != requestVersion) {
                        return@launch
                    }
                    updateTab(tabId) { currentTab ->
                        if (currentTab.kind != requestedKind || currentTab.currentPath != requestedPath) {
                            currentTab
                        } else {
                            currentTab.copy(
                                items = emptyList(),
                                isLoading = false,
                                errorMessage = error.message ?: "Không thể tải nội dung."
                            )
                        }
                    }
                }
            )
        }
    }

    private fun refreshFavorites(paths: Set<String>) {
        favoritesJob?.cancel()
        favoritesJob = viewModelScope.launch {
            val resolved = fileRepository.resolveFavorites(paths)
            _uiState.update { it.copy(favorites = resolved) }
        }
    }

    private fun refreshRecentFiles(
        recordedPaths: List<String>,
        historyCleared: Boolean = _uiState.value.preferences.recentHistoryCleared
    ) {
        recentFilesJob?.cancel()
        if (historyCleared && recordedPaths.isEmpty()) {
            _uiState.update { it.copy(recentFiles = emptyList()) }
            return
        }
        recentFilesJob = viewModelScope.launch {
            val root = File(_uiState.value.primaryRootPath.ifBlank { fileRepository.getPrimaryRoot().absolutePath })
            val resolved = fileRepository.resolveRecentFiles(
                recordedPaths = recordedPaths,
                fallbackRoot = root,
                showHidden = _uiState.value.preferences.showHiddenFiles,
                limit = 12,
                allowFallbackScan = !historyCleared
            )
            _uiState.update { it.copy(recentFiles = resolved) }
        }
    }

    private fun refreshStorageAndCounts() {
        viewModelScope.launch {
            val hasFull = fileRepository.hasAllFilesAccess()
            val root = File(_uiState.value.primaryRootPath.ifBlank { fileRepository.getPrimaryRoot().absolutePath })
            val summary = fileRepository.getStorageSummary(root, hasFull)
            _uiState.update { it.copy(storageSummary = summary) }
            refreshCategoryCounts()
        }
    }

    private fun updateTab(tabId: String, transform: (WorkspaceTab) -> WorkspaceTab) {
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { if (it.id == tabId) transform(it) else it }
            )
        }
    }

    fun showTransientMessage(message: String) = emitMessage(message)

    private fun emitMessage(message: String) {
        viewModelScope.launch {
            _events.emit(FileManagerEvent.ShowMessage(message))
        }
    }

    class Factory(
        private val appContext: Context,
        private val fileRepository: FileRepository,
        private val preferencesRepository: PreferencesRepository,
        private val cloudDriveRepository: CloudDriveRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(FileManagerViewModel::class.java))
            return FileManagerViewModel(appContext, fileRepository, preferencesRepository, cloudDriveRepository) as T
        }
    }
}
