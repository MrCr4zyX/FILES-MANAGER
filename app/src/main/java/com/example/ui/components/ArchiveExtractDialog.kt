package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.FileItem
import com.example.util.ArchiveDestinationPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@Composable
fun ArchiveExtractDialog(
    item: FileItem,
    policy: ArchiveDestinationPolicy,
    onDismiss: () -> Unit,
    onExtract: (File, String?) -> Unit
) {
    var folder by remember(item.path, policy) { mutableStateOf(policy.sourceParent) }
    var separateFolder by remember(item.path) { mutableStateOf(true) }
    var name by remember(item.path) {
        mutableStateOf(ArchiveDestinationPolicy.suggestedFolderName(item.name))
    }
    var password by remember(item.path) { mutableStateOf("") }
    // Only expose the existing local filesystem, and never enumerate the locked vault.
    val children by produceState<List<File>?>(null, folder, policy) {
        value = null
        value = withContext(Dispatchers.IO) {
            folder.listFiles()?.filter { policy.canBrowse(it) }
                ?.sortedBy { it.name.lowercase(Locale.ROOT) } ?: emptyList()
        }
    }
    val destination by produceState<File?>(null, folder, separateFolder, name, policy) {
        value = null
        value = withContext(Dispatchers.IO) {
            policy.destination(folder, if (separateFolder) name else null)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Giải nén đến…") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(item.name, style = MaterialTheme.typography.bodyMedium, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
                Text(folder.path, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { folder.parentFile?.let { if (policy.canBrowse(it)) folder = it } },
                        enabled = folder != policy.root
                    ) {
                        Icon(Icons.Filled.ArrowUpward, contentDescription = null)
                        Text(" Lên")
                    }
                    TextButton(onClick = { folder = policy.sourceParent }) { Text("Về vị trí tệp") }
                }
                Surface(color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small) {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(min = 48.dp, max = 136.dp)) {
                        val dirs = children
                        if (dirs == null) this.item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                        else if (dirs.isEmpty()) this.item {
                            Text("Không có thư mục con", modifier = Modifier.padding(12.dp))
                        }
                        else items(dirs, key = { it.path }) { dir ->
                            Row(Modifier.fillMaxWidth().clickable { folder = dir }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Folder, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text(dir.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = separateFolder, onCheckedChange = { separateFolder = it })
                    Spacer(Modifier.width(8.dp))
                    Text("Tạo thư mục riêng", modifier = Modifier.clickable { separateFolder = !separateFolder })
                }
                if (separateFolder) {
                    OutlinedTextField(value = name, onValueChange = { name = it },
                        label = { Text("Tên thư mục") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("archive_destination_name"))
                }
                if (item.extension.lowercase(Locale.ROOT) in setOf("zip", "jar", "rar", "7z")) {
                    OutlinedTextField(value = password, onValueChange = { password = it },
                        label = { Text("Mật khẩu (nếu có)") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth().testTag("archive_extract_password"))
                }
                Text(destination?.let { "Đích: ${it.path}" } ?: "Chọn thư mục đích hợp lệ.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            Button(
                enabled = destination != null,
                onClick = {
                    // Revalidate current inputs rather than using a potentially stale async result.
                    val target = policy.destination(folder, if (separateFolder) name else null)
                    if (target != null) onExtract(target, password.ifEmpty { null })
                },
                modifier = Modifier.testTag("archive_extract_confirm")
            ) { Text("Giải nén") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } }
    )
}
