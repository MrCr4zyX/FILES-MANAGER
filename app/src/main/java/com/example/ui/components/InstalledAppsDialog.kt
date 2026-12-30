package com.example.ui.components

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private data class InstalledApp(val label: String, val pkg: String, val version: String, val paths: List<String>)

@Suppress("DEPRECATION")
private fun visibleApps(context: Context): List<InstalledApp> {
    val pm = context.packageManager
    return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            runCatching {
                val p = pm.getPackageInfo(pkg, 0)
                val app = p.applicationInfo ?: return@runCatching null
                val paths = listOf(app.sourceDir) + app.splitSourceDirs.orEmpty()
                InstalledApp(app.loadLabel(pm).toString(), pkg, p.versionName.orEmpty(), paths)
            }.getOrNull()
        }.distinctBy { it.pkg }.sortedBy { it.label.lowercase() }
}

private suspend fun backupApk(context: Context, app: InstalledApp): String = withContext(Dispatchers.IO) {
    require(Build.VERSION.SDK_INT >= 29) { "Sao lưu vào Download cần Android 10 trở lên." }
    val files = app.paths.map(::File)
    require(files.isNotEmpty() && files.all { it.isFile && it.canRead() }) { "Không thể đọc APK của ứng dụng này." }
    val split = files.size > 1
    val name = app.pkg.replace(Regex("[^A-Za-z0-9._-]"), "_") + "_" + System.currentTimeMillis() + if (split) ".apks" else ".apk"
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, name)
        put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/PRO_Files_APK/")
        put(MediaStore.MediaColumns.MIME_TYPE, if (split) "application/zip" else "application/vnd.android.package-archive")
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("Không tạo được tệp sao lưu.")
    try {
        val buffer = ByteArray(128 * 1024)
        suspend fun copy(src: File, out: java.io.OutputStream) {
            src.inputStream().use { input ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                }
            }
        }
        val output = resolver.openOutputStream(uri) ?: error("Không mở được tệp đích.")
        if (split) {
            ZipOutputStream(output.buffered()).use { zip ->
                files.forEachIndexed { i, f ->
                    zip.putNextEntry(ZipEntry(if (i == 0) "base.apk" else "split_${i}_${f.name}"))
                    copy(f, zip)
                    zip.closeEntry()
                }
            }
        } else output.use { copy(files.first(), it) }
        check(resolver.update(uri, ContentValues().apply {
            put(MediaStore.MediaColumns.IS_PENDING, 0)
        }, null, null) > 0) { "Không thể hoàn tất sao lưu." }
        name
    } catch (t: Throwable) {
        runCatching { resolver.delete(uri, null, null) }
        throw t
    }
}

@Composable
fun InstalledAppsDialog(onDismiss: () -> Unit, onOpenApkFiles: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var apps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        try { apps = withContext(Dispatchers.IO) { visibleApps(context) } }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { status = e.message ?: "Không thể đọc danh sách ứng dụng." }
        finally { loading = false }
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Ứng dụng đã cài đặt") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Tìm ứng dụng") }, singleLine = true)
                Text("Hiển thị ứng dụng có biểu tượng khởi chạy. Sao lưu APK không gồm dữ liệu ứng dụng.", style = MaterialTheme.typography.bodySmall)
                if (loading || busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.bodySmall)
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(apps.filter { it.label.contains(query, true) || it.pkg.contains(query, true) }, key = { it.pkg }) { app ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Text(app.label, style = MaterialTheme.typography.titleSmall)
                            Text("${app.pkg} • ${app.version}", style = MaterialTheme.typography.bodySmall)
                            Row {
                                TextButton(enabled = !busy, onClick = {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}"))) }
                                }) { Text("Thông tin") }
                                TextButton(enabled = !busy, onClick = {
                                    busy = true
                                    status = "Đang sao lưu ${app.label}..."
                                    scope.launch {
                                        try {
                                            val file = backupApk(context, app)
                                            status = "Đã lưu Download/PRO_Files_APK/$file"
                                        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                        catch (e: Exception) { status = e.message ?: "Sao lưu thất bại." }
                                        finally { busy = false }
                                    }
                                }) { Text(if (app.paths.size > 1) "Sao lưu APKS" else "Sao lưu APK") }
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Đóng") } },
        dismissButton = { TextButton(enabled = !busy, onClick = { onDismiss(); onOpenApkFiles() }) { Text("Tệp APK") } }
    )
}
