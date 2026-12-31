package com.example.ui.components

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
    val shape = RoundedCornerShape(12.dp)
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = shape,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
            .frostedGlass(shape).testTag("undo_delete_bar")
    ) {
        Column {
            Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Đã xoá ${undo.moves.size} mục · ${seconds}s", Modifier.weight(1f))
                TextButton(onClick = { viewModel.undoLastDelete() }) {
                    Text("Hoàn tác", color = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = { viewModel.dismissUndoDelete(undo.id) }) {
                    Icon(Icons.Filled.Close, contentDescription = "Đóng")
                }
            }
            LinearProgressIndicator(progress = { remaining.value }, modifier = Modifier.fillMaxWidth().height(3.dp))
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
