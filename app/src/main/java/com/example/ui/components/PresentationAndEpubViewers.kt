package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.FileItem
import com.example.util.EpubBookContent
import com.example.util.Formatters
import com.example.util.LegacyFileTooLargeException
import com.example.util.PresentationAndEpubParsers
import com.example.util.PresentationContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun BuiltInPptViewer(
    item: FileItem,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit
) {
    var content by remember(item.path) { mutableStateOf<PresentationContent?>(null) }
    var isLoading by remember(item.path) { mutableStateOf(true) }
    var errorMessage by remember(item.path) { mutableStateOf<String?>(null) }
    var isFileTooLarge by remember(item.path) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(item.path) {
        isLoading = true
        errorMessage = null
        isFileTooLarge = false
        val parsed = withContext(Dispatchers.IO) {
            runCatching { PresentationAndEpubParsers.parsePresentation(File(item.path)) }
        }
        parsed.fold(
            onSuccess = {
                content = it
                isLoading = false
            },
            onFailure = { err ->
                isFileTooLarge = err is LegacyFileTooLargeException
                errorMessage = err.message ?: "Không thể đọc tệp trình chiếu này."
                isLoading = false
            }
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(8.dp)
            .testTag("built_in_ppt_viewer"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 4.dp
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val total = content?.slides?.size ?: 0
                    Text(
                        text = if (total > 0) "$total slide • ${Formatters.formatFileSize(item.sizeBytes)}"
                        else Formatters.formatFileSize(item.sizeBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onShare) {
                    Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.action_share))
                }
                IconButton(onClick = onOpenExternal) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = stringResource(R.string.action_open_external))
                }
            }

            HorizontalDivider()

            val ppt = content
            when {
                isLoading -> Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                errorMessage != null || ppt == null -> Box(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(errorMessage ?: "Không thể hiển thị bài trình chiếu.", textAlign = TextAlign.Center)
                        OutlinedButton(onClick = onOpenExternal) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                stringResource(
                                    if (isFileTooLarge) R.string.action_open_with_other_app
                                    else R.string.action_open_external
                                )
                            )
                        }
                    }
                }
                ppt.slides.isEmpty() -> Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("Tệp trình chiếu không có nội dung văn bản đọc được.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> {
                    val pagerState = rememberPagerState(pageCount = { ppt.slides.size })
                    Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (!ppt.warningMessage.isNullOrBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = ppt.warningMessage,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(14.dp),
                            pageSpacing = 12.dp
                        ) { idx ->
                            val slide = ppt.slides[idx]
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                SelectionContainer {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .verticalScroll(rememberScrollState())
                                            .padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(4.dp)
                                                    .height(24.dp)
                                                    .background(Color(0xFFFF7043), RoundedCornerShape(2.dp))
                                            )
                                            Text(
                                                text = slide.title,
                                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                                        slide.bullets.forEach { bullet ->
                                            Text(
                                                text = "•  $bullet",
                                                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }

                                        slide.images.forEach { bmp ->
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = slide.title,
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                            )
                                        }

                                        if (slide.notes.isNotBlank()) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.surface,
                                                shape = RoundedCornerShape(10.dp),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                            ) {
                                                Column(modifier = Modifier.padding(12.dp)) {
                                                    Text(
                                                        text = "Ghi chú người trình bày",
                                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                    Text(
                                                        text = slide.notes,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { scope.launch { pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0)) } },
                                enabled = pagerState.currentPage > 0
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Slide trước")
                            }
                            Text(
                                text = "Slide ${pagerState.currentPage + 1} / ${ppt.slides.size}",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                            IconButton(
                                onClick = { scope.launch { pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(ppt.slides.lastIndex)) } },
                                enabled = pagerState.currentPage < ppt.slides.lastIndex
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Slide sau")
                            }
                        }
                    }
                }
            }
        }
    }
}

