package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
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
    var showPassword by remember(item.path) { mutableStateOf(false) }
    var showNewFolderPrompt by remember(item.path) { mutableStateOf(false) }
    var newFolderName by remember(item.path) { mutableStateOf("") }
    var newFolderError by remember(item.path) { mutableStateOf<String?>(null) }
    var folderRefreshTick by remember(item.path) { mutableIntStateOf(0) }

    // Only expose the existing local filesystem, and never enumerate the locked vault.
    val children by produceState<List<File>?>(null, folder, policy, folderRefreshTick) {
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
                Text(
                    item.name,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    folder.path,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextButton(
                        onClick = { folder.parentFile?.let { if (policy.canBrowse(it)) folder = it } },
                        enabled = folder != policy.root
                    ) {
                        Icon(Icons.Filled.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Lên")
                    }
                    TextButton(onClick = { folder = policy.sourceParent }) {
                        Text("Về vị trí tệp", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    TextButton(
                        onClick = {
                            newFolderName = ""
                            newFolderError = null
                            showNewFolderPrompt = true
                        },
                        modifier = Modifier.testTag("archive_new_folder_button")
                    ) {
                        Icon(Icons.Filled.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Thư mục mới")
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small
                ) {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(min = 48.dp, max = 148.dp)) {
                        val dirs = children
                        if (dirs == null) {
                            this.item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                        } else if (dirs.isEmpty()) {
                            this.item {
                                Text("Không có thư mục con", modifier = Modifier.padding(12.dp))
                            }
                        } else {
                            items(dirs, key = { it.path }) { dir ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .clickable { folder = dir }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Filled.Folder,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(dir.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable { separateFolder = !separateFolder },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = separateFolder, onCheckedChange = { separateFolder = it })
                    Spacer(Modifier.width(8.dp))
                    Text("Tạo thư mục riêng")
                }
                if (separateFolder) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Tên thư mục") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("archive_destination_name")
                    )
                }
                if (item.extension.lowercase(Locale.ROOT) in setOf("zip", "jar", "rar", "7z")) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Mật khẩu (nếu có)") },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(
                                onClick = { showPassword = !showPassword },
                                modifier = Modifier.testTag("archive_password_visibility_toggle")
                            ) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showPassword) "Ẩn mật khẩu" else "Hiện mật khẩu"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("archive_extract_password")
                    )
                }
                Text(
                    destination?.let { "Đích: ${it.path}" } ?: "Chọn thư mục đích hợp lệ.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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

    if (showNewFolderPrompt) {
        AlertDialog(
            onDismissRequest = { showNewFolderPrompt = false },
            title = { Text("Tạo thư mục đích") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = newFolderName,
                        onValueChange = {
                            newFolderName = it
                            newFolderError = null
                        },
                        label = { Text("Tên thư mục mới") },
                        singleLine = true,
                        isError = newFolderError != null,
                        supportingText = newFolderError?.let { err -> { Text(err) } },
                        modifier = Modifier.fillMaxWidth().testTag("archive_new_folder_input")
                    )
                }
            },
            confirmButton = {
                val trimmed = newFolderName.trim()
                Button(
                    enabled = trimmed.isNotEmpty(),
                    onClick = {
                        val candidate = policy.destination(folder, trimmed)
                        if (candidate == null) {
                            newFolderError = "Tên thư mục không hợp lệ."
                        } else if (candidate.exists() && !candidate.isDirectory) {
                            newFolderError = "Đã tồn tại tệp trùng tên."
                        } else if (candidate.isDirectory || candidate.mkdirs()) {
                            folder = candidate
                            folderRefreshTick++
                            showNewFolderPrompt = false
                        } else {
                            newFolderError = "Không thể tạo thư mục tại vị trí này."
                        }
                    }
                ) { Text("Tạo") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderPrompt = false }) { Text("Hủy") }
            }
        )
    }
}
