package id.kalupi.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Kanto Warm tokens (spec §12). Every colour in the app comes from here.
object KalupiTokens {
    val Canvas = Color(0xFFFBF7EE)
    val Surface = Color(0xFFFFFFFF)
    val Forest = Color(0xFF14251E)
    val Ink = Color(0xFF1B2A22)
    val InkSecondary = Color(0xFF5A655C)
    // InkMuted, AmberDeep and Success are darkened from spec §12 so small text on Canvas/Surface
    // meets WCAG AA (4.5:1); see TokenContrastTest. Hues are unchanged, only value.
    val InkMuted = Color(0xFF6C716A)
    val Amber = Color(0xFFD6A85D)
    val AmberDeep = Color(0xFF8A6B34)
    val Sage = Color(0xFFC6D9C9)
    val Line = Color(0xFFE9E4D6)
    val Danger = Color(0xFFB4462F)
    val Success = Color(0xFF447756)

    fun allColors(): List<Color> = listOf(
        Canvas, Surface, Forest, Ink, InkSecondary, InkMuted,
        Amber, AmberDeep, Sage, Line, Danger, Success,
    )

    val HeroRadius = 26.dp
    val CardRadius = 18.dp
    val PillRadius = 100.dp

    // shortcut: elevation is the 4dp offset only; shadow colour/blur (0 4px 12px -6px rgba(36,49,42,0.14), spec §12) not encoded, add when a custom shadow is drawn.
    val Elevation = 4.dp

    val Space1 = 1.dp
    val Space4 = 4.dp
    val Space8 = 8.dp
    val Space12 = 12.dp
    val Space16 = 16.dp
    val Space20 = 20.dp
    val Space24 = 24.dp
    val Space32 = 32.dp
}
