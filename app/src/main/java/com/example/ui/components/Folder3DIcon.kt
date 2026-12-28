package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CategoryFolderColor

/**
 * Dimensional 3D folder icon with layered back tab, peeking document sheets,
 * vertical lighting gradient on the front pocket, specular top rim, and soft drop shadow.
 */
@Composable
fun Folder3DIcon(
    tint: Color = CategoryFolderColor,
    modifier: Modifier = Modifier,
    badge: ImageVector? = null,
    alpha: Float = 1f,
    contentDescription: String? = null
) {
    val base = tint.copy(alpha = alpha)
    val backTop = lerp(base, Color.Black, 0.22f)
    val backBottom = lerp(base, Color.Black, 0.36f)
    val frontTop = lerp(base, Color.White, 0.22f)
    val frontMid = base
    val frontBottom = lerp(base, Color.Black, 0.18f)
    val specularRim = Color.White.copy(alpha = 0.56f * alpha)
    val creaseShadow = Color.Black.copy(alpha = 0.18f * alpha)
    val docFront = Color.White.copy(alpha = 0.94f * alpha)
    val docBack = Color(0xFFE2E8F0).copy(alpha = 0.88f * alpha)
    val grooveColor = Color.White.copy(alpha = 0.22f * alpha)
    val grooveShadow = Color.Black.copy(alpha = 0.14f * alpha)

    Box(
        modifier = modifier.then(
            if (!contentDescription.isNullOrBlank()) {
                Modifier.semantics { this.contentDescription = contentDescription }
            } else {
                Modifier
            }
        ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val left = w * 0.08f
            val right = w * 0.92f
            val folderWidth = right - left
            val topTabY = h * 0.15f
            val backCorner = w * 0.09f
            val frontTopY = h * 0.33f
            val bottomY = h * 0.86f
            val frontCorner = w * 0.11f

            // 1. Soft 3D ground contact shadow
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.20f * alpha),
                topLeft = Offset(left + w * 0.03f, bottomY - h * 0.055f),
                size = Size(folderWidth - w * 0.06f, h * 0.11f),
                cornerRadius = CornerRadius(w * 0.12f, h * 0.06f)
            )

            // 2. Back plate + sculpted folder tab
            val tabEndX = left + folderWidth * 0.41f
            val tabSlopeX = left + folderWidth * 0.50f
            val backShelfY = topTabY + h * 0.11f
            val backPath = Path().apply {
                moveTo(left + backCorner, topTabY)
                lineTo(tabEndX, topTabY)
                quadraticTo(
                    tabEndX + w * 0.045f, topTabY,
                    tabSlopeX, backShelfY
                )
                lineTo(right - backCorner, backShelfY)
                quadraticTo(right, backShelfY, right, backShelfY + backCorner)
                lineTo(right, bottomY - frontCorner)
                lineTo(left, bottomY - frontCorner)
                lineTo(left, topTabY + backCorner)
                quadraticTo(left, topTabY, left + backCorner, topTabY)
                close()
            }
            drawPath(
                path = backPath,
                brush = Brush.verticalGradient(
                    colors = listOf(backTop, backBottom),
                    startY = topTabY,
                    endY = bottomY
                )
            )

            // Subtle inner highlight along top of back tab
            drawLine(
                color = Color.White.copy(alpha = 0.28f * alpha),
                start = Offset(left + backCorner, topTabY + h * 0.015f),
                end = Offset(tabEndX - w * 0.01f, topTabY + h * 0.015f),
                strokeWidth = (h * 0.024f).coerceAtLeast(1f),
                cap = StrokeCap.Round
            )

            // 3. Layered document sheets peeking out for true 3D depth
            val docWidth = folderWidth * 0.76f
            val docLeft = left + folderWidth * 0.13f
            drawRoundRect(
                color = docBack,
                topLeft = Offset(docLeft + w * 0.03f, backShelfY - h * 0.035f),
                size = Size(docWidth - w * 0.03f, h * 0.20f),
                cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
            )
            drawRoundRect(
                color = docFront,
                topLeft = Offset(docLeft, backShelfY + h * 0.008f),
                size = Size(docWidth, h * 0.20f),
                cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
            )

            // 4. Inner crease shadow directly above front pocket
            drawRoundRect(
                color = creaseShadow,
                topLeft = Offset(left + w * 0.01f, frontTopY - h * 0.022f),
                size = Size(folderWidth - w * 0.02f, h * 0.08f),
                cornerRadius = CornerRadius(frontCorner, frontCorner)
            )

            // 5. Front 3D sculpted pocket with top-lit vertical gradient
            val frontTopOffset = frontTopY
            val pocketHeight = bottomY - frontTopOffset
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(frontTop, frontMid, frontBottom),
                    startY = frontTopOffset,
                    endY = bottomY
                ),
                topLeft = Offset(left, frontTopOffset),
                size = Size(folderWidth, pocketHeight),
                cornerRadius = CornerRadius(frontCorner, frontCorner)
            )

            // Subtle glossy specular rim on top edge of front pocket
            drawLine(
                color = specularRim,
                start = Offset(left + frontCorner * 0.75f, frontTopOffset + h * 0.020f),
                end = Offset(right - frontCorner * 0.75f, frontTopOffset + h * 0.020f),
                strokeWidth = (h * 0.030f).coerceAtLeast(1.2f),
                cap = StrokeCap.Round
            )

            // Bottom rim bevel shadow for tactile thickness
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.14f * alpha),
                topLeft = Offset(left, frontTopOffset),
                size = Size(folderWidth, pocketHeight),
                cornerRadius = CornerRadius(frontCorner, frontCorner),
                style = Stroke(width = (w * 0.020f).coerceAtLeast(1f))
            )

            // Embossed horizontal detail pill/line on the front face
            val grooveY = frontTopOffset + pocketHeight * 0.56f
            val grooveStartX = left + folderWidth * 0.24f
            val grooveEndX = right - folderWidth * 0.24f
            val grooveStroke = (h * 0.032f).coerceAtLeast(1.2f)
            drawLine(
                color = grooveShadow,
                start = Offset(grooveStartX, grooveY - grooveStroke * 0.35f),
                end = Offset(grooveEndX, grooveY - grooveStroke * 0.35f),
                strokeWidth = grooveStroke,
                cap = StrokeCap.Round
            )
            drawLine(
                color = grooveColor,
                start = Offset(grooveStartX, grooveY + grooveStroke * 0.45f),
                end = Offset(grooveEndX, grooveY + grooveStroke * 0.45f),
                strokeWidth = grooveStroke * 0.85f,
                cap = StrokeCap.Round
            )
        }

        if (badge != null) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                tonalElevation = 2.dp,
                shadowElevation = 1.dp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 1.dp, bottom = 2.dp)
                    .size(16.dp)
            ) {
                Icon(
                    imageVector = badge,
                    contentDescription = null,
                    tint = base,
                    modifier = Modifier.padding(2.dp)
                )
            }
        }
    }
}

@Composable
fun Folder3DBadgedIcon(
    tint: Color = CategoryFolderColor,
    iconSize: Dp,
    badge: ImageVector? = null,
    alpha: Float = 1f,
    contentDescription: String? = null,
    modifier: Modifier = Modifier
) {
    val base = tint.copy(alpha = alpha)
    Box(
        modifier = modifier.size(iconSize),
        contentAlignment = Alignment.Center
    ) {
        Folder3DIcon(
            tint = tint,
            alpha = alpha,
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxSize()
        )
        if (badge != null) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                tonalElevation = 2.dp,
                shadowElevation = 1.dp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 1.dp, bottom = 2.dp)
                    .size((iconSize * 0.36f).coerceIn(11.dp, 18.dp))
            ) {
                Icon(
                    imageVector = badge,
                    contentDescription = null,
                    tint = base,
                    modifier = Modifier.padding(2.dp)
                )
            }
        }
    }
}
