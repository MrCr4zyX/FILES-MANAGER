package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.FileItem
import com.example.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private class PdfRenderSession(
    val pfd: ParcelFileDescriptor,
    val renderer: PdfRenderer,
    val pageCount: Int,
    val defaultAspect: Float
) {
    val mutex = Mutex()
    private val aspects = java.util.concurrent.ConcurrentHashMap<Int, Float>()
    val cache = object : LruCache<Int, Bitmap>(24 * 1024) {
        override fun sizeOf(key: Int, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    fun aspectFor(pageIndex: Int): Float = aspects[pageIndex] ?: defaultAspect

    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): Bitmap? = withContext(Dispatchers.IO) {
        cache.get(pageIndex)?.takeIf { !it.isRecycled }?.let { return@withContext it }
        mutex.withLock {
            cache.get(pageIndex)?.takeIf { !it.isRecycled }?.let { return@withLock it }
            runCatching {
                renderer.openPage(pageIndex).use { page ->
                    val pw = page.width.coerceAtLeast(1).toFloat()
                    val ph = page.height.coerceAtLeast(1).toFloat()
                    aspects[pageIndex] = pw / ph
                    val width = targetWidthPx.coerceIn(480, 1440)
                    val height = ((width.toFloat() / pw) * ph)
                        .toInt()
                        .coerceIn(320, 2600)
                    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    cache.put(pageIndex, bmp)
                    bmp
                }
            }.getOrNull()
        }
    }

    fun close() {
        runCatching { cache.evictAll() }
        runCatching { renderer.close() }
        runCatching { pfd.close() }
    }
}

@Composable
fun BuiltInPdfViewer(
    item: FileItem,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit
) {
    var session by remember(item.path) { mutableStateOf<PdfRenderSession?>(null) }
    var isLoading by remember(item.path) { mutableStateOf(true) }
    var errorMessage by remember(item.path) { mutableStateOf<String?>(null) }
    var isNightInvert by remember { mutableStateOf(false) }
    var zoomScale by remember(item.path) { mutableFloatStateOf(1f) }
    var panOffset by remember(item.path) { mutableStateOf(Offset.Zero) }
    var showJumpDialog by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val nightInvertFilter = remember {
        ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    -1f, 0f, 0f, 0f, 240f,
                    0f, -1f, 0f, 0f, 240f,
                    0f, 0f, -1f, 0f, 240f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }

    LaunchedEffect(item.path) {
        isLoading = true
        errorMessage = null
        val opened = withContext(Dispatchers.IO) {
            runCatching {
                val file = File(item.path)
                val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                val count = renderer.pageCount
                val firstAspect = if (count > 0) {
                    renderer.openPage(0).use { page ->
                        page.width.coerceAtLeast(1).toFloat() / page.height.coerceAtLeast(1).toFloat()
                    }
                } else {
                    0.707f
                }
                PdfRenderSession(pfd, renderer, count, firstAspect)
            }
        }
        opened.fold(
            onSuccess = {
                session = it
                isLoading = false
            },
            onFailure = { err ->
                errorMessage = err.message ?: "Không thể mở tệp PDF này (tệp có thể bị hỏng hoặc đặt mật khẩu)."
                isLoading = false
            }
        )
    }

    DisposableEffect(session) {
        val currentSession = session
        onDispose {
            currentSession?.close()
        }
    }

    val currentPageOneBased by remember(session) {
        derivedStateOf {
            val total = session?.pageCount ?: 0
            if (total == 0) 0 else (listState.firstVisibleItemIndex + 1).coerceIn(1, total)
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(8.dp)
            .testTag("built_in_pdf_viewer"),
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF0D2440),
        contentColor = Color.White,
        tonalElevation = 4.dp
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF133052))
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = Color.White
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val total = session?.pageCount ?: 0
                    val subtitle = if (total > 0) {
                        "Trang $currentPageOneBased/$total • ${Formatters.formatFileSize(item.sizeBytes)}"
                    } else {
                        Formatters.formatFileSize(item.sizeBytes)
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (zoomScale > 1.05f) {
                    IconButton(
                        onClick = {
                            zoomScale = 1f
                            panOffset = Offset.Zero
                        },
                        modifier = Modifier.testTag("pdf_reset_zoom_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RestartAlt,
                            contentDescription = "Thu nhỏ về 1x",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                IconButton(
                    onClick = { isNightInvert = !isNightInvert },
                    modifier = Modifier.testTag("pdf_night_mode_button")
                ) {
                    Icon(
                        imageVector = if (isNightInvert) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                        contentDescription = if (isNightInvert) "Chế độ giấy sáng" else "Chế độ đọc ban đêm",
                        tint = if (isNightInvert) MaterialTheme.colorScheme.primary else Color.White
                    )
                }
                IconButton(onClick = onShare) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = stringResource(R.string.action_share),
                        tint = Color.White
                    )
                }
                IconButton(onClick = onOpenExternal) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = stringResource(R.string.action_open_external),
                        tint = Color.White
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

            // PDF Pages Area
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color(0xFF071A2E))
                    .pointerInput(item.path) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (zoomScale > 1.15f) {
                                    zoomScale = 1f
                                    panOffset = Offset.Zero
                                } else {
                                    zoomScale = 2.2f
                                }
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

                                if (pressedCount >= 2 || zoomScale > 1.02f) {
                                    val newScale = (zoomScale * zoomChange).coerceIn(1f, 4f)
                                    zoomScale = newScale
                                    if (newScale > 1.02f) {
                                        val maxPanX = (size.width * (newScale - 1f)) / 2f
                                        val maxPanY = (size.height * (newScale - 1f)) / 2f
                                        panOffset = Offset(
                                            x = (panOffset.x + panChange.x).coerceIn(-maxPanX, maxPanX),
                                            y = (panOffset.y + panChange.y).coerceIn(-maxPanY, maxPanY)
                                        )
                                    } else {
                                        panOffset = Offset.Zero
                                    }
                                    event.changes.forEach { change ->
                                        if (change.pressed) change.consume()
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                val density = LocalDensity.current
                val renderWidthPx = with(density) { (maxWidth - 20.dp).toPx().toInt().coerceAtLeast(600) }
                val activeSession = session

                when {
                    isLoading -> CircularProgressIndicator()
                    errorMessage != null || activeSession == null -> {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = errorMessage ?: "Không thể hiển thị PDF.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                                textAlign = TextAlign.Center
                            )
                            OutlinedButton(onClick = onOpenExternal) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.action_open_external))
                            }
                        }
                    }

                    activeSession.pageCount == 0 -> {
                        Text("Tài liệu PDF không có trang nào.", color = Color.White.copy(alpha = 0.75f))
                    }

                    else -> {
                        LazyColumn(
                            state = listState,
                            userScrollEnabled = zoomScale <= 1.02f,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(
                                    scaleX = zoomScale,
                                    scaleY = zoomScale,
                                    translationX = panOffset.x,
                                    translationY = panOffset.y
                                ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(
                                count = activeSession.pageCount,
                                key = { idx -> "${item.path}_page_$idx" }
                            ) { pageIndex ->
                                PdfPageCard(
                                    session = activeSession,
                                    pageIndex = pageIndex,
                                    initialAspectRatio = activeSession.aspectFor(pageIndex),
                                    targetWidthPx = renderWidthPx,
                                    colorFilter = if (isNightInvert) nightInvertFilter else null
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Page Navigation Bar
            val activeSession = session
            if (activeSession != null && activeSession.pageCount > 0) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF133052))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            val target = (currentPageOneBased - 2).coerceAtLeast(0)
                            scope.launch { listState.animateScrollToItem(target) }
                        },
                        enabled = currentPageOneBased > 1
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Trang trước",
                            tint = if (currentPageOneBased > 1) Color.White else Color.White.copy(alpha = 0.3f)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.10f),
                        contentColor = Color.White,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { showJumpDialog = true }
                            .testTag("pdf_page_jump_button")
                    ) {
                        val zoomLabel = if (zoomScale > 1.05f) {
                            " • ${String.format(Locale.US, "%.1fx", zoomScale)}"
                        } else {
                            ""
                        }
                        Text(
                            text = "Trang $currentPageOneBased / ${activeSession.pageCount}$zoomLabel",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            val target = currentPageOneBased.coerceAtMost(activeSession.pageCount - 1)
                            scope.launch { listState.animateScrollToItem(target) }
                        },
                        enabled = currentPageOneBased < activeSession.pageCount
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Trang sau",
                            tint = if (currentPageOneBased < activeSession.pageCount) Color.White else Color.White.copy(alpha = 0.3f)
                        )
                    }
                }
            }
        }
    }

    if (showJumpDialog && session != null) {
        val total = session!!.pageCount
        var inputText by remember(currentPageOneBased) { mutableStateOf(currentPageOneBased.toString()) }
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            title = { Text("Đi tới trang (1 – $total)") },
            text = {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { s -> inputText = s.filter { it.isDigit() } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text("Số trang") }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val page = inputText.toIntOrNull()?.coerceIn(1, total)
                        if (page != null) {
                            scope.launch { listState.scrollToItem(page - 1) }
                        }
                        showJumpDialog = false
                    }
                ) {
                    Text("Chuyển")
                }
            },
            dismissButton = {
                TextButton(onClick = { showJumpDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun PdfPageCard(
    session: PdfRenderSession,
    pageIndex: Int,
    initialAspectRatio: Float,
    targetWidthPx: Int,
    colorFilter: ColorFilter?
) {
    var bitmap by remember(session, pageIndex) { mutableStateOf<Bitmap?>(null) }
    var aspectRatio by remember(session, pageIndex) { mutableFloatStateOf(initialAspectRatio) }

    LaunchedEffect(session, pageIndex, targetWidthPx) {
        val rendered = session.renderPage(pageIndex, targetWidthPx)
        bitmap = rendered
        if (rendered != null && !rendered.isRecycled && rendered.height > 0) {
            aspectRatio = rendered.width.toFloat() / rendered.height.toFloat()
        }
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color.White,
        shadowElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio.coerceIn(0.4f, 2.2f))
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val bmp = bitmap
            if (bmp != null && !bmp.isRecycled) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Trang ${pageIndex + 1}",
                    contentScale = ContentScale.Fit,
                    colorFilter = colorFilter,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
