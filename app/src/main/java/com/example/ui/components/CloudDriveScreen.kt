package com.example.ui.components

import android.accounts.AccountManager
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items as staggeredItems
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.automirrored.filled.ViewQuilt
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.cloud.CloudAccount
import com.example.cloud.CloudDriveUiState
import com.example.cloud.CloudFileItem
import com.example.cloud.CloudProvider
import com.example.cloud.CloudUploadStatus
import com.example.cloud.CloudUploadTask
import com.example.cloud.NativeGoogleAuthHelper
import com.example.model.SortDirection
import com.example.model.SortOption
import com.example.model.ViewPreset
import com.example.util.Formatters
import com.google.android.gms.auth.api.identity.Identity
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.util.Locale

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
    modifier: Modifier = Modifier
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
        // Always attempt to parse AuthorizationResult when data is present, because Google Play
        // services may return ApiException error details (e.g., DEVELOPER_ERROR / 12500) even when
        // resultCode != Activity.RESULT_OK.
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
            } catch (ce: kotlinx.coroutines.CancellationException) {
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
                } catch (ce: kotlinx.coroutines.CancellationException) {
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
            // Minimal empty lobby matching example 2: airy cloud illustration + caption + '+' FAB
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
                // Account Switcher Strip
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
                            modifier = Modifier.testTag("cloud_add_another_account")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Thêm")
                        }
                    }
                }

                // Quota + Actions Header Card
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

                // Breadcrumbs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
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
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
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

                // File List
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

    // Setup Guidance Dialog when Client ID placeholder isn't configured in Secrets panel yet
    state.setupGuidanceProvider?.let { provider ->
        AlertDialog(
            onDismissRequest = onDismissSetupGuidance,
            title = { Text("Cần cấu hình OAuth cho ${provider.displayName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Để đăng nhập tài khoản ${provider.displayName}, hãy mở mục Secrets trong AI Studio và thêm khóa sau:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "GOOGLE_DRIVE_CLIENT_ID",
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Giá trị: Web Client ID dạng ...apps.googleusercontent.com",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Redirect URI (dán trên Google Cloud Console, KHÔNG dán vào Secrets): ${provider.redirectUri}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = "Hãy tạo Web Client ID và Android OAuth Client ID (kèm Package Name + SHA-1) trong cùng dự án Google Cloud Console và bật Google Drive API.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = onDismissSetupGuidance) { Text("Đã hiểu") }
            }
        )
    }

    // Native Google Drive SHA-1 Registration Guidance Dialog
    if (state.showGoogleSha1Dialog) {
        val pkgName = context.packageName
        val sha1 = remember(pkgName) {
            NativeGoogleAuthHelper.getCurrentAppSha1(context)
                ?: "Không đọc được SHA-1 trên thiết bị này"
        }
        AlertDialog(
            onDismissRequest = onDismissGoogleSha1Dialog,
            title = { Text("Đăng ký APK trên Google Cloud") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Để hộp thoại chọn tài khoản Google hoạt động trực tiếp trên APK, hãy vào Google Cloud Console → Clients → Create client → Android và dán 2 thông tin sau:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    CopyableInfoBox(
                        label = "Package name",
                        value = pkgName,
                        onCopy = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Package name", pkgName))
                            Toast.makeText(context, "Đã sao chép Package name", Toast.LENGTH_SHORT).show()
                        }
                    )
                    CopyableInfoBox(
                        label = "SHA-1 fingerprint",
                        value = sha1,
                        onCopy = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("SHA-1", sha1))
                            Toast.makeText(context, "Đã sao chép SHA-1", Toast.LENGTH_SHORT).show()
                        }
                    )
                    Text(
                        text = "Tạo trong cùng dự án Google Cloud chứa Web Client ID (GOOGLE_DRIVE_CLIENT_ID) và nhớ bật Google Drive API. Lưu ý: bản debug và bản release có SHA-1 khác nhau — hãy dùng đúng mã hiển thị ở trên.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = onDismissGoogleSha1Dialog) { Text("Đã hiểu") }
            }
        )
    }

    // Create Folder Dialog
    if (showCreateFolderDialog) {
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            title = { Text("Tạo thư mục trên Cloud") },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text("Tên thư mục") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = folderName.trim().isNotEmpty(),
                    onClick = {
                        onCreateFolder(folderName.trim())
                        showCreateFolderDialog = false
                    }
                ) { Text("Tạo") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFolderDialog = false }) { Text("Hủy") }
            }
        )
    }

    // Rename Dialog
    itemToRename?.let { target ->
        var newName by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { itemToRename = null },
            title = { Text("Đổi tên trên Cloud") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Tên mới") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = newName.trim().isNotEmpty() && newName.trim() != target.name,
                    onClick = {
                        onRenameFile(target, newName.trim())
                        itemToRename = null
                    }
                ) { Text("Lưu") }
            },
            dismissButton = {
                TextButton(onClick = { itemToRename = null }) { Text("Hủy") }
            }
        )
    }

    // Delete Confirmation Dialog
    itemToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            title = { Text("Xóa trên Cloud Drive?") },
            text = { Text("Bạn có chắc muốn xóa \"${target.name}\" khỏi ${target.provider.displayName}?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteFile(target)
                        itemToDelete = null
                    }
                ) { Text("Xóa") }
            },
            dismissButton = {
                TextButton(onClick = { itemToDelete = null }) { Text("Hủy") }
            }
        )
    }

    // Online File Preview Dialog (swipeable pager + progressive streaming + pinch-to-zoom)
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
            onDownload = {
                onDownloadFile(it)
            },
            onDismiss = { itemToPreview = null }
        )
    }
}

