package com.example.ui.components

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.ApkBackup
import com.example.data.InstalledAppDetails
import com.example.data.InstalledAppRecord
import com.example.util.Formatters
import com.example.viewmodel.InstalledAppsTabState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

private val appIconCache = android.util.LruCache<String, ImageBitmap>(128)

@Composable
private fun AppIcon(pkg: String, updatedAt: Long) {
    val context = LocalContext.current
    val key = "$pkg:$updatedAt"
    val icon by produceState<ImageBitmap?>(appIconCache.get(key), key) {
        value = withContext(Dispatchers.IO) {
            appIconCache.get(key) ?: runCatching {
                context.packageManager.getApplicationIcon(pkg).toBitmap(48, 48).asImageBitmap()
            }.getOrNull()?.also { appIconCache.put(key, it) }
        }
    }
    val bitmap = icon
    if (bitmap == null) Icon(Icons.Filled.Android, null, Modifier.size(36.dp))
    else Image(bitmap, null, Modifier.size(36.dp))
}

private fun dateLabel(ms: Long): String = if (ms <= 0) "Không rõ"
else DateFormat.getDateInstance(DateFormat.SHORT).format(Date(ms))

private fun isSensitivePermission(name: String): Boolean {
    val upper = name.uppercase()
    return upper.contains("CAMERA") ||
        upper.contains("LOCATION") ||
        upper.contains("RECORD_AUDIO") ||
        upper.contains("CONTACTS") ||
        upper.contains("STORAGE") ||
        upper.contains("READ_MEDIA") ||
        upper.contains("PHONE") ||
        upper.contains("CALL_LOG") ||
        upper.contains("SMS") ||
        upper.contains("CALENDAR") ||
        upper.contains("BLUETOOTH") ||
        upper.contains("NEARBY_WIFI") ||
        upper.contains("BODY_SENSORS") ||
        upper.contains("ACTIVITY_RECOGNITION")
}

