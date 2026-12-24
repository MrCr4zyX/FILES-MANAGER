package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.DocumentSubFilter
import com.example.model.FileItem
import java.util.Locale

@Composable
fun DocumentFilterHeader(
    allItems: List<FileItem>,
    selectedSubFilter: DocumentSubFilter?,
    storageUsedPercent: Int,
    onSelectSubFilter: (DocumentSubFilter?) -> Unit
) {
    val countsByType = remember(allItems) {
        val map = mutableMapOf<DocumentSubFilter, Int>()
        DocumentSubFilter.entries.forEach { map[it] = 0 }
        for (item in allItems) {
            val ext = item.extension.lowercase(Locale.ROOT)
            val matched = DocumentSubFilter.entries.firstOrNull { ext in it.extensions }
            if (matched != null) {
                map[matched] = (map[matched] ?: 0) + 1
            }
        }
        map
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.84f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = if (selectedSubFilter == null) {
                        "Documents (${allItems.size})"
                    } else {
                        "Documents • ${selectedSubFilter.badgeLabel} (${countsByType[selectedSubFilter] ?: 0})"
                    },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (selectedSubFilter != null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                        contentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onSelectSubFilter(null) }
                            .testTag("doc_filter_clear_button")
                    ) {
                        Text(
                            text = "Tất cả",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MiniPieBadge(
                        percent = storageUsedPercent,
                        accentColor = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "$storageUsedPercent%",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        val rows = listOf(
            listOf(DocumentSubFilter.DOC, DocumentSubFilter.XLS, DocumentSubFilter.PPT),
            listOf(DocumentSubFilter.PDF, DocumentSubFilter.TXT, DocumentSubFilter.EBOOK)
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { rowFilters ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowFilters.forEach { filter ->
                        val isSelected = selectedSubFilter == filter
                        val count = countsByType[filter] ?: 0
                        DocumentTypeTile(
                            filter = filter,
                            count = count,
                            selected = isSelected,
                            onClick = { onSelectSubFilter(filter) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DocumentTypeTile(
    filter: DocumentSubFilter,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = Color(filter.colorHex)
    val bgColor = if (selected) {
        accent.copy(alpha = 0.22f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }
    val borderColor = if (selected) {
        accent
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("doc_filter_card_${filter.badgeLabel.lowercase(Locale.ROOT)}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DocumentTypePageBadge(
                badgeLabel = filter.badgeLabel,
                color = accent,
                modifier = Modifier.size(width = 30.dp, height = 34.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = filter.badgeLabel,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = 12.5.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$count tệp",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                    color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun DocumentTypePageBadge(
    badgeLabel: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.BottomCenter
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val fold = w * 0.28f
            val pagePath = Path().apply {
                moveTo(0f, 0f)
                lineTo(w - fold, 0f)
                lineTo(w, fold)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(pagePath, color = color)

            val foldPath = Path().apply {
                moveTo(w - fold, 0f)
                lineTo(w - fold, fold)
                lineTo(w, fold)
                close()
            }
            drawPath(foldPath, color = Color.White.copy(alpha = 0.35f))

            // Subtle header letter/lines inside document icon
            drawRect(
                color = Color.White.copy(alpha = 0.30f),
                topLeft = Offset(w * 0.20f, h * 0.24f),
                size = Size(w * 0.36f, h * 0.08f)
            )
            drawRect(
                color = Color.White.copy(alpha = 0.24f),
                topLeft = Offset(w * 0.20f, h * 0.38f),
                size = Size(w * 0.56f, h * 0.07f)
            )
        }

        Surface(
            shape = RoundedCornerShape(3.dp),
            color = Color(0xCC0B1018),
            contentColor = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 3.dp)
        ) {
            Text(
                text = badgeLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = Color.White,
                maxLines = 1,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.padding(vertical = 1.dp)
            )
        }
    }
}

@Composable
private fun MiniPieBadge(
    percent: Int,
    accentColor: Color
) {
    val sweep = (percent.coerceIn(0, 100) / 100f) * 360f
    Canvas(modifier = Modifier.size(16.dp)) {
        drawCircle(color = Color.White.copy(alpha = 0.20f))
        drawArc(
            color = accentColor,
            startAngle = -90f,
            sweepAngle = sweep,
            useCenter = true
        )
    }
}
