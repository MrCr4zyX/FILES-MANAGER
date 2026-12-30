package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.cloud.CloudFileItem
import com.example.cloud.CloudProvider
import com.example.cloud.NativeGoogleAuthHelper

@Composable
internal fun CloudSetupGuidanceDialog(
    provider: CloudProvider,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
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
            Button(onClick = onDismiss) { Text("Đã hiểu") }
        }
    )
}

@Composable
internal fun GoogleDriveSha1Dialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val pkgName = context.packageName
    val sha1 = remember(pkgName) {
        NativeGoogleAuthHelper.getCurrentAppSha1(context)
            ?: "Không đọc được SHA-1 trên thiết bị này"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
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
            Button(onClick = onDismiss) { Text("Đã hiểu") }
        }
    )
}

@Composable
internal fun CloudCreateFolderDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var folderName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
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
                onClick = { onConfirm(folderName.trim()) }
            ) { Text("Tạo") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

@Composable
internal fun CloudRenameDialog(
    target: CloudFileItem,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var newName by remember(target.id) { mutableStateOf(target.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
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
                onClick = { onConfirm(newName.trim()) }
            ) { Text("Lưu") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

@Composable
internal fun CloudDeleteConfirmDialog(
    target: CloudFileItem,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Xóa trên Cloud Drive?") },
        text = { Text("Bạn có chắc muốn xóa \"${target.name}\" khỏi ${target.provider.displayName}?") },
        confirmButton = {
            Button(onClick = onConfirm) { Text("Xóa") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}
