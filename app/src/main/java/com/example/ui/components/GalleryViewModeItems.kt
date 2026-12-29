package com.example.ui.components

import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.drawable.MovieDrawable
import coil.request.ImageRequest
import coil.request.repeatCount
import com.example.R
import com.example.model.FileItem
import com.example.ui.theme.CategoryDocumentColor
import com.example.ui.theme.CategoryFolderColor
import com.example.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private val WaterfallBadgeBlue = Color(0xFF1A73E8)

@Composable
internal fun rememberThumbnailRequest(
    path: String,
    lastModified: Long,
    sizePx: Int
): ImageRequest {
    val context = LocalContext.current
    return remember(context, path, lastModified, sizePx) {
        val cacheKey = "${path}_${lastModified}_$sizePx"
        ImageRequest.Builder(context)
            .data(File(path))
            .size(sizePx)
            .repeatCount(MovieDrawable.REPEAT_INFINITE)
            .crossfade(false)
            .memoryCacheKey(cacheKey)
            .diskCacheKey(cacheKey)
            .build()
    }
}

internal object ImageAspectRatioCache {
    private val cache = LruCache<String, Float>(800)

    fun get(key: String): Float? = synchronized(cache) { cache.get(key) }

    suspend fun loadOrDecode(path: String, lastModified: Long): Float {
        val key = "${path}_$lastModified"
        get(key)?.let { return it }

        val ratio = withContext(Dispatchers.IO) {
            runCatching {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, opts)
                var w = opts.outWidth
                var h = opts.outHeight
                if (w > 0 && h > 0) {
                    val orientation = runCatching {
                        ExifInterface(path).getAttributeInt(
                            ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_NORMAL
                        )
                    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
                    if (orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
                        orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
                        orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
                        orientation == ExifInterface.ORIENTATION_TRANSVERSE
                    ) {
                        val tmp = w
                        w = h
                        h = tmp
                    }
                    (w.toFloat() / h.toFloat()).coerceIn(0.52f, 2.05f)
                } else {
                    0.85f
                }
            }.getOrDefault(0.85f)
        }
        synchronized(cache) { cache.put(key, ratio) }
        return ratio
    }
}