private fun sortCloudItems(
    items: List<CloudFileItem>,
    sortOption: SortOption,
    sortDirection: SortDirection
): List<CloudFileItem> {
    if (items.size <= 1) return items
    val dir = if (sortDirection == SortDirection.ASCENDING) 1 else -1
    val comparator = Comparator<CloudFileItem> { a, b ->
        if (a.effectiveIsFolder != b.effectiveIsFolder) {
            return@Comparator if (a.effectiveIsFolder) -1 else 1
        }
        val cmp = when (sortOption) {
            SortOption.NAME -> a.name.lowercase(Locale.getDefault())
                .compareTo(b.name.lowercase(Locale.getDefault()))
            SortOption.SIZE -> a.sizeBytes.compareTo(b.sizeBytes)
            SortOption.DATE -> a.lastModifiedMillis.compareTo(b.lastModifiedMillis)
            SortOption.TYPE -> {
                val extA = a.name.substringAfterLast('.', "").lowercase(Locale.getDefault())
                val extB = b.name.substringAfterLast('.', "").lowercase(Locale.getDefault())
                val extCmp = extA.compareTo(extB)
                if (extCmp != 0) extCmp else a.name.lowercase(Locale.getDefault())
                    .compareTo(b.name.lowercase(Locale.getDefault()))
            }
        }
        cmp * dir
    }
    return items.sortedWith(comparator)
}

@Composable
private fun CloudLoadMoreFooter(
    isLoadingMore: Boolean,
    onLoadMore: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isLoadingMore) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(
                    text = "Đang tải thêm...",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            OutlinedButton(onClick = onLoadMore) {
                Text("Tải thêm tệp")
            }
        }
    }
}

