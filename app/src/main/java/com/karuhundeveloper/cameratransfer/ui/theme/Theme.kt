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

// Braun / Leica inspired industrial palette: matte neutral zinc paired with Signal Vermilion-Orange.
val LightAirGapPalette = AirGapPalette(
    background = Color(0xFFF5F5F2),
    surface = Color(0xFFFFFFFF),
    surfaceMuted = Color(0xFFEAEAE5),
    text = Color(0xFF131416),
    muted = Color(0xFF64666C),
    accent = Color(0xFFD1431B),
    accentSoft = Color(0xFFFBECE7),
    accentPressed = Color(0xFFB23512),
    onAccent = Color(0xFFFFFFFF),
    border = Color(0x14131416),
    divider = Color(0x12131416),
    warningBackground = Color(0xFFFBF2DF),
    warningText = Color(0xFF8A5300),
    success = Color(0xFF1B7A4B),
    error = Color(0xFFB82E2E),
)

val DarkAirGapPalette = AirGapPalette(
    background = Color(0xFF0C0D0F),
    surface = Color(0xFF15161A),
    surfaceMuted = Color(0xFF1F2126),
    text = Color(0xFFF4F4F2),
    muted = Color(0xFF9699A1),
    accent = Color(0xFFF06A3E),
    accentSoft = Color(0xFF2B1B15),
    accentPressed = Color(0xFFD9582F),
    onAccent = Color(0xFF140B07),
    border = Color(0x22FFFFFF),
    divider = Color(0x18FFFFFF),
    warningBackground = Color(0xFF2A2112),
    warningText = Color(0xFFF5BE69),
    success = Color(0xFF3EC482),
    error = Color(0xFFF06464),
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
