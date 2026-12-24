package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.FileItem
import com.example.model.MediaFolderGroup
import com.example.model.QuickFilter
import java.io.File

/**
 * Groups images or videos by their parent folder so users can switch between
 * "Tất cả" and each source folder (e.g. Camera, Screenshots, Download, Zalo).
 */
fun buildMediaFolderGroups(
    items: List<FileItem>,
    fallbackRootLabel: String
): List<MediaFolderGroup> {
    if (items.isEmpty()) return emptyList()

    val byParent = linkedMapOf<String, MutableList<FileItem>>()
    for (item in items) {
        val parentPath = File(item.path).parent ?: ""
        byParent.getOrPut(parentPath) { mutableListOf() }.add(item)
    }

    val baseNameCounts = mutableMapOf<String, Int>()
    byParent.keys.forEach { folderPath ->
        val baseName = File(folderPath).name.ifBlank { fallbackRootLabel }
        baseNameCounts[baseName] = (baseNameCounts[baseName] ?: 0) + 1
    }

    return byParent.entries
        .map { (folderPath, groupItems) ->
            val folderFile = File(folderPath)
            val baseName = folderFile.name.ifBlank { fallbackRootLabel }
            val displayName = if ((baseNameCounts[baseName] ?: 0) > 1) {
                val grandParentName = folderFile.parentFile?.name
                if (!grandParentName.isNullOrBlank()) "$grandParentName/$baseName" else baseName
            } else {
                baseName
            }
            MediaFolderGroup(
                folderPath = folderPath,
                displayName = displayName,
                itemCount = groupItems.size,
                coverItem = groupItems.first()
            )
        }
        .sortedWith(
            compareByDescending<MediaFolderGroup> { it.itemCount }
                .thenBy { it.displayName.lowercase() }
        )
}

@Composable
fun MediaFolderGroupBar(
    quickFilter: QuickFilter,
    totalCount: Int,
    groups: List<MediaFolderGroup>,
    selectedFolderPath: String?,
    folderTint: Color,
    rootPath: String,
    onSelectGroup: (String?) -> Unit,
    onOpenSourceFolder: (folderPath: String, label: String) -> Unit
) {
    val activeGroup = groups.firstOrNull { it.folderPath == selectedFolderPath }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
    ) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("media_folder_group_row"),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item(key = "__all__") {
                MediaGroupPillChip(
                    label = "Tất cả",
                    count = totalCount,
                    selected = selectedFolderPath == null,
                    coverItem = null,
                    leadingIcon = if (quickFilter == QuickFilter.VIDEOS) {
                        Icons.Filled.VideoLibrary
                    } else {
                        Icons.Filled.Collections
                    },
                    iconTint = MaterialTheme.colorScheme.primary,
                    onClick = { onSelectGroup(null) },
                    modifier = Modifier.testTag("media_group_chip_all")
                )
            }

            items(groups, key = { it.folderPath }) { group ->
                val isSelected = selectedFolderPath == group.folderPath
                MediaGroupPillChip(
                    label = group.displayName,
                    count = group.itemCount,
                    selected = isSelected,
                    coverItem = group.coverItem,
                    leadingIcon = Icons.Filled.Folder,
                    iconTint = folderTint,
                    onClick = { onSelectGroup(group.folderPath) },
                    modifier = Modifier.testTag("media_group_chip_${group.displayName}")
                )
            }
        }

        if (activeGroup != null) {
            val relativePath = formatRelativeFolderPath(activeGroup.folderPath, rootPath)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 10.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Folder,
                        contentDescription = null,
                        tint = folderTint,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "$relativePath • ${activeGroup.itemCount} mục",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    contentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onOpenSourceFolder(activeGroup.folderPath, activeGroup.displayName) }
                        .testTag("media_group_open_folder_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Mở thư mục",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = "Mở thư mục gốc",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaGroupPillChip(
    label: String,
    count: Int,
    selected: Boolean,
    coverItem: FileItem?,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 12.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (coverItem != null && coverItem.isImagePreviewable) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surface)
                ) {
                    AsyncImage(
                        model = File(coverItem.path),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (selected) contentColor else iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.width(7.dp))

            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.width(6.dp))

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (selected) {
                    contentColor.copy(alpha = 0.18f)
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                },
                contentColor = contentColor
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = contentColor,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                )
            }
        }
    }
}

private fun formatRelativeFolderPath(folderPath: String, rootPath: String): String {
    if (folderPath.isBlank()) return "Local Data"
    if (rootPath.isNotBlank() && folderPath.startsWith(rootPath)) {
        val rel = folderPath.removePrefix(rootPath).trimStart(File.separatorChar)
        return rel.ifBlank { "Local Data" }
    }
    return folderPath
}