@Composable
private fun CloudUploadQueuePanel(
    tasks: List<CloudUploadTask>,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onCancel: (String) -> Unit,
    onDismissTask: (String) -> Unit,
    onMinimize: () -> Unit
) {
    val activeCount = tasks.count {
        it.status == CloudUploadStatus.RUNNING || it.status == CloudUploadStatus.PAUSED
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .testTag("cloud_upload_queue_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.CloudUpload,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (activeCount > 0) "Tiến trình tải lên ($activeCount)" else "Hoàn tất tải lên",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onMinimize,
                    modifier = Modifier.testTag("cloud_upload_hide_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Ẩn chạy ngầm")
                }
            }

            tasks.forEach { task ->
                val pct = (task.progressFraction * 100f).toInt().coerceIn(0, 100)
                val sizeInfo = if (task.totalBytes > 0L) {
                    "${Formatters.formatFileSize(task.uploadedBytes)} / ${Formatters.formatFileSize(task.totalBytes)}"
                } else {
                    Formatters.formatFileSize(task.uploadedBytes)
                }
                val statusLabel = when (task.status) {
                    CloudUploadStatus.RUNNING -> "Đang tải lên • $pct%"
                    CloudUploadStatus.PAUSED -> "Đã tạm dừng • $pct%"
                    CloudUploadStatus.COMPLETED -> "Hoàn tất"
                    CloudUploadStatus.FAILED -> task.errorMessage ?: "Thất bại"
                    CloudUploadStatus.CANCELLED -> "Đã hủy"
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = task.fileName,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$statusLabel • $sizeInfo",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (task.status == CloudUploadStatus.FAILED) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        when (task.status) {
                            CloudUploadStatus.RUNNING -> {
                                IconButton(
                                    onClick = { onPause(task.id) },
                                    modifier = Modifier.testTag("cloud_upload_pause_${task.id}")
                                ) {
                                    Icon(Icons.Filled.Pause, contentDescription = "Tạm dừng tải lên")
                                }
                                IconButton(
                                    onClick = { onCancel(task.id) },
                                    modifier = Modifier.testTag("cloud_upload_cancel_${task.id}")
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Hủy tải lên")
                                }
                            }
                            CloudUploadStatus.PAUSED -> {
                                IconButton(
                                    onClick = { onResume(task.id) },
                                    modifier = Modifier.testTag("cloud_upload_resume_${task.id}")
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = "Tiếp tục tải lên")
                                }
                                IconButton(
                                    onClick = { onCancel(task.id) },
                                    modifier = Modifier.testTag("cloud_upload_cancel_${task.id}")
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Hủy tải lên")
                                }
                            }
                            CloudUploadStatus.FAILED -> {
                                IconButton(
                                    onClick = { onResume(task.id) },
                                    modifier = Modifier.testTag("cloud_upload_retry_${task.id}")
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = "Thử lại tải lên")
                                }
                                IconButton(
                                    onClick = { onDismissTask(task.id) },
                                    modifier = Modifier.testTag("cloud_upload_dismiss_${task.id}")
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Đóng")
                                }
                            }
                            CloudUploadStatus.COMPLETED,
                            CloudUploadStatus.CANCELLED -> {
                                IconButton(
                                    onClick = { onDismissTask(task.id) },
                                    modifier = Modifier.testTag("cloud_upload_dismiss_${task.id}")
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Đóng")
                                }
                            }
                        }
                    }
                    LinearProgressIndicator(
                        progress = { task.progressFraction.coerceIn(0f, 1f) },
                        strokeCap = StrokeCap.Round,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CloudLobbyIllustration(modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val surfaceGlow = MaterialTheme.colorScheme.primaryContainer
    val bgTint = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // Outer soft halo
            drawCircle(
                color = surfaceGlow.copy(alpha = 0.28f),
                radius = w * 0.44f,
                center = Offset(w * 0.5f, h * 0.52f)
            )
            // Floating subtle dots
            drawCircle(bgTint.copy(alpha = 0.65f), radius = w * 0.025f, center = Offset(w * 0.14f, h * 0.42f))
            drawCircle(bgTint.copy(alpha = 0.5f), radius = w * 0.018f, center = Offset(w * 0.86f, h * 0.34f))
            drawCircle(surfaceGlow.copy(alpha = 0.45f), radius = w * 0.022f, center = Offset(w * 0.22f, h * 0.72f))
            drawCircle(surfaceGlow.copy(alpha = 0.35f), radius = w * 0.012f, center = Offset(w * 0.24f, h * 0.18f))

            // Back cloud silhouette
            drawCircle(surfaceGlow.copy(alpha = 0.55f), radius = w * 0.16f, center = Offset(w * 0.32f, h * 0.40f))
            drawCircle(surfaceGlow.copy(alpha = 0.55f), radius = w * 0.18f, center = Offset(w * 0.66f, h * 0.46f))

            // Document card in center
            val docW = w * 0.40f
            val docH = h * 0.48f
            val docLeft = (w - docW) / 2f
            val docTop = h * 0.26f
            drawRoundRect(
                color = surfaceGlow.copy(alpha = 0.72f),
                topLeft = Offset(docLeft, docTop),
                size = Size(docW, docH),
                cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
            )
            drawRoundRect(
                color = accent.copy(alpha = 0.32f),
                topLeft = Offset(docLeft, docTop),
                size = Size(docW, docH),
                cornerRadius = CornerRadius(w * 0.03f, w * 0.03f),
                style = Stroke(width = w * 0.008f)
            )
            // Tiny text lines inside doc
            drawLine(
                color = accent.copy(alpha = 0.22f),
                start = Offset(docLeft + docW * 0.18f, docTop + docH * 0.18f),
                end = Offset(docLeft + docW * 0.56f, docTop + docH * 0.18f),
                strokeWidth = w * 0.012f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = accent.copy(alpha = 0.18f),
                start = Offset(docLeft + docW * 0.18f, docTop + docH * 0.26f),
                end = Offset(docLeft + docW * 0.46f, docTop + docH * 0.26f),
                strokeWidth = w * 0.010f,
                cap = StrokeCap.Round
            )

            // Front overlapping cloud puffs
            drawCircle(surfaceGlow.copy(alpha = 0.88f), radius = w * 0.11f, center = Offset(w * 0.30f, h * 0.56f))
            drawCircle(surfaceGlow.copy(alpha = 0.88f), radius = w * 0.09f, center = Offset(w * 0.68f, h * 0.62f))
            drawRoundRect(
                color = surfaceGlow.copy(alpha = 0.88f),
                topLeft = Offset(w * 0.26f, h * 0.52f),
                size = Size(w * 0.48f, h * 0.18f),
                cornerRadius = CornerRadius(w * 0.09f, w * 0.09f)
            )

            // Central upload badge circle
            val cx = w * 0.5f
            val cy = h * 0.53f
            drawCircle(
                color = accent.copy(alpha = 0.28f),
                radius = w * 0.135f,
                center = Offset(cx, cy)
            )
            drawCircle(
                color = accent.copy(alpha = 0.52f),
                radius = w * 0.135f,
                center = Offset(cx, cy),
                style = Stroke(width = w * 0.010f)
            )
            // Crisp upward arrow
            val arrowPath = Path().apply {
                moveTo(cx, cy - w * 0.07f)
                lineTo(cx - w * 0.06f, cy - w * 0.005f)
                lineTo(cx - w * 0.022f, cy - w * 0.005f)
                lineTo(cx - w * 0.022f, cy + w * 0.068f)
                lineTo(cx + w * 0.022f, cy + w * 0.068f)
                lineTo(cx + w * 0.022f, cy - w * 0.005f)
                lineTo(cx + w * 0.06f, cy - w * 0.005f)
                close()
            }
            drawPath(arrowPath, color = accent.copy(alpha = 0.92f))
        }
    }
}

