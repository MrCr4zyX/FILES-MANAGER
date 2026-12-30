@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.model.ConflictResolution
import com.example.model.FileCategory
import com.example.model.FileOperationProgress
import com.example.model.PendingPasteConflict
import com.example.model.SearchDateFilter
import com.example.model.SearchFilterConfig
import com.example.model.SearchSizeFilter
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.util.AdvancedSearchUtils
import com.example.util.ChecksumMatchState
import com.example.util.FileChecksumResult
import com.example.util.FileChecksumUtils
import com.example.util.Formatters
import kotlinx.coroutines.launch
import java.io.File

/**
 * Embedded MD5 & SHA-256 calculator and verifier for FileDetailsDialog.
 */
@Composable
fun FileChecksumSection(
    filePath: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isComputing by remember(filePath) { mutableStateOf(false) }
    var progress by remember(filePath) { mutableFloatStateOf(0f) }
    var result by remember(filePath) { mutableStateOf<FileChecksumResult?>(null) }
    var errorMessage by remember(filePath) { mutableStateOf<String?>(null) }
    var verifyInput by remember(filePath) { mutableStateOf("") }
    var copiedLabel by remember(filePath) { mutableStateOf<String?>(null) }

    fun copyHash(label: String, value: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, value))
        copiedLabel = label
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("file_checksum_section")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Fingerprint,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Mã kiểm tra toàn vẹn (MD5 / SHA-256)",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            when {
                isComputing -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                            strokeCap = StrokeCap.Round
                        )
                        Text(
                            text = "Đang tính toán mã băm... ${(progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                result != null -> {
                    val computed = result!!
                    ChecksumValueRow(
                        label = "MD5",
                        value = computed.md5,
                        copied = copiedLabel == "MD5",
                        copyTag = "checksum_copy_md5",
                        onCopy = { copyHash("MD5", computed.md5) }
                    )
                    ChecksumValueRow(
                        label = "SHA-256",
                        value = computed.sha256,
                        copied = copiedLabel == "SHA-256",
                        copyTag = "checksum_copy_sha256",
                        onCopy = { copyHash("SHA-256", computed.sha256) }
                    )

                    OutlinedTextField(
                        value = verifyInput,
                        onValueChange = { verifyInput = it },
                        label = { Text("Mã đối chiếu") },
                        supportingText = { Text("Dán mã MD5 hoặc SHA-256 để đối chiếu") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        trailingIcon = {
                            if (verifyInput.isNotEmpty()) {
                                IconButton(onClick = { verifyInput = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close))
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("checksum_verify_input")
                    )

                    val matchState = remember(verifyInput, computed) {
                        FileChecksumUtils.compareChecksum(verifyInput, computed)
                    }
                    AnimatedVisibility(visible = matchState != ChecksumMatchState.EMPTY) {
                        val isMatch = matchState == ChecksumMatchState.MATCH_MD5 ||
                            matchState == ChecksumMatchState.MATCH_SHA256
                        val badgeColor = if (isMatch) Color(0xFF16A34A) else MaterialTheme.colorScheme.error
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.testTag("checksum_verify_result")
                        ) {
                            Icon(
                                imageVector = if (isMatch) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = badgeColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = when (matchState) {
                                    ChecksumMatchState.MATCH_SHA256 -> "Khớp chính xác mã SHA-256"
                                    ChecksumMatchState.MATCH_MD5 -> "Khớp chính xác mã MD5"
                                    ChecksumMatchState.MISMATCH -> "Không khớp với tệp này"
                                    ChecksumMatchState.EMPTY -> ""
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = badgeColor
                            )
                        }
                    }
                }

                else -> {
                    errorMessage?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            isComputing = true
                            progress = 0f
                            errorMessage = null
                            scope.launch {
                                FileChecksumUtils.computeChecksums(
                                    file = File(filePath),
                                    onProgress = { pct -> progress = pct }
                                ).fold(
                                    onSuccess = { computed ->
                                        result = computed
                                        isComputing = false
                                    },
                                    onFailure = { err ->
                                        errorMessage = err.message ?: "Không thể tính mã kiểm tra."
                                        isComputing = false
                                    }
                                )
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("checksum_compute_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Fingerprint,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp).testTag("checksum_compute_icon")
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Tính MD5/SHA-256",
                            modifier = Modifier.testTag("checksum_compute_label"),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            softWrap = true
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChecksumValueRow(
    label: String,
    value: String,
    copied: Boolean,
    copyTag: String,
    onCopy: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (copied) "$label (Đã chép)" else label,
                style = MaterialTheme.typography.labelSmall,
                color = if (copied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                color = MaterialTheme.colorScheme.onSurface,
                softWrap = true,
                modifier = Modifier.fillMaxWidth().testTag("${copyTag}_value")
            )
        }
        IconButton(
            onClick = onCopy,
            modifier = Modifier.testTag(copyTag)
        ) {
            Icon(
                imageVector = Icons.Filled.ContentCopy,
                contentDescription = "Sao chép $label",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * Interactive conflict resolution dialog shown before pasting when duplicate filenames exist.
 */
@Composable
fun PasteConflictDialog(
    conflictState: PendingPasteConflict,
    onResolve: (ConflictResolution, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val current = conflictState.currentConflict ?: return
    var applyToAll by remember(conflictState.conflicts.size) {
        mutableStateOf(conflictState.remainingCount > 1)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("paste_conflict_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.WarningAmber,
                        contentDescription = null,
                        tint = Color(0xFFF59E0B),
                        modifier = Modifier.size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Tệp trùng tên tại đích",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "Mục ${conflictState.currentConflictIndex + 1}/${conflictState.conflicts.size} • ${conflictState.destinationLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = current.fileName,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            softWrap = true
                        )
                        if (!current.isDirectory) {
                            Text(
                                text = "Tệp mới: ${Formatters.formatFileSize(current.sourceSizeBytes)} • ${Formatters.formatDateTime(current.sourceModified)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Đang có: ${Formatters.formatFileSize(current.existingSizeBytes)} • ${Formatters.formatDateTime(current.existingModified)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = "Thư mục cùng tên đã tồn tại tại đích.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (conflictState.remainingCount > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { applyToAll = !applyToAll },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = applyToAll,
                            onCheckedChange = { applyToAll = it },
                            modifier = Modifier.testTag("conflict_apply_all_checkbox")
                        )
                        Text(
                            text = "Áp dụng cho tất cả ${conflictState.remainingCount} mục trùng còn lại",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onResolve(ConflictResolution.KEEP_BOTH, applyToAll) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("conflict_keep_both_button")
                    ) {
                        Text("Giữ cả hai (Tự thêm số thứ tự)")
                    }
                    ResponsiveActionGroup(minItemWidth = 96.dp) {
                        OutlinedButton(
                            onClick = { onResolve(ConflictResolution.SKIP, applyToAll) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("conflict_skip_button")
                        ) {
                            Text("Bỏ qua")
                        }
                        Button(
                            onClick = { onResolve(ConflictResolution.OVERWRITE, applyToAll) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("conflict_overwrite_button")
                        ) {
                            Text("Ghi đè")
                        }
                    }
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        }
    }
}

/**
 * Cancelable progress dialog with live percentage, item count, volume, and transfer speed.
 */
@Composable
fun FileOperationProgressDialog(
    progress: FileOperationProgress,
    onCancel: () -> Unit,
    onTogglePause: () -> Unit = {}
) {
    val percent = (progress.progressFraction * 100f).toInt().coerceIn(0, 100)

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("operation_progress_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = progress.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.weight(1f)
                    )
                    if (!progress.isIndeterminate) {
                        Text(
                            text = "$percent%",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (progress.isIndeterminate) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp),
                        strokeCap = StrokeCap.Round
                    )
                } else {
                    LinearProgressIndicator(
                        progress = { progress.progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp),
                        strokeCap = StrokeCap.Round
                    )
                }

                if (progress.currentItemName.isNotBlank()) {
                    Text(
                        text = progress.currentItemName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val volumeText = if (progress.totalBytes > 0L) {
                        "${Formatters.formatFileSize(progress.bytesProcessed)} / ${Formatters.formatFileSize(progress.totalBytes)}"
                    } else if (progress.totalItems > 0) {
                        "${progress.processedItems} / ${progress.totalItems} mục"
                    } else {
                        "Đang xử lý..."
                    }
                    Text(
                        text = volumeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (progress.speedBytesPerSec > 0L) {
                        Text(
                            text = "${Formatters.formatFileSize(progress.speedBytesPerSec)}/s",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                if (progress.canPause) {
                    OutlinedButton(onClick = onTogglePause, modifier = Modifier.fillMaxWidth()) {
                        Text(if (progress.isPaused) "Tiếp tục" else "Tạm dừng")
                    }
                }
                OutlinedButton(
                    onClick = onCancel,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("operation_cancel_button")
                ) {
                    Icon(Icons.Filled.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Hủy thao tác", softWrap = true)
                }
            }
        }
    }
}

/**
 * Compact horizontal filter chip bar rendered under the active Search bar.
 */
@Composable
fun AdvancedSearchFilterBar(
    config: SearchFilterConfig,
    onUpdateConfig: (SearchFilterConfig) -> Unit,
    onClearFilters: () -> Unit
) {
    var showCategoryMenu by remember { mutableStateOf(false) }
    var showSizeMenu by remember { mutableStateOf(false) }
    var showDateMenu by remember { mutableStateOf(false) }

    val selectableCategories = remember {
        listOf(
            null to "Mọi loại",
            FileCategory.IMAGE to "Ảnh",
            FileCategory.VIDEO to "Video",
            FileCategory.AUDIO to "Nhạc",
            FileCategory.DOCUMENT to "Tài liệu",
            FileCategory.ARCHIVE to "Tệp nén",
            FileCategory.CODE to "Mã nguồn",
            FileCategory.APK to "APK",
            FileCategory.FOLDER to "Thư mục"
        )
    }

    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .testTag("advanced_search_filter_bar"),
        contentPadding = PaddingValues(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Content search toggle
        item(key = "filter_content") {
            FilterChip(
                selected = config.searchInContent,
                onClick = { onUpdateConfig(config.copy(searchInContent = !config.searchInContent)) },
                label = { Text("Trong nội dung", maxLines = 1) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Description,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                modifier = Modifier.testTag("search_filter_content_chip")
            )
        }

        // Category filter dropdown chip
        item(key = "filter_category") {
            Box {
                FilterChip(
                    selected = config.category != null,
                    onClick = { showCategoryMenu = true },
                    label = {
                        Text(
                            text = config.category?.let { AdvancedSearchUtils.filterLabelForCategory(it) } ?: "Loại tệp",
                            maxLines = 1
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.FilterList,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.testTag("search_filter_category_chip")
                )
                DropdownMenu(
                    expanded = showCategoryMenu,
                    onDismissRequest = { showCategoryMenu = false },
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    selectableCategories.forEach { (cat, label) ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = label,
                                    fontWeight = if (config.category == cat) FontWeight.Bold else FontWeight.Normal,
                                    color = if (config.category == cat) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                showCategoryMenu = false
                                onUpdateConfig(config.copy(category = cat))
                            }
                        )
                    }
                }
            }
        }

        // Size filter dropdown chip
        item(key = "filter_size") {
            Box {
                FilterChip(
                    selected = config.sizeFilter != SearchSizeFilter.ALL,
                    onClick = { showSizeMenu = true },
                    label = {
                        Text(
                            text = if (config.sizeFilter == SearchSizeFilter.ALL) "Kích thước" else config.sizeFilter.labelVi,
                            maxLines = 1
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Straighten,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.testTag("search_filter_size_chip")
                )
                DropdownMenu(
                    expanded = showSizeMenu,
                    onDismissRequest = { showSizeMenu = false },
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    SearchSizeFilter.entries.forEach { sizeOption ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = sizeOption.labelVi,
                                    fontWeight = if (config.sizeFilter == sizeOption) FontWeight.Bold else FontWeight.Normal,
                                    color = if (config.sizeFilter == sizeOption) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                showSizeMenu = false
                                onUpdateConfig(config.copy(sizeFilter = sizeOption))
                            }
                        )
                    }
                }
            }
        }

        // Date filter dropdown chip
        item(key = "filter_date") {
            Box {
                FilterChip(
                    selected = config.dateFilter != SearchDateFilter.ALL,
                    onClick = { showDateMenu = true },
                    label = {
                        Text(
                            text = if (config.dateFilter == SearchDateFilter.ALL) "Thời gian" else config.dateFilter.labelVi,
                            maxLines = 1
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.testTag("search_filter_date_chip")
                )
                DropdownMenu(
                    expanded = showDateMenu,
                    onDismissRequest = { showDateMenu = false },
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    SearchDateFilter.entries.forEach { dateOption ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = dateOption.labelVi,
                                    fontWeight = if (config.dateFilter == dateOption) FontWeight.Bold else FontWeight.Normal,
                                    color = if (config.dateFilter == dateOption) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                showDateMenu = false
                                onUpdateConfig(config.copy(dateFilter = dateOption))
                            }
                        )
                    }
                }
            }
        }

        if (config.hasActiveFilter) {
            item(key = "filter_reset") {
                FilterChip(
                    selected = false,
                    onClick = onClearFilters,
                    label = { Text("Xóa lọc", maxLines = 1) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.testTag("search_filter_clear_chip")
                )
            }
        }
    }
}
