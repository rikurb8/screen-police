package dev.riku.screenpolice

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The whole look is these colors and two pixel fonts. Also used by the block screen, which is made of plain views. */
object Palette {
    const val INK = 0xFF05060F
    const val CREAM = 0xFFFFF1D6
    const val MUTED = 0xFFA9A3B8
    const val EMPTY = 0xFF3A3550
    const val YELLOW = 0xFFFFC400
    const val RED = 0xFFFF3B4E
    const val SIREN_RED = 0xFFB3122E
    const val SIREN_BLUE = 0xFF1C3FD0
    const val NIGHT_SKY = 0xFF0C1030
    const val NIGHT_CITY = 0xFF1B2260
    const val DAY_SKY = 0xFF2560C0
    const val DAY_CITY = 0xFF1D4F9F
}

val Ink = Color(Palette.INK)
val Cream = Color(Palette.CREAM)
val Muted = Color(Palette.MUTED)
val Empty = Color(Palette.EMPTY)
val Yellow = Color(Palette.YELLOW)
val Red = Color(Palette.RED)

/** For the clock and shouting; everything that is read uses Departure Mono. */
val Arcade = FontFamily(Font(R.font.press_start))
private val Body = TextStyle(Cream, 16.sp, fontFamily = FontFamily(Font(R.font.departure_mono)), lineHeight = 22.sp)

@Composable
fun ScreenPoliceTheme(content: @Composable () -> Unit) =
    MaterialTheme(darkColorScheme(primary = Yellow, onPrimary = Ink, background = Ink, surface = Ink, onSurface = Cream)) {
        CompositionLocalProvider(LocalTextStyle provides Body, content = content)
    }

/** The double frame of an old game's message box. */
@Composable
fun MessageBox(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) = Box(
    modifier.fillMaxWidth().border(4.dp, Cream).padding(4.dp).background(Ink).padding(3.dp).border(2.dp, Cream)
        .padding(horizontal = 14.dp, vertical = 12.dp),
    content = content,
)

@Composable
fun SlabButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) = Box(
    modifier.heightIn(min = 52.dp).background(Yellow).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 18.dp),
    Alignment.Center,
) {
    Text(text, color = Ink, fontSize = 17.sp)
}
