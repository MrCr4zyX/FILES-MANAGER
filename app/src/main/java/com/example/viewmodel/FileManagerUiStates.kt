package com.example.viewmodel

import com.example.audio.SavedAudioPlaylist
import com.example.cloud.CloudDriveUiState
import com.example.cloud.CloudUploadStatus
import com.example.model.AnalyzeFilter
import com.example.model.CategoryCounts
import com.example.model.ClipboardState
import com.example.model.ComprehensiveStorageAnalysis
import com.example.model.FileItem
import com.example.model.FileOperationProgress
import com.example.model.PendingPasteConflict
import com.example.model.StorageFolderStat
import com.example.model.StorageSummary
import com.example.model.TabKind
import com.example.model.UserPreferences
import com.example.model.WorkspaceTab
import com.example.network.ViewOnPcSettings
import com.example.service.ViewOnPcRuntimeState

data class OverviewUiState(
    val hasAllFilesPermission: Boolean = false,
    val primaryRootPath: String = "",
    val primaryRootLabel: String = "Local Data",
    val personalSpacePath: String = "",
    val storageSummary: StorageSummary? = null,
    val categoryCounts: CategoryCounts = CategoryCounts(),
    val quickDirectories: List<FileItem> = emptyList(),
    val favorites: List<FileItem> = emptyList(),
    val recentFiles: List<FileItem> = emptyList()
)

data class WorkspaceUiState(
    val tabs: List<WorkspaceTab> = listOf(
        WorkspaceTab(
            id = "tab_homepage",
            kind = TabKind.HOMEPAGE,
            title = "Homepage"
        )
    ),
    val activeTabIndex: Int = 0,
    val isDualPaneEnabled: Boolean = false,
    val secondaryTabIndex: Int? = null
) {
    val activeTab: WorkspaceTab
        get() = tabs.getOrElse(activeTabIndex) { tabs.first() }

    val resolvedSecondaryTabIndex: Int?
        get() {
            if (!isDualPaneEnabled || tabs.size < 2) return null
            return secondaryTabIndex?.takeIf { it in tabs.indices && it != activeTabIndex }
                ?: tabs.indices.firstOrNull { it != activeTabIndex }
        }

    val secondaryTab: WorkspaceTab?
        get() = resolvedSecondaryTabIndex?.let { tabs[it] }
}

data class SelectionUiState(
    val selectedPaths: Set<String> = emptySet(),
    val isExplicitSelectionMode: Boolean = false,
    val isRangeSelectMode: Boolean = false,
    val rangeAnchorPath: String? = null
) {
    val isSelectionMode: Boolean
        get() = isExplicitSelectionMode || selectedPaths.isNotEmpty()
}

data class FileOpsUiState(
    val clipboard: ClipboardState? = null,
    val pendingPasteConflict: PendingPasteConflict? = null,
    val operationProgress: FileOperationProgress? = null
)

data class PreviewUiState(
    val previewFile: FileItem? = null,
    val previewPlaylist: List<FileItem> = emptyList(),
    val previewAudioAutoAdvance: Boolean = false,
    val previewTextContent: String? = null,
    val isPreviewLoading: Boolean = false,
    val detailsFile: FileItem? = null,
    val multiDetailsItems: List<FileItem> = emptyList(),
    val savedPlaylists: List<SavedAudioPlaylist> = emptyList(),
    val videoPositions: Map<String, Int> = emptyMap()
)

data class AnalyzerUiState(
    val analyzerStats: List<StorageFolderStat> = emptyList(),
    val analyzeFilter: AnalyzeFilter = AnalyzeFilter.INTERNAL,
    val comprehensiveAnalysis: ComprehensiveStorageAnalysis? = null,
    val isAnalyzerLoading: Boolean = false
)

data class ViewOnPcUiState(
    val viewOnPcSettings: ViewOnPcSettings = ViewOnPcSettings(),
    val viewOnPcRuntime: ViewOnPcRuntimeState = ViewOnPcRuntimeState()
)

data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val isVaultUnlocked: Boolean = false
)

data class BackgroundUploadSummary(
    val totalCount: Int,
    val runningCount: Int,
    val avgPercent: Int,
    val primaryFileName: String
)

fun FileManagerUiState.toOverviewUiState(): OverviewUiState = OverviewUiState(
    hasAllFilesPermission = hasAllFilesPermission,
    primaryRootPath = primaryRootPath,
    primaryRootLabel = primaryRootLabel,
    personalSpacePath = personalSpacePath,
    storageSummary = storageSummary,
    categoryCounts = categoryCounts,
    quickDirectories = quickDirectories,
    favorites = favorites,
    recentFiles = recentFiles
)

fun FileManagerUiState.toWorkspaceUiState(): WorkspaceUiState = WorkspaceUiState(
    tabs = tabs,
    activeTabIndex = activeTabIndex,
    isDualPaneEnabled = isDualPaneEnabled,
    secondaryTabIndex = secondaryTabIndex
)

fun FileManagerUiState.toSelectionUiState(): SelectionUiState = SelectionUiState(
    selectedPaths = selectedPaths,
    isExplicitSelectionMode = isExplicitSelectionMode,
    isRangeSelectMode = isRangeSelectMode,
    rangeAnchorPath = rangeAnchorPath
)

fun FileManagerUiState.toFileOpsUiState(): FileOpsUiState = FileOpsUiState(
    clipboard = clipboard,
    pendingPasteConflict = pendingPasteConflict,
    operationProgress = operationProgress
)

fun FileManagerUiState.toPreviewUiState(): PreviewUiState = PreviewUiState(
    previewFile = previewFile,
    previewPlaylist = previewPlaylist,
    previewAudioAutoAdvance = previewAudioAutoAdvance,
    previewTextContent = previewTextContent,
    isPreviewLoading = isPreviewLoading,
    detailsFile = detailsFile,
    multiDetailsItems = multiDetailsItems,
    savedPlaylists = savedPlaylists,
    videoPositions = videoPositions
)

fun FileManagerUiState.toAnalyzerUiState(): AnalyzerUiState = AnalyzerUiState(
    analyzerStats = analyzerStats,
    analyzeFilter = analyzeFilter,
    comprehensiveAnalysis = comprehensiveAnalysis,
    isAnalyzerLoading = isAnalyzerLoading
)

fun FileManagerUiState.toViewOnPcUiState(): ViewOnPcUiState = ViewOnPcUiState(
    viewOnPcSettings = viewOnPcSettings,
    viewOnPcRuntime = viewOnPcRuntime
)

fun FileManagerUiState.toSettingsUiState(): SettingsUiState = SettingsUiState(
    preferences = preferences,
    isVaultUnlocked = isVaultUnlocked
)

fun CloudDriveUiState.toBackgroundUploadSummary(): BackgroundUploadSummary? {
    val activeTasks = uploadTasks.filter {
        it.status == CloudUploadStatus.RUNNING || it.status == CloudUploadStatus.PAUSED
    }
    val primaryTask = activeTasks.firstOrNull { it.status == CloudUploadStatus.RUNNING }
        ?: activeTasks.firstOrNull()
        ?: return null
    val runningCount = activeTasks.count { it.status == CloudUploadStatus.RUNNING }
    val avgPercent = (activeTasks.map { it.progressFraction }.average() * 100)
        .toInt()
        .coerceIn(0, 100)
    return BackgroundUploadSummary(
        totalCount = activeTasks.size,
        runningCount = runningCount,
        avgPercent = avgPercent,
        primaryFileName = primaryTask.fileName
    )
}
