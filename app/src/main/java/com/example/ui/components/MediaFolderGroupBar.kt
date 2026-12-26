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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.model.WorkspaceTab
import java.io.File

/**
 * Groups images or videos by their parent folder so users can browse
 * "Tất cả" and each source folder. Recently opened folders are promoted
 * immediately next to "Tất cả", followed by remaining folders sorted by item count.
 */
fun buildMediaFolderGroups(
    items: List<FileItem>,
    fallbackRootLabel: String,
    recentFolderPaths: List<String> = emptyList()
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

    val recentRankMap = recentFolderPaths.withIndex().associate { (index, path) -> path to index }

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
            compareBy<MediaFolderGroup> { recentRankMap[it.folderPath] ?: Int.MAX_VALUE }
                .thenByDescending { it.itemCount }
                .thenBy { it.displayName.lowercase() }
        )
}

@Composable
fun MediaFolderChipBar(
    quickFilter: QuickFilter,
    totalCount: Int,
    groups: List<MediaFolderGroup>,
    selectedFolderPath: String?,
    onSelectGroup: (String) -> Unit
) {
    val listState = rememberLazyListState()

    LaunchedEffect(selectedFolderPath, groups.firstOrNull()?.folderPath) {
        if (selectedFolderPath != null) {
            listState.animateScrollToItem(0)
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        LazyRow(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("media_folder_chip_bar"),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item(key = WorkspaceTab.ALL_MEDIA_GROUP_KEY) {
                val isSelected = selectedFolderPath == WorkspaceTab.ALL_MEDIA_GROUP_KEY
                MediaFolderFilterChip(
                    label = "Tất cả",
                    count = totalCount,
                    isSelected = isSelected,
                    leadingContent = {
                        Icon(
                            imageVector = if (quickFilter == QuickFilter.VIDEOS) {
                                Icons.Filled.VideoLibrary
                            } else {
                                Icons.Filled.Collections
                            },
                            contentDescription = null,
                            tint = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = { onSelectGroup(WorkspaceTab.ALL_MEDIA_GROUP_KEY) },
                    modifier = Modifier.testTag("media_chip_all")
                )
            }

            items(groups, key = { it.folderPath }) { group ->
                val isSelected = selectedFolderPath == group.folderPath
                MediaFolderFilterChip(
                    label = group.displayName,
                    count = group.itemCount,
                    isSelected = isSelected,
                    leadingContent = {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(6.dp))
                        ) {
                            MediaCoverThumbnail(
                                item = group.coverItem,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    },
                    onClick = { onSelectGroup(group.folderPath) },
                    modifier = Modifier.testTag("media_chip_${group.displayName}")
                )
            }
        }
    }
}

@Composable
private fun MediaFolderFilterChip(
    label: String,
    count: Int,
    isSelected: Boolean,
    leadingContent: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f)
    }
    val contentColor = if (isSelected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val borderColor = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    }
    val badgeBg = if (isSelected) {
        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.22f)
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    }

    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            leadingContent()
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 148.dp)
            )
            Surface(
                shape = CircleShape,
                color = badgeBg,
                contentColor = contentColor
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = contentColor,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
fun MediaFolderGroupsGrid(
    quickFilter: QuickFilter,
    totalCount: Int,
    allPreviewCovers: List<FileItem>,
    groups: List<MediaFolderGroup>,
    isWideScreen: Boolean,
    onSelectGroup: (String) -> Unit
) {
    val columns = if (isWideScreen) 4 else 2

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = Modifier
            .fillMaxSize()
            .testTag("media_folder_groups_grid"),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = WorkspaceTab.ALL_MEDIA_GROUP_KEY) {
            MediaAllAlbumCard(
                quickFilter = quickFilter,
                totalCount = totalCount,
                covers = allPreviewCovers,
                onClick = { onSelectGroup(WorkspaceTab.ALL_MEDIA_GROUP_KEY) },
                modifier = Modifier.testTag("media_group_card_all")
            )
        }

        items(groups, key = { it.folderPath }) { group ->
            MediaFolderAlbumCard(
                label = "${group.displayName}(${group.itemCount})",
                coverItem = group.coverItem,
                onClick = { onSelectGroup(group.folderPath) },
                modifier = Modifier.testTag("media_group_card_${group.displayName}")
            )
        }
    }
}

@Composable
private fun MediaAllAlbumCard(
    quickFilter: QuickFilter,
    totalCount: Int,
    covers: List<FileItem>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(3.dp)
                .clip(RoundedCornerShape(4.dp))
        ) {
            if (covers.size >= 4) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        MediaCoverThumbnail(item = covers[0], modifier = Modifier.weight(1f).fillMaxHeight())
                        MediaCoverThumbnail(item = covers[1], modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        MediaCoverThumbnail(item = covers[2], modifier = Modifier.weight(1f).fillMaxHeight())
                        MediaCoverThumbnail(item = covers[3], modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                }
            } else if (covers.isNotEmpty()) {
                MediaCoverThumbnail(
                    item = covers.first(),
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (quickFilter == QuickFilter.VIDEOS) {
                            Icons.Filled.VideoLibrary
                        } else {
                            Icons.Filled.Collections
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color(0xBD000000))
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "Tất cả($totalCount)",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MediaFolderAlbumCard(
    label: String,
    coverItem: FileItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(3.dp)
                .clip(RoundedCornerShape(4.dp))
        ) {
            MediaCoverThumbnail(
                item = coverItem,
                modifier = Modifier.fillMaxSize()
            )

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color(0xBD000000))
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MediaCoverThumbnail(
    item: FileItem,
    modifier: Modifier = Modifier
) {
    if (item.isImagePreviewable) {
        AsyncImage(
            model = File(item.path),
            contentDescription = item.name,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else if (item.isVideoPreviewable) {
        VideoCoverImage(
            item = item,
            modifier = modifier,
            playBadgeSize = 32.dp
        )
    } else {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
        }
    }
}

@Composable
fun MediaActiveGroupHeader(
    selectedFolderPath: String,
    activeGroup: MediaFolderGroup?,
    totalCount: Int,
    folderTint: Color,
    rootPath: String,
    onBackToGroups: () -> Unit,
    onOpenSourceFolder: (folderPath: String, label: String) -> Unit
) {
    val isAll = selectedFolderPath == WorkspaceTab.ALL_MEDIA_GROUP_KEY || activeGroup == null
    val title = if (isAll) "Tất cả ($totalCount)" else "${activeGroup.displayName} (${activeGroup.itemCount})"
    val subtitle = if (isAll) {
        "Tất cả thư mục"
    } else {
        formatRelativeFolderPath(activeGroup.folderPath, rootPath)
    }

    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBackToGroups,
                modifier = Modifier.testTag("media_group_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Quay lại danh sách nhóm",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!isAll) {
                Spacer(modifier = Modifier.width(6.dp))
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
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Folder,
                            contentDescription = null,
                            tint = folderTint,
                            modifier = Modifier.size(14.dp)
                        )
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

private fun formatRelativeFolderPath(folderPath: String, rootPath: String): String {
    if (folderPath.isBlank()) return "Local Data"
    if (rootPath.isNotBlank() && folderPath.startsWith(rootPath)) {
        val rel = folderPath.removePrefix(rootPath).trimStart(File.separatorChar)
        return rel.ifBlank { "Local Data" }
    }
    return folderPath
}
