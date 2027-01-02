package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.util.MediaDeleteDiagnostics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Only this new settings section is added to the existing settings dialog. */
@Composable
internal fun MediaDeleteDiagnosticSettings() {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    var recording by remember { mutableStateOf(MediaDeleteDiagnostics.enabled) }
    var busy by remember { mutableStateOf(false) }
    var size by remember { mutableStateOf(0L) }
    var failed by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }

    suspend fun refresh() {
        try {
            size = withContext(Dispatchers.IO) { MediaDeleteDiagnostics.sizeBytes(appContext) }
            failed = MediaDeleteDiagnostics.writeFailed
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true }
    }

    LaunchedEffect(Unit) { refresh() }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { MediaDeleteDiagnostics.export(appContext, uri) }
                message = "Đã xuất nhật ký TXT."
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { message = "Không thể xuất nhật ký. Hãy chọn lại vị trí lưu." }
            finally { busy = false }
            refresh()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Nhật ký chẩn đoán & hiệu năng", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Ghi giai đoạn xóa tệp và thời gian các thao tác chính. Mặc định tắt khi mở lại ứng dụng.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = recording,
                enabled = !busy,
                onCheckedChange = { value ->
                    busy = true
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { MediaDeleteDiagnostics.setRecording(value) }
                            recording = MediaDeleteDiagnostics.enabled
                            message = if (recording) "Đã bật ghi nhật ký." else "Đã tắt ghi nhật ký."
                            refresh()
                        } finally { busy = false }
                    }
                },
                modifier = Modifier.testTag("diagnostic_record_switch")
            )
        }

        Text(
            "Đã lưu: ${(size + 1023) / 1024} KB / 256 KB. Không ghi tên, đường dẫn hay nội dung tệp.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (failed) Text("Có lỗi ghi nhật ký; có thể thiếu dữ liệu.", color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall)

        OutlinedButton(
            onClick = {
                try {
                    exportLauncher.launch("ProFiles_Diagnostic_3.2.txt")
                } catch (_: Exception) { message = "Không mở được trình chọn nơi lưu." }
            },
            enabled = !busy && (size > 0L || com.example.util.PerfTrace.hasData),
            modifier = Modifier.fillMaxWidth().testTag("diagnostic_export")
        ) { Text("Xuất nhật ký TXT") }
        OutlinedButton(
            onClick = { confirmClear = true },
            enabled = !busy && (size > 0L || failed),
            modifier = Modifier.fillMaxWidth().testTag("diagnostic_clear")
        ) { Text("Xóa nhật ký") }
        if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall)
    }

    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("Xóa nhật ký chẩn đoán?") },
        text = { Text("Chỉ xóa nhật ký nội bộ, không xóa ảnh, tệp hoặc Thùng rác.") },
        confirmButton = {
            TextButton(onClick = {
                confirmClear = false
                busy = true
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { MediaDeleteDiagnostics.clear(appContext) }
                        message = "Đã xóa nhật ký."
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { message = "Không thể xóa hết nhật ký." }
                    finally { busy = false }
                    refresh()
                }
            }) { Text("Xóa") }
        },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Hủy") } }
    )
}
