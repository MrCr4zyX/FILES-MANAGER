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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.cloud.CloudAccount
import com.example.cloud.CloudDriveUiState
import com.example.cloud.CloudFileItem
import com.example.cloud.CloudProvider
import com.example.cloud.NativeGoogleAuthHelper
import com.example.util.Formatters
import com.google.android.gms.auth.api.identity.Identity
import kotlinx.coroutines.launch

@Composable
fun CloudDriveScreen(
    state: CloudDriveUiState,
    isGoogleConfigured: Boolean,
    isOneDriveConfigured: Boolean,
    onConnectProvider: (CloudProvider, (String) -> Unit) -> Unit,
    onSelectAccount: (String) -> Unit,
    onDisconnectAccount: (String) -> Unit,
    onRefresh: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onOpenFolder: (CloudFileItem) -> Unit,
    onNavigateBreadcrumb: (Int) -> Unit,
    onNavigateUp: () -> Unit,
    onCreateFolder: (String) -> Unit,
    onUploadUri: (Uri) -> Unit,
    onDownloadFile: (CloudFileItem) -> Unit,
    onRenameFile: (CloudFileItem, String) -> Unit,
    onDeleteFile: (CloudFileItem) -> Unit,
    onNativeGoogleSignInSuccess: (String, String) -> Unit = { _, _ -> },
    onNativeGoogleSignInError: (String, Boolean) -> Unit = { _, _ -> },
    onSetAuthenticating: (Boolean) -> Unit = {},
    onDismissGoogleSha1Dialog: () -> Unit = {},
    onDismissSetupGuidance: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showAddProviderDialog by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var itemToRename by remember { mutableStateOf<CloudFileItem?>(null) }
    var itemToDelete by remember { mutableStateOf<CloudFileItem?>(null) }
    var showSearchBar by remember { mutableStateOf(false) }
    var pendingGoogleEmail by rememberSaveable { mutableStateOf<String?>(null) }

    val uploadPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onUploadUri(uri)
        }
    }

    val googleAuthResolutionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        val email = pendingGoogleEmail.orEmpty()
        if (activityResult.resultCode != Activity.RESULT_OK || activityResult.data == null) {
            onNativeGoogleSignInError("Bạn đã hủy cấp quyền Google Drive.", false)
            return@rememberLauncherForActivityResult
        }
        runCatching {
            Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(activityResult.data)
        }.fold(
            onSuccess = { authResult ->
                val token = authResult.accessToken
                if (!token.isNullOrBlank()) {
                    onNativeGoogleSignInSuccess(email, token)
                } else {
                    onNativeGoogleSignInError("Không nhận được mã truy cập Google Drive.", false)
                }
            },
            onFailure = { err ->
                onNativeGoogleSignInError(
                    NativeGoogleAuthHelper.formatAuthErrorMessage(err),
                    NativeGoogleAuthHelper.isConfigurationError(err)
                )
            }
        )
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
        pendingGoogleEmail = email
        onSetAuthenticating(true)
        scope.launch {
            NativeGoogleAuthHelper.authorizeDriveAccess(context, email).fold(
                onSuccess = { authResult ->
                    val resolutionIntent = authResult.pendingIntent
                    if (authResult.hasResolution() && resolutionIntent != null) {
                        googleAuthResolutionLauncher.launch(
                            IntentSenderRequest.Builder(resolutionIntent.intentSender).build()
                        )
                    } else if (!authResult.accessToken.isNullOrBlank()) {
                        onNativeGoogleSignInSuccess(email, authResult.accessToken!!)
                    } else {
                        onNativeGoogleSignInError("Không nhận được quyền truy cập Google Drive.", false)
                    }
                },
                onFailure = { err ->
                    onNativeGoogleSignInError(
                        NativeGoogleAuthHelper.formatAuthErrorMessage(err),
                        NativeGoogleAuthHelper.isConfigurationError(err)
                    )
                }
            )
        }
    }

    val openBrowserForOAuth: (String) -> Unit = { authUrl ->
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(authUrl))
            context.startActivity(intent)
        }
    }

    val triggerProviderLogin: (CloudProvider) -> Unit = { provider ->
        if (provider == CloudProvider.GOOGLE_DRIVE) {
            runCatching {
                googleAccountPickerLauncher.launch(NativeGoogleAuthHelper.createChooseAccountIntent())
            }.onFailure { err ->
                onNativeGoogleSignInError(
                    err.message ?: "Không thể mở danh sách tài khoản Google trên thiết bị.",
                    false
                )
            }
        } else {
            onConnectProvider(provider, openBrowserForOAuth)
        }
    }

    if (state.breadcrumbs.size > 1) {
        BackHandler { onNavigateUp() }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (state.accounts.isEmpty()) {
            // Empty state matching reference design ("Nhấn '+' để chọn và đăng nhập Cloud Drive")
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.size(128.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.CloudUpload,
                            contentDescription = "Cloud Drive",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(64.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = "Nhấn \"+\" để chọn và đăng nhập Cloud Drive",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Kết nối trực tiếp Google Drive và Microsoft OneDrive để duyệt, tải xuống và tải lên tệp ngay trong PRO Files.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(20.dp))

                // Quick provider cards
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CloudProviderQuickCard(
                        provider = CloudProvider.GOOGLE_DRIVE,
                        isConfigured = isGoogleConfigured,
                        onClick = { triggerProviderLogin(CloudProvider.GOOGLE_DRIVE) }
                    )
                    CloudProviderQuickCard(
                        provider = CloudProvider.ONEDRIVE,
                        isConfigured = isOneDriveConfigured,
                        onClick = { triggerProviderLogin(CloudProvider.ONEDRIVE) }
                    )
                }

                if (state.isAuthenticating) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Đang hoàn tất xác thực OAuth...", style = MaterialTheme.typography.bodySmall)
                    }
                }

                if (!state.errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(14.dp))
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
                onClick = { showAddProviderDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
                    .testTag("cloud_drive_add_account_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Thêm tài khoản Cloud Drive")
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
                                    imageVector = if (account.provider == CloudProvider.GOOGLE_DRIVE) {
                                        Icons.Filled.Cloud
                                    } else {
                                        Icons.Filled.CloudQueue
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = "${account.provider.displayName}: ${account.email.ifBlank { account.displayName }}",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.testTag("cloud_account_chip_${account.provider.id}")
                        )
                    }
                    item(key = "add_account_chip") {
                        OutlinedButton(
                            onClick = { showAddProviderDialog = true },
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
                if (activeAccount != null) {
                    CloudAccountHeaderBar(
                        account = activeAccount,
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

                if (!state.operationMessage.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text(
                                text = state.operationMessage,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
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
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 84.dp)
                    ) {
                        items(state.items, key = { it.id }) { item ->
                            CloudFileRow(
                                item = item,
                                onClick = {
                                    if (item.isFolder) onOpenFolder(item) else onDownloadFile(item)
                                },
                                onDownload = { onDownloadFile(item) },
                                onRename = { itemToRename = item },
                                onDelete = { itemToDelete = item }
                            )
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                modifier = Modifier.padding(start = 64.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Add Cloud Provider Dialog
    if (showAddProviderDialog) {
        AlertDialog(
            onDismissRequest = { showAddProviderDialog = false },
            title = { Text("Chọn dịch vụ Cloud Drive") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CloudProviderQuickCard(
                        provider = CloudProvider.GOOGLE_DRIVE,
                        isConfigured = isGoogleConfigured,
                        onClick = {
                            showAddProviderDialog = false
                            triggerProviderLogin(CloudProvider.GOOGLE_DRIVE)
                        }
                    )
                    CloudProviderQuickCard(
                        provider = CloudProvider.ONEDRIVE,
                        isConfigured = isOneDriveConfigured,
                        onClick = {
                            showAddProviderDialog = false
                            triggerProviderLogin(CloudProvider.ONEDRIVE)
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddProviderDialog = false }) { Text("Đóng") }
            }
        )
    }

    // Setup Guidance Dialog when Client ID placeholder isn't configured in Secrets panel yet
    state.setupGuidanceProvider?.let { provider ->
        val secretKey = if (provider == CloudProvider.GOOGLE_DRIVE) {
            "GOOGLE_DRIVE_CLIENT_ID"
        } else {
            "ONEDRIVE_CLIENT_ID"
        }
        AlertDialog(
            onDismissRequest = onDismissSetupGuidance,
            title = { Text("Cần cấu hình OAuth cho ${provider.displayName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Để đăng nhập tài khoản ${provider.displayName} thực tế, hãy mở mục Secrets trong AI Studio và thêm khóa sau:",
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
                                text = secretKey,
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Redirect URI: ${provider.redirectUri}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = if (provider == CloudProvider.GOOGLE_DRIVE) {
                            "Tạo OAuth Client ID (Android / iOS / Native PKCE) trên Google Cloud Console và bật Google Drive API."
                        } else {
                            "Đăng ký ứng dụng trên Microsoft Entra (Azure Portal), bật Mobile/Desktop redirect URI ở trên và cấp quyền Files.ReadWrite.All, User.Read."
                        },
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
                        text = "Dự án Google Cloud: gen-lang-client-0383399711 (nhớ bật Google Drive API). Không cần nhập Client ID vào app.",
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
}

@Composable
private fun CloudProviderQuickCard(
    provider: CloudProvider,
    isConfigured: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("cloud_provider_card_${provider.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (provider == CloudProvider.GOOGLE_DRIVE) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.secondaryContainer
                },
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (provider == CloudProvider.GOOGLE_DRIVE) {
                            Icons.Filled.Cloud
                        } else {
                            Icons.Filled.CloudQueue
                        },
                        contentDescription = provider.displayName,
                        tint = if (provider == CloudProvider.GOOGLE_DRIVE) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.secondary
                        }
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = provider.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = when {
                        provider == CloudProvider.GOOGLE_DRIVE -> "Chọn tài khoản Google sẵn có trên máy"
                        isConfigured -> provider.subtitleVi
                        else -> "Cần thêm ONEDRIVE_CLIENT_ID trong Secrets"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CloudAccountHeaderBar(
    account: CloudAccount,
    onUpload: () -> Unit,
    onNewFolder: () -> Unit,
    onToggleSearch: () -> Unit,
    onRefresh: () -> Unit,
    onDisconnect: () -> Unit
) {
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
                horizontalArrangement = Arrangement.SpaceBetween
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
                Row(verticalAlignment = Alignment.CenterVertically) {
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
                        Icon(Icons.Filled.Logout, contentDescription = "Đăng xuất Cloud")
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
        }
    }
}

@Composable
private fun CloudFileRow(
    item: CloudFileItem,
    onClick: () -> Unit,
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
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (item.isFolder) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest
            },
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (item.isFolder) Icons.Filled.Folder else Icons.AutoMirrored.Filled.InsertDriveFile,
                    contentDescription = if (item.isFolder) "Thư mục" else "Tệp",
                    tint = if (item.isFolder) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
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
                if (!item.isFolder && item.sizeBytes > 0L) add(Formatters.formatFileSize(item.sizeBytes))
                if (item.lastModifiedMillis > 0L) add(Formatters.formatDateTime(item.lastModifiedMillis))
                if (item.isFolder) add("Thư mục")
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
                if (!item.isFolder) {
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