@Composable
internal fun InstalledAppsScreen(
    state: InstalledAppsTabState,
    isActive: Boolean,
    onActivate: () -> Unit,
    onOpenApkFiles: () -> Unit
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val repository = state.repository
    val reload = state.revision
    val apps = state.apps
    val loading = state.loading
    var query by state::query
    var filter by state::filter
    val sort = state.sort
    var selected by state::selected
    var status by state::status
    val busy = state.busy
    val usage = state.usage
    val usageEnabled = state.usageEnabled
    var detail by remember(state) { mutableStateOf<InstalledAppRecord?>(null) }
    var sortMenu by remember(state) { mutableStateOf(false) }
    var showBackupHistory by remember(state) { mutableStateOf(false) }
    var resumed by remember(lifecycle) {
        mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    DisposableEffect(lifecycle, state) {
        var wasPaused = false
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                wasPaused = true
                resumed = false
            }
            if (event == Lifecycle.Event.ON_RESUME) {
                resumed = true
                if (wasPaused) {
                    wasPaused = false
                    state.refresh()
                }
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(state, isActive) {
        if (isActive) state.refreshIfStale()
        else { detail = null; sortMenu = false }
    }
    val visible = remember(apps, query, filter, sort, usage) {
        val matches = apps.filter { record ->
            val matchesFilter = when (filter) {
                "Tất cả" -> true
                "Hệ thống" -> record.system
                "Đã tắt" -> !record.enabled
                else -> !record.system
            }
            matchesFilter && (record.label.contains(query, true) || record.pkg.contains(query, true))
        }
        when (sort) {
            "Dung lượng APK" -> matches.sortedByDescending { it.apkBytes }
            "Cài đặt mới" -> matches.sortedByDescending { it.installedAt }
            "Cập nhật mới" -> matches.sortedByDescending { it.updatedAt }
            "Sử dụng gần đây" -> matches.sortedByDescending { usage[it.pkg] ?: -1L }
            else -> matches
        }
    }

    fun launchIntent(intent: Intent) {
        if (runCatching { context.startActivity(intent) }.isFailure) status = "Không mở được chức năng này."
    }
    fun share(backup: ApkBackup) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = backup.mime
            putExtra(Intent.EXTRA_STREAM, backup.uri)
            clipData = ClipData.newRawUri(backup.name, backup.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        launchIntent(Intent.createChooser(send, "Chia sẻ APK"))
    }
    val pending = state.pendingShare
    LaunchedEffect(state, isActive, resumed, pending) {
        if (isActive && resumed && pending != null && state.takePendingShare(pending)) share(pending)
    }

    Surface(
        Modifier.fillMaxSize().testTag("app_manager_tab"),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.weight(1f).testTag("app_manager_search")
                        .semantics { contentDescription = "Tìm tên hoặc package" },
                    decorationBox = { innerTextField ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                                .padding(start = 10.dp, end = if (query.isNotEmpty()) 2.dp else 10.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(Modifier.weight(1f)) {
                                if (query.isEmpty()) {
                                    Text(
                                        "Tìm tên hoặc package",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                innerTextField()
                            }
                            if (query.isNotEmpty()) {
                                IconButton(
                                    onClick = { query = "" },
                                    modifier = Modifier.testTag("app_manager_search_clear")
                                ) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = "Xóa từ khóa",
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                )
                IconButton(onClick = { state.refresh() }, enabled = !busy) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Làm mới")
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("Người dùng", "Hệ thống", "Đã tắt", "Tất cả").forEach { value ->
                        FilterChip(
                            selected = filter == value,
                            onClick = { filter = value },
                            label = { Text(value, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                        )
                    }
                }
                Box {
                    IconButton(onClick = { sortMenu = true }) {
                        Icon(Icons.Filled.SortByAlpha, contentDescription = "Sắp xếp: $sort")
                    }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        listOf("Tên", "Dung lượng APK", "Cài đặt mới", "Cập nhật mới", "Sử dụng gần đây").forEach { value ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        value,
                                        color = if (sort == value) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                onClick = {
                                    state.changeSort(value)
                                    sortMenu = false
                                    if (value == "Sử dụng gần đây" && !usageEnabled) {
                                        launchIntent(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                                    }
                                }
                            )
                        }
                    }
                }
                val allVisibleSelected = visible.isNotEmpty() && visible.all { it.pkg in selected }
                IconButton(
                    onClick = {
                        val paths = visible.map { it.pkg }.toSet()
                        selected = if (selected.containsAll(paths)) selected - paths else selected + paths
                    },
                    enabled = !busy && visible.isNotEmpty()
                ) {
                    Icon(
                        if (allVisibleSelected) Icons.Filled.CheckBox else Icons.Filled.SelectAll,
                        contentDescription = if (allVisibleSelected) "Bỏ chọn tất cả kết quả" else "Chọn tất cả kết quả"
                    )
                }
            }
            if (loading || busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall)
            if (sort == "Sử dụng gần đây") {
                Text(
                    if (usageEnabled) "Thống kê trong 30 ngày; không có dữ liệu ≠ chưa từng dùng."
                    else "Chưa cấp quyền Usage Access.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = state.listState) {
                if (visible.isEmpty() && !loading && !busy) item {
                    Text("Không tìm thấy ứng dụng.", modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items(visible, key = { it.pkg }) { app ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !busy) { onActivate(); detail = app }
                            .heightIn(min = 56.dp)
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppIcon(app.pkg, app.updatedAt)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    app.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (!app.enabled) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.errorContainer
                                    ) {
                                        Text(
                                            text = "Đã tắt",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                app.pkg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall
                            )
                            Text(
                                "${app.version} · ${Formatters.formatFileSize(app.apkBytes)} · " +
                                    if (app.system) "Hệ thống" else "Người dùng",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (sort == "Sử dụng gần đây") {
                                Text("Dùng: ${dateLabel(usage[app.pkg] ?: 0)}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Checkbox(
                            checked = app.pkg in selected,
                            enabled = !busy,
                            onCheckedChange = {
                                selected = if (it) selected + app.pkg else selected - app.pkg
                            }
                        )
                    }
                    HorizontalDivider()
                }
            }
            HorizontalDivider()
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text("${visible.size}/${apps.size} ứng dụng", style = MaterialTheme.typography.labelSmall)
                    Text("${selected.size} đã chọn", style = MaterialTheme.typography.labelSmall)
                }
                TextButton(
                    onClick = { onOpenApkFiles() },
                    enabled = !busy,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text("Tệp APK", style = MaterialTheme.typography.labelMedium)
                }
                if (!busy && selected.isEmpty()) {
                    TextButton(onClick = { showBackupHistory = true },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)) {
                        Text("Lịch sử", style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (busy) {
                    OutlinedButton(
                        onClick = { state.cancelBackup() },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("Dừng sao lưu", style = MaterialTheme.typography.labelMedium)
                    }
                } else if (selected.isNotEmpty()) {
                    Button(
                        onClick = { state.backup(apps.filter { it.pkg in selected }) },
                        enabled = selected.isNotEmpty(),
                        modifier = Modifier.testTag("app_manager_backup_selected"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("Sao lưu", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
    if (isActive && showBackupHistory) {
        AlertDialog(onDismissRequest = { showBackupHistory = false },
            title = { Text("Lịch sử sao lưu APK") },
            text = {
                if (state.backupHistory.isEmpty()) Text("Chưa có bản sao lưu.")
                else LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.backupHistory) { entry ->
                        Text(entry.name, style = MaterialTheme.typography.bodyMedium)
                        Text(entry.location, style = MaterialTheme.typography.labelSmall)
                        Text(dateLabel(entry.time), style = MaterialTheme.typography.labelSmall)
                        HorizontalDivider()
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showBackupHistory = false }) { Text("Đóng") } })
    }
    if (isActive) {
        detail?.let { app ->
            val info by produceState<InstalledAppDetails?>(null, app.pkg, reload) {
                value = try {
                    repository.details(app.pkg)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }
            val rawPerms = info?.permissions.orEmpty()
            val grantedCount = remember(rawPerms) { rawPerms.count { it.second } }
            val orderedPerms = remember(rawPerms) {
                rawPerms.sortedWith(
                    compareByDescending<Pair<String, Boolean>> { isSensitivePermission(it.first) }
                        .thenByDescending { it.second }
                        .thenBy { it.first }
                )
            }

            AlertDialog(
                onDismissRequest = { detail = null },
                title = { Text(app.label) },
                text = {
                    LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            Column {
                                Text(app.pkg)
                                Text("Phiên bản: ${app.version}")
                                Text("APK: ${Formatters.formatFileSize(app.apkBytes)}")
                            }
                        }
                        item { Text("Cài đặt: ${dateLabel(app.installedAt)} • Cập nhật: ${dateLabel(app.updatedAt)}") }
                        item {
                            Column {
                                val stats = info
                                if (stats?.appBytes != null) {
                                    Text("Ứng dụng: ${Formatters.formatFileSize(stats.appBytes)}")
                                    Text("Dữ liệu: ${Formatters.formatFileSize(stats.dataBytes ?: 0)}")
                                    Text("Cache: ${Formatters.formatFileSize(stats.cacheBytes ?: 0)}")
                                } else {
                                    TextButton(onClick = { launchIntent(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }) {
                                        Text("Cấp quyền xem dung lượng dữ liệu/cache")
                                    }
                                }
                            }
                        }
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Button(
                                    onClick = {
                                        val intent = context.packageManager.getLaunchIntentForPackage(app.pkg)
                                        if (intent != null) launchIntent(intent)
                                        else status = "Ứng dụng không có trình khởi chạy."
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    enabled = app.enabled
                                ) { Text("Mở ứng dụng") }
                                OutlinedButton(
                                    onClick = {
                                        launchIntent(
                                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}"))
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Thông tin hệ thống") }
                                OutlinedButton(
                                    onClick = { detail = null; state.backup(listOf(app)) },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Sao lưu APK/APKS") }
                                OutlinedButton(
                                    onClick = { detail = null; state.backup(listOf(app), true) },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Sao lưu và chia sẻ") }
                                if (!app.system && app.pkg != context.packageName) {
                                    OutlinedButton(
                                        onClick = {
                                            detail = null
                                            launchIntent(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.pkg}")))
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text("Gỡ cài đặt") }
                                }
                            }
                        }
                        item {
                            Text(
                                text = "Quyền đã khai báo ($grantedCount/${rawPerms.size} đã cấp)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        items(orderedPerms, key = { it.first }) { (name, granted) ->
                            val shortName = name.substringAfterLast('.')
                            val sensitive = isSensitivePermission(name)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (granted) "✓" else "–",
                                    color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(shortName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                    if (shortName != name) {
                                        Text(
                                            name,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (sensitive) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                            text = "Nhạy cảm",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { detail = null }) { Text("Đóng") } }
            )
        }
    }
}
