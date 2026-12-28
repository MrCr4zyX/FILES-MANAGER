package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.FileItem
import com.example.ui.theme.AppTypography
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SuppressForceDarkForReader
import com.example.ui.theme.readerColorScheme
import com.example.util.DocumentParsers
import com.example.util.Formatters
import com.example.util.LegacyFileTooLargeException
import com.example.util.WordBlock
import com.example.util.WordDocumentContent
import com.example.util.WordSpanStyle
import com.example.util.WordTextAlign
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun BuiltInWordViewer(
    item: FileItem,
    onDismiss: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit
) {
    var content by remember(item.path) { mutableStateOf<WordDocumentContent?>(null) }
    var isLoading by remember(item.path) { mutableStateOf(true) }
    var errorMessage by remember(item.path) { mutableStateOf<String?>(null) }
    var isFileTooLarge by remember(item.path) { mutableStateOf(false) }
    var fontSizeSp by remember { mutableFloatStateOf(16f) }
    var isSearchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var matchCursor by remember { mutableIntStateOf(0) }
    val initialIsDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    var isDarkReader by remember { mutableStateOf(initialIsDark) }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(item.path) {
        isLoading = true
        errorMessage = null
        isFileTooLarge = false
        val parsed = withContext(Dispatchers.IO) {
            runCatching { DocumentParsers.parseWordDocument(File(item.path)) }
        }
        parsed.fold(
            onSuccess = {
                content = it
                isLoading = false
            },
            onFailure = { err ->
                isFileTooLarge = err is LegacyFileTooLargeException
                errorMessage = err.message ?: "Không thể đọc tài liệu Word này."
                isLoading = false
            }
        )
    }

    val matchingIndices = remember(content, searchQuery) {
        val doc = content ?: return@remember emptyList<Int>()
        val q = searchQuery.trim()
        if (q.isEmpty()) return@remember emptyList()
        doc.blocks.mapIndexedNotNull { idx, block ->
            val hit = when (block) {
                is WordBlock.Paragraph -> block.spans.any { it.text.contains(q, ignoreCase = true) }
                is WordBlock.Table -> block.rows.any { r -> r.any { it.contains(q, ignoreCase = true) } }
                is WordBlock.EmbeddedImage -> false
            }
            if (hit) idx else null
        }
    }

    LaunchedEffect(matchingIndices) {
        matchCursor = 0
        if (matchingIndices.isNotEmpty()) {
            listState.animateScrollToItem(matchingIndices.first())
        }
    }

    val totalPages = remember(content) {
        val doc = content ?: return@remember 1
        val byWords = ((doc.wordCount + 249) / 250).coerceAtLeast(1)
        val byBlocks = ((doc.blocks.size + 13) / 14).coerceAtLeast(1)
        maxOf(byWords, byBlocks).coerceAtLeast(1)
    }

    val currentPage by remember(content, totalPages) {
        derivedStateOf {
            val totalBlocks = content?.blocks?.size ?: 0
            if (totalBlocks <= 1 || totalPages <= 1) {
                1
            } else {
                val layoutInfo = listState.layoutInfo
                val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                if (lastVisible >= totalBlocks - 1 && listState.firstVisibleItemIndex > 0) {
                    totalPages
                } else {
                    val progress = listState.firstVisibleItemIndex.toFloat() / (totalBlocks - 1).coerceAtLeast(1)
                    (1 + (progress * (totalPages - 1)).toInt()).coerceIn(1, totalPages)
                }
            }
        }
    }

    val activeColorScheme = readerColorScheme(isDarkReader)
    MaterialTheme(colorScheme = activeColorScheme, typography = AppTypography) {
        SuppressForceDarkForReader(isDarkReader)
        CompositionLocalProvider(LocalContentColor provides activeColorScheme.onSurface) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(8.dp)
                    .testTag("built_in_word_viewer"),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 4.dp
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
            // Top Toolbar (actions only so filename is never truncated or hidden)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = { fontSizeSp = (fontSizeSp - 2f).coerceAtLeast(13f) },
                    modifier = Modifier.testTag("word_font_decrease")
                ) {
                    Icon(
                        imageVector = Icons.Filled.TextDecrease,
                        contentDescription = "Thu nhỏ chữ",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = { fontSizeSp = (fontSizeSp + 2f).coerceAtMost(24f) },
                    modifier = Modifier.testTag("word_font_increase")
                ) {
                    Icon(
                        imageVector = Icons.Filled.TextIncrease,
                        contentDescription = "Phóng to chữ",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = { isDarkReader = !isDarkReader },
                    modifier = Modifier.testTag("word_theme_mode_button")
                ) {
                    Icon(
                        imageVector = if (isDarkReader) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                        contentDescription = if (isDarkReader) "Chế độ đọc sáng" else "Chế độ đọc tối",
                        tint = if (isDarkReader) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = {
                        isSearchVisible = !isSearchVisible
                        if (!isSearchVisible) searchQuery = ""
                    },
                    modifier = Modifier.testTag("word_search_toggle")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = "Tìm trong tài liệu",
                        tint = if (isSearchVisible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(onClick = onShare) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = stringResource(R.string.action_share),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(onClick = onOpenExternal) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = stringResource(R.string.action_open_external),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            AnimatedVisibility(visible = isSearchVisible) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        placeholder = { Text("Tìm từ khóa...") },
                        modifier = Modifier.weight(1f)
                    )
                    if (matchingIndices.isNotEmpty()) {
                        Text(
                            text = "${matchCursor + 1}/${matchingIndices.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        IconButton(
                            onClick = {
                                val next = (matchCursor + 1) % matchingIndices.size
                                matchCursor = next
                                scope.launch { listState.animateScrollToItem(matchingIndices[next]) }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = "Kết quả tiếp theo",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            HorizontalDivider()

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val doc = content
                when {
                    isLoading -> CircularProgressIndicator()
                    errorMessage != null || doc == null -> {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = errorMessage ?: "Không thể hiển thị tài liệu Word.",
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )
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

                    else -> {
                        val isDarkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.5f
                        val defaultTextColor = MaterialTheme.colorScheme.onSurface
                        val headingAccent = MaterialTheme.colorScheme.primary
                        val queryTrimmed = searchQuery.trim()

                        Column(modifier = Modifier.fillMaxSize()) {
                            if (!doc.warningMessage.isNullOrBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = doc.warningMessage,
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }

                            if (doc.blocks.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Tài liệu chưa có nội dung văn bản đọc được.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                SelectionContainer {
                                    LazyColumn(
                                        state = listState,
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        itemsIndexed(doc.blocks) { _, block ->
                                            when (block) {
                                                is WordBlock.Paragraph -> {
                                                    val blockSizeSp = when (block.headingLevel) {
                                                        1 -> (fontSizeSp + 6f).sp
                                                        2 -> (fontSizeSp + 3.5f).sp
                                                        3 -> (fontSizeSp + 1.5f).sp
                                                        else -> fontSizeSp.sp
                                                    }
                                                    val lineHeightSp = (blockSizeSp.value * 1.5f).sp
                                                    val annotated = remember(block, queryTrimmed, isDarkSurface, defaultTextColor, headingAccent) {
                                                        buildStyledWordParagraph(
                                                            spans = block.spans,
                                                            headingLevel = block.headingLevel,
                                                            isListItem = block.isListItem,
                                                            listBullet = block.listBullet,
                                                            query = queryTrimmed,
                                                            isDarkSurface = isDarkSurface,
                                                            defaultColor = if (block.headingLevel == 1) headingAccent else defaultTextColor
                                                        )
                                                    }
                                                    val textAlign = when (block.align) {
                                                        WordTextAlign.CENTER -> TextAlign.Center
                                                        WordTextAlign.END -> TextAlign.End
                                                        WordTextAlign.JUSTIFY -> TextAlign.Justify
                                                        WordTextAlign.START -> TextAlign.Start
                                                    }
                                                    Text(
                                                        text = annotated,
                                                        fontSize = blockSizeSp,
                                                        lineHeight = lineHeightSp,
                                                        textAlign = textAlign,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(
                                                                start = if (block.isListItem) 12.dp else 0.dp,
                                                                top = if (block.headingLevel > 0) 6.dp else 0.dp
                                                            )
                                                    )
                                                }

                                                is WordBlock.Table -> {
                                                    WordTableCard(rows = block.rows)
                                                }

                                                is WordBlock.EmbeddedImage -> {
                                                    Surface(
                                                        shape = RoundedCornerShape(10.dp),
                                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(vertical = 4.dp)
                                                    ) {
                                                        Image(
                                                            bitmap = block.bitmap.asImageBitmap(),
                                                            contentDescription = block.label,
                                                            contentScale = ContentScale.Fit,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .clip(RoundedCornerShape(10.dp))
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom File Info & Page Indicator Bar
            HorizontalDivider()
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("word_bottom_info_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .basicMarquee()
                                .testTag("word_bottom_filename")
                        )
                        val doc = content
                        val metaText = if (doc != null) {
                            "${doc.wordCount} từ • ${doc.paragraphCount} đoạn • ${Formatters.formatFileSize(item.sizeBytes)}"
                        } else {
                            Formatters.formatFileSize(item.sizeBytes)
                        }
                        Text(
                            text = metaText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        contentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("word_bottom_page_badge")
                    ) {
                        Text(
                            text = "Trang $currentPage / $totalPages",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
            }
        }
    }
}

@Composable
private fun WordTableCard(rows: List<List<String>>) {
    val hScroll = rememberScrollState()
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    val headerBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .horizontalScroll(hScroll)
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .clip(RoundedCornerShape(8.dp))
    ) {
        Column {
            rows.forEachIndexed { rowIdx, row ->
                Row(
                    modifier = Modifier.background(if (rowIdx == 0) headerBg else Color.Transparent)
                ) {
                    row.forEachIndexed { colIdx, cell ->
                        Box(
                            modifier = Modifier
                                .widthIn(min = 96.dp, max = 220.dp)
                                .border(0.5.dp, borderColor.copy(alpha = 0.55f))
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = cell.ifEmpty { " " },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = if (rowIdx == 0) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun buildStyledWordParagraph(
    spans: List<WordSpanStyle>,
    headingLevel: Int,
    isListItem: Boolean,
    listBullet: String,
    query: String,
    isDarkSurface: Boolean,
    defaultColor: Color
): AnnotatedString = buildAnnotatedString {
    if (isListItem) {
        append(listBullet)
    }
    for (span in spans) {
        val start = length
        append(span.text)
        val end = length
        val resolvedColor = span.colorRgb?.let { rgb ->
            val raw = Color(rgb)
            when {
                isDarkSurface && raw.luminance() < 0.22f -> defaultColor
                !isDarkSurface && raw.luminance() > 0.78f -> defaultColor
                else -> raw
            }
        } ?: defaultColor

        val decorations = mutableListOf<TextDecoration>()
        if (span.underline) decorations.add(TextDecoration.Underline)
        if (span.strike) decorations.add(TextDecoration.LineThrough)
        val decoration = when (decorations.size) {
            0 -> null
            1 -> decorations.first()
            else -> TextDecoration.combine(decorations)
        }

        addStyle(
            style = SpanStyle(
                color = resolvedColor,
                fontWeight = if (span.bold || headingLevel > 0) FontWeight.Bold else null,
                fontStyle = if (span.italic) FontStyle.Italic else null,
                textDecoration = decoration
            ),
            start = start,
            end = end
        )
    }

    if (query.isNotEmpty()) {
        val fullText = toString()
        var idx = fullText.indexOf(query, ignoreCase = true)
        while (idx >= 0) {
            addStyle(
                style = SpanStyle(
                    background = Color(0xFFF5B700).copy(alpha = 0.42f),
                    color = Color.Black,
                    fontWeight = FontWeight.Bold
                ),
                start = idx,
                end = idx + query.length
            )
            idx = fullText.indexOf(query, startIndex = idx + query.length, ignoreCase = true)
        }
    }
}