@Composable
private fun CloudAccountHeaderBar(
    account: CloudAccount,
    viewMode: CloudViewMode,
    activeUploadCount: Int,
    activeUploadProgressPercent: Int,
    isUploadPanelMinimized: Boolean,
    onExpandUploads: () -> Unit,
    onViewModeChange: (CloudViewMode) -> Unit,
    onUpload: () -> Unit,
    onNewFolder: () -> Unit,
    onToggleSearch: () -> Unit,
    onRefresh: () -> Unit,
    onDisconnect: () -> Unit
) {
    var viewMenuExpanded by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = account.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (account.totalBytes > 0L) {
                        Text(
                            text = "${Formatters.formatFileSize(account.usedBytes)} / ${Formatters.formatFileSize(account.totalBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (activeUploadCount > 0 && isUploadPanelMinimized) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .clickable(onClick = onExpandUploads)
                            .testTag("cloud_upload_minimized_pill")
                    ) {
                        Text(
                            text = "↑ $activeUploadCount • $activeUploadProgressPercent%",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            if (account.totalBytes > 0L) {
                val fraction = (account.usedBytes.toFloat() / account.totalBytes.toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { fraction },
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box {
                    IconButton(
                        onClick = { viewMenuExpanded = true },
                        modifier = Modifier.testTag("cloud_view_mode_button")
                    ) {
                        Icon(
                            imageVector = when (viewMode) {
                                CloudViewMode.LIST -> Icons.AutoMirrored.Filled.ViewList
                                CloudViewMode.GRID -> Icons.Filled.GridView
                                CloudViewMode.WATERFALL -> Icons.AutoMirrored.Filled.ViewQuilt
                            },
                            contentDescription = "Đổi kiểu xem Cloud"
                        )
                    }
                    DropdownMenu(
                        expanded = viewMenuExpanded,
                        onDismissRequest = { viewMenuExpanded = false }
                    ) {
                        CloudViewMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = { Text(mode.label) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = when (mode) {
                                            CloudViewMode.LIST -> Icons.AutoMirrored.Filled.ViewList
                                            CloudViewMode.GRID -> Icons.Filled.GridView
                                            CloudViewMode.WATERFALL -> Icons.AutoMirrored.Filled.ViewQuilt
                                        },
                                        contentDescription = null
                                    )
                                },
                                trailingIcon = if (mode == viewMode) {
                                    { Icon(Icons.Filled.Check, contentDescription = null) }
                                } else {
                                    null
                                },
                                onClick = {
                                    viewMenuExpanded = false
                                    onViewModeChange(mode)
                                },
                                modifier = Modifier.testTag("cloud_view_mode_${mode.name.lowercase()}")
                            )
                        }
                    }
                }
                IconButton(onClick = onUpload, modifier = Modifier.testTag("cloud_upload_button")) {
                    Icon(Icons.Filled.CloudUpload, contentDescription = "Tải tệp lên")
                }
                IconButton(onClick = onNewFolder, modifier = Modifier.testTag("cloud_new_folder_button")) {
                    Icon(Icons.Filled.CreateNewFolder, contentDescription = "Tạo thư mục")
                }
                IconButton(onClick = onToggleSearch, modifier = Modifier.testTag("cloud_search_toggle_button")) {
                    Icon(Icons.Filled.Search, contentDescription = "Tìm kiếm Cloud")
                }
                IconButton(onClick = onRefresh, modifier = Modifier.testTag("cloud_refresh_button")) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Làm mới Cloud")
                }
                IconButton(onClick = onDisconnect, modifier = Modifier.testTag("cloud_disconnect_button")) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Đăng xuất Cloud")
                }
            }
        }
    }
}

