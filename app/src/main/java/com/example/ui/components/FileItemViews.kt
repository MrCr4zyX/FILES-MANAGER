package com.example.ui.components

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.os.Build
import android.os.ParcelFileDescriptor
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
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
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
import androidx.compose.ui.platform.LocalContext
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
import com.example.model.DocumentSubFilter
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

private val sharedThumbnailBudget = Semaphore(permits = 3)

internal object VideoThumbnailCache {
    private const val MAX_KB = 12 * 1024
    private val decodeSemaphore = sharedThumbnailBudget
    private val cache = object : LruCache<String, Bitmap>(MAX_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    fun get(key: String): Bitmap? = synchronized(cache) { cache.get(key) }

    fun trimMemory(aggressive: Boolean) {
        synchronized(cache) {
            if (aggressive) cache.evictAll() else cache.trimToSize(MAX_KB / 2)
        }
    }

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

internal object ApkIconCache {
    private const val MAX_KB = 8 * 1024
    private val decodeSemaphore = sharedThumbnailBudget
    private val cache = object : LruCache<String, Bitmap>(MAX_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }
    private val failedKeys = linkedSetOf<String>()

    fun get(key: String): Bitmap? = synchronized(cache) { cache.get(key) }

    fun trimMemory(aggressive: Boolean) {
        synchronized(cache) {
            if (aggressive) cache.evictAll() else cache.trimToSize(MAX_KB / 2)
        }
        if (aggressive) {
            synchronized(failedKeys) { failedKeys.clear() }
        }
    }

    suspend fun loadOrExtract(context: Context, path: String, lastModified: Long): Bitmap? {
        val key = "${path}_$lastModified"
        if (!withContext(Dispatchers.IO) { File(path).isFile }) {
            synchronized(cache) { cache.remove(key) }
            synchronized(failedKeys) { failedKeys.remove(key) }
            return null
        }
        get(key)?.let { return it }
        synchronized(failedKeys) {
            if (failedKeys.contains(key)) return null
        }

        return decodeSemaphore.withPermit {
            get(key)?.let { return@withPermit it }
            val appContext = context.applicationContext
            withContext(Dispatchers.IO) {
                val bmp = extractApkIcon(appContext, path)
                if (bmp != null) {
                    synchronized(cache) { cache.put(key, bmp) }
                } else {
                    synchronized(failedKeys) {
                        if (failedKeys.size > 500) failedKeys.clear()
                        failedKeys.add(key)
                    }
                }
                bmp
            }
        }
    }

    private fun extractApkIcon(context: Context, path: String): Bitmap? {
        val file = File(path)
        if (!file.exists() || !file.isFile) return null
        return try {
            val pm = context.packageManager
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(path, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(path, 0)
            } ?: return null

            val appInfo = pkgInfo.applicationInfo ?: return null
            appInfo.sourceDir = path
            appInfo.publicSourceDir = path

            val drawable = appInfo.loadIcon(pm) ?: return null
            drawableToBitmap(drawable, targetPx = 160)
        } catch (_: Throwable) {
            null
        }
    }

    private fun drawableToBitmap(drawable: Drawable, targetPx: Int): Bitmap? {
        if (drawable is BitmapDrawable) {
            val src = drawable.bitmap
            if (src != null && !src.isRecycled) {
                return if (src.width > targetPx || src.height > targetPx) {
                    val ratio = minOf(targetPx.toFloat() / src.width, targetPx.toFloat() / src.height)
                    val w = (src.width * ratio).toInt().coerceAtLeast(1)
                    val h = (src.height * ratio).toInt().coerceAtLeast(1)
                    Bitmap.createScaledBitmap(src, w, h, true)
                } else {
                    src
                }
            }
        }

        val iw = drawable.intrinsicWidth
        val ih = drawable.intrinsicHeight
        val isAdaptive = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            drawable is android.graphics.drawable.AdaptiveIconDrawable

        val (drawW, drawH) = when {
            isAdaptive || iw <= 0 || ih <= 0 -> targetPx to targetPx
            else -> {
                val scale = minOf(targetPx.toFloat() / iw.toFloat(), targetPx.toFloat() / ih.toFloat(), 1f)
                ((iw * scale).toInt().coerceAtLeast(1)) to ((ih * scale).toInt().coerceAtLeast(1))
            }
        }

        val bitmap = Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val left = (targetPx - drawW) / 2
        val top = (targetPx - drawH) / 2
        drawable.setBounds(left, top, left + drawW, top + drawH)
        drawable.draw(canvas)
        return bitmap
    }
}

internal object PdfThumbnailCache {
    private const val MAX_KB = 6 * 1024
    private val renderSemaphore = sharedThumbnailBudget
    private val cache = object : LruCache<String, Bitmap>(MAX_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }
    private val failedKeys = linkedSetOf<String>()

    fun get(key: String): Bitmap? = synchronized(cache) { cache.get(key) }

    fun trimMemory(aggressive: Boolean) {
        synchronized(cache) {
            if (aggressive) cache.evictAll() else cache.trimToSize(MAX_KB / 2)
        }
        if (aggressive) {
            synchronized(failedKeys) { failedKeys.clear() }
        }
    }

    suspend fun loadOrRender(path: String, lastModified: Long): Bitmap? {
        val key = "${path}_$lastModified"
        get(key)?.let { return it }
        synchronized(failedKeys) {
            if (failedKeys.contains(key)) return null
        }

        return renderSemaphore.withPermit {
            get(key)?.let { return@withPermit it }
            withContext(Dispatchers.IO) {
                val bmp = renderFirstPdfPage(path)
                if (bmp != null) {
                    synchronized(cache) { cache.put(key, bmp) }
                } else {
                    synchronized(failedKeys) {
                        if (failedKeys.size > 400) failedKeys.clear()
                        failedKeys.add(key)
                    }
                }
                bmp
            }
        }
    }

    private fun renderFirstPdfPage(path: String): Bitmap? {
        val file = File(path)
        if (!file.exists() || !file.isFile || !file.canRead()) return null
        return try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (renderer.pageCount <= 0) return null
                    renderer.openPage(0).use { page ->
                        val maxSide = 220f
                        val scale = minOf(maxSide / page.width.coerceAtLeast(1), maxSide / page.height.coerceAtLeast(1))
                        val w = (page.width * scale).toInt().coerceIn(80, 240)
                        val h = (page.height * scale).toInt().coerceIn(80, 240)
                        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(android.graphics.Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmap
                    }
                }
            }
        } catch (_: Throwable) {
            null
        }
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
    FileCategory.OTHER -> Icons.AutoMirrored.Filled.InsertDriveFile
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
                                if (item.childCount >= 0) "${item.childCount} mục" else "Thư mục"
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
                        Box(
                            modifier = Modifier
                                .size(iconSize)
                                .clip(RoundedCornerShape(10.dp))
                        ) {
                            AsyncImage(
                                model = rememberThumbnailRequest(item.path, item.lastModified, 200),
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
                model = rememberThumbnailRequest(item.path, item.lastModified, 160),
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(8.dp))
            )
            if (item.isGifImage && size >= 36.dp) {
                GifOverlayBadge(
                    compact = true,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(2.dp)
                )
            }
        } else if (item.isVideoPreviewable) {
            VideoThumbnailBox(
                item = item,
                size = size,
                cornerRadius = 8.dp
            )
        } else if (item.isApkIconExtractable) {
            ApkThumbnailBox(
                item = item,
                size = size,
                cornerRadius = 8.dp
            )
        } else if (!item.isDirectory && item.extension.equals("pdf", ignoreCase = true)) {
            PdfThumbnailBox(
                item = item,
                size = size,
                cornerRadius = 8.dp
            )
        } else if (!item.isDirectory && (item.category == FileCategory.DOCUMENT || item.extension.lowercase(Locale.ROOT) in DocumentSubFilter.TXT.extensions)) {
            val matchedDocType = DocumentSubFilter.entries.firstOrNull {
                item.extension.lowercase(Locale.ROOT) in it.extensions
            }
            if (matchedDocType != null) {
                DocumentTypePageBadge(
                    badgeLabel = matchedDocType.badgeLabel,
                    color = Color(matchedDocType.colorHex),
                    modifier = Modifier.size(width = size * 0.84f, height = size * 0.96f)
                )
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
        } else if (item.isDirectory) {
            Folder3DBadgedIcon(
                tint = tint,
                iconSize = size,
                badge = folderBadgeIcon(item.name),
                alpha = if (item.isHidden) 0.58f else 1f,
                contentDescription = stringResource(R.string.cd_folder_icon)
            )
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
private fun PdfThumbnailBox(
    item: FileItem,
    size: Dp,
    cornerRadius: Dp
) {
    val cacheKey = "${item.path}_${item.lastModified}"
    val pageBitmap by produceState<Bitmap?>(
        initialValue = PdfThumbnailCache.get(cacheKey),
        key1 = item.path,
        key2 = item.lastModified
    ) {
        if (value == null) {
            value = PdfThumbnailCache.loadOrRender(item.path, item.lastModified)
        }
    }

    val bmp = pageBitmap
    if (bmp != null) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(cornerRadius))
                .background(Color.White)
        ) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Surface(
                shape = RoundedCornerShape(3.dp),
                color = Color(0xFFEF5350),
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(2.dp)
            ) {
                Text(
                    text = "PDF",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }
    } else {
        DocumentTypePageBadge(
            badgeLabel = "PDF",
            color = Color(DocumentSubFilter.PDF.colorHex),
            modifier = Modifier.size(width = size * 0.84f, height = size * 0.96f)
        )
    }
}

@Composable
fun VideoCoverImage(
    item: FileItem,
    modifier: Modifier = Modifier,
    playBadgeSize: Dp = 34.dp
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
        modifier = modifier.background(CategoryVideoColor.copy(alpha = 0.16f)),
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
                    .size(playBadgeSize)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.56f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(playBadgeSize * 0.62f)
                )
            }
        } else {
            Icon(
                imageVector = Icons.Filled.VideoFile,
                contentDescription = stringResource(R.string.cd_file_icon),
                tint = CategoryVideoColor,
                modifier = Modifier.size(44.dp)
            )
        }
    }
}

@Composable
private fun ApkThumbnailBox(
    item: FileItem,
    size: Dp,
    cornerRadius: Dp
) {
    val context = LocalContext.current
    val cacheKey = "${item.path}_${item.lastModified}"
    val iconBitmap by produceState<Bitmap?>(
        initialValue = ApkIconCache.get(cacheKey),
        key1 = item.path,
        key2 = item.lastModified
    ) {
        if (value == null) {
            value = ApkIconCache.loadOrExtract(context, item.path, item.lastModified)
        }
    }

    val bmp = iconBitmap
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = item.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(cornerRadius))
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(cornerRadius))
                .background(CategoryApkColor.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Android,
                contentDescription = stringResource(R.string.cd_file_icon),
                tint = CategoryApkColor,
                modifier = Modifier.size(size * 0.62f)
            )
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
