package com.example.ui.components

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.ApkBackup
import com.example.data.InstalledAppRecord
import com.example.data.InstalledAppDetails
import com.example.viewmodel.InstalledAppsTabState
import com.example.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

@Composable
private fun AppIcon(pkg: String, updatedAt: Long) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, pkg, updatedAt) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.packageManager.getApplicationIcon(pkg).toBitmap(48, 48).asImageBitmap() }.getOrNull()
        }
    }
    val bitmap = icon
    if (bitmap == null) Icon(Icons.Filled.Android, null, Modifier.size(42.dp))
    else Image(bitmap, null, Modifier.size(42.dp))
}

private fun dateLabel(ms: Long): String = if (ms <= 0) "Không rõ"
else DateFormat.getDateInstance(DateFormat.SHORT).format(Date(ms))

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
        val matches = apps.filter {
            (filter == "Tất cả" || (filter == "Hệ thống") == it.system) &&
                (it.label.contains(query, true) || it.pkg.contains(query, true))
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

    Surface(Modifier.fillMaxSize().testTag("app_manager_tab"),
        color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${visible.size}/${apps.size} ứng dụng · ${selected.size} đã chọn",
                        style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = { state.refresh() }, enabled = !busy) { Text("Làm mới") }
            }
            OutlinedTextField(query, { query = it }, label = { Text("Tìm tên hoặc package") },
                singleLine = true, modifier = Modifier.fillMaxWidth().testTag("app_manager_search"))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Người dùng", "Hệ thống", "Tất cả").forEach { value ->
                    FilterChip(selected = filter == value, onClick = { filter = value }, label = { Text(value) })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box {
                    TextButton(onClick = { sortMenu = true }) { Text("Sắp xếp: $sort") }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        listOf("Tên", "Dung lượng APK", "Cài đặt mới", "Cập nhật mới", "Sử dụng gần đây").forEach { value ->
                            DropdownMenuItem(text = { Text(value) }, onClick = {
                                state.changeSort(value); sortMenu = false
                                if (value == "Sử dụng gần đây" && !usageEnabled)
                                    launchIntent(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                            })
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = {
                    val paths = visible.map { it.pkg }.toSet()
                    selected = if (selected.containsAll(paths)) selected - paths else selected + paths
                }, enabled = !busy && visible.isNotEmpty()) { Text("Chọn mục") }
            }
            if (loading || busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall)
            if (sort == "Sử dụng gần đây") Text(if (usageEnabled) "Thống kê trong 30 ngày; không có dữ liệu ≠ chưa từng dùng."
                else "Chưa cấp quyền Usage Access.", style = MaterialTheme.typography.bodySmall)
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = state.listState) {
                items(visible, key = { it.pkg }) { app ->
                    Row(Modifier.fillMaxWidth().clickable(enabled = !busy) { onActivate(); detail = app }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(app.pkg, app.updatedAt)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(app.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(app.pkg, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                            Text("${app.version} · ${Formatters.formatFileSize(app.apkBytes)} · " +
                                if (app.system) "Hệ thống" else "Người dùng",
                                style = MaterialTheme.typography.labelSmall)
                            if (sort == "Sử dụng gần đây") Text("Dùng: ${dateLabel(usage[app.pkg] ?: 0)}",
                                style = MaterialTheme.typography.labelSmall)
                        }
                        Checkbox(checked = app.pkg in selected, enabled = !busy, onCheckedChange = {
                            selected = if (it) selected + app.pkg else selected - app.pkg
                        })
                    }
                    HorizontalDivider()
                }
            }
            if (busy) OutlinedButton(onClick = { state.cancelBackup() }, modifier = Modifier.fillMaxWidth()) { Text("Dừng sao lưu") }
            else Button(onClick = { state.backup(apps.filter { it.pkg in selected }) },
                enabled = selected.isNotEmpty(), modifier = Modifier.fillMaxWidth().testTag("app_manager_backup_selected")) {
                Text("Sao lưu đã chọn (${selected.size})")
            }
            TextButton(onClick = { onOpenApkFiles() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text("Xem tệp APK")
            }
        }
    }
    if (isActive) detail?.let { app ->
        val info by produceState<InstalledAppDetails?>(null, app.pkg, reload) {
            value = try { repository.details(app.pkg) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { null }
        }
        AlertDialog(onDismissRequest = { detail = null }, title = { Text(app.label) }, text = {
            LazyColumn(Modifier.heightIn(max = 400.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Column {
                    Text(app.pkg); Text("Phiên bản: ${app.version}"); Text("APK: ${Formatters.formatFileSize(app.apkBytes)}")
                } }
                item { Text("Cài đặt: ${dateLabel(app.installedAt)} • Cập nhật: ${dateLabel(app.updatedAt)}") }
                item { Column {
                    val stats = info
                    if (stats?.appBytes != null) {
                        Text("Ứng dụng: ${Formatters.formatFileSize(stats.appBytes)}")
                        Text("Dữ liệu: ${Formatters.formatFileSize(stats.dataBytes ?: 0)}")
                        Text("Cache: ${Formatters.formatFileSize(stats.cacheBytes ?: 0)}")
                    } else TextButton(onClick = { launchIntent(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }) {
                        Text("Cấp quyền xem dung lượng dữ liệu/cache")
                    }
                } }
                item { Column {
                    Button(onClick = {
                        val intent = context.packageManager.getLaunchIntentForPackage(app.pkg)
                        if (intent != null) launchIntent(intent) else status = "Ứng dụng không có trình khởi chạy."
                    }, modifier = Modifier.fillMaxWidth(), enabled = app.enabled) { Text("Mở ứng dụng") }
                    OutlinedButton(onClick = {
                        launchIntent(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}")))
                    }, modifier = Modifier.fillMaxWidth()) { Text("Thông tin hệ thống") }
                    OutlinedButton(onClick = { detail = null; state.backup(listOf(app)) }, modifier = Modifier.fillMaxWidth()) { Text("Sao lưu APK/APKS") }
                    OutlinedButton(onClick = { detail = null; state.backup(listOf(app), true) }, modifier = Modifier.fillMaxWidth()) { Text("Sao lưu và chia sẻ") }
                    if (!app.system && app.pkg != context.packageName) {
                        OutlinedButton(onClick = {
                            detail = null
                            launchIntent(Intent(Intent.ACTION_UNINSTALL_PACKAGE, Uri.parse("package:${app.pkg}")))
                        }, modifier = Modifier.fillMaxWidth()) { Text("Gỡ cài đặt") }
                    }
                } }
                item { Text("Quyền đã khai báo (✓: đã cấp)", style = MaterialTheme.typography.titleSmall) }
                items(info?.permissions.orEmpty(), key = { it.first }) { (name, granted) ->
                    Text((if (granted) "✓ " else "– ") + name, style = MaterialTheme.typography.bodySmall)
                }
            }
        }, confirmButton = { TextButton(onClick = { detail = null }) { Text("Đóng") } })
    }
}
