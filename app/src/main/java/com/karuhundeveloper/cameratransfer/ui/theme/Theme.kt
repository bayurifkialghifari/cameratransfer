package com.karuhundeveloper.cameratransfer.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

data class AirGapPalette(
    val background: Color,
    val surface: Color,
    val surfaceMuted: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentPressed: Color,
    val onAccent: Color,
    val border: Color,
    val divider: Color,
    val warningBackground: Color,
    val warningText: Color,
    val success: Color,
    val error: Color,
)

// Cool slate-paper base paired with a crisp Optical Indigo accent — clearly distinct from ToneDrop's warm teal.
val LightAirGapPalette = AirGapPalette(
    background = Color(0xFFF4F6FA),
    surface = Color(0xFFFFFFFF),
    surfaceMuted = Color(0xFFE6EBF2),
    text = Color(0xFF11151F),
    muted = Color(0xFF5E687B),
    accent = Color(0xFF3B4FE4),
    accentSoft = Color(0xFFE8ECFE),
    accentPressed = Color(0xFF2D3EC2),
    onAccent = Color(0xFFFFFFFF),
    border = Color(0x1811151F),
    divider = Color(0x1411151F),
    warningBackground = Color(0xFFFFF3DC),
    warningText = Color(0xFF8A5200),
    success = Color(0xFF158052),
    error = Color(0xFFC63B3B),
)

val DarkAirGapPalette = AirGapPalette(
    background = Color(0xFF0A0D14),
    surface = Color(0xFF131824),
    surfaceMuted = Color(0xFF1C2333),
    text = Color(0xFFEEF2FA),
    muted = Color(0xFF939FB5),
    accent = Color(0xFF7C8CFF),
    accentSoft = Color(0xFF1E2647),
    accentPressed = Color(0xFF6373E6),
    onAccent = Color(0xFF09102A),
    border = Color(0x22FFFFFF),
    divider = Color(0x1AFFFFFF),
    warningBackground = Color(0xFF2D2212),
    warningText = Color(0xFFFFC978),
    success = Color(0xFF42C98A),
    error = Color(0xFFEF6A6A),
)

val LocalAirGapPalette = staticCompositionLocalOf { LightAirGapPalette }

object AirGapTheme {
    val palette: AirGapPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalAirGapPalette.current
}

val AirGapTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.7).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.2.sp,
    ),
)

@Composable
fun AirGapStreamTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val palette = if (dark) DarkAirGapPalette else LightAirGapPalette

    val colorScheme = if (dark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            background = palette.background,
            onBackground = palette.text,
            surface = palette.surface,
            onSurface = palette.text,
            surfaceVariant = palette.surfaceMuted,
            onSurfaceVariant = palette.muted,
            outline = palette.muted,
            error = palette.error,
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            background = palette.background,
            onBackground = palette.text,
            surface = palette.surface,
            onSurface = palette.text,
            surfaceVariant = palette.surfaceMuted,
            onSurfaceVariant = palette.muted,
            outline = palette.muted,
            error = palette.error,
        )
    }

    CompositionLocalProvider(LocalAirGapPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AirGapTypography,
            content = content,
        )
    }
}
