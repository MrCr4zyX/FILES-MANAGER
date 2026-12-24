package com.example.ui.components

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.FileCategory
import com.example.model.FileItem
import com.example.model.ViewDensity
import com.example.model.ViewPreset
import com.example.model.ViewStyle
import com.example.ui.theme.CategoryApkColor
import com.example.ui.theme.CategoryArchiveColor
import com.example.ui.theme.CategoryAudioColor
import com.example.ui.theme.CategoryCodeColor
import com.example.ui.theme.CategoryDocumentColor
import com.example.ui.theme.CategoryFolderColor
import com.example.ui.theme.CategoryImageColor
import com.example.ui.theme.CategoryOtherColor
import com.example.ui.theme.CategoryVideoColor
import com.example.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private object VideoThumbnailCache {
    private val decodeSemaphore = Semaphore(permits = 3)
    private val cache = object : LruCache<String, Bitmap>(16 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    fun get(key: String): Bitmap? = synchronized(cache) { cache.get(key) }

    suspend fun loadOrExtract(path: String, lastModified: Long): Bitmap? {
        val key = "${path}_$lastModified"
        get(key)?.let { return it }

        return decodeSemaphore.withPermit {
            get(key)?.let { return@withPermit it }
            withContext(Dispatchers.IO) {
                val bmp = extractVideoFrame(path)
                if (bmp != null) {
                    synchronized(cache) { cache.put(key, bmp) }
                }
                bmp
            }
        }
    }

    private fun extractVideoFrame(path: String): Bitmap? {
        val file = File(path)
        if (!file.exists() || !file.isFile) return null

        val retriever = MediaMetadataRetriever()
        val fromRetriever = try {
            retriever.setDataSource(path)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    -1L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    240,
                    240
                )
            } else {
                retriever.getFrameAtTime(-1L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { raw ->
                    scaleDownBitmap(raw, 240)
                }
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
        if (fromRetriever != null) return fromRetriever

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                ThumbnailUtils.createVideoThumbnail(file, Size(240, 240), null)
            }.getOrNull()
        } else {
            null
        }
    }

    private fun scaleDownBitmap(source: Bitmap, maxDim: Int): Bitmap {
        val width = source.width
        val height = source.height
        if (width <= maxDim && height <= maxDim) return source
        val ratio = minOf(maxDim.toFloat() / width.toFloat(), maxDim.toFloat() / height.toFloat())
        val targetW = (width * ratio).toInt().coerceAtLeast(1)
        val targetH = (height * ratio).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(source, targetW, targetH, true)
        if (scaled != source) source.recycle()
        return scaled
    }
}

fun categoryIcon(category: FileCategory): ImageVector = when (category) {
    FileCategory.FOLDER -> Icons.Filled.Folder
    FileCategory.IMAGE -> Icons.Filled.Image
    FileCategory.VIDEO -> Icons.Filled.VideoFile
    FileCategory.AUDIO -> Icons.Filled.AudioFile
    FileCategory.DOCUMENT -> Icons.Filled.Description
    FileCategory.ARCHIVE -> Icons.Filled.FolderZip
    FileCategory.CODE -> Icons.Filled.Code
    FileCategory.APK -> Icons.Filled.Android
    FileCategory.OTHER -> Icons.Filled.InsertDriveFile
}

fun categoryColor(
    category: FileCategory,
    isHidden: Boolean = false,
    folderTint: Color = CategoryFolderColor
): Color = when (category) {
    FileCategory.FOLDER -> if (isHidden) folderTint.copy(alpha = 0.52f) else folderTint
    FileCategory.IMAGE -> CategoryImageColor
    FileCategory.VIDEO -> CategoryVideoColor
    FileCategory.AUDIO -> CategoryAudioColor
    FileCategory.DOCUMENT -> CategoryDocumentColor
    FileCategory.ARCHIVE -> CategoryArchiveColor
    FileCategory.CODE -> CategoryCodeColor
    FileCategory.APK -> CategoryApkColor
    FileCategory.OTHER -> CategoryOtherColor
}

