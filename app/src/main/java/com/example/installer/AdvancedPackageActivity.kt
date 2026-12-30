package com.example.installer

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.example.ui.theme.TepSachTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

/** Analysis screen only. Installation confirmation belongs to Android. */
class AdvancedPackageActivity : ComponentActivity() {
    private var plan by mutableStateOf<AdvancedPackageEngine.Plan?>(null)
    private var status by mutableStateOf("Phân tích gói trước khi cài.")
    private var busy by mutableStateOf(false)
    private var password by mutableStateOf("")
    private var expansion: AdvancedPackageEngine.Expansion? = null
    private var showObbConfirm by mutableStateOf(false)
    private var exported by mutableStateOf(setOf<String>())
    private val createObb = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val pending = expansion
        expansion = null
        val current = plan
        if (uri != null && pending != null && current != null) {
            launchTask("Đang xuất ${pending.name}…") {
                val chars = password.toCharArray()
                try {
                    AdvancedPackageEngine.exportExpansion(this@AdvancedPackageActivity, current, pending, uri, chars)
                    exported = exported + pending.name
                    status = "Đã xuất ${pending.name} đến vị trí bạn chọn."
                } catch (e: Exception) {
                    // The provider may have created a partial document; tell the user, never delete an existing document silently.
                    status = "Xuất OBB chưa hoàn tất; kiểm tra/xóa tệp đích dở dang. ${e.message.orEmpty()}"
                    if (e is CancellationException) throw e
                } finally { chars.fill('\u0000') }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val source = intent.getStringExtra("path")?.let { File(it) } ?: run { finish(); return }
        InstallJournal.updates.value = InstallJournal.read(this)
        setContent {
            val record by InstallJournal.updates.collectAsState()
            val confirmation by InstallJournal.confirmation.collectAsState()
            TepSachTheme {
                Surface(Modifier.fillMaxSize()) {
                    BackHandler(enabled = busy) { /* Avoid leaving a partially staged install. */ }
                    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                        .verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Cài đặt nâng cao", style = MaterialTheme.typography.titleLarge)
                        Text(source.name, style = MaterialTheme.typography.bodyMedium)
                        if (record != null) {
                            OutlinedCard(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Phiên Android: ${record?.packageName}", style = MaterialTheme.typography.titleSmall)
                                    Text(record?.message.orEmpty())
                                    if (record?.active == true) {
                                        if (confirmation != null) Button(onClick = {
                                            val action = InstallJournal.confirmation.value ?: return@Button
                                            runCatching { startActivity(action) }.onSuccess {
                                                InstallJournal.confirmation.value = null
                                            }.onFailure { status = "Không mở được xác nhận Android: ${it.message.orEmpty()}" }
                                        }, enabled = !busy) { Text("Xác nhận qua Android") }
                                        else Text("Nếu hộp thoại không còn xuất hiện, hãy hủy phiên rồi thử lại.", style = MaterialTheme.typography.bodySmall)
                                        TextButton(onClick = { launchTask("Đang hủy phiên…") {
                                            AndroidInstallBridge.cancel(this@AdvancedPackageActivity)
                                            status = "Đã yêu cầu hủy phiên. Không gỡ ứng dụng đã cài."
                                        } }, enabled = !busy) { Text("Hủy phiên") }
                                    }
                                }
                            }
                        }
                        Text(status)
                        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        if (plan == null) {
                            OutlinedTextField(password, { password = it }, modifier = Modifier.fillMaxWidth(),
                                label = { Text("Mật khẩu ZIP (nếu có)") }, singleLine = true,
                                visualTransformation = PasswordVisualTransformation(), enabled = !busy)
                            Button(onClick = {
                                launchTask("Đang phân tích gói…") {
                                    val chars = password.toCharArray()
                                    try {
                                        plan = AdvancedPackageEngine.analyze(this@AdvancedPackageActivity, source, chars)
                                        status = "Đã phân tích. Android sẽ xác minh chữ ký khi cài."
                                    } finally { chars.fill('\u0000') }
                                }
                            }, enabled = !busy && record?.active != true) { Text("Phân tích") }
                        }
                        plan?.let { current ->
                            OutlinedCard(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text(current.title, style = MaterialTheme.typography.titleMedium)
                                    Text(current.base.info.packageName)
                                    Text("Phiên bản: ${current.base.info.versionName.ifBlank { current.base.info.versionCode.toString() }}")
                                    Text("APK được chọn: ${current.selected.size}/${current.allCount}" +
                                        " (${current.variant})")
                                    Text("Dung lượng APK: ${current.totalBytes / (1024 * 1024)} MiB")
                                    Text(current.signerStatus, style = MaterialTheme.typography.bodySmall)
                                    current.installedVersion?.let { Text("Đã cài: $it • Android sẽ kiểm tra điều kiện cập nhật.") }
                                    current.selected.forEach { part -> Text(part.info.split.ifBlank { "base" }, style = MaterialTheme.typography.bodySmall) }
                                }
                            }
                            if (current.obbs.isNotEmpty()) {
                                Text("Dữ liệu OBB", style = MaterialTheme.typography.titleMedium)
                                Text("Xuất từng tệp tới vị trí được Android cho phép. Không tự ghi vào Android/obb; nếu bị hạn chế, ứng dụng có thể chưa chạy được.")
                                Text("Thư mục cần thiết: Android/obb/${current.base.info.packageName}")
                                current.obbs.forEach { obb ->
                                    OutlinedButton(onClick = {
                                        expansion = obb
                                        createObb.launch(obb.name)
                                    }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                                        Text((if (obb.name in exported) "Xuất lại " else "Xuất ") + obb.name)
                                    }
                                }
                            }
                            Button(onClick = {
                                if (current.obbs.isNotEmpty()) showObbConfirm = true else requestInstall(current)
                            }, enabled = !busy && record?.active != true, modifier = Modifier.fillMaxWidth()) { Text("Cài qua hệ thống") }
                            TextButton(onClick = {
                                current.cleanup(); plan = null; exported = emptySet(); status = "Chọn Phân tích để kiểm tra lại."
                            }, enabled = !busy && record?.active != true) { Text("Phân tích lại") }
                        }
                        TextButton(onClick = { finish() }, enabled = !busy) { Text("Đóng") }
                    }
                }
            }
            if (showObbConfirm) AlertDialog(
                onDismissRequest = { showObbConfirm = false },
                title = { Text("Gói có dữ liệu OBB") },
                text = { Text("Android sẽ chỉ cài APK. Bạn cần tự bố trí OBB đúng vị trí bằng phương thức được hệ điều hành cho phép. Tiếp tục?") },
                confirmButton = { TextButton(onClick = { showObbConfirm = false; plan?.let(::requestInstall) }) { Text("Tiếp tục") } },
                dismissButton = { TextButton(onClick = { showObbConfirm = false }) { Text("Quay lại") } }
            )
        }
    }

    private fun requestInstall(current: AdvancedPackageEngine.Plan) {
        if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
            status = "Cho phép cài ứng dụng từ Pro Files trong Android rồi nhấn Cài lại."
            runCatching { startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))) }
                .onFailure { status = "Không mở được quyền cài ứng dụng." }
            return
        }
        launchTask("Đang chuẩn bị phiên Android…") {
            AndroidInstallBridge.commit(applicationContext, current)
            status = "Đã gửi bộ APK; chờ Android yêu cầu xác nhận."
        }
    }

    private fun launchTask(message: String, work: suspend () -> Unit) {
        if (busy) return
        busy = true; status = message
        lifecycleScope.launch {
            try { work() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { status = e.message ?: "Không thể hoàn thành tác vụ." }
            finally { busy = false }
        }
    }
    override fun onDestroy() {
        // System session owns its copied APKs after commit. Never abandon it merely by closing UI.
        // On process death, disposable cache is pruned on a later analysis.
        if (!busy) plan?.cleanup()
        password = ""
        super.onDestroy()
    }
}
