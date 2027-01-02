package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Shortcut
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.cloud.CloudFileItem
import java.util.Locale

enum class CloudViewMode(val label: String) {
    LIST("Danh sách"),
    GRID("Lưới ảnh"),
    WATERFALL("Thác nước")
}

internal enum class CloudPreviewKind {
    IMAGE,
    VIDEO,
    AUDIO,
    TEXT,
    WEB_OR_DOC
}

internal fun classifyCloudPreview(item: CloudFileItem): CloudPreviewKind {
    val mime = item.effectiveMimeType.lowercase(Locale.ROOT)
    val ext = item.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return when {
        mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp") ->
            CloudPreviewKind.IMAGE
        mime.startsWith("video/") || ext in setOf("mp4", "mkv", "webm", "mov", "3gp") ->
            CloudPreviewKind.VIDEO
        mime.startsWith("audio/") || ext in setOf("mp3", "m4a", "wav", "ogg", "flac", "aac") ->
            CloudPreviewKind.AUDIO
        mime.startsWith("text/") ||
            mime == "application/json" ||
            mime == "application/xml" ||
            mime == "application/vnd.google-apps.document" ||
            ext in setOf("txt", "md", "json", "xml", "csv", "log", "kt", "java", "py", "js", "html", "css") ->
            CloudPreviewKind.TEXT
        else -> CloudPreviewKind.WEB_OR_DOC
    }
}

fun upgradeDriveThumbUrl(url: String?, targetSizePx: Int): String? {
    val raw = url?.takeIf { it.isNotBlank() } ?: return null
    return raw.replace(Regex("=s\\d+$"), "=s$targetSizePx")
}

fun cloudFileFallbackIcon(item: CloudFileItem): ImageVector {
    if (item.effectiveIsFolder) return Icons.Filled.Folder
    val mime = item.effectiveMimeType.lowercase(Locale.ROOT)
    val ext = item.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return when {
        mime.startsWith("image/") -> Icons.Filled.Image
        mime.startsWith("video/") -> Icons.Filled.VideoFile
        mime.startsWith("audio/") -> Icons.Filled.AudioFile
        mime == "application/pdf" || ext == "pdf" -> Icons.Filled.PictureAsPdf
        mime.contains("zip") || mime.contains("rar") || mime.contains("7z") ||
            ext in setOf("zip", "rar", "7z", "tar", "gz") -> Icons.Filled.FolderZip
        mime.startsWith("text/") || mime.contains("google-apps.document") ||
            mime.contains("word") || mime.contains("sheet") || mime.contains("presentation") ->
            Icons.Filled.Description
        else -> Icons.AutoMirrored.Filled.InsertDriveFile
    }
}

@Composable
fun CloudItemThumbnail(
    item: CloudFileItem,
    accessToken: String?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val fallbackIcon = remember(item.id, item.effectiveMimeType, item.effectiveIsFolder) {
        cloudFileFallbackIcon(item)
    }
    val containerColor = if (item.effectiveIsFolder) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val iconTint = if (item.effectiveIsFolder) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(modifier = modifier.size(44.dp)) {
        val thumbUrl = item.thumbnailUrl?.takeIf { it.isNotBlank() && !item.effectiveIsFolder }
        if (thumbUrl != null) {
            val request = remember(thumbUrl, accessToken) {
                ImageRequest.Builder(context)
                    .data(thumbUrl)
                    .apply {
                        if (!accessToken.isNullOrBlank() && thumbUrl.contains("googleapis.com", ignoreCase = true)) {
                            addHeader("Authorization", "Bearer $accessToken")
                        }
                    }
                    .size(132, 132)
                    .crossfade(true)
                    .build()
            }
            SubcomposeAsyncImage(
                model = request,
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(10.dp))
                    .background(containerColor),
                loading = {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(fallbackIcon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
                    }
                },
                error = {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(fallbackIcon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
                    }
                }
            )
            if (item.effectiveMimeType.startsWith("video/", ignoreCase = true)) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        } else if (item.effectiveIsFolder) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Folder3DIcon(
                    tint = MaterialTheme.colorScheme.primary,
                    contentDescription = "Thư mục",
                    modifier = Modifier.size(38.dp)
                )
            }
        } else {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = containerColor,
                modifier = Modifier.fillMaxSize()
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = fallbackIcon,
                        contentDescription = "Tệp",
                        tint = iconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        if (item.isShortcut) {
            ShortcutMiniBadge(modifier = Modifier.align(Alignment.BottomEnd))
        }
        if (item.isGifImage) {
            GifOverlayBadge(
                compact = true,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(2.dp)
            )
        }
    }
}

