package id.kalupi.design

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.kalupi.designsystem.R

// Nunito static TTFs (SemiBold/Bold/ExtraBold) from Google Fonts, OFL 1.1 (core/designsystem/OFL.txt).
// shortcut: only the three weights the type scale uses are bundled, add a weight when a style needs it.
private val KalupiFontFamily = FontFamily(
    Font(R.font.nunito_semibold, FontWeight.SemiBold),
    Font(R.font.nunito_bold, FontWeight.Bold),
    Font(R.font.nunito_extrabold, FontWeight.ExtraBold),
)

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
    displaySmall = TextStyle(
        fontFamily = KalupiFontFamily, fontWeight = FontWeight.ExtraBold,
        fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.03).em,
        fontFeatureSettings = "tnum",
    ),
    headlineLarge = TextStyle(
        fontFamily = KalupiFontFamily, fontWeight = FontWeight.ExtraBold,
        fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.03).em,
        fontFeatureSettings = "tnum",
    ),
    headlineMedium = TextStyle(
        fontFamily = KalupiFontFamily, fontWeight = FontWeight.ExtraBold,
        fontSize = 24.sp, lineHeight = 28.sp, letterSpacing = (-0.03).em,
        fontFeatureSettings = "tnum",
    ),
    headlineSmall = TextStyle(
        fontFamily = KalupiFontFamily, fontWeight = FontWeight.ExtraBold,
        fontSize = 22.sp, lineHeight = 26.sp, letterSpacing = (-0.03).em,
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
    titleSmall = TextStyle(
        fontFamily = KalupiFontFamily, fontWeight = FontWeight.Bold,
        fontSize = 14.sp, lineHeight = 18.sp, fontFeatureSettings = "tnum",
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

// Every slot mapped from KalupiTokens; no Material defaults. Containers take distinct pale tokens:
// primaryContainer=Canvas (warm paper), secondaryContainer=Line (pale warm neutral),
// tertiaryContainer=Surface (white card, Success text), surfaceVariant=Sage (spec secondary surface).
// errorContainer reuses Canvas (no pale red in the palette) with Danger text carrying the meaning.
private val KalupiColorScheme = lightColorScheme(
    primary = KalupiTokens.Amber,
    onPrimary = KalupiTokens.Forest,
    primaryContainer = KalupiTokens.Canvas,
    onPrimaryContainer = KalupiTokens.Forest,
    inversePrimary = KalupiTokens.Amber,
    secondary = KalupiTokens.Forest,
    onSecondary = KalupiTokens.Canvas,
    secondaryContainer = KalupiTokens.Line,
    onSecondaryContainer = KalupiTokens.Forest,
    tertiary = KalupiTokens.Success,
    onTertiary = KalupiTokens.Surface,
    tertiaryContainer = KalupiTokens.Surface,
    onTertiaryContainer = KalupiTokens.Success,
    background = KalupiTokens.Canvas,
    onBackground = KalupiTokens.Forest,
    surface = KalupiTokens.Surface,
    onSurface = KalupiTokens.Ink,
    surfaceVariant = KalupiTokens.Sage,
    onSurfaceVariant = KalupiTokens.InkSecondary,
    surfaceTint = KalupiTokens.Amber,
    inverseSurface = KalupiTokens.Forest,
    inverseOnSurface = KalupiTokens.Canvas,
    error = KalupiTokens.Danger,
    onError = KalupiTokens.Surface,
    errorContainer = KalupiTokens.Canvas,
    onErrorContainer = KalupiTokens.Danger,
    outline = KalupiTokens.Line,
    outlineVariant = KalupiTokens.Line,
    scrim = KalupiTokens.Forest,
    surfaceBright = KalupiTokens.Surface,
    surfaceDim = KalupiTokens.Line,
    surfaceContainer = KalupiTokens.Line,
    surfaceContainerHigh = KalupiTokens.Sage,
    surfaceContainerHighest = KalupiTokens.InkMuted,
    surfaceContainerLow = KalupiTokens.Canvas,
    surfaceContainerLowest = KalupiTokens.Surface,
    primaryFixed = KalupiTokens.Canvas,
    primaryFixedDim = KalupiTokens.Line,
    onPrimaryFixed = KalupiTokens.Forest,
    onPrimaryFixedVariant = KalupiTokens.AmberDeep,
    secondaryFixed = KalupiTokens.Sage,
    secondaryFixedDim = KalupiTokens.InkMuted,
    onSecondaryFixed = KalupiTokens.Forest,
    onSecondaryFixedVariant = KalupiTokens.InkSecondary,
    tertiaryFixed = KalupiTokens.Surface,
    tertiaryFixedDim = KalupiTokens.Sage,
    onTertiaryFixed = KalupiTokens.Forest,
    onTertiaryFixedVariant = KalupiTokens.Success,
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
