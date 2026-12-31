package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.PlaylistRemove
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import com.example.util.WallpaperImageOptimizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.audio.AudioPlaybackController
import com.example.audio.AudioPlaybackState
import com.example.audio.PLAYLIST_ID_ALL_SONGS
import com.example.audio.PLAYLIST_ID_UNSAVED
import com.example.audio.PLAYLIST_LABEL_ALL_SONGS
import com.example.audio.PLAYLIST_LABEL_UNSAVED
import com.example.audio.PlaybackMode
import com.example.audio.SavedAudioPlaylist
import com.example.model.FileItem
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.util.LrcParser
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun BuiltInAudioPlayerScreen(
    item: FileItem,
    initialPlaylist: List<FileItem>,
    initialAutoAdvance: Boolean,
    savedPlaylists: List<SavedAudioPlaylist>,
    onLoadAllSongs: suspend () -> List<FileItem>,
    onResolvePlaylistItems: (List<String>) -> List<FileItem>,
    onSavePlaylist: (name: String, trackPaths: List<String>, existingId: String?) -> Unit,
    onDeletePlaylist: (playlistId: String) -> Unit,
    onAddTrackToPlaylist: (playlistId: String, trackPath: String) -> Unit,
    onRemoveTrackFromSavedPlaylist: (playlistId: String, trackPath: String) -> Unit,
    onUpdateSavedPlaylistOrder: (playlistId: String, orderedPaths: List<String>) -> Unit = { _, _ -> },
    onDeleteFile: (FileItem) -> Unit,
    onDismiss: () -> Unit,
    onSelectItem: (FileItem) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val audioMetaFlow = remember {
        AudioPlaybackController.state
            .map { it.copy(positionMs = 0) }
            .distinctUntilChanged()
    }
    val initialMeta = remember {
        AudioPlaybackController.currentStateSnapshot().copy(positionMs = 0)
    }
    val audioState by audioMetaFlow.collectAsStateWithLifecycle(
        initialValue = initialMeta
    )
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 2 })

    // Request POST_NOTIFICATIONS on Android 13+ so background notification controls appear
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Track one-way handoff direction so switching tracks from a folder never ping-pongs
    // with the previously active track in AudioPlaybackController.
    var hasSyncedInitialTrack by remember { mutableStateOf(false) }
    var lastControllerSyncedPath by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(item.path) {
        // Ignore updates that originated from the controller itself (Next/Prev/Queue tap).
        if (lastControllerSyncedPath == item.path) {
            hasSyncedInitialTrack = true
            return@LaunchedEffect
        }
        hasSyncedInitialTrack = false
        AudioPlaybackController.playTrack(
            context = context,
            item = item,
            playlist = initialPlaylist,
            autoAdvance = initialAutoAdvance
        )
        lastControllerSyncedPath = item.path
        hasSyncedInitialTrack = true
    }

    val activeTrack = audioState.currentItem
    LaunchedEffect(activeTrack?.path, hasSyncedInitialTrack) {
        if (!hasSyncedInitialTrack) return@LaunchedEffect
        if (activeTrack != null && activeTrack.path != item.path) {
            lastControllerSyncedPath = activeTrack.path
            onSelectItem(activeTrack)
        }
    }

    val isControllerAligned = activeTrack?.path == item.path
    val effectiveTrack = if (isControllerAligned) activeTrack else item
    val effectivePlaylist = if (isControllerAligned) {
        audioState.playlist.ifEmpty { initialPlaylist.ifEmpty { listOf(item) } }
    } else {
        initialPlaylist.ifEmpty { listOf(item) }
    }
    val displayTitle = if (isControllerAligned) {
        audioState.title.ifBlank { effectiveTrack.name.substringBeforeLast('.') }
    } else {
        item.name.substringBeforeLast('.').ifBlank { item.name }
    }
    val displayArtist = if (isControllerAligned) {
        audioState.artist.ifBlank { "Nghệ sĩ không rõ" }
    } else {
        "Tệp âm thanh cục bộ"
    }

    // Dialog / menu states
    var showPlayingMenu by remember { mutableStateOf(false) }
    var showPlaylistMenu by remember { mutableStateOf(false) }
    var showPlaylistSelector by remember { mutableStateOf(false) }
    var showAddToPlaylistDialog by remember { mutableStateOf(false) }
    var showSavePlaylistDialog by remember { mutableStateOf(false) }
    var showDeletePlaylistConfirm by remember { mutableStateOf(false) }
    var showDeleteFileConfirm by remember { mutableStateOf(false) }
    var showPropertiesDialog by remember { mutableStateOf(false) }
    var isLoadingAllSongs by remember { mutableStateOf(false) }

    val exitAndStop: () -> Unit = {
        AudioPlaybackController.stopAndClear(context)
        onDismiss()
    }

    // Soft ambient accent color extracted from album artwork
    val artAccent = remember(audioState.albumArt) {
        extractDominantColor(audioState.albumArt) ?: Color(0xFF1E3A5F)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF071A2E))
    ) {
        // Full-bleed soft blurred cover art backdrop (pre-blurred once off the UI thread)
        val bgArt = audioState.albumArt
        val blurredBackdrop by produceState<androidx.compose.ui.graphics.ImageBitmap?>(
            initialValue = null,
            key1 = bgArt,
            key2 = pagerState.currentPage == 0
        ) {
            value = if (bgArt != null && !bgArt.isRecycled && pagerState.currentPage == 0) {
                withContext(Dispatchers.IO) {
                    WallpaperImageOptimizer.blurBitmapInMemory(bgArt, blurDp = 54f, maxDim = 160)
                        ?.asImageBitmap()
                }
            } else {
                null
            }
        }
        val renderedBackdrop = blurredBackdrop
        if (renderedBackdrop != null && pagerState.currentPage == 0) {
            Image(
                bitmap = renderedBackdrop,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xA6080B12),
                                Color(0x8C0A0E18),
                                Color(0xD90A0D15),
                                Color(0xF2060910)
                            )
                        )
                    )
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                artAccent.copy(alpha = 0.55f),
                                Color(0xFF0D1320),
                                Color(0xFF071A2E)
                            )
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Playing / Playlist indicator tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlayerTopTabIndicator(
                    icon = Icons.Filled.PlayCircleOutline,
                    label = "Playing",
                    selected = pagerState.currentPage == 0,
                    onClick = { scope.launch { pagerState.animateScrollToPage(0) } },
                    testTag = "audio_tab_playing"
                )
                Spacer(modifier = Modifier.width(6.dp))
                PlayerTopTabIndicator(
                    icon = Icons.AutoMirrored.Filled.QueueMusic,
                    label = "Playlist",
                    selected = pagerState.currentPage == 1,
                    onClick = { scope.launch { pagerState.animateScrollToPage(1) } },
                    testTag = "audio_tab_playlist"
                )
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("audio_player_pager")
            ) { page ->
                if (page == 0) {
                    PlayingTabPage(
                        audioState = audioState,
                        displayTitle = displayTitle,
                        displayArtist = displayArtist,
                        showMenu = showPlayingMenu,
                        onToggleMenu = { showPlayingMenu = it },
                        onMinimize = onDismiss,
                        onOpenPlaylistTab = {
                            scope.launch { pagerState.animateScrollToPage(1) }
                        },
                        onAddToPlaylist = {
                            showPlayingMenu = false
                            showAddToPlaylistDialog = true
                        },
                        onRemoveFromPlaylist = {
                            showPlayingMenu = false
                            val path = effectiveTrack.path
                            if (audioState.activePlaylistId != PLAYLIST_ID_UNSAVED &&
                                audioState.activePlaylistId != PLAYLIST_ID_ALL_SONGS
                            ) {
                                onRemoveTrackFromSavedPlaylist(audioState.activePlaylistId, path)
                            }
                            AudioPlaybackController.removeFromCurrentPlaylist(context, path)
                        },
                        onDeleteFile = {
                            showPlayingMenu = false
                            showDeleteFileConfirm = true
                        },
                        onProperties = {
                            showPlayingMenu = false
                            showPropertiesDialog = true
                        },
                        onExit = {
                            showPlayingMenu = false
                            exitAndStop()
                        }
                    )
                } else {
                    PlaylistTabPage(
                        audioState = audioState,
                        playlistItems = effectivePlaylist,
                        savedPlaylists = savedPlaylists,
                        isLoadingAllSongs = isLoadingAllSongs,
                        showSelectorMenu = showPlaylistSelector,
                        onToggleSelectorMenu = { showPlaylistSelector = it },
                        showOverflowMenu = showPlaylistMenu,
                        onToggleOverflowMenu = { showPlaylistMenu = it },
                        onSelectAllSongs = {
                            showPlaylistSelector = false
                            scope.launch {
                                isLoadingAllSongs = true
                                val songs = onLoadAllSongs()
                                isLoadingAllSongs = false
                                AudioPlaybackController.switchPlaylist(
                                    context = context,
                                    playlistId = PLAYLIST_ID_ALL_SONGS,
                                    playlistLabel = PLAYLIST_LABEL_ALL_SONGS,
                                    items = songs,
                                    startPlayingFirst = false
                                )
                            }
                        },
                        onSelectUnsavedList = {
                            showPlaylistSelector = false
                            AudioPlaybackController.switchPlaylist(
                                context = context,
                                playlistId = PLAYLIST_ID_UNSAVED,
                                playlistLabel = PLAYLIST_LABEL_UNSAVED,
                                items = audioState.unsavedQueue,
                                startPlayingFirst = false
                            )
                        },
                        onSelectSavedPlaylist = { saved ->
                            showPlaylistSelector = false
                            val resolved = onResolvePlaylistItems(saved.trackPaths)
                            AudioPlaybackController.switchPlaylist(
                                context = context,
                                playlistId = saved.id,
                                playlistLabel = saved.name,
                                items = resolved,
                                startPlayingFirst = false
                            )
                        },
                        onSavePlaylist = {
                            showPlaylistMenu = false
                            showSavePlaylistDialog = true
                        },
                        onDeletePlaylist = {
                            showPlaylistMenu = false
                            showDeletePlaylistConfirm = true
                        },
                        onExit = {
                            showPlaylistMenu = false
                            exitAndStop()
                        },
                        onTrackClick = { clicked ->
                            AudioPlaybackController.playTrack(
                                context = context,
                                item = clicked,
                                playlist = effectivePlaylist,
                                forceRestart = true,
                                autoAdvance = effectivePlaylist.size > 1,
                                playlistId = audioState.activePlaylistId,
                                playlistLabel = audioState.activePlaylistLabel
                            )
                        },
                        onOrderCommitted = { ordered ->
                            val id = audioState.activePlaylistId
                            if (id != PLAYLIST_ID_UNSAVED && id != PLAYLIST_ID_ALL_SONGS) {
                                onUpdateSavedPlaylistOrder(id, ordered.map { it.path })
                            }
                        },
                        onOpenPlayingTab = {
                            scope.launch { pagerState.animateScrollToPage(0) }
                        }
                    )
                }
            }
        }
    }

    // Add current track to saved playlist dialog
    if (showAddToPlaylistDialog) {
        AddToPlaylistDialog(
            trackTitle = displayTitle,
            savedPlaylists = savedPlaylists,
            onDismiss = { showAddToPlaylistDialog = false },
            onSelectPlaylist = { target ->
                onAddTrackToPlaylist(target.id, effectiveTrack.path)
                showAddToPlaylistDialog = false
            },
            onCreateNew = { newName ->
                val trimmed = newName.trim()
                if (trimmed.isNotEmpty()) {
                    onSavePlaylist(trimmed, listOf(effectiveTrack.path), null)
                    showAddToPlaylistDialog = false
                }
            }
        )
    }

    // Save current playlist dialog
    if (showSavePlaylistDialog) {
        val defaultName = if (audioState.activePlaylistId != PLAYLIST_ID_UNSAVED &&
            audioState.activePlaylistId != PLAYLIST_ID_ALL_SONGS
        ) {
            audioState.activePlaylistLabel
        } else {
            ""
        }
        SavePlaylistDialog(
            initialName = defaultName,
            trackCount = effectivePlaylist.size,
            onDismiss = { showSavePlaylistDialog = false },
            onConfirm = { name ->
                val existingId = audioState.activePlaylistId.takeIf {
                    it != PLAYLIST_ID_UNSAVED && it != PLAYLIST_ID_ALL_SONGS &&
                        name.trim().equals(audioState.activePlaylistLabel, ignoreCase = true)
                }
                onSavePlaylist(name, effectivePlaylist.map { it.path }, existingId)
                showSavePlaylistDialog = false
            }
        )
    }

    // Delete playlist confirmation
    if (showDeletePlaylistConfirm) {
        val isSaved = audioState.activePlaylistId != PLAYLIST_ID_UNSAVED &&
            audioState.activePlaylistId != PLAYLIST_ID_ALL_SONGS
        AlertDialog(
            onDismissRequest = { showDeletePlaylistConfirm = false },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            title = {
                Text(if (isSaved) "Xóa danh sách phát?" else "Xóa danh sách đang mở?")
            },
            text = {
                Text(
                    if (isSaved) {
                        "Xóa danh sách phát \"${audioState.activePlaylistLabel}\"? Các tệp nhạc trên máy vẫn được giữ nguyên."
                    } else {
                        "Xóa toàn bộ bài hát khỏi \"$PLAYLIST_LABEL_UNSAVED\"?"
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeletePlaylistConfirm = false
                        if (isSaved) {
                            onDeletePlaylist(audioState.activePlaylistId)
                            AudioPlaybackController.switchPlaylist(
                                context = context,
                                playlistId = PLAYLIST_ID_UNSAVED,
                                playlistLabel = PLAYLIST_LABEL_UNSAVED,
                                items = audioState.unsavedQueue,
                                startPlayingFirst = false
                            )
                        } else {
                            AudioPlaybackController.switchPlaylist(
                                context = context,
                                playlistId = PLAYLIST_ID_UNSAVED,
                                playlistLabel = PLAYLIST_LABEL_UNSAVED,
                                items = emptyList(),
                                startPlayingFirst = false
                            )
                        }
                    }
                ) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeletePlaylistConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    // Delete file confirmation
    if (showDeleteFileConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteFileConfirm = false },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            title = { Text("Xóa tệp nhạc?") },
            text = { Text("Chuyển \"${effectiveTrack.name}\" vào Thùng rác?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteFileConfirm = false
                        val toDelete = effectiveTrack
                        AudioPlaybackController.removeFromCurrentPlaylist(context, toDelete.path)
                        onDeleteFile(toDelete)
                        if (AudioPlaybackController.state.value.currentItem == null) {
                            onDismiss()
                        }
                    }
                ) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteFileConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showPropertiesDialog) {
        FileDetailsDialog(
            item = effectiveTrack,
            onDismiss = { showPropertiesDialog = false }
        )
    }
}

@Composable
private fun PlayerTopTabIndicator(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val contentColor = if (selected) Color.White else Color.White.copy(alpha = 0.42f)
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(16.dp)
        )
        if (selected) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                ),
                color = contentColor
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlayingTabPage(
    audioState: AudioPlaybackState,
    displayTitle: String,
    displayArtist: String,
    showMenu: Boolean,
    onToggleMenu: (Boolean) -> Unit,
    onMinimize: () -> Unit,
    onOpenPlaylistTab: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onRemoveFromPlaylist: () -> Unit,
    onDeleteFile: () -> Unit,
    onProperties: () -> Unit,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val activePath = audioState.currentItem?.path.orEmpty()
    var isSeeking by remember(activePath) { mutableStateOf(false) }
    var seekPreviewMs by remember(activePath) { mutableIntStateOf(0) }
    var showLyrics by remember { mutableStateOf(false) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showSleepMenu by remember { mutableStateOf(false) }
    var showModeMenu by remember { mutableStateOf(false) }
    val lyricsListState = rememberLazyListState()
    val speedOptions = remember { listOf(0.75f, 1.0f, 1.25f, 1.5f) }

    val durationMs = audioState.durationMs
    val lyricIdxFlow = remember(audioState.lyricsLines) {
        AudioPlaybackController.state
            .map { LrcParser.findActiveLineIndex(audioState.lyricsLines, it.positionMs) }
            .distinctUntilChanged()
    }
    val initialLyricIdx = remember(audioState.lyricsLines) {
        LrcParser.findActiveLineIndex(
            audioState.lyricsLines,
            AudioPlaybackController.currentStateSnapshot().positionMs
        )
    }
    val playbackLyricIdx by lyricIdxFlow.collectAsStateWithLifecycle(
        initialValue = initialLyricIdx
    )
    val activeLyricIdx = if (isSeeking) {
        LrcParser.findActiveLineIndex(audioState.lyricsLines, seekPreviewMs)
    } else {
        playbackLyricIdx
    }

    LaunchedEffect(activeLyricIdx, showLyrics) {
        if (showLyrics && activeLyricIdx >= 0) {
            lyricsListState.animateScrollToItem((activeLyricIdx - 2).coerceAtLeast(0))
        }
    }

    val sleepBadgeText = when {
        audioState.sleepAfterCurrentTrack -> "Hết bài"
        audioState.sleepTimerRemainingSec > 0 -> {
            val m = audioState.sleepTimerRemainingSec / 60
            val s = audioState.sleepTimerRemainingSec % 60
            String.format(Locale.US, "%02d:%02d", m, s)
        }
        else -> null
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Minimal translucent header bar matching screenshot 1 (Minimize on left, More menu on right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onMinimize,
                modifier = Modifier.testTag("audio_minimize_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.audio_minimize_bg),
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Box {
                IconButton(
                    onClick = { onToggleMenu(true) },
                    modifier = Modifier.testTag("audio_playing_menu_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.cd_more_options),
                        tint = Color.White
                    )
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { onToggleMenu(false) },
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    DropdownMenuItem(
                        text = { Text("Thêm vào danh sách phát", color = MaterialTheme.colorScheme.onSurface) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                        onClick = onAddToPlaylist,
                        modifier = Modifier.testTag("audio_menu_add_playlist")
                    )
                    DropdownMenuItem(
                        text = { Text("Xóa khỏi danh sách phát", color = MaterialTheme.colorScheme.onSurface) },
                        leadingIcon = { Icon(Icons.Filled.PlaylistRemove, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                        onClick = onRemoveFromPlaylist,
                        modifier = Modifier.testTag("audio_menu_remove_playlist")
                    )
                    DropdownMenuItem(
                        text = { Text("Xóa tệp", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                        onClick = onDeleteFile,
                        modifier = Modifier.testTag("audio_menu_delete_file")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_details), color = MaterialTheme.colorScheme.onSurface) },
                        leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                        onClick = onProperties,
                        modifier = Modifier.testTag("audio_menu_properties")
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Thoát", color = MaterialTheme.colorScheme.onSurface) },
                        leadingIcon = { Icon(Icons.Filled.Close, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                        onClick = onExit,
                        modifier = Modifier.testTag("audio_menu_exit")
                    )
                }
            }
        }

        // Main stage: Static high-resolution album cover OR stylized vector note OR synced .lrc lyrics
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            if (showLyrics) {
                if (audioState.lyricsLines.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable { showLyrics = false }
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lyrics,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.55f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Chưa có lời bài hát (.lrc)",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Đặt tệp .lrc cùng tên với tệp nhạc trong cùng thư mục để tự động cuộn lời.\nChạm để quay lại ảnh bìa.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.62f),
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        state = lyricsListState,
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 56.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("audio_lyrics_list")
                    ) {
                        itemsIndexed(
                            items = audioState.lyricsLines,
                            key = { idx, line -> "${idx}_${line.timestampMs}" }
                        ) { idx, line ->
                            val isActiveLine = idx == activeLyricIdx
                            Text(
                                text = line.text,
                                style = if (isActiveLine) {
                                    MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                } else {
                                    MaterialTheme.typography.bodyMedium
                                },
                                color = if (isActiveLine) {
                                    Color(0xFF38BDF8)
                                } else {
                                    Color.White.copy(alpha = 0.55f)
                                },
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { AudioPlaybackController.seekTo(line.timestampMs) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    val artShape = RoundedCornerShape(22.dp)
                    val highResArt = audioState.albumArt
                    Box(
                        modifier = Modifier
                            .widthIn(max = 360.dp)
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .shadow(elevation = 16.dp, shape = artShape, clip = false)
                            .clip(artShape)
                            .clickable { showLyrics = true }
                            .testTag("audio_static_artwork"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (highResArt != null && !highResArt.isRecycled) {
                            Image(
                                bitmap = highResArt.asImageBitmap(),
                                contentDescription = displayTitle,
                                contentScale = ContentScale.Crop,
                                filterQuality = FilterQuality.High,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            val previewPainter = if (LocalInspectionMode.current) {
                                painterResource(R.drawable.img_music_note_3d)
                            } else {
                                null
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .border(
                                        width = 1.dp,
                                        color = Color.White.copy(alpha = 0.16f),
                                        shape = artShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                AsyncImage(
                                    model = R.drawable.img_music_note_3d,
                                    contentDescription = displayTitle,
                                    placeholder = previewPainter,
                                    error = previewPainter,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .testTag("audio_3d_music_note_art")
                                )
                            }
                        }
                    }

                    audioState.errorMessage?.let { err ->
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Black.copy(alpha = 0.55f)
                        ) {
                            Text(
                                text = err,
                                color = Color(0xFFFCA5A5),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        // Song title & artist inside the player (matching screenshot 1, positioned above utility row)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(top = 6.dp, bottom = 6.dp)
        ) {
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 22.sp
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee()
                    .testTag("audio_track_title")
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = displayArtist,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("audio_track_artist")
            )
        }

        // Utility row: Lyrics (.lrc), Playback speed (0.75x–1.5x), Sleep timer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (showLyrics) Color(0x3838BDF8) else Color.White.copy(alpha = 0.08f),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(999.dp))
                    .clickable { showLyrics = !showLyrics }
                    .testTag("audio_lyrics_toggle")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lyrics,
                        contentDescription = "Lời bài hát",
                        tint = if (showLyrics || audioState.lyricsLines.isNotEmpty()) {
                            Color(0xFF38BDF8)
                        } else {
                            Color.White.copy(alpha = 0.75f)
                        },
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = if (audioState.lyricsLines.isNotEmpty()) "Lời (.lrc)" else "Lời",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (showLyrics) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.85f)
                    )
                }
            }

            Box {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (audioState.playbackSpeed != 1.0f) Color(0x3838BDF8) else Color.White.copy(alpha = 0.08f),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { showSpeedMenu = true }
                        .testTag("audio_speed_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Speed,
                            contentDescription = "Tốc độ phát",
                            tint = if (audioState.playbackSpeed != 1.0f) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = "${audioState.playbackSpeed}x",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = if (audioState.playbackSpeed != 1.0f) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.88f)
                        )
                    }
                }
                DropdownMenu(
                    expanded = showSpeedMenu,
                    onDismissRequest = { showSpeedMenu = false },
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    speedOptions.forEach { spd ->
                        DropdownMenuItem(
                            text = { Text("${spd}x", color = MaterialTheme.colorScheme.onSurface) },
                            trailingIcon = if (audioState.playbackSpeed == spd) {
                                { Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                            } else null,
                            onClick = {
                                AudioPlaybackController.setPlaybackSpeed(spd)
                                showSpeedMenu = false
                            }
                        )
                    }
                }
            }

            Box {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (audioState.hasSleepTimer) Color(0x3838BDF8) else Color.White.copy(alpha = 0.08f),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { showSleepMenu = true }
                        .testTag("audio_sleep_timer_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Timer,
                            contentDescription = "Hẹn giờ tắt nhạc",
                            tint = if (audioState.hasSleepTimer) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = sleepBadgeText ?: "Hẹn giờ",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = if (audioState.sleepTimerRemainingSec > 0) JetBrainsMonoFamily else MaterialTheme.typography.labelSmall.fontFamily
                            ),
                            color = if (audioState.hasSleepTimer) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
                DropdownMenu(
                    expanded = showSleepMenu,
                    onDismissRequest = { showSleepMenu = false },
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    val options = listOf(
                        0 to "Tắt hẹn giờ",
                        15 to "15 phút",
                        30 to "30 phút",
                        60 to "60 phút",
                        -1 to "Hết bài đang phát"
                    )
                    options.forEach { (minutes, label) ->
                        val isSelected = when (minutes) {
                            0 -> !audioState.hasSleepTimer
                            -1 -> audioState.sleepAfterCurrentTrack
                            else -> false
                        }
                        DropdownMenuItem(
                            text = { Text(label, color = MaterialTheme.colorScheme.onSurface) },
                            trailingIcon = if (isSelected) {
                                { Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                            } else null,
                            onClick = {
                                AudioPlaybackController.setSleepTimerMinutes(minutes)
                                showSleepMenu = false
                            }
                        )
                    }
                }
            }
        }

        // Isolated scrubber so 250ms positionMs ticks never recompose the rest of the player screen.
        AudioPlaybackScrubber(
            durationMs = durationMs,
            isSeeking = isSeeking,
            seekPreviewMs = seekPreviewMs,
            onSeekPreviewChange = {
                isSeeking = true
                seekPreviewMs = it
            },
            onSeekCommit = {
                AudioPlaybackController.seekTo(seekPreviewMs)
                isSeeking = false
            }
        )

        // Bottom transport row matching screenshot 1 & 2:
        // [Unified Shuffle/Loop Menu]   [|<]   [|| / ▶]   [>|]   [Playlist]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. Unified Playback Mode button (Tap = open menu like screenshot 2; Long-press = quick cycle in order)
            Box {
                val activeMode = audioState.playbackMode
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .clip(CircleShape)
                        .combinedClickable(
                            onClick = { showModeMenu = true },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                AudioPlaybackController.cyclePlaybackMode()
                            }
                        )
                        .testTag("audio_playback_mode_button"),
                    contentAlignment = Alignment.Center
                ) {
                    PlaybackModeIcon(
                        mode = activeMode,
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }

                DropdownMenu(
                    expanded = showModeMenu,
                    onDismissRequest = { showModeMenu = false },
                    containerColor = Color(0xF52A2A2D),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .widthIn(min = 196.dp)
                        .testTag("audio_playback_mode_menu")
                ) {
                    PlaybackMode.entries.forEach { mode ->
                        val isSelected = mode == activeMode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isSelected) Color.White.copy(alpha = 0.14f) else Color.Transparent
                                )
                                .clickable {
                                    AudioPlaybackController.setPlaybackMode(mode)
                                    showModeMenu = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                                .testTag("audio_mode_option_${mode.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            PlaybackModeIcon(
                                mode = mode,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = mode.labelVi,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                                    fontSize = 15.sp
                                ),
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // 2. Previous track
            IconButton(
                onClick = { AudioPlaybackController.playPrevious(context) },
                enabled = audioState.playlist.isNotEmpty(),
                modifier = Modifier.testTag("audio_prev_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipPrevious,
                    contentDescription = stringResource(R.string.audio_prev_track),
                    tint = Color.White,
                    modifier = Modifier.size(34.dp)
                )
            }

            // 3. Play / Pause
            IconButton(
                onClick = { AudioPlaybackController.togglePlayPause(context) },
                modifier = Modifier
                    .size(56.dp)
                    .testTag("audio_play_pause_button")
            ) {
                Icon(
                    imageVector = if (audioState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (audioState.isPlaying) "Tạm dừng" else "Phát",
                    tint = Color.White,
                    modifier = Modifier.size(44.dp)
                )
            }

            // 4. Next track
            IconButton(
                onClick = { AudioPlaybackController.playNext(context) },
                enabled = audioState.playlist.isNotEmpty(),
                modifier = Modifier.testTag("audio_next_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipNext,
                    contentDescription = stringResource(R.string.audio_next_track),
                    tint = Color.White,
                    modifier = Modifier.size(34.dp)
                )
            }

            // 5. Playlist shortcut (switches to Playlist tab)
            IconButton(
                onClick = onOpenPlaylistTab,
                modifier = Modifier.testTag("audio_open_playlist_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                    contentDescription = "Danh sách phát",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

@Composable
private fun PlaybackModeIcon(
    mode: PlaybackMode,
    tint: Color,
    modifier: Modifier = Modifier
) {
    when (mode) {
        PlaybackMode.SHUFFLE -> Icon(
            imageVector = Icons.Filled.Shuffle,
            contentDescription = mode.labelVi,
            tint = tint,
            modifier = modifier
        )
        PlaybackMode.LOOP_ALL -> Icon(
            imageVector = Icons.Filled.Repeat,
            contentDescription = mode.labelVi,
            tint = tint,
            modifier = modifier
        )
        PlaybackMode.REPEAT_ONE -> Icon(
            imageVector = Icons.Filled.RepeatOne,
            contentDescription = mode.labelVi,
            tint = tint,
            modifier = modifier
        )
        PlaybackMode.NO_LOOP -> NoLoopVectorIcon(
            tint = tint,
            modifier = modifier
        )
    }
}

/**
 * Custom crisp vector icon matching reference screenshot 2 ("No loop": 3 horizontal list bars + "1").
 */
@Composable
private fun NoLoopVectorIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = (w * 0.095f).coerceAtLeast(1.8f)

        // Top full line
        drawLine(
            color = tint,
            start = Offset(w * 0.12f, h * 0.24f),
            end = Offset(w * 0.86f, h * 0.24f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        // Middle shorter line
        drawLine(
            color = tint,
            start = Offset(w * 0.12f, h * 0.50f),
            end = Offset(w * 0.56f, h * 0.50f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        // Bottom shorter line
        drawLine(
            color = tint,
            start = Offset(w * 0.12f, h * 0.76f),
            end = Offset(w * 0.50f, h * 0.76f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        // Numeral "1" on bottom-right
        val onePath = Path().apply {
            moveTo(w * 0.69f, h * 0.56f)
            lineTo(w * 0.79f, h * 0.48f)
            lineTo(w * 0.79f, h * 0.84f)
        }
        drawPath(
            path = onePath,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/**
 * Clean minimalist stylized single musical note vector rendered centered inside the static
 * artwork card when a track has no embedded cover image.
 */
@Composable
private fun StylizedVectorMusicNote(
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val noteBrush = Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.94f),
                Color(0xFFBAE6FD).copy(alpha = 0.78f)
            ),
            start = Offset(w * 0.2f, h * 0.1f),
            end = Offset(w * 0.85f, h * 0.9f)
        )

        // Subtle soft glow halo behind the note
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.10f),
                    Color.Transparent
                ),
                center = Offset(w * 0.50f, h * 0.52f),
                radius = w * 0.46f
            ),
            radius = w * 0.46f,
            center = Offset(w * 0.50f, h * 0.52f)
        )

        // Gracefully tilted elliptical note head
        rotate(degrees = -20f, pivot = Offset(w * 0.41f, h * 0.71f)) {
            drawOval(
                brush = noteBrush,
                topLeft = Offset(w * 0.23f, h * 0.59f),
                size = Size(w * 0.34f, h * 0.23f)
            )
            // Subtle inner highlight glint on the note head
            drawRoundRect(
                color = Color.White.copy(alpha = 0.32f),
                topLeft = Offset(w * 0.29f, h * 0.64f),
                size = Size(w * 0.12f, h * 0.055f),
                cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
            )
        }

        // Sleek stem + flowing double-curve ribbon flag
        val strokeW = (w * 0.082f).coerceAtLeast(3f)
        val stemAndFlag = Path().apply {
            moveTo(w * 0.52f, h * 0.67f)
            lineTo(w * 0.52f, h * 0.19f)
            cubicTo(
                w * 0.72f, h * 0.23f,
                w * 0.84f, h * 0.35f,
                w * 0.74f, h * 0.52f
            )
        }
        drawPath(
            path = stemAndFlag,
            brush = noteBrush,
            style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Secondary delicate accent arc for stylized flourish
        val accentFlag = Path().apply {
            moveTo(w * 0.52f, h * 0.33f)
            cubicTo(
                w * 0.66f, h * 0.36f,
                w * 0.73f, h * 0.44f,
                w * 0.67f, h * 0.54f
            )
        }
        drawPath(
            path = accentFlag,
            color = Color.White.copy(alpha = 0.45f),
            style = Stroke(width = strokeW * 0.58f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun PlaylistTabPage(
    audioState: AudioPlaybackState,
    playlistItems: List<FileItem>,
    savedPlaylists: List<SavedAudioPlaylist>,
    isLoadingAllSongs: Boolean,
    showSelectorMenu: Boolean,
    onToggleSelectorMenu: (Boolean) -> Unit,
    showOverflowMenu: Boolean,
    onToggleOverflowMenu: (Boolean) -> Unit,
    onSelectAllSongs: () -> Unit,
    onSelectUnsavedList: () -> Unit,
    onSelectSavedPlaylist: (SavedAudioPlaylist) -> Unit,
    onSavePlaylist: () -> Unit,
    onDeletePlaylist: () -> Unit,
    onExit: () -> Unit,
    onTrackClick: (FileItem) -> Unit,
    onOrderCommitted: (List<FileItem>) -> Unit = {},
    onOpenPlayingTab: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var isSearching by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var draggedIndex by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val rowHeightPx = with(density) { 64.dp.toPx() }

    val filteredItems = remember(playlistItems, searchQuery, audioState.trackMetadataCache) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            playlistItems
        } else {
            playlistItems.filter { track ->
                val meta = audioState.trackMetadataCache[track.path]
                track.name.contains(q, ignoreCase = true) ||
                    (meta?.title?.contains(q, ignoreCase = true) == true) ||
                    (meta?.artist?.contains(q, ignoreCase = true) == true)
            }
        }
    }
    val canReorder = searchQuery.isBlank() && playlistItems.size > 1

    Column(modifier = Modifier.fillMaxSize()) {
        // Header matching screenshot 2: Music icon, clickable playlist dropdown, search, ⋮ overflow menu
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0A101A))
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.MusicNote,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.9f),
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Box(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onToggleSelectorMenu(true) }
                        .padding(horizontal = 4.dp, vertical = 8.dp)
                        .testTag("audio_playlist_selector"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = audioState.activePlaylistLabel,
                        style = MaterialTheme.typography.titleMedium.copy(color = Color(0xFF38BDF8)),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(
                        imageVector = Icons.Filled.ArrowDropDown,
                        contentDescription = "Chọn danh sách phát",
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(20.dp)
                    )
                }
                DropdownMenu(
                    expanded = showSelectorMenu,
                    onDismissRequest = { onToggleSelectorMenu(false) },
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Filled.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) },
                        text = {
                            Text(
                                text = PLAYLIST_LABEL_ALL_SONGS,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        },
                        trailingIcon = if (audioState.activePlaylistId == PLAYLIST_ID_ALL_SONGS) {
                            { Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                        } else null,
                        onClick = onSelectAllSongs,
                        modifier = Modifier.testTag("playlist_option_all_songs")
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) },
                        text = {
                            val suffix = if (audioState.activePlaylistId == PLAYLIST_ID_UNSAVED) " (đang mở)" else ""
                            Text(
                                text = "$PLAYLIST_LABEL_UNSAVED$suffix",
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        },
                        trailingIcon = if (audioState.activePlaylistId == PLAYLIST_ID_UNSAVED) {
                            { Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                        } else null,
                        onClick = onSelectUnsavedList,
                        modifier = Modifier.testTag("playlist_option_unsaved")
                    )
                    if (savedPlaylists.isNotEmpty()) {
                        HorizontalDivider()
                        savedPlaylists.forEach { saved ->
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface) },
                                text = {
                                    Text(
                                        text = "${saved.name} (${saved.trackPaths.size})",
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                trailingIcon = if (audioState.activePlaylistId == saved.id) {
                                    { Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                                } else null,
                                onClick = { onSelectSavedPlaylist(saved) }
                            )
                        }
                    }
                }
            }
            IconButton(
                onClick = {
                    if (isSearching) {
                        searchQuery = ""
                        isSearching = false
                    } else {
                        isSearching = true
                    }
                },
                modifier = Modifier.testTag("audio_playlist_search_toggle")
            ) {
                Icon(
                    imageVector = if (isSearching) Icons.Filled.Close else Icons.Filled.Search,
                    contentDescription = if (isSearching) "Đóng tìm kiếm" else "Tìm trong danh sách phát",
                    tint = if (isSearching) Color(0xFF38BDF8) else Color.White
                )
            }
            Box {
                IconButton(
                    onClick = { onToggleOverflowMenu(true) },
                    modifier = Modifier.testTag("audio_playlist_menu_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.cd_more_options),
                        tint = Color.White
                    )
                }
                DropdownMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { onToggleOverflowMenu(false) },
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    DropdownMenuItem(
                        text = { Text("Lưu danh sách phát", color = MaterialTheme.colorScheme.onSurface) },
                        leadingIcon = { Icon(Icons.Filled.Save, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                        onClick = onSavePlaylist,
                        modifier = Modifier.testTag("playlist_menu_save")
                    )
                    DropdownMenuItem(
                        text = { Text("Xóa danh sách phát", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                        onClick = onDeletePlaylist,
                        modifier = Modifier.testTag("playlist_menu_delete")
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Thoát", color = MaterialTheme.colorScheme.onSurface) },
                        leadingIcon = { Icon(Icons.Filled.Close, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                        onClick = onExit,
                        modifier = Modifier.testTag("playlist_menu_exit")
                    )
                }
            }
        }

        if (isSearching) {
            TextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Tìm tên bài hát, nghệ sĩ...", color = Color.White.copy(alpha = 0.5f)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = Color(0xFF38BDF8)) },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Xóa từ khóa", tint = Color.White.copy(alpha = 0.72f))
                        }
                    }
                } else null,
                singleLine = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color(0xFF0D2440),
                    unfocusedContainerColor = Color(0xFF0D2440),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedIndicatorColor = Color(0xFF38BDF8),
                    unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = Color(0xFF38BDF8)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("audio_playlist_search_input")
            )
        } else {
            HorizontalDivider(color = Color(0xFF38BDF8).copy(alpha = 0.65f), thickness = 1.dp)
        }

        // Track list
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFF0F2C4C), Color(0xFF081D33))
                    )
                )
        ) {
            when {
                isLoadingAllSongs -> {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                        color = Color(0xFF38BDF8)
                    )
                }

                filteredItems.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.45f),
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = if (searchQuery.isNotBlank()) "Không tìm thấy bài hát phù hợp" else "Danh sách phát trống",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                        if (searchQuery.isBlank()) {
                            Text(
                                text = "Chọn \"Tất cả bài hát\" hoặc chọn nhiều tệp nhạc rồi nhấn Thêm → Phát.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.55f),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        itemsIndexed(
                            items = filteredItems,
                            key = { _, item -> item.path }
                        ) { index, track ->
                            val isCurrent = audioState.currentItem?.path == track.path
                            val isDragging = draggedIndex == index
                            val meta = audioState.trackMetadataCache[track.path]
                            val title = meta?.title ?: track.name.substringBeforeLast('.')
                            val artist = meta?.artist ?: "Tệp âm thanh cục bộ"
                            val duration = meta?.durationMs ?: if (isCurrent) audioState.durationMs else 0
                            val textColor = if (isCurrent) Color(0xFF38BDF8) else Color.White

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .zIndex(if (isDragging) 1f else 0f)
                                    .graphicsLayer {
                                        if (isDragging) {
                                            translationY = dragOffsetY
                                            shadowElevation = 12f
                                        }
                                    }
                                    .background(if (isDragging) Color(0xFF1A3B62) else Color.Transparent)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onTrackClick(track) }
                                        .padding(start = 14.dp, end = if (canReorder) 4.dp else 14.dp, top = 10.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.width(34.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "${index + 1}",
                                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                                            color = if (isCurrent) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.65f)
                                        )
                                        if (isCurrent) {
                                            Icon(
                                                imageVector = Icons.Filled.Equalizer,
                                                contentDescription = "Đang phát",
                                                tint = Color(0xFF38BDF8),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal
                                            ),
                                            color = textColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = artist,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isCurrent) Color(0xFF38BDF8).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.6f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (duration > 0) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = formatAudioTime(duration),
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                            color = if (isCurrent) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.65f)
                                        )
                                    }
                                    if (canReorder) {
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .pointerInput(track.path, playlistItems.size) {
                                                    detectDragGestures(
                                                        onDragStart = {
                                                            val startIdx = AudioPlaybackController.state.value.playlist
                                                                .indexOfFirst { it.path == track.path }
                                                            draggedIndex = startIdx
                                                            dragOffsetY = 0f
                                                        },
                                                        onDragEnd = {
                                                            val finalOrder = AudioPlaybackController.state.value.playlist
                                                            draggedIndex = -1
                                                            dragOffsetY = 0f
                                                            onOrderCommitted(finalOrder)
                                                        },
                                                        onDragCancel = {
                                                            draggedIndex = -1
                                                            dragOffsetY = 0f
                                                        },
                                                        onDrag = { change, dragAmount ->
                                                            change.consume()
                                                            val currentIdx = draggedIndex
                                                            if (currentIdx < 0) return@detectDragGestures
                                                            dragOffsetY += dragAmount.y
                                                            val listSize = AudioPlaybackController.state.value.playlist.size
                                                            if (dragOffsetY > rowHeightPx * 0.7f && currentIdx < listSize - 1) {
                                                                AudioPlaybackController.moveTrack(currentIdx, currentIdx + 1)
                                                                draggedIndex = currentIdx + 1
                                                                dragOffsetY -= rowHeightPx
                                                            } else if (dragOffsetY < -rowHeightPx * 0.7f && currentIdx > 0) {
                                                                AudioPlaybackController.moveTrack(currentIdx, currentIdx - 1)
                                                                draggedIndex = currentIdx - 1
                                                                dragOffsetY += rowHeightPx
                                                            }
                                                        }
                                                    )
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.DragHandle,
                                                contentDescription = "Kéo để đổi thứ tự",
                                                tint = Color.White.copy(alpha = 0.55f),
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }
                                HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
                            }
                        }
                    }
                }
            }
        }

        // Bottom mini bar matching screenshot 2
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0A1F38))
                .clickable(onClick = onOpenPlayingTab)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val thumb = audioState.albumArt
            if (thumb != null && !thumb.isRecycled) {
                Image(
                    bitmap = thumb.asImageBitmap(),
                    contentDescription = audioState.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(6.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF1E3A5F)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = Color.White
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = audioState.title.ifBlank { "Chưa chọn bài" },
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = Color(0xFF38BDF8),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = audioState.artist.ifBlank { "Nghệ sĩ không rõ" },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF38BDF8).copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = { AudioPlaybackController.playPrevious(context) },
                enabled = audioState.playlist.isNotEmpty()
            ) {
                Icon(Icons.Filled.SkipPrevious, contentDescription = stringResource(R.string.audio_prev_track), tint = Color.White)
            }
            IconButton(
                onClick = { AudioPlaybackController.togglePlayPause(context) }
            ) {
                Icon(
                    imageVector = if (audioState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (audioState.isPlaying) "Tạm dừng" else "Phát",
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
            }
            IconButton(
                onClick = { AudioPlaybackController.playNext(context) },
                enabled = audioState.playlist.isNotEmpty()
            ) {
                Icon(Icons.Filled.SkipNext, contentDescription = stringResource(R.string.audio_next_track), tint = Color.White)
            }
        }
    }
}