private fun folderBadgeIcon(folderName: String): ImageVector? {
    return when (folderName.lowercase(Locale.ROOT)) {
        "download", "downloads" -> Icons.Filled.Download
        "movies", "video", "videos" -> Icons.Filled.PlayArrow
        "pictures", "images" -> Icons.Filled.Image
        "dcim", "camera" -> Icons.Filled.CameraAlt
        "music", "audio" -> Icons.Filled.MusicNote
        "documents" -> Icons.Filled.Description
        else -> null
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileRowByPreset(
    item: FileItem,
    preset: ViewPreset,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    isFavorite: Boolean,
    folderTint: Color = CategoryFolderColor,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val iconSize: Dp
    val verticalPadding: Dp
    val titleSize = when (preset.density) {
        ViewDensity.LARGE -> {
            iconSize = 46.dp
            verticalPadding = 9.dp
            16.sp
        }

        ViewDensity.MEDIUM -> {
            iconSize = 38.dp
            verticalPadding = 7.dp
            14.5.sp
        }

        ViewDensity.SMALL -> {
            iconSize = 30.dp
            verticalPadding = 5.dp
            13.sp
        }
    }

    val rowBackground = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    } else {
        Color.Transparent
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("file_row_${item.name}"),
        color = rowBackground,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(10.dp),
        border = if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = verticalPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FolderOrFileIcon(
                item = item,
                size = iconSize,
                folderTint = folderTint
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(if (preset.density == ViewDensity.SMALL) 1.dp else 3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = titleSize,
                            fontWeight = FontWeight.Normal
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isFavorite) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = stringResource(R.string.action_favorite),
                            tint = CategoryDocumentColor,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                if (preset.style == ViewStyle.DETAIL_LIST) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (item.isDirectory) {
                                "${item.childCount} mục"
                            } else {
                                Formatters.formatFileSize(item.sizeBytes)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1.1f),
                            maxLines = 1
                        )
                        Text(
                            text = item.permissionsLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(0.7f),
                            maxLines = 1
                        )
                        Text(
                            text = Formatters.formatShortDate(item.lastModified),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f),
                            maxLines = 1
                        )
                    }
                }
            }

            if (isSelectionMode) {
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                    contentDescription = if (isSelected) "Đã chọn" else "Chưa chọn",
                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileGridTileByPreset(
    item: FileItem,
    preset: ViewPreset,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    isFavorite: Boolean,
    folderTint: Color = CategoryFolderColor,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val iconSize = when (preset.density) {
        ViewDensity.LARGE -> 52.dp
        ViewDensity.MEDIUM -> 40.dp
        ViewDensity.SMALL -> 32.dp
    }
    val textSize = when (preset.density) {
        ViewDensity.LARGE -> 13.sp
        ViewDensity.MEDIUM -> 12.sp
        ViewDensity.SMALL -> 11.sp
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("file_grid_${item.name}"),
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        } else {
            Color.Transparent
        },
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                when {
                    item.isImagePreviewable -> {
                        AsyncImage(
                            model = File(item.path),
                            contentDescription = item.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(iconSize)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }

                    item.isVideoPreviewable -> {
                        VideoThumbnailBox(
                            item = item,
                            size = iconSize,
                            cornerRadius = 10.dp
                        )
                    }

                    else -> {
                        FolderOrFileIcon(item = item, size = iconSize, folderTint = folderTint)
                    }
                }

                Text(
                    text = item.name,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = textSize),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isFavorite) {
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = stringResource(R.string.action_favorite),
                    tint = CategoryDocumentColor,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .size(13.dp)
                )
            }

            if (isSelectionMode) {
                Icon(
                    imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(18.dp)
                )
            }
        }
    }
}

@Composable
fun FolderOrFileIcon(
    item: FileItem,
    size: Dp,
    folderTint: Color = CategoryFolderColor,
    modifier: Modifier = Modifier
) {
    val tint = categoryColor(item.category, item.isHidden, folderTint)
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        if (item.isImagePreviewable) {
            AsyncImage(
                model = File(item.path),
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(8.dp))
            )
        } else if (item.isVideoPreviewable) {
            VideoThumbnailBox(
                item = item,
                size = size,
                cornerRadius = 8.dp
            )
        } else if (item.isDirectory) {
            Icon(
                imageVector = Icons.Filled.Folder,
                contentDescription = stringResource(R.string.cd_folder_icon),
                tint = tint,
                modifier = Modifier.fillMaxSize()
            )
            folderBadgeIcon(item.name)?.let { badge ->
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 1.dp, bottom = 3.dp)
                        .size(size * 0.36f)
                ) {
                    Icon(
                        imageVector = badge,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.padding(2.dp)
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(8.dp))
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = categoryIcon(item.category),
                    contentDescription = stringResource(R.string.cd_file_icon),
                    tint = tint,
                    modifier = Modifier.size(size * 0.62f)
                )
            }
        }
    }
}

@Composable
private fun VideoThumbnailBox(
    item: FileItem,
    size: Dp,
    cornerRadius: Dp
) {
    val cacheKey = "${item.path}_${item.lastModified}"
    val thumbnail by produceState<Bitmap?>(
        initialValue = VideoThumbnailCache.get(cacheKey),
        key1 = item.path,
        key2 = item.lastModified
    ) {
        if (value == null) {
            value = VideoThumbnailCache.loadOrExtract(item.path, item.lastModified)
        }
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(CategoryVideoColor.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
    ) {
        val bmp = thumbnail
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .size((size * 0.44f).coerceIn(16.dp, 24.dp))
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.58f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size((size * 0.30f).coerceIn(12.dp, 16.dp))
                )
            }
        } else {
            Icon(
                imageVector = Icons.Filled.VideoFile,
                contentDescription = stringResource(R.string.cd_file_icon),
                tint = CategoryVideoColor,
                modifier = Modifier.size(size * 0.62f)
            )
        }
    }
}

@Composable
fun EmptyDirectoryState(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_storage_empty_1797911919285),
            contentDescription = stringResource(R.string.cd_empty_illustration),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(width = 180.dp, height = 132.dp)
                .clip(RoundedCornerShape(22.dp))
        )
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onActionClick != null) {
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = onActionClick,
                modifier = Modifier.testTag("empty_state_action_button")
            ) {
                Text(text = actionLabel)
            }
        }
    }
}
