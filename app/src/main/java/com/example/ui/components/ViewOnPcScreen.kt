package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.network.PcTransferHistoryEntry
import com.example.network.ViewOnPcSettings
import com.example.network.WifiNetworkStatus
import com.example.network.WifiNetworkUtils
import com.example.service.ViewOnPcRuntimeState
import com.example.util.Formatters
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun ViewOnPcScreen(
    settings: ViewOnPcSettings,
    runtimeState: ViewOnPcRuntimeState,
    defaultRootPath: String,
    onToggleServer: () -> Unit,
    onUpdateSettings: (ViewOnPcSettings) -> Unit,
    onClearHistory: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var wifiStatus by remember {
        mutableStateOf(
            WifiNetworkStatus(
                isWifiConnected = false,
                isAnyLanConnected = false,
                ipAddress = null,
                statusLabelVi = "Đang kiểm tra mạng..."
            )
        )
    }
    var showSettingsPage by rememberSaveable { mutableStateOf(false) }
    var showHistoryDialog by rememberSaveable { mutableStateOf(false) }
    val uiScope = androidx.compose.runtime.rememberCoroutineScope()

    LaunchedEffect(runtimeState.isRunning) {
        wifiStatus = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            WifiNetworkUtils.detectNetworkStatus(context)
        }
    }

    if (showSettingsPage) {
        BackHandler { showSettingsPage = false }
        ViewOnPcSettingsPane(
            settings = settings,
            defaultRootPath = defaultRootPath,
            onBack = { showSettingsPage = false },
            onUpdateSettings = { updated ->
                onUpdateSettings(updated)
                if (runtimeState.isRunning) {
                    onShowMessage("Đã lưu cài đặt. Tắt và bật lại máy chủ để áp dụng ngay.")
                }
            }
        )
        return
    }

    val effectiveRoot = settings.rootPath.ifBlank { defaultRootPath }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top bar: Settings & History actions matching reference flow
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Xem trên PC (Wi-Fi)",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Truyền tệp nội bộ tốc độ cao không cần cáp USB",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            uiScope.launch {
                                wifiStatus = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    WifiNetworkUtils.detectNetworkStatus(context)
                                }
                                onShowMessage("Đã cập nhật trạng thái Wi-Fi")
                            }
                        },
                        modifier = Modifier.testTag("view_on_pc_refresh_wifi_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Làm mới Wi-Fi")
                    }
                    IconButton(
                        onClick = { showHistoryDialog = true },
                        modifier = Modifier.testTag("view_on_pc_history_button")
                    ) {
                        Icon(Icons.Filled.History, contentDescription = "Lịch sử truy cập PC")
                    }
                    IconButton(
                        onClick = { showSettingsPage = true },
                        modifier = Modifier.testTag("view_on_pc_settings_button")
                    ) {
                        Icon(Icons.Filled.Settings, contentDescription = "Cài đặt Xem trên PC")
                    }
                }
            }

            // Hero transfer graphic card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (runtimeState.isRunning) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            modifier = Modifier.size(60.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.PhoneAndroid,
                                    contentDescription = "Điện thoại",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = if (runtimeState.isRunning) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.SwapHoriz,
                                    contentDescription = "Kết nối",
                                    tint = if (runtimeState.isRunning) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                            modifier = Modifier.size(60.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Computer,
                                    contentDescription = "Máy tính",
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = if (runtimeState.isRunning) {
                            "Máy chủ Wi-Fi đang hoạt động"
                        } else {
                            "Sẵn sàng kết nối với máy tính"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (runtimeState.isRunning) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                    Text(
                        text = "Cổng FTP ${settings.sanitizedPort} • ${settings.accountDisplayLabel} • ${settings.charsetName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Wi-Fi Status Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Trạng thái Wi-Fi: ${wifiStatus.statusLabelVi}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = wifiStatus.ipAddress?.let { "IP nội bộ: $it" }
                                    ?: "Hãy kết nối cùng mạng Wi-Fi với máy tính (hoặc bật Hotspot)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = if (wifiStatus.isAnyLanConnected) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                            contentDescription = "Trạng thái Wi-Fi",
                            tint = if (wifiStatus.isAnyLanConnected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    if (runtimeState.isRunning && !runtimeState.ftpAddress.isNullOrBlank()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Nhập địa chỉ này trên máy tính (Windows File Explorer / FileZilla):",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            AddressCopyShareRow(
                                label = "FTP",
                                address = runtimeState.ftpAddress,
                                onCopy = {
                                    copyToClipboard(context, "PRO Files FTP", runtimeState.ftpAddress)
                                    onShowMessage("Đã sao chép địa chỉ FTP")
                                },
                                onShare = {
                                    shareText(context, "Địa chỉ FTP PRO Files: ${runtimeState.ftpAddress}")
                                },
                                tagPrefix = "ftp_address"
                            )

                            if (!runtimeState.webAddress.isNullOrBlank()) {
                                Text(
                                    text = "Hoặc mở trực tiếp trên trình duyệt Chrome / Edge:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                AddressCopyShareRow(
                                    label = "Web",
                                    address = runtimeState.webAddress,
                                    onCopy = {
                                        copyToClipboard(context, "PRO Files Web", runtimeState.webAddress)
                                        onShowMessage("Đã sao chép địa chỉ Web")
                                    },
                                    onShare = {
                                        shareText(context, "Mở tệp trên trình duyệt PC: ${runtimeState.webAddress}")
                                    },
                                    tagPrefix = "web_address"
                                )
                            }

                            Text(
                                text = "Thư mục chia sẻ: $effectiveRoot",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                softWrap = true
                            )

                            val uniqueClients = remember(runtimeState.history) {
                                runtimeState.history.map { it.clientIp }.distinct().size
                            }
                            Text(
                                text = "Nhật ký gần đây: ${runtimeState.history.size} hoạt động • $uniqueClients IP đã ghi nhận",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )

                            PcConnectionQrCard(
                                webAddress = runtimeState.webAddress,
                                ftpAddress = runtimeState.ftpAddress
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Truy cập tệp trên điện thoại từ máy tính sau khi bật dịch vụ.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "Thư mục gốc: $effectiveRoot",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                softWrap = true
                            )
                        }
                    }
                }
            }

            if (!runtimeState.errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = runtimeState.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Primary Turn On / Turn Off Button
            Button(
                onClick = onToggleServer,
                enabled = !runtimeState.isTransitioning,
                shape = RoundedCornerShape(28.dp),
                colors = if (runtimeState.isRunning) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("view_on_pc_toggle_button")
            ) {
                Text(
                    text = when {
                        runtimeState.isTransitioning -> "Đang xử lý..."
                        runtimeState.isRunning -> "Tắt máy chủ"
                        else -> "Bật máy chủ"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            OutlinedButton(
                onClick = { showSettingsPage = true },
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("view_on_pc_open_settings_button")
            ) {
                Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Cổng, thư mục & tài khoản",
                    modifier = Modifier.testTag("view_on_pc_settings_label"),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    softWrap = true
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showHistoryDialog) {
        PcTransferHistoryDialog(
            entries = runtimeState.history,
            onClear = onClearHistory,
            onDismiss = { showHistoryDialog = false }
        )
    }
}

@Composable
private fun AddressCopyShareRow(
    label: String,
    address: String,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    tagPrefix: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 8.dp, bottom = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = onCopy,
                    modifier = Modifier.testTag("${tagPrefix}_copy_button")
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Sao chép $label")
                }
                IconButton(
                    onClick = onShare,
                    modifier = Modifier.testTag("${tagPrefix}_share_button")
                ) {
                    Icon(Icons.Filled.Share, contentDescription = "Chia sẻ $label")
                }
            }
            // The URL has its own full-width line(s), independent of action buttons.
            Text(
                text = address,
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                softWrap = true,
                modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_text")
            )
        }
    }
}

