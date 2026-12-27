package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioPlaybackController
import com.example.audio.PLAYLIST_ID_UNSAVED
import com.example.audio.PLAYLIST_LABEL_UNSAVED
import com.example.audio.SavedAudioPlaylist
import com.example.data.FileRepository
import com.example.data.PreferencesRepository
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
import com.example.model.DocumentSubFilter
import com.example.model.FileItem
import com.example.model.FolderColorPreset
import com.example.model.QuickFilter
import com.example.model.SortDirection
import com.example.model.SortOption
import com.example.model.StorageFolderStat
import com.example.model.StorageSummary
import com.example.model.TabKind
import com.example.model.ThemeMode
import com.example.model.UserPreferences
import com.example.model.ViewPreset
import com.example.model.WorkspaceTab
import com.example.util.DuplicateAnalyzerUtils
import com.example.util.Formatters
import com.example.util.SelectionRangeUtils
import com.example.util.VaultSecurityUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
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
    val tabs: List<WorkspaceTab> = listOf(
        WorkspaceTab(
            id = "tab_homepage",
            kind = TabKind.HOMEPAGE,
            title = "Homepage"
        )
    ),
    val activeTabIndex: Int = 0,
    val selectedPaths: Set<String> = emptySet(),
    val isExplicitSelectionMode: Boolean = false,
    val isRangeSelectMode: Boolean = false,
    val rangeAnchorPath: String? = null,
    val clipboard: ClipboardState? = null,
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
    val videoPositions: Map<String, Int> = emptyMap()
) {
    val activeTab: WorkspaceTab
        get() = tabs.getOrElse(activeTabIndex) { tabs.first() }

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
    private val fileRepository: FileRepository,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(FileManagerUiState())
    val uiState: StateFlow<FileManagerUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<FileManagerEvent>()
    val events: SharedFlow<FileManagerEvent> = _events.asSharedFlow()

    private val tabJobs = mutableMapOf<String, Job>()
    private var searchJob: Job? = null
    private var countsJob: Job? = null
    private var cleanerJob: Job? = null
    private var analyzerJob: Job? = null
    private var analyzerOverviewJob: Job? = null

    init {
        observePreferences()
        refreshStorageState()
    }

    private fun observePreferences() {
        viewModelScope.launch {
            preferencesRepository.preferencesFlow.collect { prefs ->
                val previous = _uiState.value.preferences
                _uiState.update { it.copy(preferences = prefs) }
                refreshFavorites(prefs.favoritePaths)

                val sortingOrHiddenChanged = previous.sortOption != prefs.sortOption ||
                    previous.sortDirection != prefs.sortDirection ||
                    previous.showHiddenFiles != prefs.showHiddenFiles

                if (sortingOrHiddenChanged) {
                    reloadAllContentTabs()
                    if (previous.showHiddenFiles != prefs.showHiddenFiles) {
                        refreshCategoryCounts()
                    }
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
    }

    fun refreshStorageState() {
        viewModelScope.launch {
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
        _uiState.update {
            it.withClearedSelection().copy(activeTabIndex = index)
        }
    }

    fun closeTab(index: Int) {
        val state = _uiState.value
        if (index !in state.tabs.indices) return
        val tab = state.tabs[index]
        if (!tab.isClosable) return

        tabJobs.remove(tab.id)?.cancel()
        val newTabs = state.tabs.toMutableList().apply { removeAt(index) }
        val newIndex = when {
            state.activeTabIndex > index -> state.activeTabIndex - 1
            state.activeTabIndex == index -> (index - 1).coerceAtLeast(0)
            else -> state.activeTabIndex
        }.coerceIn(0, newTabs.lastIndex)

        _uiState.update {
            it.withClearedSelection().copy(
                tabs = newTabs,
                activeTabIndex = newIndex
            )
        }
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
        if (active.kind == TabKind.HOMEPAGE || active.kind == TabKind.ANALYZER || active.kind == TabKind.CLEANER) {
            openStorageInNewTab()
            val newlyCreatedId = _uiState.value.activeTab.id
            updateTab(newlyCreatedId) { it.copy(isSearchActive = true) }
            return
        }
        updateTab(active.id) { it.copy(isSearchActive = true) }
        _uiState.update { it.withClearedSelection() }
    }

    fun closeSearchInActiveTab() {
        searchJob?.cancel()
        val active = _uiState.value.activeTab
        updateTab(active.id) { it.copy(isSearchActive = false, searchQuery = "") }
        loadTabContent(active.id)
    }

    fun onSearchQueryChanged(query: String) {
        val active = _uiState.value.activeTab
        updateTab(active.id) { it.copy(searchQuery = query) }
        searchJob?.cancel()
        if (query.isBlank()) {
            loadTabContent(active.id)
            return
        }
        searchJob = viewModelScope.launch {
            delay(220L)
            updateTab(active.id) { it.copy(isLoading = true, errorMessage = null) }
            val prefs = _uiState.value.preferences
            val searchRoot = File(
                active.currentPath.ifBlank {
                    active.rootPath.ifBlank { fileRepository.getPrimaryRoot().absolutePath }
                }
            )
            fileRepository.searchFiles(
                rootDirectory = searchRoot,
                query = query,
                showHidden = prefs.showHiddenFiles,
                sortOption = prefs.sortOption,
                sortDirection = prefs.sortDirection
            ).fold(
                onSuccess = { results ->
                    updateTab(active.id) { it.copy(items = results, isLoading = false, errorMessage = null) }
                },
                onFailure = { error ->
                    updateTab(active.id) {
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
        if (item.isAudioPreviewable) {
            AudioPlaybackController.pause()
        }
        viewModelScope.launch {
            _events.emit(FileManagerEvent.OpenExternal(File(item.path)))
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
        _uiState.update {
            it.copy(
                previewFile = activeItem,
                previewPlaylist = audioState.playlist.ifEmpty { listOf(activeItem) },
                previewAudioAutoAdvance = audioState.autoAdvance,
                previewTextContent = null,
                isPreviewLoading = false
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

    fun playVideoAsBackgroundAudio(context: Context, videoItem: FileItem, startPositionMs: Int) {
        AudioPlaybackController.playTrack(
            context = context,
            item = videoItem,
            playlist = listOf(videoItem),
            forceRestart = true,
            autoAdvance = false,
            playlistId = PLAYLIST_ID_UNSAVED,
            playlistLabel = PLAYLIST_LABEL_UNSAVED,
            startPositionMs = startPositionMs
        )
        closePreview()
        emitMessage("Đang phát âm thanh nền: \"${videoItem.name}\"")
    }

    fun saveRotatedImage(item: FileItem, deltaDegrees: Int, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                ImageExifUtils.saveRotatedImage(File(item.path), deltaDegrees)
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
        _uiState.update { it.copy(detailsFile = item, multiDetailsItems = emptyList()) }
    }

    fun closeDetails() {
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
        viewModelScope.launch {
            fileRepository.createTextFile(File(parentPath), name, content).fold(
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
                        state.copy(
                            previewFile = updatedPreview,
                            previewPlaylist = updatedPlaylist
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
                            previewPlaylist = remaining
                        )
                    }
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

    fun extractZipFile(item: FileItem, createSubfolder: Boolean) {
        val zipFile = File(item.path)
        val parentDir = zipFile.parentFile ?: File(
            _uiState.value.primaryRootPath.ifBlank { fileRepository.getPrimaryRoot().absolutePath }
        )
        val baseName = item.name.substringBeforeLast('.').ifBlank { "Archive" }
        val destinationDir = if (createSubfolder) File(parentDir, baseName) else parentDir

        viewModelScope.launch {
            fileRepository.extractZip(zipFile, destinationDir).fold(
                onSuccess = { count ->
                    closePreview()
                    reloadAllContentTabs()
                    refreshStorageAndCounts()
                    val folderNote = if (createSubfolder) " vào thư mục \"${destinationDir.name}\"" else ""
                    emitMessage("Đã giải nén $count tệp$folderNote.")
                },
                onFailure = { error ->
                    emitMessage(error.message ?: "Giải nén ZIP thất bại.")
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
        viewModelScope.launch {
            fileRepository.compressToZip(paths, zipName, destDir).fold(
                onSuccess = { outZip ->
                    clearSelection()
                    reloadAllContentTabs()
                    refreshStorageAndCounts()
                    emitMessage("Đã nén thành \"${outZip.name}\".")
                },
                onFailure = { error ->
                    emitMessage(error.message ?: "Nén ZIP thất bại.")
                }
            )
        }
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
                val hash = VaultSecurityUtils.hashPin(pin)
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
                    val deletedSet = paths.toSet()
                    val isPermanentDelete = permanent || _uiState.value.activeTab.kind == TabKind.RECYCLE_BIN
                    preferencesRepository.removeFavorites(paths)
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
                            comprehensiveAnalysis = prunedAnalysis,
                            analyzerStats = prunedAnalysis?.folderStats ?: state.analyzerStats,
                            cleanerState = state.cleanerState.copy(
                                groups = prunedCleanerGroups,
                                selectedPaths = state.cleanerState.selectedPaths - deletedSet
                            )
                        )
                    }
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
        val destPath = active.currentPath
        viewModelScope.launch {
            updateTab(active.id) { it.copy(isLoading = true) }
            fileRepository.pasteFiles(
                sourcePaths = clipboard.sourcePaths,
                destinationDir = File(destPath),
                operation = clipboard.operation
            ).fold(
                onSuccess = { count ->
                    if (clipboard.operation == ClipboardOperation.MOVE) {
                        preferencesRepository.removeFavorites(clipboard.sourcePaths)
                    }
                    _uiState.update { it.copy(clipboard = null) }
                    reloadAllContentTabs()
                    refreshStorageAndCounts()
                    val verb = if (clipboard.operation == ClipboardOperation.COPY) "sao chép" else "di chuyển"
                    emitMessage("Đã $verb thành công $count mục vào ${active.title}.")
                },
                onFailure = { error ->
                    updateTab(active.id) { it.copy(isLoading = false) }
                    emitMessage(error.message ?: "Thao tác dán thất bại.")
                }
            )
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

    fun setBackgroundBlurDp(blurDp: Float) {
        viewModelScope.launch { preferencesRepository.setBackgroundBlurDp(blurDp) }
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
            else -> reloadTabById(active.id)
        }
    }

    private fun reloadAllContentTabs() {
        _uiState.value.tabs.forEach { tab ->
            if (tab.kind != TabKind.HOMEPAGE && tab.kind != TabKind.CLEANER) {
                reloadTabById(tab.id)
            }
        }
    }

    private fun reloadTabById(tabId: String) {
        val tab = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
        when (tab.kind) {
            TabKind.HOMEPAGE, TabKind.CLEANER -> Unit
            TabKind.ANALYZER -> loadAnalyzerData()
            else -> {
                if (tab.isSearchActive && tab.searchQuery.isNotBlank()) {
                    onSearchQueryChanged(tab.searchQuery)
                } else {
                    loadTabContent(tab.id)
                }
            }
        }
    }

    private fun loadTabContent(tabId: String) {
        val tab = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
        if (tab.kind == TabKind.HOMEPAGE || tab.kind == TabKind.ANALYZER) return

        tabJobs[tabId]?.cancel()
        tabJobs[tabId] = viewModelScope.launch {
            updateTab(tabId) { it.copy(isLoading = true, errorMessage = null) }
            val prefs = _uiState.value.preferences
            val result = when (tab.kind) {
                TabKind.DIRECTORY, TabKind.RECYCLE_BIN -> {
                    fileRepository.listDirectory(
                        directory = File(tab.currentPath),
                        showHidden = prefs.showHiddenFiles,
                        sortOption = prefs.sortOption,
                        sortDirection = prefs.sortDirection
                    )
                }

                TabKind.CATEGORY -> {
                    val filter = tab.quickFilter ?: QuickFilter.IMAGES
                    fileRepository.scanByCategory(
                        rootDirectory = File(tab.rootPath.ifBlank { fileRepository.getPrimaryRoot().absolutePath }),
                        filter = filter,
                        showHidden = prefs.showHiddenFiles,
                        sortOption = prefs.sortOption,
                        sortDirection = prefs.sortDirection
                    )
                }

                else -> Result.success(emptyList())
            }

            result.fold(
                onSuccess = { list ->
                    updateTab(tabId) { currentTab ->
                        val activeGroup = currentTab.selectedFolderGroupPath
                        val keepGroup = activeGroup == WorkspaceTab.ALL_MEDIA_GROUP_KEY ||
                            (activeGroup != null && list.any { File(it.path).parent == activeGroup })
                        currentTab.copy(
                            items = list,
                            selectedFolderGroupPath = if (keepGroup) activeGroup else null,
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                },
                onFailure = { error ->
                    updateTab(tabId) {
                        it.copy(
                            items = emptyList(),
                            isLoading = false,
                            errorMessage = error.message ?: "Không thể tải nội dung."
                        )
                    }
                }
            )
        }
    }

    private fun refreshFavorites(paths: Set<String>) {
        viewModelScope.launch {
            val resolved = fileRepository.resolveFavorites(paths)
            _uiState.update { it.copy(favorites = resolved) }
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

    private fun emitMessage(message: String) {
        viewModelScope.launch {
            _events.emit(FileManagerEvent.ShowMessage(message))
        }
    }

    class Factory(
        private val fileRepository: FileRepository,
        private val preferencesRepository: PreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(FileManagerViewModel::class.java))
            return FileManagerViewModel(fileRepository, preferencesRepository) as T
        }
    }
}
