package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Light Palette - Clean High-Contrast Utility
val LightPrimary = Color(0xFF0369A1)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightPrimaryContainer = Color(0xFFE0F2FE)
val LightOnPrimaryContainer = Color(0xFF0C4A6E)

val LightSecondary = Color(0xFF334155)
val LightOnSecondary = Color(0xFFFFFFFF)
val LightSecondaryContainer = Color(0xFFE2E8F0)
val LightOnSecondaryContainer = Color(0xFF0F172A)

val LightTertiary = Color(0xFF4D7C0F)
val LightOnTertiary = Color(0xFFFFFFFF)
val LightTertiaryContainer = Color(0xFFECFCCB)
val LightOnTertiaryContainer = Color(0xFF365314)

val LightBackground = Color(0xFFF1F5F9)
val LightOnBackground = Color(0xFF0F172A)
val LightSurface = Color(0xFFFFFFFF)
val LightOnSurface = Color(0xFF0F172A)
val LightSurfaceVariant = Color(0xFFE2E8F0)
val LightOnSurfaceVariant = Color(0xFF334155)
val LightOutline = Color(0xFF94A3B8)
val LightOutlineVariant = Color(0xFFCBD5E1)

val LightError = Color(0xFFB91C1C)
val LightOnError = Color(0xFFFFFFFF)
val LightErrorContainer = Color(0xFFFEE2E2)
val LightOnErrorContainer = Color(0xFF7F1D1D)
val LightSurfaceContainerLowest = Color(0xFFFFFFFF)
val LightSurfaceContainerLow = Color(0xFFF8FAFC)
val LightSurfaceContainer = Color(0xFFF1F5F9)
val LightSurfaceContainerHigh = Color(0xFFE8EEF5)
val LightSurfaceContainerHighest = Color(0xFFE2E8F0)
val LightInverseSurface = Color(0xFF0F172A)
val LightInverseOnSurface = Color(0xFFF8FAFC)

// Dark Palette - Midnight Obsidian & Cyan Accent (matching reference screenshots)
val DarkPrimary = Color(0xFF29B6F6)
val DarkOnPrimary = Color(0xFF041E2B)
val DarkPrimaryContainer = Color(0xFF12507A)
val DarkOnPrimaryContainer = Color(0xFFB3E5FC)

val DarkSecondary = Color(0xFF94A3B8)
val DarkOnSecondary = Color(0xFF0F172A)
val DarkSecondaryContainer = Color(0xFF17365A)
val DarkOnSecondaryContainer = Color(0xFFE2E8F0)

val DarkTertiary = Color(0xFF8BC34A)
val DarkOnTertiary = Color(0xFF142407)
val DarkTertiaryContainer = Color(0xFF274212)
val DarkOnTertiaryContainer = Color(0xFFDCEDC8)

val DarkBackground = Color(0xFF071A2E)
val DarkOnBackground = Color(0xFFFFFFFF)
val DarkSurface = Color(0xFF0D2440)
val DarkOnSurface = Color(0xFFFFFFFF)
val DarkSurfaceVariant = Color(0xFF143052)
val DarkOnSurfaceVariant = Color(0xFFCBD5E1)
val DarkOutline = Color(0xFF3D5A80)
val DarkOutlineVariant = Color(0xFF26456B)

val DarkError = Color(0xFFF87171)
val DarkOnError = Color(0xFF450A0A)
val DarkErrorContainer = Color(0xFF7F1D1D)
val DarkOnErrorContainer = Color(0xFFFEE2E2)
val DarkSurfaceContainerLowest = Color(0xFF06172A)
val DarkSurfaceContainerLow = Color(0xFF0A1F38)
val DarkSurfaceContainer = Color(0xFF0D2440)
val DarkSurfaceContainerHigh = Color(0xFF133052)
val DarkSurfaceContainerHighest = Color(0xFF1A3B62)
val DarkInverseSurface = Color(0xFFF1F5F9)
val DarkInverseOnSurface = Color(0xFF0F172A)

// Semantic Category & Folder Accents (matching screenshots)
val CategoryFolderColor = Color(0xFF8BC34A)
val CategoryFolderHiddenColor = Color(0xFF556B45)
val CategoryImageColor = Color(0xFF29B6F6)
val CategoryAudioColor = Color(0xFFEF5350)
val CategoryVideoColor = Color(0xFF3B82F6)
val CategoryDocumentColor = Color(0xFFFBC02D)
val CategoryApkColor = Color(0xFF7CB342)
val CategoryArchiveColor = Color(0xFF26A69A)
val CategoryCodeColor = Color(0xFF818CF8)
val CategoryOtherColor = Color(0xFF78909C)

/**
 * Darkens bright semantic accents when displayed as text/small labels on light surfaces
 * so contrast stays crisp and legible in both Light and Dark themes.
 */
fun readableAccentText(color: Color, isLightSurface: Boolean): Color {
    if (!isLightSurface) return color
    val r = color.red
    val g = color.green
    val b = color.blue
    val perceivedLuminance = 0.299f * r + 0.587f * g + 0.114f * b
    return if (perceivedLuminance > 0.42f) {
        val factor = (0.36f / perceivedLuminance).coerceIn(0.40f, 0.72f)
        Color(
            red = (r * factor).coerceIn(0f, 1f),
            green = (g * factor).coerceIn(0f, 1f),
            blue = (b * factor).coerceIn(0f, 1f),
            alpha = color.alpha
        )
    } else {
        color
    }
}
