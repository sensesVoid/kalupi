package id.kalupi.design

import androidx.compose.ui.graphics.toArgb
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TokensTest {
    @Test fun `all twelve colour tokens match the approved spec`() {
        assertEquals(0xFFFBF7EE.toInt(), KalupiTokens.Canvas.toArgb())
        assertEquals(0xFFFFFFFF.toInt(), KalupiTokens.Surface.toArgb())
        assertEquals(0xFF14251E.toInt(), KalupiTokens.Forest.toArgb())
        assertEquals(0xFF1B2A22.toInt(), KalupiTokens.Ink.toArgb())
        assertEquals(0xFF5A655C.toInt(), KalupiTokens.InkSecondary.toArgb())
        assertEquals(0xFF8A9188.toInt(), KalupiTokens.InkMuted.toArgb())
        assertEquals(0xFFD6A85D.toInt(), KalupiTokens.Amber.toArgb())
        assertEquals(0xFFA8823F.toInt(), KalupiTokens.AmberDeep.toArgb())
        assertEquals(0xFFC6D9C9.toInt(), KalupiTokens.Sage.toArgb())
        assertEquals(0xFFE9E4D6.toInt(), KalupiTokens.Line.toArgb())
        assertEquals(0xFFB4462F.toInt(), KalupiTokens.Danger.toArgb())
        assertEquals(0xFF4C8460.toInt(), KalupiTokens.Success.toArgb())
    }

    @Test fun `every colour token is fully opaque`() {
        assertEquals(12, KalupiTokens.allColors().size)
        KalupiTokens.allColors().forEach { assertEquals(0xFF, it.toArgb() ushr 24) }
    }
}