@Composable
private fun CloudFileRow(
    item: CloudFileItem,
    accessToken: String?,
    onClick: () -> Unit,
    onPreview: () -> Unit,
    onOpenInBrowser: () -> Unit,
    onDownload: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("cloud_file_row_${item.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CloudItemThumbnail(
            item = item,
            accessToken = accessToken
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val meta = buildList {
                if (item.isShortcut) add("Lối tắt")
                if (!item.effectiveIsFolder && item.sizeBytes > 0L) add(Formatters.formatFileSize(item.sizeBytes))
                if (item.lastModifiedMillis > 0L) add(Formatters.formatDateTime(item.lastModifiedMillis))
                if (item.effectiveIsFolder) add("Thư mục")
            }.joinToString(" • ")
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(Icons.Filled.MoreVert, contentDescription = "Tùy chọn tệp Cloud")
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                if (!item.effectiveIsFolder) {
                    DropdownMenuItem(
                        text = { Text("Xem trực tuyến") },
                        leadingIcon = { Icon(Icons.Filled.Visibility, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onPreview()
                        }
                    )
                    if (!item.webUrl.isNullOrBlank()) {
                        DropdownMenuItem(
                            text = { Text("Mở trên Google Drive") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onOpenInBrowser()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Tải xuống điện thoại") },
                        leadingIcon = { Icon(Icons.Filled.CloudDownload, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onDownload()
                        }
                    )
                }
                DropdownMenuItem(
                    text = { Text("Đổi tên") },
                    leadingIcon = { Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onRename()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Xóa") },
                    leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    }
                )
            }
        }
    }
}

@Composable
private fun CopyableInfoBox(
    label: String,
    value: String,
    onCopy: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onCopy) {
                Icon(Icons.Filled.ContentCopy, contentDescription = "Sao chép $label")
            }
        }
    }
}