/**
 * Sample 1: Modern List view (thumbnail vuông bo góc trái, tên tệp 2 dòng đậm, kích thước | ngày sửa).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileModernListRow(
    item: FileItem,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    isFavorite: Boolean,
    folderTint: Color = CategoryFolderColor,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rowBg = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
    } else {
        Color.Transparent
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(rowBg)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("file_modern_list_${item.name}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                when {
                    item.isImagePreviewable -> {
                        AsyncImage(
                            model = rememberThumbnailRequest(item.path, item.lastModified, 168),
                            contentDescription = item.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (item.isGifImage) {
                            GifOverlayBadge(
                                compact = true,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(3.dp)
                            )
                        }
                    }

                    item.isVideoPreviewable -> {
                        VideoCoverImage(
                            item = item,
                            playBadgeSize = 24.dp,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    else -> {
                        FolderOrFileIcon(
                            item = item,
                            size = 52.dp,
                            folderTint = folderTint
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isFavorite) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = stringResource(R.string.action_favorite),
                            tint = CategoryDocumentColor,
                            modifier = Modifier
                                .padding(top = 3.dp)
                                .size(14.dp)
                        )
                    }
                }

                val sizeOrCount = if (item.isDirectory) {
                    if (item.childCount >= 0) "${item.childCount} mục" else "Thư mục"
                } else {
                    Formatters.formatFileSize(item.sizeBytes)
                }
                Text(
                    text = "$sizeOrCount  |  ${Formatters.formatShortDate(item.lastModified)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isSelectionMode) {
                Spacer(modifier = Modifier.width(10.dp))
                Icon(
                    imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                    contentDescription = if (isSelected) "Đã chọn" else "Chưa chọn",
                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(start = 84.dp, end = 14.dp),
            thickness = 0.6.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        )
    }
}

/**
 * Sample 2: Waterfall masonry card (giữ đúng tỉ lệ ảnh/video tự nhiên với góc bo tròn & nhãn loại tệp màu xanh ở góc trên phải).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileWaterfallCard(
    item: FileItem,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    isFavorite: Boolean,
    folderTint: Color = CategoryFolderColor,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)
    val borderStroke = if (isSelected) {
        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("file_waterfall_${item.name}"),
        shape = shape,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f)
        },
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = borderStroke
    ) {
        if (item.isImagePreviewable) {
            val cacheKey = "${item.path}_${item.lastModified}"
            val aspectRatio by produceState(
                initialValue = ImageAspectRatioCache.get(cacheKey) ?: 0.85f,
                key1 = item.path,
                key2 = item.lastModified
            ) {
                value = ImageAspectRatioCache.loadOrDecode(item.path, item.lastModified)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(aspectRatio)
            ) {
                AsyncImage(
                    model = rememberThumbnailRequest(item.path, item.lastModified, 480),
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                val extBadge = item.extension.uppercase(Locale.ROOT).takeIf { it.isNotBlank() } ?: "IMG"
                WaterfallExtBadge(
                    label = extBadge,
                    modifier = Modifier.align(Alignment.TopEnd)
                )

                if (isFavorite) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = stringResource(R.string.action_favorite),
                        tint = CategoryDocumentColor,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .size(16.dp)
                    )
                }

                if (isSelectionMode) {
                    SelectionOverlayBadge(
                        isSelected = isSelected,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                    )
                }
            }
        } else if (item.isVideoPreviewable) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.2f)
            ) {
                VideoCoverImage(
                    item = item,
                    playBadgeSize = 38.dp,
                    modifier = Modifier.fillMaxSize()
                )

                val extBadge = item.extension.uppercase(Locale.ROOT).takeIf { it.isNotBlank() } ?: "VID"
                WaterfallExtBadge(
                    label = extBadge,
                    modifier = Modifier.align(Alignment.TopEnd)
                )

                if (isSelectionMode) {
                    SelectionOverlayBadge(
                        isSelected = isSelected,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                    )
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FolderOrFileIcon(
                        item = item,
                        size = 52.dp,
                        folderTint = folderTint
                    )
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (item.isDirectory) {
                            if (item.childCount >= 0) "${item.childCount} mục" else "Thư mục"
                        } else {
                            Formatters.formatFileSize(item.sizeBytes)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }

                if (!item.isDirectory && item.extension.isNotBlank()) {
                    WaterfallExtBadge(
                        label = item.extension.uppercase(Locale.ROOT).take(5),
                        modifier = Modifier.align(Alignment.TopEnd)
                    )
                }

                if (isFavorite) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = stringResource(R.string.action_favorite),
                        tint = CategoryDocumentColor,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .size(14.dp)
                    )
                }

                if (isSelectionMode) {
                    SelectionOverlayBadge(
                        isSelected = isSelected,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                    )
                }
            }
        }
    }
}

/**
 * Sample 3: Tight 4-column edge-to-edge Grid view (ô vuông 1:1 sắc nét giống thư viện ảnh).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileGalleryGridTile(
    item: FileItem,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    isFavorite: Boolean,
    folderTint: Color = CategoryFolderColor,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
            .then(
                if (isSelected) {
                    Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary)
                } else {
                    Modifier
                }
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("file_gallery_grid_${item.name}")
    ) {
        when {
            item.isImagePreviewable -> {
                AsyncImage(
                    model = rememberThumbnailRequest(item.path, item.lastModified, 280),
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (item.isGifImage) {
                    GifOverlayBadge(
                        compact = false,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(5.dp)
                    )
                }
            }

            item.isVideoPreviewable -> {
                VideoCoverImage(
                    item = item,
                    playBadgeSize = 26.dp,
                    modifier = Modifier.fillMaxSize()
                )
            }

            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    FolderOrFileIcon(
                        item = item,
                        size = 40.dp,
                        folderTint = folderTint
                    )
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }

        if (isSelected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.20f))
            )
        }

        if (isFavorite) {
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = stringResource(R.string.action_favorite),
                tint = CategoryDocumentColor,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
                    .size(13.dp)
            )
        }

        if (isSelectionMode) {
            SelectionOverlayBadge(
                isSelected = isSelected,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
            )
        }
    }
}

@Composable
internal fun GifOverlayBadge(
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(if (compact) 4.dp else 6.dp),
        color = Color.Black.copy(alpha = 0.72f),
        contentColor = Color.White,
        modifier = modifier
    ) {
        Text(
            text = "GIF",
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = if (compact) 8.5.sp else 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.4.sp,
                lineHeight = if (compact) 10.sp else 12.sp
            ),
            color = Color.White,
            modifier = Modifier.padding(
                horizontal = if (compact) 4.dp else 6.dp,
                vertical = if (compact) 1.dp else 2.dp
            )
        )
    }
}

@Composable
private fun WaterfallExtBadge(
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(bottomStart = 8.dp, topEnd = 12.dp),
        color = WaterfallBadgeBlue,
        contentColor = Color.White,
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.3.sp
            ),
            color = Color.White,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun SelectionOverlayBadge(
    isSelected: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.45f),
        modifier = modifier
    ) {
        Icon(
            imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
            contentDescription = if (isSelected) "Đã chọn" else "Chưa chọn",
            tint = if (isSelected) MaterialTheme.colorScheme.primary else Color.White,
            modifier = Modifier
                .padding(2.dp)
                .size(20.dp)
        )
    }
}
