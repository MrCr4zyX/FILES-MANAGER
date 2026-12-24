package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.QuickFilter

val MinimalImageCyan = Color(0xFF1CC2F2)
val MinimalMusicCoral = Color(0xFFF44E43)
val MinimalMovieBlue = Color(0xFF2B7BF6)
val MinimalBookYellow = Color(0xFFF5C811)
val MinimalAppLime = Color(0xFF84D421)

@Composable
fun MinimalCategoryLineIcon(
    filter: QuickFilter,
    contentDescriptionText: String,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp
) {
    val strokeDp = 2.4.dp
    when (filter) {
        QuickFilter.IMAGES -> ImageLineIcon(
            color = MinimalImageCyan,
            strokeWidth = strokeDp,
            description = contentDescriptionText,
            modifier = modifier.size(size)
        )

        QuickFilter.AUDIO -> MusicLineIcon(
            color = MinimalMusicCoral,
            strokeWidth = strokeDp,
            description = contentDescriptionText,
            modifier = modifier.size(size)
        )

        QuickFilter.VIDEOS -> MovieLineIcon(
            color = MinimalMovieBlue,
            strokeWidth = strokeDp,
            description = contentDescriptionText,
            modifier = modifier.size(size)
        )

        QuickFilter.DOCUMENTS -> BookLineIcon(
            color = MinimalBookYellow,
            strokeWidth = strokeDp,
            description = contentDescriptionText,
            modifier = modifier.size(size)
        )

        QuickFilter.APPS -> AppLineIcon(
            color = MinimalAppLime,
            strokeWidth = strokeDp,
            description = contentDescriptionText,
            modifier = modifier.size(size)
        )

        else -> BookLineIcon(
            color = MinimalImageCyan,
            strokeWidth = strokeDp,
            description = contentDescriptionText,
            modifier = modifier.size(size)
        )
    }
}

@Composable
private fun ImageLineIcon(
    color: Color,
    strokeWidth: Dp,
    description: String,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.semantics { contentDescription = description }) {
        val sw = strokeWidth.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val w = size.width
        val h = size.height

        val left = w * 0.08f
        val top = h * 0.16f
        val rectW = w * 0.84f
        val rectH = h * 0.68f
        val bottom = top + rectH

        drawRoundRect(
            color = color,
            topLeft = Offset(left, top),
            size = Size(rectW, rectH),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
            style = stroke
        )

        // Two mountain peaks
        val mountainPath = Path().apply {
            moveTo(left + rectW * 0.06f, bottom - sw * 0.25f)
            lineTo(left + rectW * 0.37f, top + rectH * 0.34f)
            lineTo(left + rectW * 0.67f, bottom - sw * 0.25f)
            moveTo(left + rectW * 0.56f, top + rectH * 0.64f)
            lineTo(left + rectW * 0.72f, top + rectH * 0.48f)
            lineTo(left + rectW * 0.94f, bottom - sw * 0.25f)
        }
        drawPath(path = mountainPath, color = color, style = stroke)

        // Small sun dot on upper right
        drawCircle(
            color = color,
            radius = w * 0.065f,
            center = Offset(left + rectW * 0.78f, top + rectH * 0.28f)
        )
    }
}

@Composable
private fun MusicLineIcon(
    color: Color,
    strokeWidth: Dp,
    description: String,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.semantics { contentDescription = description }) {
        val sw = strokeWidth.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val w = size.width
        val h = size.height

        val leftStemX = w * 0.36f
        val rightStemX = w * 0.84f
        val leftTopY = h * 0.20f
        val rightTopY = h * 0.10f
        val leftNoteY = h * 0.78f
        val rightNoteY = h * 0.68f

        // Top beam + two stems
        val stemPath = Path().apply {
            moveTo(leftStemX, leftNoteY - h * 0.02f)
            lineTo(leftStemX, leftTopY)
            lineTo(rightStemX, rightTopY)
            lineTo(rightStemX, rightNoteY - h * 0.02f)
        }
        drawPath(path = stemPath, color = color, style = stroke)

        // Two open oval noteheads
        val noteW = w * 0.25f
        val noteH = h * 0.19f
        drawRoundRect(
            color = color,
            topLeft = Offset(leftStemX - noteW, leftNoteY - noteH * 0.55f),
            size = Size(noteW, noteH),
            cornerRadius = CornerRadius(noteH * 0.5f, noteH * 0.5f),
            style = stroke
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(rightStemX - noteW, rightNoteY - noteH * 0.55f),
            size = Size(noteW, noteH),
            cornerRadius = CornerRadius(noteH * 0.5f, noteH * 0.5f),
            style = stroke
        )
    }
}