@Composable
private fun ViewOnPcSettingsPane(
    settings: ViewOnPcSettings,
    defaultRootPath: String,
    onBack: () -> Unit,
    onUpdateSettings: (ViewOnPcSettings) -> Unit
) {
    var showPortDialog by remember { mutableStateOf(false) }
    var showRootDialog by remember { mutableStateOf(false) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var showCharsetDialog by remember { mutableStateOf(false) }

    val effectiveRoot = settings.rootPath.ifBlank { defaultRootPath }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("view_on_pc_settings_back")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                }
                Text(
                    text = "Cài đặt Xem trên PC",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            HorizontalDivider()

            // Close on exit
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onUpdateSettings(settings.copy(closeOnExit = !settings.closeOnExit)) }
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("pc_setting_close_on_exit"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tự tắt khi thoát ứng dụng",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Ngắt máy chủ khi đóng PRO Files để tiết kiệm pin",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.closeOnExit,
                    onCheckedChange = { onUpdateSettings(settings.copy(closeOnExit = it)) }
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Enable companion Web browser access
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onUpdateSettings(settings.copy(enableWebBrowserAccess = !settings.enableWebBrowserAccess))
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("pc_setting_web_access"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Bật truy cập bằng trình duyệt Web",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Cung cấp thêm địa chỉ http:// (cổng ${settings.webPort}) cho Chrome/Edge",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.enableWebBrowserAccess,
                    onCheckedChange = { onUpdateSettings(settings.copy(enableWebBrowserAccess = it)) }
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            SettingsClickableItem(
                title = "Đặt cổng kết nối (1025 – 65534)",
                subtitle = "Cổng hiện tại: ${settings.sanitizedPort}",
                tag = "pc_setting_port",
                onClick = { showPortDialog = true }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            SettingsClickableItem(
                title = "Thư mục gốc chia sẻ",
                subtitle = "Thư mục hiện tại: $effectiveRoot",
                tag = "pc_setting_root",
                onClick = { showRootDialog = true }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            SettingsClickableItem(
                title = "Tài khoản quản lý",
                subtitle = "Người dùng hiện tại: ${settings.accountDisplayLabel}",
                tag = "pc_setting_account",
                onClick = { showAccountDialog = true }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            SettingsClickableItem(
                title = "Bảng mã ký tự (Charset)",
                subtitle = "Bảng mã hiện tại: ${settings.charsetName}",
                tag = "pc_setting_charset",
                onClick = { showCharsetDialog = true }
            )
        }
    }

    if (showPortDialog) {
        var portText by remember { mutableStateOf(settings.sanitizedPort.toString()) }
        val parsed = portText.trim().toIntOrNull()
        val isValid = parsed != null && parsed in 1025..65534
        AlertDialog(
            onDismissRequest = { showPortDialog = false },
            title = { Text("Đặt cổng FTP (1025 – 65534)") },
            text = {
                OutlinedTextField(
                    value = portText,
                    onValueChange = { portText = it.filter(Char::isDigit).take(5) },
                    label = { Text("Số cổng") },
                    singleLine = true,
                    isError = !isValid,
                    supportingText = {
                        Text(if (isValid) "Cổng Web sẽ tự dùng ${if (parsed!! < 65534) parsed + 1 else parsed - 1}" else "Nhập số trong khoảng 1025 đến 65534")
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = isValid,
                    onClick = {
                        onUpdateSettings(settings.copy(port = parsed!!))
                        showPortDialog = false
                    }
                ) { Text("Lưu") }
            },
            dismissButton = {
                TextButton(onClick = { showPortDialog = false }) { Text("Hủy") }
            }
        )
    }

    if (showRootDialog) {
        val baseDir = File(defaultRootPath)
        val presets = remember(defaultRootPath) {
            buildList {
                add("Toàn bộ bộ nhớ ($defaultRootPath)" to defaultRootPath)
                listOf("Download", "Documents", "DCIM", "Pictures", "Music").forEach { child ->
                    val f = File(baseDir, child)
                    if (f.exists() && f.isDirectory) {
                        add(child to f.absolutePath)
                    }
                }
            }
        }
        var selectedPath by remember { mutableStateOf(effectiveRoot) }
        AlertDialog(
            onDismissRequest = { showRootDialog = false },
            title = { Text("Chọn thư mục gốc chia sẻ") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    presets.forEach { (label, path) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedPath = path }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = selectedPath == path, onClick = { selectedPath = path })
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(label, modifier = Modifier.weight(1f), softWrap = true)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateSettings(settings.copy(rootPath = selectedPath))
                    showRootDialog = false
                }) { Text("Áp dụng") }
            },
            dismissButton = {
                TextButton(onClick = { showRootDialog = false }) { Text("Hủy") }
            }
        )
    }

    if (showAccountDialog) {
        var useAnonymous by remember { mutableStateOf(settings.anonymousAllowed || settings.passwordHash.isNullOrBlank()) }
        var username by remember { mutableStateOf(settings.username.ifBlank { "profiles" }) }
        var password by remember { mutableStateOf("") }
        val hasExistingHash = !settings.passwordHash.isNullOrBlank()
        val canSave = useAnonymous || (username.trim().isNotEmpty() && (password.length >= 4 || hasExistingHash))

        AlertDialog(
            onDismissRequest = { showAccountDialog = false },
            title = { Text("Tài khoản quản lý truy cập PC") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { useAnonymous = true }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = useAnonymous, onClick = { useAnonymous = true })
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Ẩn danh (Anonymous — không cần mật khẩu)")
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { useAnonymous = false }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = !useAnonymous, onClick = { useAnonymous = false })
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Bảo vệ bằng tài khoản & mật khẩu")
                    }
                    if (!useAnonymous) {
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text("Tên đăng nhập") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = {
                                Text(if (hasExistingHash) "Mật khẩu mới (để trống để giữ cũ)" else "Mật khẩu (tối thiểu 4 ký tự)")
                            },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = canSave,
                    onClick = {
                        val updated = if (useAnonymous) {
                            settings.copy(anonymousAllowed = true)
                        } else {
                            val newHash = if (password.isNotEmpty()) {
                                WifiNetworkUtils.hashPassword(password)
                            } else {
                                settings.passwordHash
                            }
                            settings.copy(
                                anonymousAllowed = false,
                                username = username.trim().ifBlank { "profiles" },
                                passwordHash = newHash
                            )
                        }
                        onUpdateSettings(updated)
                        showAccountDialog = false
                    }
                ) { Text("Lưu") }
            },
            dismissButton = {
                TextButton(onClick = { showAccountDialog = false }) { Text("Hủy") }
            }
        )
    }

    if (showCharsetDialog) {
        val charsets = listOf("UTF-8", "ISO-8859-1", "GBK", "Shift_JIS")
        AlertDialog(
            onDismissRequest = { showCharsetDialog = false },
            title = { Text("Chọn bảng mã ký tự (Charset)") },
            text = {
                Column {
                    charsets.forEach { cs ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdateSettings(settings.copy(charsetName = cs))
                                    showCharsetDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.charsetName.equals(cs, ignoreCase = true),
                                onClick = {
                                    onUpdateSettings(settings.copy(charsetName = cs))
                                    showCharsetDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(Icons.Filled.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (cs == "UTF-8") "UTF-8 (Khuyên dùng cho tiếng Việt)" else cs)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCharsetDialog = false }) { Text("Đóng") }
            }
        )
    }
}

