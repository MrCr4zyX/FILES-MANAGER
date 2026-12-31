package com.example.ui.components

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.util.MediaDeleteDiagnostics
import kotlinx.coroutines.*
import java.io.File

private enum class DeleteMethod(val label: String) {
    RAW("Raw File API"), MEDIA("MediaStore API"), SAF("Storage Access Framework")
}

@Composable
internal fun MediaDeleteCompatibilitySettings() {
    val context = LocalContext.current
    val app = context.applicationContext
    val prefs = remember { app.getSharedPreferences("delete_compat32", 0) }
    val scope = rememberCoroutineScope()
    var method by remember { mutableStateOf(DeleteMethod.values().firstOrNull { it.name == prefs.getString("method", "RAW") } ?: DeleteMethod.RAW) }
    var selected by remember { mutableStateOf<Uri?>(null) }
    var rawPath by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    fun report(m: DeleteMethod, result: String) {
        message = "${m.label}: $result"
        scope.launch(Dispatchers.IO) { MediaDeleteDiagnostics.compatibilityResult(app, m.name, result) }
    }
    val mediaConfirm = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        busy = false
        report(DeleteMethod.MEDIA, if (result.resultCode == Activity.RESULT_OK) "SYSTEM_APPROVED" else "CANCELLED")
        selected = null
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        selected = if (result.resultCode == Activity.RESULT_OK) result.data?.data else null
        if (selected == null) message = "Chưa chọn ảnh thử."
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Phương thức xóa (kiểm thử 3.2)", style = MaterialTheme.typography.titleSmall)
        Text("Lựa chọn được lưu riêng cho kiểm thử xóa vĩnh viễn ảnh mẫu. Nút xóa thông thường, Thùng rác và Undo không thay đổi.", style = MaterialTheme.typography.bodySmall)
        DeleteMethod.values().forEach { option ->
            Row {
                RadioButton(selected = method == option, enabled = !busy, onClick = {
                    method = option; selected = null; rawPath = ""; message = ""
                    prefs.edit().putString("method", option.name).apply()
                })
                Text(option.label, modifier = Modifier.padding(top = 12.dp))
            }
        }
        if (method == DeleteMethod.RAW) {
            OutlinedTextField(value = rawPath, onValueChange = { rawPath = it }, enabled = !busy,
                label = { Text("Đường dẫn tuyệt đối của ảnh thử") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        } else {
            OutlinedButton(enabled = !busy && (method != DeleteMethod.MEDIA || Build.VERSION.SDK_INT >= 30), onClick = {
                try {
                    val intent = if (method == DeleteMethod.MEDIA) Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
                    else Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type = "image/*"; addCategory(Intent.CATEGORY_OPENABLE); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
                    picker.launch(intent)
                } catch (_: Exception) { message = "Không mở được trình chọn ảnh." }
            }) { Text(if (selected == null) "Chọn ảnh thử" else "Đã chọn ảnh thử – chọn lại") }
        }
        OutlinedButton(enabled = !busy && if (method == DeleteMethod.RAW) rawPath.isNotBlank() else selected != null,
            onClick = { confirm = true }) { Text("Kiểm thử xóa vĩnh viễn") }
        if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall)
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Xóa vĩnh viễn ảnh thử?") },
        text = { Text("Ảnh đã chọn sẽ không vào Thùng rác và không thể Undo. Chỉ dùng ảnh mẫu. Phương thức: ${method.label}.") },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Hủy") } },
        confirmButton = { TextButton(onClick = {
            confirm = false
            val m = method; val uri = selected; val path = rawPath
            busy = true
            scope.launch {
                var waiting = false
                try {
                    when (m) {
                        DeleteMethod.RAW -> {
                            val ok = withContext(Dispatchers.IO) {
                                val f = File(path).canonicalFile
                                require(f.isAbsolute && f.isFile && f.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp"))
                                f.delete() && !f.exists()
                            }
                            report(m, if (ok) "DELETED" else "FAILED")
                        }
                        DeleteMethod.MEDIA -> {
                            require(Build.VERSION.SDK_INT >= 30 && uri != null && uri.authority == "media")
                            val request = withContext(Dispatchers.IO) { MediaStore.createDeleteRequest(app.contentResolver, listOf(uri)) }
                            mediaConfirm.launch(IntentSenderRequest.Builder(request.intentSender).build())
                            waiting = true
                        }
                        DeleteMethod.SAF -> {
                            require(uri != null && DocumentsContract.isDocumentUri(app, uri))
                            val ok = withContext(Dispatchers.IO) { DocumentsContract.deleteDocument(app.contentResolver, uri) }
                            report(m, if (ok) "PROVIDER_REPORTED_DELETED" else "FAILED")
                        }
                    }
                } catch (e: CancellationException) { throw e }
                catch (_: SecurityException) { report(m, "PERMISSION_DENIED") }
                catch (_: Exception) { report(m, "FAILED_OR_UNSUPPORTED") }
                finally { if (!waiting) { busy = false; selected = null; rawPath = "" } }
            }
        }) { Text("Xác nhận xóa") } })
}
