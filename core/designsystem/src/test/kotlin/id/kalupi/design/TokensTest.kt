package id.kalupi.design

import androidx.compose.ui.graphics.toArgb
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TokensTest {
    @Test fun `canvas and forest match the approved spec`() {
        assertEquals(0xFFFBF7EE.toInt(), KalupiTokens.Canvas.toArgb())
        assertEquals(0xFF14251E.toInt(), KalupiTokens.Forest.toArgb())
    }

    @Test fun `every colour token is fully opaque`() {
        assertEquals(12, KalupiTokens.allColors().size)
        KalupiTokens.allColors().forEach { assertEquals(0xFF, it.toArgb() ushr 24) }
    }
}
