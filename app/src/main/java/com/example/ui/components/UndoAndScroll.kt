package com.example.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.viewmodel.FileManagerViewModel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// The notice has a light white background even in dark theme.
private val NoticeText = Color(0xFF0F172A)
private val NoticeAccent = Color(0xFF0B2942)

/** Shared notice card: live content blur (Android 12+) or wallpaper-only fallback. */
@Composable
private fun NoticeCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val liveBackdrop = LocalNoticeLiveBackdrop.current
    val hasGlass = liveBackdrop != null || LocalFrostedGlass.current != null
    val glassModifier = if (liveBackdrop != null) Modifier.liveNoticeGlass(shape, liveBackdrop)
        else Modifier.frostedGlass(shape, notice = true)
    Surface(
        // The live layer draws its own tint; older devices retain the wallpaper/white fallback.
        color = if (hasGlass) Color.Transparent else Color.White,
        contentColor = NoticeText,
        shape = shape,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
            .then(glassModifier).then(modifier),
        content = content
    )
}

@Composable
fun FrostedSnackbar(data: SnackbarData) {
    NoticeCard {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(data.visuals.message, Modifier.weight(1f))
            data.visuals.actionLabel?.let { label ->
                TextButton(onClick = { data.performAction() }) { Text(label, color = NoticeAccent) }
            }
            if (data.visuals.withDismissAction) {
                IconButton(onClick = { data.dismiss() }) { Icon(Icons.Filled.Close, contentDescription = "Đóng") }
            }
        }
    }
}

/** Small "deleted" bar with a 10 second countdown, Undo and close. */
@Composable
fun UndoDeleteBar(viewModel: FileManagerViewModel) {
    val pending by viewModel.undoDelete.collectAsStateWithLifecycle()
    val undo = pending ?: return
    val remaining = remember(undo.id) { Animatable(1f) }
    // Wall-clock delay, so turning system animations off does not shorten the 10 seconds.
    var seconds by remember(undo.id) { mutableIntStateOf(10) }
    LaunchedEffect(undo.id) {
        launch { remaining.animateTo(0f, tween(10_000, easing = LinearEasing)) }
        while (seconds > 0) {
            kotlinx.coroutines.delay(1_000)
            seconds--
        }
        viewModel.dismissUndoDelete(undo.id)
    }
    NoticeCard(Modifier.testTag("undo_delete_bar")) {
        Column {
            Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Đã xoá ${undo.moves.size} mục · ${seconds}s", Modifier.weight(1f))
                TextButton(onClick = { viewModel.undoLastDelete() }) {
                    Text("Hoàn tác", color = NoticeAccent, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                }
                IconButton(onClick = { viewModel.dismissUndoDelete(undo.id) }) {
                    Icon(Icons.Filled.Close, contentDescription = "Đóng")
                }
            }
            LinearProgressIndicator(
                progress = { remaining.value },
                modifier = Modifier.fillMaxWidth().height(3.dp),
                color = NoticeAccent,
                trackColor = NoticeAccent.copy(alpha = 0.18f)
            )
        }
    }
}

/** Thin draggable thumb on the right edge, shown only for long lists. */
@Composable
fun FastScrollbar(totalItems: Int, firstIndex: () -> Int, scrollTo: suspend (Int) -> Unit) {
    if (totalItems <= 60) return
    val scope = rememberCoroutineScope()
    var trackPx by remember { mutableIntStateOf(0) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val thumbPx = with(LocalDensity.current) { 48.dp.toPx() }
    val travel = (trackPx - thumbPx).coerceAtLeast(1f)
    val total by rememberUpdatedState(totalItems)
    Box(
        modifier = Modifier.fillMaxSize().zIndex(1f).onSizeChanged { trackPx = it.height },
        contentAlignment = Alignment.TopEnd
    ) {
        Box(
            modifier = Modifier
                .offset {
                    val fraction = dragFraction ?: (firstIndex().toFloat() / (total - 1).coerceAtLeast(1))
                    IntOffset(0, (fraction.coerceIn(0f, 1f) * travel).roundToInt())
                }
                .size(width = 24.dp, height = 48.dp)
                .draggable(
                    orientation = Orientation.Vertical,
                    state = rememberDraggableState { delta ->
                        val next = ((dragFraction ?: 0f) + delta / travel).coerceIn(0f, 1f)
                        dragFraction = next
                        scope.launch { scrollTo((next * (total - 1)).roundToInt()) }
                    },
                    onDragStarted = { dragFraction = firstIndex().toFloat() / (total - 1).coerceAtLeast(1) },
                    onDragStopped = { dragFraction = null }
                )
                .testTag("fast_scrollbar"),
            contentAlignment = Alignment.CenterEnd
        ) {
            Box(
                Modifier.padding(end = 3.dp).size(width = 5.dp, height = 48.dp)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.7f), RoundedCornerShape(3.dp))
            )
        }
    }
}

/** One-shot request to bring an item into view after "open file location". */
object FocusRequest {
    var path by mutableStateOf<String?>(null)
}

@Composable
fun ScrollToFocused(items: List<com.example.model.FileItem>, scrollTo: suspend (Int) -> Unit) {
    val target = FocusRequest.path ?: return
    LaunchedEffect(target, items.size) {
        // Wait until the folder that holds the item is the one on screen.
        if (items.firstOrNull()?.path?.substringBeforeLast('/') != target.substringBeforeLast('/')) return@LaunchedEffect
        val index = items.indexOfFirst { it.path == target }
        if (index >= 0) scrollTo(index)
        FocusRequest.path = null
    }
}