@Composable
private fun MovieLineIcon(
    color: Color,
    strokeWidth: Dp,
    description: String,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.semantics { contentDescription = description }) {
        val sw = strokeWidth.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val w = size.width
        val h = size.height

        val left = w * 0.08f
        val top = h * 0.16f
        val rectW = w * 0.84f
        val rectH = h * 0.68f

        drawRoundRect(
            color = color,
            topLeft = Offset(left, top),
            size = Size(rectW, rectH),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
            style = stroke
        )

        val playPath = Path().apply {
            moveTo(w * 0.42f, h * 0.34f)
            lineTo(w * 0.66f, h * 0.50f)
            lineTo(w * 0.42f, h * 0.66f)
            close()
        }
        drawPath(path = playPath, color = color, style = stroke)
    }
}

@Composable
private fun BookLineIcon(
    color: Color,
    strokeWidth: Dp,
    description: String,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.semantics { contentDescription = description }) {
        val sw = strokeWidth.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val w = size.width
        val h = size.height

        val left = w * 0.18f
        val right = w * 0.82f
        val top = h * 0.09f
        val bottom = h * 0.90f
        val fold = w * 0.22f
        val r = w * 0.07f

        // Document outline with folded top-right dog-ear
        val docPath = Path().apply {
            moveTo(left + r, top)
            lineTo(right - fold, top)
            lineTo(right, top + fold)
            lineTo(right, bottom - r)
            quadraticTo(right, bottom, right - r, bottom)
            lineTo(left + r, bottom)
            quadraticTo(left, bottom, left, bottom - r)
            lineTo(left, top + r)
            quadraticTo(left, top, left + r, top)
            close()
        }
        drawPath(path = docPath, color = color, style = stroke)

        // Fold crease
        val foldPath = Path().apply {
            moveTo(right - fold, top)
            lineTo(right - fold, top + fold)
            lineTo(right, top + fold)
        }
        drawPath(path = foldPath, color = color, style = stroke)

        // 3 horizontal lines in lower half (2 long, 1 short)
        val lineStartX = left + (right - left) * 0.20f
        val lineEndX = right - (right - left) * 0.20f
        val shortEndX = left + (right - left) * 0.42f

        drawLine(
            color = color,
            start = Offset(lineStartX, h * 0.51f),
            end = Offset(lineEndX, h * 0.51f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(lineStartX, h * 0.64f),
            end = Offset(lineEndX, h * 0.64f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(lineStartX, h * 0.76f),
            end = Offset(shortEndX, h * 0.76f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun AppLineIcon(
    color: Color,
    strokeWidth: Dp,
    description: String,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.semantics { contentDescription = description }) {
        val sw = strokeWidth.toPx()
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val w = size.width
        val h = size.height

        val left = w * 0.12f
        val right = w * 0.88f
        val domeTop = h * 0.14f
        val headBottom = h * 0.74f
        val domeArcHeight = (headBottom - domeTop) * 0.88f

        // Android-style dome head outline
        val headPath = Path().apply {
            moveTo(left, headBottom)
            lineTo(left, domeTop + domeArcHeight * 0.52f)
            arcTo(
                rect = Rect(left, domeTop, right, domeTop + domeArcHeight),
                startAngleDegrees = 180f,
                sweepAngleDegrees = 180f,
                forceMoveTo = false
            )
            lineTo(right, headBottom)
            close()
        }
        drawPath(path = headPath, color = color, style = stroke)

        // Two short antennae
        drawLine(
            color = color,
            start = Offset(w * 0.28f, h * 0.24f),
            end = Offset(w * 0.18f, h * 0.11f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(w * 0.72f, h * 0.24f),
            end = Offset(w * 0.82f, h * 0.11f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )

        // Two hollow ring eyes
        val eyeRadius = w * 0.055f
        drawCircle(
            color = color,
            radius = eyeRadius,
            center = Offset(w * 0.35f, h * 0.50f),
            style = stroke
        )
        drawCircle(
            color = color,
            radius = eyeRadius,
            center = Offset(w * 0.65f, h * 0.50f),
            style = stroke
        )

        // Clean horizontal bar under head
        drawLine(
            color = color,
            start = Offset(left, h * 0.87f),
            end = Offset(right, h * 0.87f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
    }
}
