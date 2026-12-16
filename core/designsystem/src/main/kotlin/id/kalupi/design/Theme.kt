package id.kalupi.design

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

// shortcut: Nunito font file not bundled yet, SansSerif stands in; swap when the font resource lands.
private val KalupiFontFamily = FontFamily.SansSerif

private val KalupiTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = KalupiFontFamily, fontWeight = FontWeight.ExtraBold,
        fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-0.03).em,
        fontFeatureSettings = "tnum",
    ),
    displayMedium = TextStyle(
        fontFamily = KalupiFontFamily, fontWeight = FontWeight.ExtraBold,
        fontSize = 32.sp, lineHeight = 36.sp, letterSpacing = (-0.03).em,
        fontFeatureSettings = "tnum",
    ),
    headlineLarge = TextStyle(
        fontFamily = KalupiFontFamily, fontWeight = FontWeight.ExtraBold,
        fontSize = 28.sp, lineHeight = 32.sp, letterSpacing = (-0.03).em,
        fontFeatureSettings = "tnum",
    ),
    headlineMedium = TextStyle(
        fontFamily = KalupiFontFamily, fontWeight = FontWeight.ExtraBold,
        fontSize = 24.sp, lineHeight = 28.sp, letterSpacing = (-0.03).em,
        fontFeatureSettings = "tnum",
    ),
    titleLarge = TextStyle(
        fontFamily = KalupiFontFamily, fontWeight = FontWeight.ExtraBold,
        fontSize = 20.sp, lineHeight = 24.sp, letterSpacing = (-0.03).em,
        fontFeatureSettings = "tnum",
    ),
    titleMedium = TextStyle(
        fontFamily = KalupiFontFamily, fontWeight = FontWeight.Bold,
        fontSize = 16.sp, lineHeight = 20.sp, fontFeatureSettings = "tnum",
    ),
    bodyLarge = TextStyle(
        fontFamily = KalupiFontFamily, fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp, lineHeight = 24.sp, fontFeatureSettings = "tnum",
    ),
    bodyMedium = TextStyle(
        fontFamily = KalupiFontFamily, fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp, lineHeight = 20.sp, fontFeatureSettings = "tnum",
    ),
    bodySmall = TextStyle(
        fontFamily = KalupiFontFamily, fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp, lineHeight = 16.sp, fontFeatureSettings = "tnum",
    ),
    labelLarge = TextStyle(
        fontFamily = KalupiFontFamily, fontWeight = FontWeight.ExtraBold,
        fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.13.em,
    ),
    labelMedium = TextStyle(
        fontFamily = KalupiFontFamily, fontWeight = FontWeight.ExtraBold,
        fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.13.em,
    ),
    labelSmall = TextStyle(
        fontFamily = KalupiFontFamily, fontWeight = FontWeight.ExtraBold,
        fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 0.13.em,
    ),
)

private val KalupiShapes = Shapes(
    extraSmall = RoundedCornerShape(KalupiTokens.Space12),
    small = RoundedCornerShape(KalupiTokens.CardRadius),
    medium = RoundedCornerShape(KalupiTokens.CardRadius),
    large = RoundedCornerShape(KalupiTokens.HeroRadius),
    extraLarge = RoundedCornerShape(KalupiTokens.HeroRadius),
)

private val KalupiColorScheme = lightColorScheme(
    primary = KalupiTokens.Amber,
    onPrimary = KalupiTokens.Forest,
    primaryContainer = KalupiTokens.Sage,
    onPrimaryContainer = KalupiTokens.Forest,
    secondary = KalupiTokens.AmberDeep,
    onSecondary = KalupiTokens.Canvas,
    secondaryContainer = KalupiTokens.Sage,
    onSecondaryContainer = KalupiTokens.Forest,
    tertiary = KalupiTokens.Success,
    onTertiary = KalupiTokens.Surface,
    tertiaryContainer = KalupiTokens.Sage,
    onTertiaryContainer = KalupiTokens.Forest,
    error = KalupiTokens.Danger,
    onError = KalupiTokens.Surface,
    errorContainer = KalupiTokens.Line,
    onErrorContainer = KalupiTokens.Danger,
    background = KalupiTokens.Canvas,
    onBackground = KalupiTokens.Forest,
    surface = KalupiTokens.Surface,
    onSurface = KalupiTokens.Ink,
    surfaceVariant = KalupiTokens.Sage,
    onSurfaceVariant = KalupiTokens.InkSecondary,
    outline = KalupiTokens.Line,
    outlineVariant = KalupiTokens.Line,
    scrim = KalupiTokens.Forest,
)

@Composable
fun KalupiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = KalupiColorScheme,
        typography = KalupiTypography,
        shapes = KalupiShapes,
        content = content,
    )
}
