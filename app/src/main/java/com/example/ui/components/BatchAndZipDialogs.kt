package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.model.FileItem
import com.example.util.BatchRenameConfig
import com.example.util.BatchRenameEngine
import com.example.util.BatchRenameMode
import com.example.util.CaseStyle

@Composable
fun CreateZipDialog(
    selectedCount: Int,
    defaultZipName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember(defaultZipName) { mutableStateOf(defaultZipName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.FolderZip, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Nén $selectedCount mục thành ZIP") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text("Tên tệp nén (.zip)") },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) {
                        onConfirm(trimmed)
                        onDismiss()
                    }
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("confirm_create_zip_button")
            ) {
                Text("Nén ZIP")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun BatchRenameDialog(
    items: List<FileItem>,
    onDismiss: () -> Unit,
    onConfirm: (List<Pair<String, String>>) -> Unit
) {
    var config by remember { mutableStateOf(BatchRenameConfig()) }
    var startNumInput by remember { mutableStateOf("1") }

    val previews = remember(items, config) {
        BatchRenameEngine.generatePreviews(items, config)
    }
    val hasConflicts = remember(previews) { previews.any { it.hasConflict } }
    val changedCount = remember(previews) { previews.count { it.originalName != it.newName && !it.hasConflict } }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("batch_rename_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Đổi tên hàng loạt (${items.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(BatchRenameMode.entries) { mode ->
                        FilterChip(
                            selected = config.mode == mode,
                            onClick = { config = config.copy(mode = mode) },
                            label = { Text(mode.labelVi) }
                        )
                    }
                }

                when (config.mode) {
                    BatchRenameMode.PREFIX_SUFFIX -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = config.prefix,
                                onValueChange = { config = config.copy(prefix = it) },
                                singleLine = true,
                                label = { Text("Tiền tố") },
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = config.suffix,
                                onValueChange = { config = config.copy(suffix = it) },
                                singleLine = true,
                                label = { Text("Hậu tố") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    BatchRenameMode.FIND_REPLACE -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = config.findText,
                                onValueChange = { config = config.copy(findText = it) },
                                singleLine = true,
                                label = { Text("Tìm chuỗi") },
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = config.replaceText,
                                onValueChange = { config = config.copy(replaceText = it) },
                                singleLine = true,
                                label = { Text("Thay bằng") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    BatchRenameMode.NUMBERING -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = config.baseName,
                                onValueChange = { config = config.copy(baseName = it) },
                                singleLine = true,
                                label = { Text("Tên mẫu") },
                                modifier = Modifier.weight(1.6f)
                            )
                            OutlinedTextField(
                                value = startNumInput,
                                onValueChange = { s ->
                                    val digits = s.filter { it.isDigit() }.take(5)
                                    startNumInput = digits
                                    config = config.copy(startNumber = digits.toIntOrNull() ?: 1)
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                label = { Text("Từ số") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    BatchRenameMode.CASE_STYLE -> {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(CaseStyle.entries) { style ->
                                FilterChip(
                                    selected = config.caseStyle == style,
                                    onClick = { config = config.copy(caseStyle = style) },
                                    label = { Text(style.labelVi) }
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Giữ nguyên đuôi tệp (.jpg, .pdf...)", style = MaterialTheme.typography.bodySmall)
                    Switch(
                        checked = config.keepExtension,
                        onCheckedChange = { config = config.copy(keepExtension = it) }
                    )
                }

                HorizontalDivider()

                Text(
                    text = "Xem trước thay đổi",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp, max = 220.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(previews, key = { it.originalPath }) { p ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (p.hasConflict) {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            }
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(
                                    text = p.originalName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        tint = if (p.hasConflict) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(end = 6.dp).height(14.dp)
                                    )
                                    Text(
                                        text = p.newName,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (p.hasConflict) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (p.errorReason != null) {
                                    Text(
                                        text = p.errorReason,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    Button(
                        onClick = {
                            onConfirm(previews.map { it.originalPath to it.newName })
                            onDismiss()
                        },
                        enabled = !hasConflicts && changedCount > 0,
                        modifier = Modifier.weight(1f).testTag("batch_rename_confirm_button")
                    ) {
                        Text("Áp dụng ($changedCount)")
                    }
                }
            }
        }
    }
}
