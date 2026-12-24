package id.kalupi.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.pow
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// WCAG 2.1 contrast for the text-on-background pairs the app actually renders.
// Normal text needs 4.5:1. Pairs asserted here (foreground token -> background it sits on):
//  - Ink, InkSecondary, InkMuted, Danger, Success, AmberDeep as text on Canvas and on Surface
//    (body/labels/meta, coloured amounts, links and chips over the screen/card backgrounds)
//  - Forest as text/icon on Canvas, Surface and Amber (onPrimary buttons/FAB on Amber)
//  - Canvas on Forest (hero text) and Surface on Forest (inverse surface text)
//  - Surface (white) on Success and Danger (onTertiary/onError fills behind their labels)
class TokenContrastTest {

    @Test fun `ink and status text colours meet AA on canvas and surface`() {
        val textTokens = listOf(
            "Ink" to KalupiTokens.Ink,
            "InkSecondary" to KalupiTokens.InkSecondary,
            "InkMuted" to KalupiTokens.InkMuted,
            "Danger" to KalupiTokens.Danger,
            "Success" to KalupiTokens.Success,
            "AmberDeep" to KalupiTokens.AmberDeep,
        )
        for ((name, fg) in textTokens) {
            assertAtLeast(name, fg, KalupiTokens.Canvas, 4.5)
            assertAtLeast(name, fg, KalupiTokens.Surface, 4.5)
        }
    }

    @Test fun `forest text and reversed pairs meet AA`() {
        assertAtLeast("Forest", KalupiTokens.Forest, KalupiTokens.Canvas, 4.5)
        assertAtLeast("Forest", KalupiTokens.Forest, KalupiTokens.Surface, 4.5)
        assertAtLeast("Forest", KalupiTokens.Forest, KalupiTokens.Amber, 4.5)
        assertAtLeast("Canvas", KalupiTokens.Canvas, KalupiTokens.Forest, 4.5)
        assertAtLeast("Surface", KalupiTokens.Surface, KalupiTokens.Forest, 4.5)
        assertAtLeast("Surface", KalupiTokens.Surface, KalupiTokens.Success, 4.5)
        assertAtLeast("Surface", KalupiTokens.Surface, KalupiTokens.Danger, 4.5)
    }

    private fun assertAtLeast(name: String, fg: Color, bg: Color, minimum: Double) {
        val ratio = contrastRatio(fg.toArgb(), bg.toArgb())
        assertTrue(ratio >= minimum, "$name contrast $ratio is below $minimum")
    }

    // WCAG relative luminance from sRGB channels.
    private fun contrastRatio(fgArgb: Int, bgArgb: Int): Double {
        val lighter = maxOf(luminance(fgArgb), luminance(bgArgb))
        val darker = minOf(luminance(fgArgb), luminance(bgArgb))
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun luminance(argb: Int): Double {
        fun channel(shift: Int): Double {
            val c = ((argb shr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }
}
