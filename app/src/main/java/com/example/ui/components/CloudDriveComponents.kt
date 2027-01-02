package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.automirrored.filled.ViewQuilt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.cloud.CloudAccount
import com.example.cloud.CloudFileItem
import com.example.cloud.CloudUploadStatus
import com.example.cloud.CloudUploadTask
import com.example.model.SortDirection
import com.example.model.SortOption
import com.example.util.Formatters
import java.util.Locale

internal fun sortCloudItems(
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
internal fun CloudLoadMoreFooter(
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
internal fun CloudUploadQueuePanel(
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
                    CloudUploadStatus.PAUSED -> task.errorMessage ?: "Đã tạm dừng • $pct%"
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
                                softWrap = true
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
internal fun CloudLobbyIllustration(modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val surfaceGlow = MaterialTheme.colorScheme.primaryContainer
    val bgTint = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawCircle(
                color = surfaceGlow.copy(alpha = 0.28f),
                radius = w * 0.44f,
                center = Offset(w * 0.5f, h * 0.52f)
            )
            drawCircle(bgTint.copy(alpha = 0.65f), radius = w * 0.025f, center = Offset(w * 0.14f, h * 0.42f))
            drawCircle(bgTint.copy(alpha = 0.5f), radius = w * 0.018f, center = Offset(w * 0.86f, h * 0.34f))
            drawCircle(surfaceGlow.copy(alpha = 0.45f), radius = w * 0.022f, center = Offset(w * 0.22f, h * 0.72f))
            drawCircle(surfaceGlow.copy(alpha = 0.35f), radius = w * 0.012f, center = Offset(w * 0.24f, h * 0.18f))

            drawCircle(surfaceGlow.copy(alpha = 0.55f), radius = w * 0.16f, center = Offset(w * 0.32f, h * 0.40f))
            drawCircle(surfaceGlow.copy(alpha = 0.55f), radius = w * 0.18f, center = Offset(w * 0.66f, h * 0.46f))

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

            drawCircle(surfaceGlow.copy(alpha = 0.88f), radius = w * 0.11f, center = Offset(w * 0.30f, h * 0.56f))
            drawCircle(surfaceGlow.copy(alpha = 0.88f), radius = w * 0.09f, center = Offset(w * 0.68f, h * 0.62f))
            drawRoundRect(
                color = surfaceGlow.copy(alpha = 0.88f),
                topLeft = Offset(w * 0.26f, h * 0.52f),
                size = Size(w * 0.48f, h * 0.18f),
                cornerRadius = CornerRadius(w * 0.09f, w * 0.09f)
            )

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
internal fun CloudAccountHeaderBar(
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
                            .minimumInteractiveComponentSize()
                            .clickable(onClick = onExpandUploads)
                            .testTag("cloud_upload_minimized_pill")
                    ) {
                        Text(
                            text = "↑ $activeUploadCount • $activeUploadProgressPercent%",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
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
internal fun CloudFileRow(
    item: CloudFileItem,
    accessToken: String?,
    onClick: () -> Unit,
    onPreview: () -> Unit,
    onOpenInBrowser: () -> Unit,
    onDownload: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onOpenLocation: (() -> Unit)? = null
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
                if (onOpenLocation != null) {
                    DropdownMenuItem(
                        text = { Text("Mở vị trí tệp") },
                        onClick = {
                            menuExpanded = false
                            onOpenLocation()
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
internal fun CopyableInfoBox(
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