@Composable
internal fun ShortcutMiniBadge(modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        tonalElevation = 2.dp,
        modifier = modifier.size(18.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Shortcut,
                contentDescription = "Lối tắt",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(11.dp)
            )
        }
    }
}

@Composable
fun CloudMediaCard(
    item: CloudFileItem,
    accessToken: String?,
    waterfall: Boolean,
    onClick: () -> Unit,
    onPreview: () -> Unit,
    onOpenInBrowser: () -> Unit,
    onDownload: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onOpenLocation: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }
    val fallbackIcon = remember(item.id, item.effectiveMimeType, item.effectiveIsFolder) {
        cloudFileFallbackIcon(item)
    }
    val thumbUrl = remember(item.thumbnailUrl, item.effectiveIsFolder, waterfall) {
        if (item.effectiveIsFolder) null
        else upgradeDriveThumbUrl(item.thumbnailUrl, if (waterfall) 560 else 420)
    }
    val isVideo = item.effectiveMimeType.startsWith("video/", ignoreCase = true)
    val waterfallRatio = remember(item.id, item.effectiveIsFolder, isVideo) {
        when {
            item.effectiveIsFolder -> 1.8f
            isVideo -> 1.35f
            else -> {
                val bucket = (item.id.hashCode() and 0x7FFFFFFF) % 4
                when (bucket) {
                    0 -> 0.72f
                    1 -> 0.90f
                    2 -> 1.15f
                    else -> 0.80f
                }
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (item.effectiveIsFolder) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("cloud_media_card_${item.id}")
    ) {
        if (item.effectiveIsFolder) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                    Folder3DIcon(
                        tint = MaterialTheme.colorScheme.primary,
                        contentDescription = "Thư mục",
                        modifier = Modifier.size(32.dp)
                    )
                    if (item.isShortcut) {
                        ShortcutMiniBadge(modifier = Modifier.align(Alignment.BottomEnd))
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (waterfall && thumbUrl != null) {
                            Modifier.aspectRatio(waterfallRatio)
                        } else {
                            Modifier.aspectRatio(1f)
                        }
                    )
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            ) {
                if (thumbUrl != null) {
                    val request = remember(thumbUrl, accessToken, waterfall) {
                        ImageRequest.Builder(context)
                            .data(thumbUrl)
                            .apply {
                                if (!accessToken.isNullOrBlank() && thumbUrl.contains("googleapis.com", ignoreCase = true)) {
                                    addHeader("Authorization", "Bearer $accessToken")
                                }
                            }
                            .size(if (waterfall) 560 else 420)
                            .crossfade(true)
                            .build()
                    }
                    SubcomposeAsyncImage(
                        model = request,
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loading = {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    fallbackIcon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        },
                        error = {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    fallbackIcon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            fallbackIcon,
                            contentDescription = item.name,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                if (isVideo) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.58f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Video",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                if (item.isShortcut) {
                    ShortcutMiniBadge(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                    )
                }

                if (item.isGifImage) {
                    GifOverlayBadge(
                        compact = false,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 6.dp, bottom = 30.dp)
                    )
                }

                Box(modifier = Modifier.align(Alignment.TopEnd)) {
                    IconButton(onClick = { menuExpanded = true }) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.45f),
                            modifier = Modifier.size(26.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = "Tùy chọn tệp Cloud",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Xem trực tuyến") },
                            leadingIcon = { Icon(Icons.Filled.Visibility, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onPreview()
                            }
                        )
                        if (!item.webUrl.isNullOrBlank()) {
                            DropdownMenuItem(
                                text = { Text("Mở trên Google Drive") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenInBrowser()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Tải xuống điện thoại") },
                            leadingIcon = { Icon(Icons.Filled.CloudDownload, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onDownload()
                            }
                        )
                        if (onOpenLocation != null) {
                            DropdownMenuItem(
                                text = { Text("Mở vị trí tệp") },
                                onClick = {
                                    menuExpanded = false
                                    onOpenLocation()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Đổi tên") },
                            leadingIcon = { Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onRename()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Xóa") },
                            leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                            )
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
