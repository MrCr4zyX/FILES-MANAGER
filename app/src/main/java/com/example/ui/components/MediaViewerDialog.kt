package com.example.ui.components

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Animatable as PlatformAnimatable
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.view.WindowManager
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TextButton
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.heightIn
import coil.compose.AsyncImage
import coil.drawable.MovieDrawable
import coil.request.ImageRequest
import coil.request.repeatCount
import com.example.R
import com.example.audio.SavedAudioPlaylist
import com.example.model.FileItem
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.util.Formatters
import com.example.util.ImageCacheManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun InAppMediaViewerDialog(
    item: FileItem,
    playlist: List<FileItem>,
    textContent: String?,
    isLoading: Boolean,
    folderTint: Color,
    favoritePaths: Set<String> = emptySet(),
    videoPositions: Map<String, Int> = emptyMap(),
    videoAutoPlayNext: Boolean = false,
    onSetVideoAutoPlayNext: (Boolean) -> Unit = {},
    onSaveVideoPosition: (String, Int) -> Unit = { _, _ -> },
    onPlayVideoAsBackgroundAudio: (FileItem, Int) -> Unit = { _, _ -> },
    onSaveRotatedImage: (FileItem, Int, (Boolean) -> Unit) -> Unit = { _, _, _ -> },
    audioAutoAdvance: Boolean = false,
    savedPlaylists: List<SavedAudioPlaylist> = emptyList(),
    onLoadAllAudioSongs: suspend () -> List<FileItem> = { emptyList() },
    onResolvePlaylistItems: (List<String>) -> List<FileItem> = { emptyList() },
    onSaveAudioPlaylist: (name: String, trackPaths: List<String>, existingId: String?) -> Unit = { _, _, _ -> },
    onDeleteAudioPlaylist: (String) -> Unit = {},
    onAddTrackToAudioPlaylist: (playlistId: String, trackPath: String) -> Unit = { _, _ -> },
    onRemoveTrackFromSavedPlaylist: (playlistId: String, trackPath: String) -> Unit = { _, _ -> },
    onUpdateSavedPlaylistOrder: (playlistId: String, orderedPaths: List<String>) -> Unit = { _, _ -> },
    onDeleteAudioFile: (FileItem) -> Unit = {},
    onToggleFavorite: (String) -> Unit = {},
    onDeleteImage: (FileItem) -> Unit = {},
    onRenameImage: (FileItem, String) -> Unit = { _, _ -> },
    onLoadImageAlbums: suspend (String) -> List<FileItem> = { emptyList() },
    onAddImageToAlbum: (FileItem, FileItem?, String?, Boolean) -> Unit = { _, _, _, _ -> },
    onDismiss: () -> Unit,
    onSelectItem: (FileItem) -> Unit,
    onOpenExternal: (FileItem) -> Unit,
    onShare: (FileItem) -> Unit,
    onSaveText: (String) -> Unit,
    onExtractZip: (FileItem, Boolean, String?) -> Unit,
    onExtractSelectedZipEntries: (FileItem, Set<String>, Boolean, String?) -> Unit = { _, _, _, _ -> },
    onPreviewZipEntry: (FileItem, String, String?) -> Unit = { _, _, _ -> }
) {
    var isVideoTouchLocked by remember(item.path) { mutableStateOf(false) }

    Dialog(
        onDismissRequest = {
            if (!(item.isVideoPreviewable && isVideoTouchLocked)) {
                onDismiss()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = !(item.isVideoPreviewable && isVideoTouchLocked),
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        when {
            item.isImagePreviewable -> {
                ImageGalleryViewer(
                    item = item,
                    playlist = playlist,
                    favoritePaths = favoritePaths,
                    onToggleFavorite = onToggleFavorite,
                    onDeleteImage = onDeleteImage,
                    onRenameImage = onRenameImage,
                    onSaveRotatedImage = onSaveRotatedImage,
                    onLoadImageAlbums = onLoadImageAlbums,
                    onAddImageToAlbum = onAddImageToAlbum,
                    onDismiss = onDismiss,
                    onSelectItem = onSelectItem,
                    onOpenExternal = onOpenExternal,
                    onShare = onShare
                )
            }

            item.isVideoPreviewable -> {
                BuiltInVideoPlayerScreen(
                    item = item,
                    playlist = playlist,
                    savedPositionMs = videoPositions[item.path] ?: 0,
                    autoPlayNext = videoAutoPlayNext,
                    onAutoPlayNextChange = onSetVideoAutoPlayNext,
                    isFavorite = item.path in favoritePaths,
                    onToggleFavorite = { onToggleFavorite(item.path) },
                    onDeleteFile = onDeleteImage,
                    onRenameFile = onRenameImage,
                    onLockChanged = { isVideoTouchLocked = it },
                    onSavePosition = onSaveVideoPosition,
                    onPlayAsBackgroundAudio = onPlayVideoAsBackgroundAudio,
                    onDismiss = onDismiss,
                    onSelectItem = onSelectItem,
                    onOpenExternal = { onOpenExternal(item) },
                    onShare = { onShare(item) }
                )
            }

            item.isAudioPreviewable -> {
                BuiltInAudioPlayerScreen(
                    item = item,
                    initialPlaylist = playlist,
                    initialAutoAdvance = audioAutoAdvance,
                    savedPlaylists = savedPlaylists,
                    onLoadAllSongs = onLoadAllAudioSongs,
                    onResolvePlaylistItems = onResolvePlaylistItems,
                    onSavePlaylist = onSaveAudioPlaylist,
                    onDeletePlaylist = onDeleteAudioPlaylist,
                    onAddTrackToPlaylist = onAddTrackToAudioPlaylist,
                    onRemoveTrackFromSavedPlaylist = onRemoveTrackFromSavedPlaylist,
                    onUpdateSavedPlaylistOrder = onUpdateSavedPlaylistOrder,
                    onDeleteFile = onDeleteAudioFile,
                    onDismiss = onDismiss,
                    onSelectItem = onSelectItem
                )
            }

            item.isPdfPreviewable -> {
                BuiltInPdfViewer(
                    item = item,
                    onDismiss = onDismiss,
                    onOpenExternal = { onOpenExternal(item) },
                    onShare = { onShare(item) }
                )
            }

            item.isWordPreviewable -> {
                BuiltInWordViewer(
                    item = item,
                    onDismiss = onDismiss,
                    onOpenExternal = { onOpenExternal(item) },
                    onShare = { onShare(item) }
                )
            }

            item.isExcelPreviewable -> {
                BuiltInExcelViewer(
                    item = item,
                    onDismiss = onDismiss,
                    onOpenExternal = { onOpenExternal(item) },
                    onShare = { onShare(item) }
                )
            }

            item.isPptPreviewable -> {
                BuiltInPptViewer(
                    item = item,
                    onDismiss = onDismiss,
                    onOpenExternal = { onOpenExternal(item) },
                    onShare = { onShare(item) }
                )
            }

            item.isEpubPreviewable -> {
                BuiltInEpubViewer(
                    item = item,
                    onDismiss = onDismiss,
                    onOpenExternal = { onOpenExternal(item) },
                    onShare = { onShare(item) }
                )
            }

            item.isZipPreviewable -> {
                BuiltInZipViewer(
                    item = item,
                    folderTint = folderTint,
                    onDismiss = onDismiss,
                    onExtractHere = { zipItem, createSubfolder, password ->
                        onExtractZip(zipItem, createSubfolder, password)
                    },
                    onExtractSelected = onExtractSelectedZipEntries,
                    onPreviewEntry = onPreviewZipEntry,
                    onOpenExternal = { onOpenExternal(item) },
                    onShare = { onShare(item) }
                )
            }

            else -> {
                BuiltInTextViewer(
                    item = item,
                    textContent = textContent,
                    isLoading = isLoading,
                    onDismiss = onDismiss,
                    onOpenExternal = { onOpenExternal(item) },
                    onShare = { onShare(item) },
                    onSaveText = onSaveText
                )
            }
        }
    }
}

@Composable
private fun ImageGalleryViewer(
    item: FileItem,
    playlist: List<FileItem>,
    favoritePaths: Set<String>,
    onToggleFavorite: (String) -> Unit,
    onDeleteImage: (FileItem) -> Unit,
    onRenameImage: (FileItem, String) -> Unit,
    onSaveRotatedImage: (FileItem, Int, (Boolean) -> Unit) -> Unit,
    onLoadImageAlbums: suspend (String) -> List<FileItem>,
    onAddImageToAlbum: (FileItem, FileItem?, String?, Boolean) -> Unit,
    onDismiss: () -> Unit,
    onSelectItem: (FileItem) -> Unit,
    onOpenExternal: (FileItem) -> Unit,
    onShare: (FileItem) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val gallery = remember(playlist, if (playlist.isEmpty()) item.path else null) {
        if (playlist.isNotEmpty()) playlist else listOf(item)
    }
    val initialIndex = remember(gallery) {
        gallery.indexOfFirst { it.path == item.path }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(
        initialPage = initialIndex,
        pageCount = { gallery.size }
    )
    val thumbnailListState = rememberLazyListState()
    var showChrome by remember { mutableStateOf(true) }
    var activePageScale by remember { mutableFloatStateOf(1f) }
    var pageRotations by remember { mutableStateOf(mapOf<String, Float>()) }
    var cacheBustVersions by remember { mutableStateOf(mapOf<String, Int>()) }
    var isSavingRotation by remember { mutableStateOf(false) }
    var isSlideshowActive by remember { mutableStateOf(false) }
    var slideshowIntervalSec by remember { mutableIntStateOf(3) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDetailsDialog by remember { mutableStateOf(false) }
    var showAlbumDialog by remember { mutableStateOf(false) }
    var pausedGifPaths by remember { mutableStateOf(emptySet<String>()) }
    var detectedAnimatedPaths by remember { mutableStateOf(emptySet<String>()) }

    val currentSelectedPath by rememberUpdatedState(item.path)
    val latestSelectItem by rememberUpdatedState(onSelectItem)
    LaunchedEffect(pagerState, gallery) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page ->
                activePageScale = 1f
                gallery.getOrNull(page)?.let { target ->
                    if (target.path != currentSelectedPath) {
                        latestSelectItem(target)
                    }
                }
            }
    }

    LaunchedEffect(item.path, gallery) {
        val targetIndex = gallery.indexOfFirst { it.path == item.path }
        if (targetIndex >= 0 && targetIndex != pagerState.currentPage) {
            pagerState.animateScrollToPage(targetIndex)
        }
    }

    LaunchedEffect(isSlideshowActive, slideshowIntervalSec, gallery.size) {
        if (isSlideshowActive && gallery.size > 1) {
            while (true) {
                delay(slideshowIntervalSec * 1000L)
                val nextPage = (pagerState.currentPage + 1) % gallery.size
                pagerState.animateScrollToPage(nextPage)
            }
        }
    }

    val currentIndex = pagerState.currentPage.coerceIn(0, (gallery.size - 1).coerceAtLeast(0))
    val displayedItem = gallery.getOrElse(currentIndex) { item }
    val isFavorite = displayedItem.path in favoritePaths
    val pendingRotationDeg = ((pageRotations[displayedItem.path] ?: 0f).roundToInt() % 360 + 360) % 360
    val hasPendingRotation = pendingRotationDeg != 0
    val canSaveRotation = hasPendingRotation && !displayedItem.isGifImage
    val isCurrentGifOrAnimated = displayedItem.isGifImage || displayedItem.path in detectedAnimatedPaths
    val isCurrentAnimationPaused = displayedItem.path in pausedGifPaths

    LaunchedEffect(currentIndex, gallery.size) {
        if (gallery.size > 1) {
            thumbnailListState.animateScrollToItem((currentIndex - 2).coerceAtLeast(0))
        }
    }

    val saveCurrentRotation: () -> Unit = {
        if (canSaveRotation && !isSavingRotation) {
            val targetPath = displayedItem.path
            val targetItem = displayedItem
            val deg = pendingRotationDeg
            isSavingRotation = true
            onSaveRotatedImage(targetItem, deg) { success ->
                isSavingRotation = false
                if (success) {
                    pageRotations = pageRotations - targetPath
                    val nextVer = (cacheBustVersions[targetPath] ?: 0) + 1
                    cacheBustVersions = cacheBustVersions + (targetPath to nextVer)
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF06080D))
    ) {
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            userScrollEnabled = activePageScale <= 1.02f,
            modifier = Modifier
                .fillMaxSize()
                .testTag("image_gallery_pager")
        ) { pageIndex ->
            val pageItem = gallery[pageIndex]
            val isPageActive = pageIndex == pagerState.currentPage
            val isPagePaused = (pageItem.path in pausedGifPaths) || !isPageActive
            ZoomableGalleryImagePage(
                item = pageItem,
                rotationDegrees = pageRotations[pageItem.path] ?: 0f,
                cacheBustVersion = cacheBustVersions[pageItem.path] ?: 0,
                isActivePage = isPageActive,
                isAnimationPaused = isPagePaused,
                onAnimatableDetected = { isAnimatable ->
                    if (isAnimatable) {
                        detectedAnimatedPaths = detectedAnimatedPaths + pageItem.path
                    }
                },
                onToggleChrome = {
                    if (isSlideshowActive) isSlideshowActive = false
                    showChrome = !showChrome
                },
                onScaleChange = { newScale ->
                    if (pageIndex == pagerState.currentPage) {
                        activePageScale = newScale
                    }
                }
            )
        }

        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xCC000000), Color.Transparent)
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    isSlideshowActive = false
                    onDismiss()
                }) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = Color.White
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayedItem.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${currentIndex + 1} / ${gallery.size} • ${Formatters.formatFileSize(displayedItem.sizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }
                if (gallery.size > 1) {
                    if (isSlideshowActive) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xCC0EA5E9),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    slideshowIntervalSec = if (slideshowIntervalSec == 3) 5 else 3
                                }
                                .testTag("image_slideshow_interval_chip")
                        ) {
                            Text(
                                text = "${slideshowIntervalSec}s",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            isSlideshowActive = !isSlideshowActive
                            if (isSlideshowActive) showChrome = true
                        },
                        modifier = Modifier.testTag("image_slideshow_button")
                    ) {
                        Icon(
                            imageVector = if (isSlideshowActive) {
                                Icons.Filled.PauseCircleOutline
                            } else {
                                Icons.Filled.Slideshow
                            },
                            contentDescription = if (isSlideshowActive) "Dừng trình chiếu" else "Trình chiếu tự động",
                            tint = if (isSlideshowActive) Color(0xFF38BDF8) else Color.White
                        )
                    }
                }
                IconButton(
                    onClick = { onShare(displayedItem) },
                    modifier = Modifier.testTag("preview_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = stringResource(R.string.action_share),
                        tint = Color.White
                    )
                }
                IconButton(
                    onClick = { onOpenExternal(displayedItem) },
                    modifier = Modifier.testTag("preview_open_external_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = stringResource(R.string.action_open_external),
                        tint = Color.White
                    )
                }
            }
        }

        // Bottom stack: optional Save rotation chip + thumbnail strip + 4-action bar
        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xE605070B), Color(0xF505070B))
                        )
                    )
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (isCurrentGifOrAnimated || canSaveRotation || (hasPendingRotation && displayedItem.isGifImage)) {
                    Row(
                        modifier = Modifier
                            .padding(bottom = 8.dp, start = 12.dp, end = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isCurrentGifOrAnimated) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isCurrentAnimationPaused) Color(0xCC1E293B) else Color(0xCC0EA5E9),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable {
                                        pausedGifPaths = if (isCurrentAnimationPaused) {
                                            pausedGifPaths - displayedItem.path
                                        } else {
                                            pausedGifPaths + displayedItem.path
                                        }
                                    }
                                    .testTag("gif_play_pause_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isCurrentAnimationPaused) {
                                            Icons.Filled.PlayArrow
                                        } else {
                                            Icons.Filled.Pause
                                        },
                                        contentDescription = if (isCurrentAnimationPaused) "Phát ảnh động" else "Tạm dừng ảnh động",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (isCurrentAnimationPaused) "GIF • Tạm dừng" else "GIF • Đang phát",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        if (canSaveRotation) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color(0xE60EA5E9),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable(enabled = !isSavingRotation, onClick = saveCurrentRotation)
                                    .testTag("image_save_rotation_chip")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (isSavingRotation) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.Save,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Text(
                                        text = if (isSavingRotation) "Đang lưu ảnh..." else "Lưu xoay (${pendingRotationDeg}°)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White
                                    )
                                }
                            }
                        } else if (hasPendingRotation && displayedItem.isGifImage) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color(0xCC1E293B)
                            ) {
                                Text(
                                    text = "Xoay xem tạm (${pendingRotationDeg}°)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.88f),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                if (gallery.size > 1) {
                    LazyRow(
                        state = thumbnailListState,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("image_thumbnail_strip")
                    ) {
                        itemsIndexed(
                            items = gallery,
                            key = { idx, g -> "${idx}_${g.path}" }
                        ) { idx, thumbItem ->
                            val isSelected = idx == currentIndex
                            val ver = cacheBustVersions[thumbItem.path] ?: 0
                            val thumbRequest = remember(thumbItem.path, thumbItem.lastModified, thumbItem.sizeBytes, ver) {
                                ImageRequest.Builder(context)
                                    .data(File(thumbItem.path))
                                    .size(128)
                                    .repeatCount(0)
                                    .crossfade(false)
                                    .memoryCacheKey("${thumbItem.path}_${thumbItem.lastModified}_${thumbItem.sizeBytes}_thumb_$ver")
                                    .diskCacheKey("${thumbItem.path}_${thumbItem.lastModified}_${thumbItem.sizeBytes}_thumb_$ver")
                                    .build()
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                border = if (isSelected) BorderStroke(2.dp, Color(0xFF38BDF8)) else null,
                                color = Color(0xFF1A1F2C),
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        isSlideshowActive = false
                                        scope.launch { pagerState.animateScrollToPage(idx) }
                                    }
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    AsyncImage(
                                        model = thumbRequest,
                                        contentDescription = thumbItem.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer { alpha = if (isSelected) 1f else 0.58f }
                                    )
                                    if (thumbItem.isGifImage) {
                                        GifOverlayBadge(
                                            compact = true,
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ImageViewerBottomAction(
                        icon = Icons.Filled.RotateRight,
                        label = "Xoay",
                        tint = if (hasPendingRotation) Color(0xFF38BDF8) else Color.White,
                        onClick = {
                            val next = ((pageRotations[displayedItem.path] ?: 0f) + 90f) % 360f
                            pageRotations = pageRotations + (displayedItem.path to next)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("image_rotate_button")
                    )
                    ImageViewerBottomAction(
                        icon = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        label = "Yêu thích",
                        tint = if (isFavorite) Color(0xFFFB7185) else Color.White,
                        onClick = { onToggleFavorite(displayedItem.path) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("image_favorite_button")
                    )
                    ImageViewerBottomAction(
                        icon = Icons.Filled.Delete,
                        label = "Xóa",
                        tint = Color.White,
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("image_delete_button")
                    )
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        ImageViewerBottomAction(
                            icon = Icons.Filled.MoreHoriz,
                            label = "Thêm",
                            tint = Color.White,
                            onClick = { showMoreMenu = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("image_more_button")
                        )
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                            containerColor = Color(0xFF141821)
                        ) {
                            if (canSaveRotation) {
                                DropdownMenuItem(
                                    text = { Text("Lưu ảnh đã xoay", color = Color(0xFF38BDF8)) },
                                    leadingIcon = { Icon(Icons.Filled.Save, contentDescription = null, tint = Color(0xFF38BDF8)) },
                                    onClick = {
                                        showMoreMenu = false
                                        saveCurrentRotation()
                                    },
                                    modifier = Modifier.testTag("image_menu_save_rotation")
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Thêm vào album", color = Color.White) },
                                leadingIcon = { Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = Color.White) },
                                onClick = {
                                    showMoreMenu = false
                                    showAlbumDialog = true
                                },
                                modifier = Modifier.testTag("image_menu_add_album")
                            )
                            DropdownMenuItem(
                                text = { Text("Đổi tên", color = Color.White) },
                                leadingIcon = { Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = null, tint = Color.White) },
                                onClick = {
                                    showMoreMenu = false
                                    showRenameDialog = true
                                },
                                modifier = Modifier.testTag("image_menu_rename")
                            )
                            DropdownMenuItem(
                                text = { Text("Chi tiết", color = Color.White) },
                                leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null, tint = Color.White) },
                                onClick = {
                                    showMoreMenu = false
                                    showDetailsDialog = true
                                },
                                modifier = Modifier.testTag("image_menu_details")
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Xóa ảnh?") },
            text = { Text("Chuyển \"${displayedItem.name}\" vào Thùng rác?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteImage(displayedItem)
                    }
                ) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showRenameDialog) {
        var newName by remember(displayedItem.path) { mutableStateOf(displayedItem.name) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Đổi tên ảnh") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    label = { Text("Tên mới") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = newName.trim()
                        if (trimmed.isNotEmpty() && trimmed != displayedItem.name) {
                            onRenameImage(displayedItem, trimmed)
                        }
                        showRenameDialog = false
                    },
                    enabled = newName.trim().isNotEmpty()
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showDetailsDialog) {
        FileDetailsDialog(
            item = displayedItem,
            onDismiss = { showDetailsDialog = false }
        )
    }

    if (showAlbumDialog) {
        AddToAlbumDialog(
            imageItem = displayedItem,
            onLoadAlbums = { onLoadImageAlbums(displayedItem.path) },
            onDismiss = { showAlbumDialog = false },
            onAddToExisting = { folder, moveInstead ->
                showAlbumDialog = false
                onAddImageToAlbum(displayedItem, folder, null, moveInstead)
            },
            onCreateNewAlbum = { albumName, moveInstead ->
                showAlbumDialog = false
                onAddImageToAlbum(displayedItem, null, albumName, moveInstead)
            }
        )
    }
}

@Composable
private fun ImageViewerBottomAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(24.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.92f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AddToAlbumDialog(
    imageItem: FileItem,
    onLoadAlbums: suspend () -> List<FileItem>,
    onDismiss: () -> Unit,
    onAddToExisting: (FileItem, Boolean) -> Unit,
    onCreateNewAlbum: (String, Boolean) -> Unit
) {
    var albums by remember { mutableStateOf<List<FileItem>?>(null) }
    var newAlbumName by remember { mutableStateOf("") }
    var moveInsteadOfCopy by remember { mutableStateOf(false) }

    LaunchedEffect(imageItem.path) {
        albums = onLoadAlbums()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Thêm vào album") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !moveInsteadOfCopy,
                        onClick = { moveInsteadOfCopy = false },
                        label = { Text("Sao chép") }
                    )
                    FilterChip(
                        selected = moveInsteadOfCopy,
                        onClick = { moveInsteadOfCopy = true },
                        label = { Text("Di chuyển") }
                    )
                }

                OutlinedTextField(
                    value = newAlbumName,
                    onValueChange = { newAlbumName = it },
                    label = { Text("Tên album mới") },
                    supportingText = { Text("Tạo trong thư mục Pictures") },
                    leadingIcon = { Icon(Icons.Filled.CreateNewFolder, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Album / thư mục có sẵn",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val loaded = albums
                when {
                    loaded == null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(80.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp))
                        }
                    }

                    loaded.isEmpty() -> {
                        Text(
                            text = "Chưa tìm thấy album nào. Nhập tên ở trên để tạo mới.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(loaded, key = { it.path }) { folder ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onAddToExisting(folder, moveInsteadOfCopy) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Folder,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = folder.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${folder.childCount} mục",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreateNewAlbum(newAlbumName.trim(), moveInsteadOfCopy) },
                enabled = newAlbumName.trim().isNotEmpty()
            ) {
                Text("Tạo mới")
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
private fun ZoomableGalleryImagePage(
    item: FileItem,
    rotationDegrees: Float,
    cacheBustVersion: Int,
    isActivePage: Boolean,
    isAnimationPaused: Boolean,
    onAnimatableDetected: (Boolean) -> Unit,
    onToggleChrome: () -> Unit,
    onScaleChange: (Float) -> Unit
) {
    val context = LocalContext.current
    var scale by remember(item.path) { mutableFloatStateOf(1f) }
    var offset by remember(item.path) { mutableStateOf(Offset.Zero) }
    var pageAnimatable by remember(item.path, cacheBustVersion) { mutableStateOf<PlatformAnimatable?>(null) }
    val imageRequest = remember(item.path, item.lastModified, item.sizeBytes, item.isGifImage, cacheBustVersion) {
        ImageRequest.Builder(context)
            .data(File(item.path))
            .apply {
                if (item.isGifImage) {
                    size(if ((context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager).isLowRamDevice) 1024 else 2048)
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                        allowHardware(false)
                    }
                } else {
                    size(2048)
                }
            }
            .repeatCount(MovieDrawable.REPEAT_INFINITE)
            .allowRgb565(false)
            .memoryCacheKey("${item.path}_${item.lastModified}_${item.sizeBytes}_$cacheBustVersion")
            .diskCacheKey("${item.path}_${item.lastModified}_${item.sizeBytes}_$cacheBustVersion")
            .crossfade(false)
            .build()
    }

    LaunchedEffect(pageAnimatable, isAnimationPaused) {
        val anim = pageAnimatable ?: return@LaunchedEffect
        if (isAnimationPaused) {
            anim.stop()
        } else {
            anim.start()
        }
    }

    LaunchedEffect(isActivePage) {
        if (!isActivePage && scale != 1f) {
            scale = 1f
            offset = Offset.Zero
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(item.path) {
                detectTapGestures(
                    onTap = { onToggleChrome() },
                    onDoubleTap = {
                        if (scale > 1.15f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                        onScaleChange(scale)
                    }
                )
            }
            .pointerInput(item.path) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()

                        if (pressedCount >= 2 || scale > 1.02f) {
                            val newScale = (scale * zoomChange).coerceIn(1f, 5f)
                            scale = newScale
                            if (newScale > 1.02f) {
                                offset += panChange
                            } else {
                                offset = Offset.Zero
                            }
                            onScaleChange(scale)
                            event.changes.forEach { change ->
                                if (change.pressed) change.consume()
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = imageRequest,
            contentDescription = item.name,
            contentScale = ContentScale.Fit,
            onSuccess = { success ->
                val anim = ImageCacheManager.extractAnimatable(success.result.drawable)
                pageAnimatable = anim
                onAnimatableDetected(anim != null)
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    rotationZ = rotationDegrees,
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                )
        )
    }
}



@Composable
private fun BuiltInTextViewer(
    item: FileItem,
    textContent: String?,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit,
    onSaveText: (String) -> Unit
) {
    var isEditing by remember(item.path) { mutableStateOf(false) }
    var editableText by remember(item.path, textContent) { mutableStateOf(textContent.orEmpty()) }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(10.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 4.dp
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = Formatters.formatFileSize(item.sizeBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (item.isTextPreviewable && item.canWrite && !isLoading) {
                    IconButton(
                        onClick = {
                            if (isEditing) {
                                onSaveText(editableText)
                                isEditing = false
                            } else {
                                isEditing = true
                            }
                        },
                        modifier = Modifier.testTag("preview_edit_save_button")
                    ) {
                        Icon(
                            imageVector = if (isEditing) Icons.Filled.Save else Icons.Filled.Edit,
                            contentDescription = if (isEditing) "Lưu" else "Chỉnh sửa",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                IconButton(onClick = onShare) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = stringResource(R.string.action_share),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = onOpenExternal,
                    modifier = Modifier.testTag("preview_open_external_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = stringResource(R.string.action_open_external),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            HorizontalDivider()

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isLoading -> CircularProgressIndicator()
                    item.isTextPreviewable -> {
                        if (isEditing) {
                            OutlinedTextField(
                                value = editableText,
                                onValueChange = { editableText = it },
                                textStyle = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                            ) {
                                Text(
                                    text = textContent.orEmpty().ifEmpty { "(Tệp trống)" },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFamily
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    else -> {
                        OutlinedButton(onClick = onOpenExternal) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.action_open_external))
                        }
                    }
                }
            }
        }
    }
}



