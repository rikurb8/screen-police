package dev.riku.screenpolice

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** The colors, also used by the block screen, which is made of plain views. */
object Palette {
    const val BACKGROUND = 0xFF0B0E1A
    const val BACKGROUND_TOP = 0xFF1C2246
    const val CARD = 0xFF161B2E
    const val RAISED = 0xFF232A45
    const val TEXT = 0xFFF2F3FA
    const val MUTED = 0xFF9AA2C3
    const val NIGHT = 0xFF9DA8FF
    const val DAY = 0xFFFFC977
    const val BLOCKED = 0xFFFF8A80
}

@Composable
fun ScreenPoliceTheme(content: @Composable () -> Unit) = MaterialTheme(
    darkColorScheme(
        primary = Color(Palette.NIGHT),
        onPrimary = Color(Palette.BACKGROUND),
        primaryContainer = Color(0xFF39427E),
        onPrimaryContainer = Color(Palette.TEXT),
        tertiaryContainer = Color(0xFF39427E),
        onTertiaryContainer = Color(Palette.TEXT),
        background = Color(Palette.BACKGROUND),
        onBackground = Color(Palette.TEXT),
        surface = Color(Palette.BACKGROUND),
        onSurface = Color(Palette.TEXT),
        surfaceVariant = Color(Palette.RAISED),
        onSurfaceVariant = Color(Palette.MUTED),
        surfaceContainer = Color(Palette.CARD),
        surfaceContainerHigh = Color(Palette.CARD),
        surfaceContainerHighest = Color(Palette.RAISED),
        outline = Color(0xFF5A638A),
        outlineVariant = Color(Palette.RAISED),
    ),
    content = content,
)