private enum class EpubTheme(val labelVi: String, val bgColor: Color, val textColor: Color) {
    DARK("Tối", Color(0xFF0E131D), Color(0xFFE6EDF7)),
    SEPIA("Giấy ấm", Color(0xFFF4ECD8), Color(0xFF3E3022)),
    LIGHT("Sáng", Color(0xFFFFFFFF), Color(0xFF1A1F29))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuiltInEpubViewer(
    item: FileItem,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit
) {
    var book by remember(item.path) { mutableStateOf<EpubBookContent?>(null) }
    var isLoading by remember(item.path) { mutableStateOf(true) }
    var errorMessage by remember(item.path) { mutableStateOf<String?>(null) }
    var chapterIndex by remember(item.path) { mutableIntStateOf(0) }
    var fontSizeSp by remember { mutableFloatStateOf(17f) }
    var epubTheme by remember { mutableStateOf(EpubTheme.SEPIA) }
    var showChaptersSheet by remember { mutableStateOf(false) }

    LaunchedEffect(item.path) {
        isLoading = true
        errorMessage = null
        val parsed = withContext(Dispatchers.IO) {
            runCatching { PresentationAndEpubParsers.parseEpub(File(item.path)) }
        }
        parsed.fold(
            onSuccess = {
                book = it
                chapterIndex = 0
                isLoading = false
            },
            onFailure = { err ->
                errorMessage = err.message ?: "Không thể mở sách EPUB này."
                isLoading = false
            }
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(8.dp)
            .testTag("built_in_epub_viewer"),
        shape = RoundedCornerShape(20.dp),
        color = epubTheme.bgColor,
        contentColor = epubTheme.textColor,
        tonalElevation = 4.dp
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close), tint = epubTheme.textColor)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = book?.title ?: item.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = epubTheme.textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = book?.author ?: Formatters.formatFileSize(item.sizeBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = epubTheme.textColor.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { showChaptersSheet = true }) {
                    Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Mục lục", tint = epubTheme.textColor)
                }
                IconButton(onClick = { fontSizeSp = (fontSizeSp - 2f).coerceAtLeast(13f) }) {
                    Icon(Icons.Filled.TextDecrease, contentDescription = "Thu nhỏ chữ", tint = epubTheme.textColor)
                }
                IconButton(onClick = { fontSizeSp = (fontSizeSp + 2f).coerceAtMost(24f) }) {
                    Icon(Icons.Filled.TextIncrease, contentDescription = "Phóng to chữ", tint = epubTheme.textColor)
                }
                IconButton(
                    onClick = {
                        val entries = EpubTheme.entries
                        epubTheme = entries[(entries.indexOf(epubTheme) + 1) % entries.size]
                    }
                ) {
                    Icon(Icons.Filled.Palette, contentDescription = "Đổi màu trang", tint = epubTheme.textColor)
                }
                IconButton(onClick = onShare) {
                    Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.action_share), tint = epubTheme.textColor)
                }
                IconButton(onClick = onOpenExternal) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = stringResource(R.string.action_open_external), tint = epubTheme.textColor)
                }
            }

            HorizontalDivider(color = epubTheme.textColor.copy(alpha = 0.14f))

            val loadedBook = book
            when {
                isLoading -> Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                errorMessage != null || loadedBook == null -> Box(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(errorMessage ?: "Không thể hiển thị sách.", color = epubTheme.textColor, textAlign = TextAlign.Center)
                        OutlinedButton(onClick = onOpenExternal) { Text(stringResource(R.string.action_open_external)) }
                    }
                }
                loadedBook.chapters.isEmpty() -> Box(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = loadedBook.warningMessage ?: "Sách chưa có nội dung.",
                        color = epubTheme.textColor.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center
                    )
                }
                else -> {
                    val safeIndex = chapterIndex.coerceIn(0, loadedBook.chapters.lastIndex)
                    val chapter = loadedBook.chapters[safeIndex]
                    SelectionContainer(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            item {
                                Text(
                                    text = chapter.title,
                                    fontSize = (fontSizeSp + 4f).sp,
                                    fontWeight = FontWeight.Bold,
                                    color = epubTheme.textColor,
                                    modifier = Modifier.padding(bottom = 6.dp)
                                )
                                HorizontalDivider(color = epubTheme.textColor.copy(alpha = 0.15f))
                            }
                            items(chapter.paragraphs) { para ->
                                Text(
                                    text = para,
                                    fontSize = fontSizeSp.sp,
                                    lineHeight = (fontSizeSp * 1.58f).sp,
                                    color = epubTheme.textColor
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = epubTheme.textColor.copy(alpha = 0.14f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { if (safeIndex > 0) chapterIndex = safeIndex - 1 },
                            enabled = safeIndex > 0
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Chương trước",
                                tint = if (safeIndex > 0) epubTheme.textColor else epubTheme.textColor.copy(alpha = 0.3f)
                            )
                        }
                        Text(
                            text = "Chương ${safeIndex + 1} / ${loadedBook.chapters.size} • ${epubTheme.labelVi}",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = epubTheme.textColor,
                            modifier = Modifier.clickable { showChaptersSheet = true }.padding(8.dp)
                        )
                        IconButton(
                            onClick = { if (safeIndex < loadedBook.chapters.lastIndex) chapterIndex = safeIndex + 1 },
                            enabled = safeIndex < loadedBook.chapters.lastIndex
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Chương sau",
                                tint = if (safeIndex < loadedBook.chapters.lastIndex) epubTheme.textColor else epubTheme.textColor.copy(alpha = 0.3f)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showChaptersSheet && book != null) {
        val chapters = book!!.chapters
        ModalBottomSheet(onDismissRequest = { showChaptersSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Mục lục (${chapters.size} chương)",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(bottom = 10.dp)
                )
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(chapters) { idx, ch ->
                        val active = idx == chapterIndex
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    chapterIndex = idx
                                    showChaptersSheet = false
                                }
                        ) {
                            Text(
                                text = "${idx + 1}. ${ch.title}",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
