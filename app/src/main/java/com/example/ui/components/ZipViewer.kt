package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.FileItem
import com.example.model.ZipEntryNode
import com.example.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.zip.ZipFile

private data class ZipDisplayRow(
    val key: String,
    val displayName: String,
    val fullPath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val childCount: Int = 0
)

@Composable
fun BuiltInZipViewer(
    item: FileItem,
    folderTint: Color,
    onDismiss: () -> Unit,
    onExtractHere: (zipFile: FileItem, createSubfolder: Boolean, password: String?) -> Unit,
    onExtractSelected: (zipFile: FileItem, selectedEntryNames: Set<String>, createSubfolder: Boolean, password: String?) -> Unit = { _, _, _, _ -> },
    onPreviewEntry: (zipFile: FileItem, entryName: String, password: String?) -> Unit = { _, _, _ -> },
    onOpenExternal: () -> Unit,
    onShare: () -> Unit
) {
    var passwordDraft by remember(item.path) { mutableStateOf("") }
    var appliedPassword by remember(item.path) { mutableStateOf<String?>(null) }
    var passwordVisible by remember(item.path) { mutableStateOf(false) }
    var entries by remember(item.path) { mutableStateOf<List<ZipEntryNode>>(emptyList()) }
    var isLoading by remember(item.path) { mutableStateOf(true) }
    var errorMessage by remember(item.path) { mutableStateOf<String?>(null) }

    var currentDirPrefix by remember(item.path) { mutableStateOf("") }
    var isSearchVisible by remember(item.path) { mutableStateOf(false) }
    var searchQuery by remember(item.path) { mutableStateOf("") }
    var isSelectionMode by remember(item.path) { mutableStateOf(false) }
    var selectedEntries by remember(item.path) { mutableStateOf<Set<String>>(emptySet()) }

    BackHandler(enabled = currentDirPrefix.isNotEmpty() || isSelectionMode || isSearchVisible) {
        when {
            isSearchVisible -> {
                isSearchVisible = false
                searchQuery = ""
            }
            isSelectionMode -> {
                isSelectionMode = false
                selectedEntries = emptySet()
            }
            currentDirPrefix.isNotEmpty() -> {
                val trimmed = currentDirPrefix.trimEnd('/')
                currentDirPrefix = if (trimmed.contains('/')) {
                    trimmed.substringBeforeLast('/') + "/"
                } else {
                    ""
                }
            }
        }
    }

    LaunchedEffect(item.path, appliedPassword) {
        isLoading = true
        errorMessage = null
        val archive = File(item.path)
        entries = emptyList()
        selectedEntries = emptySet()
        currentDirPrefix = ""
        val loaded = if (archive.extension.equals("rar", true) || com.example.data.PasswordArchiveHelper.isPackageArchive(archive) ||
            (appliedPassword != null && com.example.data.PasswordArchiveHelper.supports(archive)))
            com.example.data.PasswordArchiveHelper.list(archive, appliedPassword)
        else if (com.example.data.ExtendedArchiveHelper.supports(archive))
            com.example.data.ExtendedArchiveHelper.list(archive, appliedPassword)
        else {
            val legacy = com.example.data.ZipArchiveHelper.listZipEntries(archive)
            if (legacy.isFailure && com.example.data.PasswordArchiveHelper.supports(archive))
                com.example.data.PasswordArchiveHelper.list(archive) else legacy
        }
        loaded.fold(
            onSuccess = {
                entries = it
                isLoading = false
            },
            onFailure = { err ->
                errorMessage = err.message ?: "Không thể đọc gói nén này."
                isLoading = false
            }
        )
    }

    val fileEntriesCount = remember(entries) { entries.count { !it.isDirectory } }
    val uncompressedTotal = remember(entries) { entries.sumOf { it.sizeBytes } }

    // Build either flat filtered search list or directory-level folder tree rows
    val visibleRows = remember(entries, currentDirPrefix, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        if (q.isNotEmpty()) {
            entries.filter { node ->
                node.displayName.lowercase(Locale.ROOT).contains(q) ||
                    node.entryName.lowercase(Locale.ROOT).contains(q)
            }.map { node ->
                ZipDisplayRow(
                    key = node.entryName,
                    displayName = node.displayName,
                    fullPath = node.entryName,
                    isDirectory = node.isDirectory,
                    sizeBytes = node.sizeBytes
                )
            }
        } else {
            val folderRows = LinkedHashMap<String, ZipDisplayRow>()
            val fileRows = mutableListOf<ZipDisplayRow>()

            for (node in entries) {
                val normalized = node.entryName.trimStart('/')
                if (!normalized.startsWith(currentDirPrefix)) continue
                val remainder = normalized.removePrefix(currentDirPrefix).trimEnd('/')
                if (remainder.isEmpty()) continue

                val slashIndex = remainder.indexOf('/')
                if (slashIndex >= 0 || node.isDirectory) {
                    val folderName = if (slashIndex >= 0) remainder.substring(0, slashIndex) else remainder
                    val folderKey = "$currentDirPrefix$folderName/"
                    val existing = folderRows[folderKey]
                    val addFiles = if (node.isDirectory) 0 else 1
                    folderRows[folderKey] = ZipDisplayRow(
                        key = folderKey,
                        displayName = folderName,
                        fullPath = folderKey,
                        isDirectory = true,
                        sizeBytes = (existing?.sizeBytes ?: 0L) + node.sizeBytes,
                        childCount = (existing?.childCount ?: 0) + addFiles
                    )
                } else {
                    fileRows.add(
                        ZipDisplayRow(
                            key = node.entryName,
                            displayName = remainder,
                            fullPath = node.entryName,
                            isDirectory = false,
                            sizeBytes = node.sizeBytes
                        )
                    )
                }
            }

            folderRows.values.sortedBy { it.displayName.lowercase(Locale.ROOT) } +
                fileRows.sortedBy { it.displayName.lowercase(Locale.ROOT) }
        }
    }

    val breadcrumbs = remember(currentDirPrefix) {
        buildList {
            add("Gốc" to "")
            if (currentDirPrefix.isNotEmpty()) {
                val parts = currentDirPrefix.trimEnd('/').split('/').filter { it.isNotEmpty() }
                var acc = ""
                for (p in parts) {
                    acc += "$p/"
                    add(p to acc)
                }
            }
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(8.dp)
            .testTag("built_in_zip_viewer"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 4.dp
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("zip_close_button")) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close))
                }
                Icon(
                    imageVector = Icons.Filled.FolderZip,
                    contentDescription = null,
                    tint = Color(0xFFF59E0B),
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$fileEntriesCount tệp • Gốc ${Formatters.formatFileSize(uncompressedTotal)} / Nén ${Formatters.formatFileSize(item.sizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        isSearchVisible = !isSearchVisible
                        if (!isSearchVisible) searchQuery = ""
                    },
                    modifier = Modifier.testTag("zip_search_toggle")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = stringResource(R.string.action_search),
                        tint = if (isSearchVisible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = {
                        isSelectionMode = !isSelectionMode
                        if (!isSelectionMode) selectedEntries = emptySet()
                    },
                    modifier = Modifier.testTag("zip_select_mode_toggle")
                ) {
                    Icon(
                        imageVector = if (isSelectionMode) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                        contentDescription = stringResource(R.string.action_select_items),
                        tint = if (isSelectionMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(onClick = onShare) {
                    Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.action_share))
                }
                if (item.isInstallablePackage) {
                    androidx.compose.material3.TextButton(onClick = onOpenExternal) { Text("Cài đặt") }
                } else IconButton(onClick = onOpenExternal) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = stringResource(R.string.action_open_external))
                }
            }

            if (item.extension.lowercase(Locale.ROOT) in setOf("zip", "jar", "rar", "7z", "apks", "xapk", "apkm", "aab")) {
                androidx.compose.material3.TextButton(onClick = { passwordVisible = !passwordVisible }) {
                    Text(if (appliedPassword == null) "Nhập mật khẩu gói nén" else "Đổi / xóa mật khẩu")
                }
                if (passwordVisible) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = passwordDraft, onValueChange = { passwordDraft = it },
                            label = { Text("Mật khẩu") }, singleLine = true,
                            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            modifier = Modifier.weight(1f))
                        androidx.compose.material3.TextButton(onClick = {
                            appliedPassword = passwordDraft.ifEmpty { null }
                            passwordDraft = ""; passwordVisible = false
                        }) { Text("Áp dụng") }
                    }
                }
            }

            // Search bar
            AnimatedVisibility(visible = isSearchVisible) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Tìm tệp bên trong gói nén...") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close))
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .testTag("zip_search_input")
                )
            }

            // Breadcrumb & Selection count bar
            if (searchQuery.isBlank() && entries.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        itemsIndexed(breadcrumbs) { idx, (label, prefix) ->
                            val isLast = idx == breadcrumbs.lastIndex
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = if (isLast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { currentDirPrefix = prefix }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                            if (!isLast) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    if (isSelectionMode && visibleRows.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                val keys = visibleRows.map { it.fullPath }.toSet()
                                selectedEntries = if (keys.all { it in selectedEntries }) {
                                    selectedEntries - keys
                                } else {
                                    selectedEntries + keys
                                }
                            },
                            modifier = Modifier.testTag("zip_select_all_visible_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SelectAll,
                                contentDescription = stringResource(R.string.action_select_all),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            HorizontalDivider()

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isLoading -> CircularProgressIndicator()
                    errorMessage != null -> Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(errorMessage.orEmpty(), textAlign = TextAlign.Center)
                        OutlinedButton(onClick = onOpenExternal) {
                            Text(stringResource(R.string.action_open_external))
                        }
                    }
                    entries.isEmpty() -> Text("Tệp nén đang trống.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    visibleRows.isEmpty() -> Text(
                        text = if (searchQuery.isNotBlank()) "Không tìm thấy mục khớp \"$searchQuery\"." else "Thư mục trong gói nén đang trống.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(24.dp)
                    )
                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(visibleRows, key = { it.key }) { row ->
                                val isChecked = row.fullPath in selectedEntries
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isChecked) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                    },
                                    border = BorderStroke(
                                        width = if (isChecked) 1.dp else 0.5.dp,
                                        color = if (isChecked) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            if (isSelectionMode) {
                                                selectedEntries = if (isChecked) {
                                                    selectedEntries - row.fullPath
                                                } else {
                                                    selectedEntries + row.fullPath
                                                }
                                            } else if (row.isDirectory) {
                                                currentDirPrefix = row.fullPath
                                                searchQuery = ""
                                            } else {
                                                onPreviewEntry(item, row.fullPath, appliedPassword)
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        if (isSelectionMode) {
                                            Checkbox(
                                                checked = isChecked,
                                                onCheckedChange = { checked ->
                                                    selectedEntries = if (checked) {
                                                        selectedEntries + row.fullPath
                                                    } else {
                                                        selectedEntries - row.fullPath
                                                    }
                                                }
                                            )
                                        }
                                        Icon(
                                            imageVector = if (row.isDirectory) Icons.Filled.Folder else Icons.AutoMirrored.Filled.InsertDriveFile,
                                            contentDescription = null,
                                            tint = if (row.isDirectory) folderTint else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = row.displayName,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (row.isDirectory) {
                                                    "${row.childCount} tệp • ${Formatters.formatFileSize(row.sizeBytes)}"
                                                } else if (searchQuery.isNotBlank()) {
                                                    row.fullPath
                                                } else {
                                                    "Chạm để xem nhanh • ${Formatters.formatFileSize(row.sizeBytes)}"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (!isSelectionMode) {
                                            if (row.isDirectory) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                    contentDescription = "Mở thư mục",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            } else {
                                                IconButton(
                                                    onClick = { onPreviewEntry(item, row.fullPath, appliedPassword) }
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Visibility,
                                                        contentDescription = "Xem trước tệp",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val compact = maxWidth >= 340.dp && LocalDensity.current.fontScale <= 1.15f
                if (compact && !(isSelectionMode && selectedEntries.isNotEmpty())) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { onExtractHere(item, false, appliedPassword) },
                            enabled = !isLoading && errorMessage == null && entries.isNotEmpty(),
                            modifier = Modifier.weight(1f).testTag("zip_extract_current_button"),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)) {
                            Text("Giải nén tại đây", textAlign = TextAlign.Center)
                        }
                        Button(onClick = { onExtractHere(item, true, appliedPassword) },
                            enabled = !isLoading && errorMessage == null && entries.isNotEmpty(),
                            modifier = Modifier.weight(1f).testTag("zip_extract_subfolder_button"),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)) {
                            Text("Thư mục riêng", textAlign = TextAlign.Center)
                        }
                    }
                } else Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (isSelectionMode && selectedEntries.isNotEmpty()) {
                    Button(
                        onClick = {
                            val chosen = selectedEntries
                            selectedEntries = emptySet()
                            isSelectionMode = false
                            onExtractSelected(item, chosen, true, appliedPassword)
                        },
                        enabled = !isLoading && errorMessage == null,
                        modifier = Modifier.fillMaxWidth().testTag("zip_extract_selected_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                    ) {
                        Icon(Icons.Filled.Unarchive, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Giải nén đã chọn (${selectedEntries.size})", textAlign = TextAlign.Center)
                    }
                    OutlinedButton(
                        onClick = {
                            selectedEntries = emptySet()
                            isSelectionMode = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                } else {
                    Button(
                        onClick = { onExtractHere(item, true, appliedPassword) },
                        enabled = !isLoading && errorMessage == null && entries.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().testTag("zip_extract_subfolder_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                    ) {
                        Icon(Icons.Filled.Unarchive, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Giải nén vào thư mục riêng", textAlign = TextAlign.Center)
                    }
                    OutlinedButton(
                        onClick = { onExtractHere(item, false, appliedPassword) },
                        enabled = !isLoading && errorMessage == null && entries.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().testTag("zip_extract_current_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                    ) {
                        Text("Giải nén tại đây", textAlign = TextAlign.Center)
                    }
                }
            }
            }
        }
    }
}
