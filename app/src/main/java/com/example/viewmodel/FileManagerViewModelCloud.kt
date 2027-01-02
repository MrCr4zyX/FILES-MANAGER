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

// Cloud Drive actions, split out of FileManagerViewModel.

fun FileManagerViewModel.openCloudDriveTab() {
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

fun FileManagerViewModel.isCloudProviderConfigured(provider: CloudProvider): Boolean =
    cloudDriveRepository.isProviderConfigured(provider)

fun FileManagerViewModel.connectCloudProvider(provider: CloudProvider, openAuthUrl: (String) -> Unit) {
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

fun FileManagerViewModel.setCloudAuthenticating(authenticating: Boolean) {
    _uiState.update { state ->
        state.copy(
            cloudDriveState = state.cloudDriveState.copy(
                isAuthenticating = authenticating,
                errorMessage = if (authenticating) null else state.cloudDriveState.errorMessage
            )
        )
    }
}

fun FileManagerViewModel.cancelCloudAuthentication() {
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

fun FileManagerViewModel.dismissCloudSetupGuidance() {
    _uiState.update { state ->
        state.copy(cloudDriveState = state.cloudDriveState.copy(setupGuidanceProvider = null))
    }
}

fun FileManagerViewModel.handleCloudOAuthRedirect(uri: Uri) {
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

fun FileManagerViewModel.selectCloudAccount(accountId: String) {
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

fun FileManagerViewModel.disconnectCloudAccount(accountId: String) {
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

fun FileManagerViewModel.refreshCloudDrive() {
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

fun FileManagerViewModel.loadMoreCloudFiles() {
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

fun FileManagerViewModel.searchCloudDrive(query: String) {
    _uiState.update { state ->
        state.copy(cloudDriveState = state.cloudDriveState.copy(searchQuery = query, nextPageToken = null))
    }
    refreshCloudDrive()
}

fun FileManagerViewModel.openCloudFolder(item: CloudFileItem) {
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

suspend fun FileManagerViewModel.loadCloudTextPreview(item: CloudFileItem): Result<String> {
    val account = _uiState.value.cloudDriveState.activeAccount
        ?: return Result.failure(IllegalStateException("Chưa chọn tài khoản Google Drive."))
    return cloudDriveRepository.fetchTextPreview(account, item)
}

fun FileManagerViewModel.navigateCloudBreadcrumb(index: Int) {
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

fun FileManagerViewModel.navigateCloudUp() {
    val crumbs = _uiState.value.cloudDriveState.breadcrumbs
    if (crumbs.size <= 1) return
    navigateCloudBreadcrumb(crumbs.lastIndex - 1)
}

fun FileManagerViewModel.createCloudFolder(folderName: String) {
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

fun FileManagerViewModel.uploadUriToCloud(uri: Uri) {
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

fun FileManagerViewModel.pauseCloudUpload(taskId: String) {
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

fun FileManagerViewModel.resumeCloudUpload(taskId: String) {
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

fun FileManagerViewModel.cancelCloudUpload(taskId: String) {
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

fun FileManagerViewModel.dismissCloudUploadTask(taskId: String) {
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

fun FileManagerViewModel.setCloudUploadMinimized(minimized: Boolean) {
    _uiState.update { state ->
        state.copy(
            cloudDriveState = state.cloudDriveState.copy(isUploadPanelMinimized = minimized)
        )
    }
}

internal fun FileManagerViewModel.launchCloudUploadTask(taskId: String, control: CloudUploadControl) {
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

internal fun FileManagerViewModel.updateCloudUploadTask(taskId: String, transform: (CloudUploadTask) -> CloudUploadTask) {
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

fun FileManagerViewModel.downloadCloudFile(item: CloudFileItem) {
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

fun FileManagerViewModel.renameCloudFile(item: CloudFileItem, newName: String) {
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

fun FileManagerViewModel.deleteCloudFile(item: CloudFileItem) {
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

/** Leave the search results and show the folder that contains [item]. */
fun FileManagerViewModel.openCloudFileLocation(item: CloudFileItem) {
    val state = _uiState.value.cloudDriveState
    val root = state.breadcrumbs.firstOrNull() ?: return
    val parent = item.parentId.ifBlank { root.id }
    val crumbs = if (parent == root.id) listOf(root) else listOf(root, CloudBreadcrumb(parent, "Thư mục chứa tệp"))
    _uiState.update {
        it.copy(cloudDriveState = it.cloudDriveState.copy(breadcrumbs = crumbs, searchQuery = "", nextPageToken = null))
    }
    refreshCloudDrive()
}