@Composable
private fun AddToPlaylistDialog(
    trackTitle: String,
    savedPlaylists: List<SavedAudioPlaylist>,
    onDismiss: () -> Unit,
    onSelectPlaylist: (SavedAudioPlaylist) -> Unit,
    onCreateNew: (String) -> Unit
) {
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = { Text("Thêm vào danh sách phát") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = trackTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                savedPlaylists.forEach { playlist ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectPlaylist(playlist) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = playlist.name,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${playlist.trackPaths.size} bài",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Tạo danh sách mới") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreateNew(newName) },
                enabled = newName.trim().isNotEmpty()
            ) {
                Text("Tạo & thêm")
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
private fun SavePlaylistDialog(
    initialName: String,
    trackCount: Int,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = { Text("Lưu danh sách phát") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Lưu $trackCount bài hát vào danh sách phát mới hoặc cập nhật tên hiện tại.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Tên danh sách phát") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name) },
                enabled = name.trim().isNotEmpty() && trackCount > 0
            ) {
                Text("Lưu")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

private fun extractDominantColor(bitmap: Bitmap?): Color? {
    if (bitmap == null || bitmap.isRecycled) return null
    return runCatching {
        val sample = Bitmap.createScaledBitmap(bitmap, 8, 8, true)
        var r = 0L
        var g = 0L
        var b = 0L
        var count = 0L
        for (x in 0 until sample.width) {
            for (y in 0 until sample.height) {
                val px = sample.getPixel(x, y)
                r += android.graphics.Color.red(px)
                g += android.graphics.Color.green(px)
                b += android.graphics.Color.blue(px)
                count++
            }
        }
        if (sample !== bitmap) sample.recycle()
        if (count == 0L) null else Color(
            red = ((r / count) * 0.65f).toInt().coerceIn(12, 200),
            green = ((g / count) * 0.65f).toInt().coerceIn(12, 200),
            blue = ((b / count) * 0.65f).toInt().coerceIn(18, 220)
        )
    }.getOrNull()
}

@Composable
private fun AudioPlaybackScrubber(
    durationMs: Int,
    isSeeking: Boolean,
    seekPreviewMs: Int,
    onSeekPreviewChange: (Int) -> Unit,
    onSeekCommit: () -> Unit
) {
    val positionFlow = remember {
        AudioPlaybackController.state
            .map { it.positionMs }
            .distinctUntilChanged()
    }
    val initialPositionMs = remember {
        AudioPlaybackController.currentStateSnapshot().positionMs
    }
    val positionMs by positionFlow.collectAsStateWithLifecycle(
        initialValue = initialPositionMs
    )
    val shownPositionMs = if (isSeeking) seekPreviewMs else positionMs

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 2.dp)
    ) {
        Slider(
            value = if (durationMs > 0) shownPositionMs.coerceIn(0, durationMs).toFloat() else 0f,
            onValueChange = { onSeekPreviewChange(it.toInt()) },
            onValueChangeFinished = onSeekCommit,
            valueRange = 0f..(durationMs.coerceAtLeast(1).toFloat()),
            colors = SliderDefaults.colors(
                thumbColor = Color(0xFF3B82F6),
                activeTrackColor = Color(0xFF3B82F6),
                inactiveTrackColor = Color.White.copy(alpha = 0.30f)
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatAudioTime(shownPositionMs),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 12.sp
                ),
                color = Color.White.copy(alpha = 0.78f)
            )
            Text(
                text = formatAudioTime(durationMs),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 12.sp
                ),
                color = Color.White.copy(alpha = 0.78f)
            )
        }
    }
}

private fun formatAudioTime(ms: Int): String {
    val totalSeconds = (ms.coerceAtLeast(0)) / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}
