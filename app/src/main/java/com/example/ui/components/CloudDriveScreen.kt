package com.example.ui.components

import android.accounts.AccountManager
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items as staggeredItems
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.cloud.CloudDriveUiState
import com.example.cloud.CloudFileItem
import com.example.cloud.CloudProvider
import com.example.cloud.CloudUploadStatus
import com.example.cloud.NativeGoogleAuthHelper
import com.example.model.SortDirection
import com.example.model.SortOption
import com.example.model.ViewPreset
import com.google.android.gms.auth.api.identity.Identity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Composable
fun CloudDriveScreen(
    state: CloudDriveUiState,
    isGoogleConfigured: Boolean,
    viewPreset: ViewPreset = ViewPreset.MODERN_LIST,
    sortOption: SortOption = SortOption.NAME,
    sortDirection: SortDirection = SortDirection.ASCENDING,
    onSelectViewPreset: (ViewPreset) -> Unit = {},
    onConnectProvider: (CloudProvider, (String) -> Unit) -> Unit,
    onSelectAccount: (String) -> Unit,
    onDisconnectAccount: (String) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit = {},
    onSearchQueryChange: (String) -> Unit,
    onOpenFolder: (CloudFileItem) -> Unit,
    onNavigateBreadcrumb: (Int) -> Unit,
    onNavigateUp: () -> Unit,
    onCreateFolder: (String) -> Unit,
    onUploadUri: (Uri) -> Unit,
    onPauseUpload: (String) -> Unit = {},
    onResumeUpload: (String) -> Unit = {},
    onCancelUpload: (String) -> Unit = {},
    onDismissUploadTask: (String) -> Unit = {},
    onSetUploadMinimized: (Boolean) -> Unit = {},
    onDownloadFile: (CloudFileItem) -> Unit,
    onRenameFile: (CloudFileItem, String) -> Unit,
    onDeleteFile: (CloudFileItem) -> Unit,
    onOpenLocation: (CloudFileItem) -> Unit = {},
    onNativeGoogleSignInSuccess: (String, String) -> Unit = { _, _ -> },
    onNativeGoogleSignInError: (String, Boolean) -> Unit = { _, _ -> },
    onOAuthRedirectUri: (Uri) -> Unit = {},
    onSetAuthenticating: (Boolean) -> Unit = {},
    onCancelAuthentication: () -> Unit = {},
    onDismissGoogleSha1Dialog: () -> Unit = {},
    onDismissSetupGuidance: () -> Unit,
    onLoadTextPreview: suspend (CloudFileItem) -> Result<String> = {
        Result.failure(IllegalStateException("Chưa hỗ trợ xem trước trực tuyến."))
    },
    modifier: Modifier = Modifier,
    onResumePendingDownload: (String) -> Unit = {},
    onDiscardPendingDownload: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var itemToPreview by remember { mutableStateOf<CloudFileItem?>(null) }
    var itemToRename by remember { mutableStateOf<CloudFileItem?>(null) }
    var itemToDelete by remember { mutableStateOf<CloudFileItem?>(null) }
    var showSearchBar by remember { mutableStateOf(false) }
    var pendingGoogleEmail by rememberSaveable { mutableStateOf<String?>(null) }

    val viewMode = remember(viewPreset) {
        when (viewPreset) {
            ViewPreset.WATERFALL -> CloudViewMode.WATERFALL
            ViewPreset.GALLERY_GRID,
            ViewPreset.ICON_LARGE,
            ViewPreset.ICON_MEDIUM,
            ViewPreset.ICON_SMALL -> CloudViewMode.GRID
            else -> CloudViewMode.LIST
        }
    }
    val gridMinCellSize = remember(viewPreset) {
        when (viewPreset) {
            ViewPreset.ICON_LARGE -> 148.dp
            ViewPreset.ICON_SMALL -> 88.dp
            else -> 112.dp
        }
    }
    val sortedItems = remember(state.items, sortOption, sortDirection) {
        sortCloudItems(state.items, sortOption, sortDirection)
    }

    val uploadPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        uris.forEach { uri -> onUploadUri(uri) }
    }

    val googleAuthResolutionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        val email = pendingGoogleEmail.orEmpty()
        val data = activityResult.data
        if (data != null) {
            runCatching {
                Identity.getAuthorizationClient(context)
                    .getAuthorizationResultFromIntent(data)
            }.fold(
                onSuccess = { authResult ->
                    val token = authResult.accessToken
                    when {
                        token.isNullOrBlank() ->
                            onNativeGoogleSignInError(
                                if (activityResult.resultCode != Activity.RESULT_OK) {
                                    "Bạn đã hủy cấp quyền Google Drive."
                                } else {
                                    "Không nhận được mã truy cập Google Drive."
                                },
                                false
                            )
                        !NativeGoogleAuthHelper.hasDriveScope(authResult) -> {
                            scope.launch {
                                NativeGoogleAuthHelper.clearCachedToken(context, token)
                                NativeGoogleAuthHelper.clearCredentialState(context)
                            }
                            onNativeGoogleSignInError(
                                "Bạn chưa tích chọn quyền truy cập Google Drive trên màn hình xác nhận Google. Vui lòng chọn lại và giữ tích chọn quyền Google Drive.",
                                false
                            )
                        }
                        else -> onNativeGoogleSignInSuccess(email, token)
                    }
                },
                onFailure = { err ->
                    onNativeGoogleSignInError(
                        NativeGoogleAuthHelper.formatAuthErrorMessage(err),
                        NativeGoogleAuthHelper.isConfigurationError(err)
                    )
                }
            )
            return@rememberLauncherForActivityResult
        }
        onNativeGoogleSignInError("Bạn đã hủy cấp quyền Google Drive.", false)
    }

    val authorizeSelectedGoogleAccount: (String) -> Unit = { email ->
        pendingGoogleEmail = email
        onSetAuthenticating(true)
        scope.launch {
            var launchedResolution = false
            try {
                NativeGoogleAuthHelper.authorizeDriveAccess(context, email).fold(
                    onSuccess = { authResult ->
                        val resolutionIntent = authResult.pendingIntent
                        when {
                            authResult.hasResolution() && resolutionIntent != null -> {
                                launchedResolution = true
                                googleAuthResolutionLauncher.launch(
                                    IntentSenderRequest.Builder(resolutionIntent.intentSender).build()
                                )
                            }
                            !authResult.accessToken.isNullOrBlank() -> {
                                val token = authResult.accessToken!!
                                if (!NativeGoogleAuthHelper.hasDriveScope(authResult)) {
                                    NativeGoogleAuthHelper.clearCachedToken(context, token)
                                    NativeGoogleAuthHelper.clearCredentialState(context)
                                    onNativeGoogleSignInError(
                                        "Tài khoản chưa cấp quyền Google Drive. Vui lòng chọn lại và tích chọn quyền Drive.",
                                        false
                                    )
                                } else {
                                    onNativeGoogleSignInSuccess(email, token)
                                }
                            }
                            else -> onNativeGoogleSignInError("Không nhận được quyền truy cập Google Drive.", false)
                        }
                    },
                    onFailure = { err ->
                        onNativeGoogleSignInError(
                            NativeGoogleAuthHelper.formatAuthErrorMessage(err),
                            NativeGoogleAuthHelper.isConfigurationError(err)
                        )
                    }
                )
            } catch (ce: CancellationException) {
                if (!launchedResolution) onSetAuthenticating(false)
                throw ce
            }
        }
    }

    val googleAccountPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK || result.data == null) {
            onSetAuthenticating(false)
            return@rememberLauncherForActivityResult
        }
        val email = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
        if (email.isNullOrBlank()) {
            onNativeGoogleSignInError("Không thể đọc email tài khoản Google đã chọn.", false)
            return@rememberLauncherForActivityResult
        }
        authorizeSelectedGoogleAccount(email)
    }

    val launchLegacyGoogleAccountPicker: () -> Unit = {
        runCatching {
            googleAccountPickerLauncher.launch(NativeGoogleAuthHelper.createChooseAccountIntent())
        }.onFailure { err ->
            onNativeGoogleSignInError(
                err.message ?: "Không thể mở danh sách tài khoản Google trên thiết bị.",
                false
            )
        }
    }

    val triggerGoogleDriveLogin: () -> Unit = {
        val webClientId = BuildConfig.GOOGLE_DRIVE_CLIENT_ID
        if (NativeGoogleAuthHelper.isValidGoogleWebClientId(webClientId)) {
            onSetAuthenticating(true)
            scope.launch {
                try {
                    NativeGoogleAuthHelper.signInWithGoogleCredentialManager(context, webClientId).fold(
                        onSuccess = { credential ->
                            val email = credential.id.trim()
                            if (email.isBlank()) {
                                onNativeGoogleSignInError("Không thể đọc email tài khoản Google đã chọn.", false)
                            } else {
                                authorizeSelectedGoogleAccount(email)
                            }
                        },
                        onFailure = { err ->
                            when {
                                NativeGoogleAuthHelper.isUserCancellation(err) -> {
                                    onSetAuthenticating(false)
                                }
                                NativeGoogleAuthHelper.shouldFallbackFromCredentialManager(err) -> {
                                    onSetAuthenticating(false)
                                    launchLegacyGoogleAccountPicker()
                                }
                                else -> {
                                    onNativeGoogleSignInError(
                                        NativeGoogleAuthHelper.formatAuthErrorMessage(err),
                                        NativeGoogleAuthHelper.isConfigurationError(err)
                                    )
                                }
                            }
                        }
                    )
                } catch (ce: CancellationException) {
                    onSetAuthenticating(false)
                    throw ce
                }
            }
        } else {
            launchLegacyGoogleAccountPicker()
        }
    }

    if (state.breadcrumbs.size > 1) {
        BackHandler { onNavigateUp() }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (state.accounts.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 520.dp)
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CloudLobbyIllustration(modifier = Modifier.size(210.dp))
                Spacer(modifier = Modifier.height(22.dp))
                Text(
                    text = "Nhấn \"+\" để chọn và đăng nhập Google Drive",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Normal,
                    textAlign = TextAlign.Center
                )

                if (state.isAuthenticating) {
                    Spacer(modifier = Modifier.height(20.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Đang hoàn tất xác thực...", style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = onCancelAuthentication) {
                            Text("Hủy")
                        }
                    }
                }

                if (!state.errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            FloatingActionButton(
                onClick = triggerGoogleDriveLogin,
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(24.dp)
                    .size(58.dp)
                    .testTag("cloud_drive_add_account_fab")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "Đăng nhập Google Drive",
                    modifier = Modifier.size(28.dp)
                )
            }
        } else {
            val activeAccount = state.activeAccount
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 840.dp)
                    .align(Alignment.TopCenter)
            ) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(state.accounts, key = { it.id }) { account ->
                        val selected = account.id == activeAccount?.id
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectAccount(account.id) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Cloud,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = account.email.ifBlank { account.displayName },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.testTag("cloud_account_chip_${account.provider.id}")
                        )
                    }
                    item(key = "add_account_chip") {
                        OutlinedButton(
                            onClick = triggerGoogleDriveLogin,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("cloud_add_another_account")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Thêm")
                        }
                    }
                }

                val activeUploads = state.uploadTasks.filter {
                    it.status == CloudUploadStatus.RUNNING || it.status == CloudUploadStatus.PAUSED
                }
                if (activeAccount != null) {
                    CloudAccountHeaderBar(
                        account = activeAccount,
                        viewMode = viewMode,
                        activeUploadCount = activeUploads.size,
                        activeUploadProgressPercent = if (activeUploads.isNotEmpty()) {
                            (activeUploads.map { it.progressFraction }.average() * 100.0).toInt().coerceIn(0, 100)
                        } else {
                            0
                        },
                        isUploadPanelMinimized = state.isUploadPanelMinimized,
                        onExpandUploads = { onSetUploadMinimized(false) },
                        onViewModeChange = { chosen ->
                            val targetPreset = when (chosen) {
                                CloudViewMode.LIST -> ViewPreset.MODERN_LIST
                                CloudViewMode.GRID -> ViewPreset.GALLERY_GRID
                                CloudViewMode.WATERFALL -> ViewPreset.WATERFALL
                            }
                            onSelectViewPreset(targetPreset)
                        },
                        onUpload = { uploadPickerLauncher.launch(arrayOf("*/*")) },
                        onNewFolder = { showCreateFolderDialog = true },
                        onToggleSearch = {
                            showSearchBar = !showSearchBar
                            if (!showSearchBar && state.searchQuery.isNotBlank()) {
                                onSearchQueryChange("")
                            }
                        },
                        onRefresh = onRefresh,
                        onDisconnect = { onDisconnectAccount(activeAccount.id) }
                    )
                }

                if (state.uploadTasks.isNotEmpty() && !state.isUploadPanelMinimized) {
                    CloudUploadQueuePanel(
                        tasks = state.uploadTasks,
                        onPause = onPauseUpload,
                        onResume = onResumeUpload,
                        onCancel = onCancelUpload,
                        onDismissTask = onDismissUploadTask,
                        onMinimize = { onSetUploadMinimized(true) }
                    )
                }

                if (state.downloadingItemId == null) {
                    val pending = state.pendingDownloads.firstOrNull { it.accountId == activeAccount?.id }
                    if (pending != null) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Chưa hoàn tất: ${pending.item.name}", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            TextButton(onClick = { onResumePendingDownload(pending.key) }) { Text("Tiếp tục") }
                            TextButton(onClick = { onDiscardPendingDownload(pending.key) }) { Text("Bỏ") }
                        }
                    }
                }

                if (showSearchBar) {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("Tìm kiếm trên ${activeAccount?.provider?.displayName ?: "Cloud"}...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (state.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Xóa tìm kiếm")
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .testTag("cloud_search_input")
                    )
                }

                val breadcrumbScrollState = rememberScrollState()
                LaunchedEffect(state.breadcrumbs.size) {
                    if (state.breadcrumbs.isNotEmpty()) {
                        breadcrumbScrollState.animateScrollTo(breadcrumbScrollState.maxValue)
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(breadcrumbScrollState)
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    state.breadcrumbs.forEachIndexed { index, crumb ->
                        if (index > 0) {
                            Icon(
                                imageVector = Icons.Filled.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        TextButton(
                            onClick = { onNavigateBreadcrumb(index) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text(
                                text = crumb.title,
                                fontWeight = if (index == state.breadcrumbs.lastIndex) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (state.isAuthenticating) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Text(
                                    text = "Đang xác thực tài khoản Cloud...",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            TextButton(onClick = onCancelAuthentication) {
                                Text("Hủy")
                            }
                        }
                    }
                }

                if (!state.operationMessage.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Text(
                                    text = state.operationMessage,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (state.downloadingItemId != null) {
                                val progress = state.downloadProgress
                                if (progress != null) {
                                    LinearProgressIndicator(
                                        progress = { progress.coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                            }
                        }
                    }
                }

                if (!state.errorMessage.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                HorizontalDivider()

                if (state.isLoading) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (state.items.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (state.searchQuery.isNotBlank()) {
                                "Không tìm thấy tệp khớp với \"${state.searchQuery}\"."
                            } else {
                                "Thư mục đám mây đang trống."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    val openItemInBrowser: (CloudFileItem) -> Unit = { target ->
                        target.webUrl?.takeIf { it.isNotBlank() }?.let { url ->
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }.onFailure {
                                Toast.makeText(context, "Không mở được liên kết trên thiết bị.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    val hasMore = !state.nextPageToken.isNullOrBlank()
                    val loadMoreTrigger: (Int, Int) -> Unit = { lastVisibleIndex, totalCount ->
                        if (hasMore && !state.isLoadingMore && totalCount > 0 && lastVisibleIndex >= totalCount - 8) {
                            onLoadMore()
                        }
                    }

                    when (viewMode) {
                        CloudViewMode.LIST -> {
                            val listState = rememberLazyListState()
                            LaunchedEffect(listState, sortedItems.size, hasMore, state.isLoadingMore) {
                                snapshotFlow {
                                    listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                                }.distinctUntilChanged().collect { lastVisible ->
                                    loadMoreTrigger(lastVisible, sortedItems.size)
                                }
                            }
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cloud_list_view"),
                                contentPadding = PaddingValues(bottom = 84.dp)
                            ) {
                                items(sortedItems, key = { it.id }) { item ->
                                    CloudFileRow(
                                        item = item,
                                        accessToken = state.activeAccessToken,
                                        onClick = {
                                            if (item.effectiveIsFolder) onOpenFolder(item) else itemToPreview = item
                                        },
                                        onPreview = { itemToPreview = item },
                                        onOpenInBrowser = { openItemInBrowser(item) },
                                        onDownload = { onDownloadFile(item) },
                                        onOpenLocation = if (state.searchQuery.isNotBlank()) {
                                            { onOpenLocation(item) }
                                        } else null,
                                        onRename = { itemToRename = item },
                                        onDelete = { itemToDelete = item }
                                    )
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                        modifier = Modifier.padding(start = 70.dp)
                                    )
                                }
                                if (hasMore || state.isLoadingMore) {
                                    item(key = "cloud_list_load_more") {
                                        CloudLoadMoreFooter(
                                            isLoadingMore = state.isLoadingMore,
                                            onLoadMore = onLoadMore
                                        )
                                    }
                                }
                            }
                        }

                        CloudViewMode.GRID -> {
                            val folders = remember(sortedItems) { sortedItems.filter { it.effectiveIsFolder } }
                            val files = remember(sortedItems) { sortedItems.filterNot { it.effectiveIsFolder } }
                            val gridState = rememberLazyGridState()
                            LaunchedEffect(gridState, sortedItems.size, hasMore, state.isLoadingMore) {
                                snapshotFlow {
                                    gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                                }.distinctUntilChanged().collect { lastVisible ->
                                    loadMoreTrigger(lastVisible, gridState.layoutInfo.totalItemsCount)
                                }
                            }
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Adaptive(minSize = gridMinCellSize),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .testTag("cloud_grid_view"),
                                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 84.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                gridItems(folders, key = { it.id }) { folder ->
                                    CloudMediaCard(
                                        item = folder,
                                        accessToken = state.activeAccessToken,
                                        waterfall = false,
                                        onClick = { onOpenFolder(folder) },
                                        onPreview = { itemToPreview = folder },
                                        onOpenInBrowser = { openItemInBrowser(folder) },
                                        onDownload = { onDownloadFile(folder) },
                                        onOpenLocation = if (state.searchQuery.isNotBlank()) {
                                            { onOpenLocation(folder) }
                                        } else null,
                                        onRename = { itemToRename = folder },
                                        onDelete = { itemToDelete = folder }
                                    )
                                }
                                if (folders.isNotEmpty() && files.isNotEmpty()) {
                                    item(span = { GridItemSpan(maxLineSpan) }, key = "grid_media_divider") {
                                        Spacer(modifier = Modifier.height(2.dp))
                                    }
                                }
                                gridItems(files, key = { it.id }) { file ->
                                    CloudMediaCard(
                                        item = file,
                                        accessToken = state.activeAccessToken,
                                        waterfall = false,
                                        onClick = { itemToPreview = file },
                                        onPreview = { itemToPreview = file },
                                        onOpenInBrowser = { openItemInBrowser(file) },
                                        onDownload = { onDownloadFile(file) },
                                        onOpenLocation = if (state.searchQuery.isNotBlank()) {
                                            { onOpenLocation(file) }
                                        } else null,
                                        onRename = { itemToRename = file },
                                        onDelete = { itemToDelete = file }
                                    )
                                }
                                if (hasMore || state.isLoadingMore) {
                                    item(span = { GridItemSpan(maxLineSpan) }, key = "cloud_grid_load_more") {
                                        CloudLoadMoreFooter(
                                            isLoadingMore = state.isLoadingMore,
                                            onLoadMore = onLoadMore
                                        )
                                    }
                                }
                            }
                        }

                        CloudViewMode.WATERFALL -> {
                            val folders = remember(sortedItems) { sortedItems.filter { it.effectiveIsFolder } }
                            val files = remember(sortedItems) { sortedItems.filterNot { it.effectiveIsFolder } }
                            val staggeredState = rememberLazyStaggeredGridState()
                            LaunchedEffect(staggeredState, sortedItems.size, hasMore, state.isLoadingMore) {
                                snapshotFlow {
                                    staggeredState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                                }.distinctUntilChanged().collect { lastVisible ->
                                    loadMoreTrigger(lastVisible, staggeredState.layoutInfo.totalItemsCount)
                                }
                            }
                            LazyVerticalStaggeredGrid(
                                state = staggeredState,
                                columns = StaggeredGridCells.Adaptive(minSize = 148.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .testTag("cloud_waterfall_view"),
                                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 84.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalItemSpacing = 8.dp
                            ) {
                                staggeredItems(folders, key = { it.id }) { folder ->
                                    CloudMediaCard(
                                        item = folder,
                                        accessToken = state.activeAccessToken,
                                        waterfall = true,
                                        onClick = { onOpenFolder(folder) },
                                        onPreview = { itemToPreview = folder },
                                        onOpenInBrowser = { openItemInBrowser(folder) },
                                        onDownload = { onDownloadFile(folder) },
                                        onOpenLocation = if (state.searchQuery.isNotBlank()) {
                                            { onOpenLocation(folder) }
                                        } else null,
                                        onRename = { itemToRename = folder },
                                        onDelete = { itemToDelete = folder }
                                    )
                                }
                                if (folders.isNotEmpty() && files.isNotEmpty()) {
                                    item(span = StaggeredGridItemSpan.FullLine, key = "waterfall_media_divider") {
                                        Spacer(modifier = Modifier.height(2.dp))
                                    }
                                }
                                staggeredItems(files, key = { it.id }) { file ->
                                    CloudMediaCard(
                                        item = file,
                                        accessToken = state.activeAccessToken,
                                        waterfall = true,
                                        onClick = { itemToPreview = file },
                                        onPreview = { itemToPreview = file },
                                        onOpenInBrowser = { openItemInBrowser(file) },
                                        onDownload = { onDownloadFile(file) },
                                        onOpenLocation = if (state.searchQuery.isNotBlank()) {
                                            { onOpenLocation(file) }
                                        } else null,
                                        onRename = { itemToRename = file },
                                        onDelete = { itemToDelete = file }
                                    )
                                }
                                if (hasMore || state.isLoadingMore) {
                                    item(span = StaggeredGridItemSpan.FullLine, key = "cloud_waterfall_load_more") {
                                        CloudLoadMoreFooter(
                                            isLoadingMore = state.isLoadingMore,
                                            onLoadMore = onLoadMore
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

    state.setupGuidanceProvider?.let { provider ->
        CloudSetupGuidanceDialog(provider = provider, onDismiss = onDismissSetupGuidance)
    }

    if (state.showGoogleSha1Dialog) {
        GoogleDriveSha1Dialog(onDismiss = onDismissGoogleSha1Dialog)
    }

    if (showCreateFolderDialog) {
        CloudCreateFolderDialog(
            onDismiss = { showCreateFolderDialog = false },
            onConfirm = { name ->
                onCreateFolder(name)
                showCreateFolderDialog = false
            }
        )
    }

    itemToRename?.let { target ->
        CloudRenameDialog(
            target = target,
            onDismiss = { itemToRename = null },
            onConfirm = { newName ->
                onRenameFile(target, newName)
                itemToRename = null
            }
        )
    }

    itemToDelete?.let { target ->
        CloudDeleteConfirmDialog(
            target = target,
            onDismiss = { itemToDelete = null },
            onConfirm = {
                onDeleteFile(target)
                itemToDelete = null
            }
        )
    }

    itemToPreview?.let { target ->
        val previewableItems = remember(sortedItems, target.id) {
            val nonFolders = sortedItems.filterNot { it.effectiveIsFolder }
            if (nonFolders.any { it.id == target.id }) nonFolders else listOf(target)
        }
        val startIndex = remember(previewableItems, target.id) {
            previewableItems.indexOfFirst { it.id == target.id }.coerceAtLeast(0)
        }
        CloudOnlinePreviewDialog(
            items = previewableItems,
            initialIndex = startIndex,
            accessToken = state.activeAccessToken,
            hasMorePages = !state.nextPageToken.isNullOrBlank(),
            isLoadingMore = state.isLoadingMore,
            operationMessage = state.operationMessage,
            downloadingItemId = state.downloadingItemId,
            downloadProgress = state.downloadProgress,
            errorMessage = state.errorMessage,
            onRequestMoreItems = onLoadMore,
            onLoadTextPreview = onLoadTextPreview,
            onDownload = { onDownloadFile(it) },
            onDismiss = { itemToPreview = null }
        )
    }
}