@Composable
private fun SettingsClickableItem(
    title: String,
    subtitle: String,
    tag: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp)
            .testTag(tag),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            softWrap = true
        )
    }
}

@Composable
private fun PcTransferHistoryDialog(
    entries: List<PcTransferHistoryEntry>,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Lịch sử kết nối PC")
                if (entries.isNotEmpty()) {
                    IconButton(onClick = onClear) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = "Xóa lịch sử")
                    }
                }
            }
        },
        text = {
            if (entries.isEmpty()) {
                Text(
                    text = "Chưa có phiên truy cập hoặc truyền tệp nào từ máy tính.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(entries, key = { it.id }) { entry ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "[${entry.protocol}] ${entry.action}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = Formatters.formatDateTime(entry.timestampMillis),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "${entry.detail} • IP: ${entry.clientIp}",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Đóng") }
        }
    )
}

@Composable
private fun PcConnectionQrCard(
    webAddress: String?,
    ftpAddress: String?
) {
    val hasWeb = !webAddress.isNullOrBlank()
    val hasFtp = !ftpAddress.isNullOrBlank()
    if (!hasWeb && !hasFtp) return

    var preferWebQr by rememberSaveable(hasWeb, hasFtp) { mutableStateOf(hasWeb) }
    val qrPayload = if (preferWebQr && hasWeb) webAddress!! else (ftpAddress ?: webAddress!!)
    val qrMatrix by produceState<BitMatrix?>(initialValue = null, key1 = qrPayload) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                QRCodeWriter().encode(
                    qrPayload,
                    BarcodeFormat.QR_CODE,
                    64,
                    64,
                    mapOf(EncodeHintType.MARGIN to 1)
                )
            }.getOrNull()
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("view_on_pc_qr_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.QrCode2,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Quét mã QR để mở nhanh",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    softWrap = true
                )
            }
            if (hasWeb && hasFtp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                ) {
                    FilterChip(
                        selected = preferWebQr,
                        onClick = { preferWebQr = true },
                        label = { Text("Web", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("view_on_pc_qr_web")
                    )
                    FilterChip(
                        selected = !preferWebQr,
                        onClick = { preferWebQr = false },
                        label = { Text("FTP", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("view_on_pc_qr_ftp")
                    )
                }
            }

            qrMatrix?.let { matrix ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ) {
                    Canvas(
                        modifier = Modifier
                            .padding(10.dp)
                            .size(156.dp)
                    ) {
                        val width = matrix.width
                        val height = matrix.height
                        val cellW = size.width / width.toFloat()
                        val cellH = size.height / height.toFloat()
                        for (y in 0 until height) {
                            for (x in 0 until width) {
                                if (matrix.get(x, y)) {
                                    drawRect(
                                        color = Color.Black,
                                        topLeft = Offset(x * cellW, y * cellH),
                                        size = Size(cellW + 0.5f, cellH + 0.5f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Text(
                text = qrPayload,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                softWrap = true,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().testTag("view_on_pc_qr_address")
            )
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun shareText(context: Context, text: String) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(sendIntent, "Chia sẻ địa chỉ kết nối PC"))
}
