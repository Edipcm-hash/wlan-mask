package io.wlanmask.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Nothing-OS inspired: pure black, white type, red glyph accent.
val MaskBg = Color(0xFF000000)
val MaskSurface = Color(0xFF0A0A0A)
val MaskSurfaceHigh = Color(0xFF141414)
val MaskLine = Color(0xFF222222)
val MaskText = Color(0xFFF2F2F2)
val MaskMuted = Color(0xFF7A7A7A)
val MaskAccent = Color(0xFFD71921)   // Nothing red
val MaskAccentDim = Color(0xFF5C0B0F)
val MaskGreen = Color(0xFF3DDC97)
val MaskWarn = Color(0xFFFFC857)
val MaskDanger = Color(0xFFFF3B5C)

val MaskColors = darkColorScheme(
    primary = MaskAccent,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = MaskAccentDim,
    onPrimaryContainer = Color(0xFFFFD9DB),
    secondary = MaskText,
    onSecondary = MaskBg,
    background = MaskBg,
    onBackground = MaskText,
    surface = MaskSurface,
    onSurface = MaskText,
    surfaceVariant = MaskSurfaceHigh,
    onSurfaceVariant = MaskMuted,
    outline = MaskLine,
    error = MaskDanger,
    onError = MaskBg,
)

/** Nothing OS uses a single dot-matrix display face and a mono text face. */
private val MaskTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Light,
        fontSize = 44.sp,
        letterSpacing = (-1).sp,
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 28.sp,
        letterSpacing = 1.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 20.sp,
        letterSpacing = 1.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        letterSpacing = 0.6.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        letterSpacing = 0.4.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 15.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        letterSpacing = 1.6.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 1.2.sp,
    ),
)

@Composable
fun MaskTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = MaskColors, typography = MaskTypography, content = content)
}

/** Uppercase label with wide tracking, the signature Nothing caption. */
@Composable
fun captionStyle() = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.sp)
