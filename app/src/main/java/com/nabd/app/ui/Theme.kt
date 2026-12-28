package com.nabd.app.ui

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp

enum class AppThemeMode(val storageKey: String, val isLight: Boolean) {
    OBSIDIAN("obsidian", isLight = false),
    MIDNIGHT("midnight", isLight = false),
    LIGHT("light", isLight = true);

    companion object {
        fun fromStorage(raw: String?): AppThemeMode =
            entries.firstOrNull { it.storageKey == raw } ?: OBSIDIAN
    }
}

data class NabdPalette(
    val coral: Color,
    val success: Color,
    val background: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val muted: Color,
    val text: Color,
    val outline: Color,
    val isLight: Boolean,
)

private val ObsidianPalette = NabdPalette(
    coral = Color(0xFFFF3B5C),
    success = Color(0xFF4ADE80),
    background = Color(0xFF000000),
    surface = Color(0xFF15151B),
    surfaceHigh = Color(0xFF202028),
    muted = Color(0xFFA3A3AF),
    text = Color.White,
    outline = Color(0x1FFFFFFF),
    isLight = false,
)

private val MidnightPalette = NabdPalette(
    coral = Color(0xFFFF4B6E),
    success = Color(0xFF34D399),
    background = Color(0xFF0A1020),
    surface = Color(0xFF121B33),
    surfaceHigh = Color(0xFF1C2747),
    muted = Color(0xFF9AA8C7),
    text = Color(0xFFF3F6FF),
    outline = Color(0x22A8C2FF),
    isLight = false,
)

private val LightPalette = NabdPalette(
    coral = Color(0xFFE62E52),
    success = Color(0xFF16A34A),
    background = Color(0xFFF5F6FA),
    surface = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFEAEEF5),
    muted = Color(0xFF5F6575),
    text = Color(0xFF14151B),
    outline = Color(0x2214151B),
    isLight = true,
)

private fun paletteFor(mode: AppThemeMode): NabdPalette = when (mode) {
    AppThemeMode.OBSIDIAN -> ObsidianPalette
    AppThemeMode.MIDNIGHT -> MidnightPalette
    AppThemeMode.LIGHT -> LightPalette
}

// Reactive Compose state backing global color tokens for seamless live theme switching
private var currentPalette by mutableStateOf(ObsidianPalette)

val NabdCoral: Color get() = currentPalette.coral
val NabdSuccess: Color get() = currentPalette.success
val NabdBackground: Color get() = currentPalette.background
val NabdSurface: Color get() = currentPalette.surface
val NabdSurfaceHigh: Color get() = currentPalette.surfaceHigh
val NabdMuted: Color get() = currentPalette.muted
val NabdText: Color get() = currentPalette.text
val NabdOutline: Color get() = currentPalette.outline
val NabdAlertRed: Color = Color(0xFFFF1E2D)

val LocalThemeMode = staticCompositionLocalOf { AppThemeMode.OBSIDIAN }

private fun colorSchemeFor(palette: NabdPalette) = if (palette.isLight) {
    lightColorScheme(
        primary = palette.coral,
        onPrimary = Color.White,
        secondary = palette.text,
        onSecondary = Color.White,
        background = palette.background,
        onBackground = palette.text,
        surface = palette.surface,
        onSurface = palette.text,
        surfaceVariant = palette.surfaceHigh,
        onSurfaceVariant = palette.muted,
        outline = Color(0xFFD2D6E0),
    )
} else {
    darkColorScheme(
        primary = palette.coral,
        onPrimary = Color.White,
        secondary = palette.text,
        onSecondary = Color.Black,
        background = palette.background,
        onBackground = palette.text,
        surface = palette.surface,
        onSurface = palette.text,
        surfaceVariant = palette.surfaceHigh,
        onSurfaceVariant = palette.muted,
        outline = Color(0xFF3C3C47),
    )
}

private fun nabdTypography(textDir: TextDirection) = Typography(
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        textDirection = textDir,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 24.sp,
        textDirection = textDir,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        textDirection = textDir,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 22.sp,
        textDirection = textDir,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        textDirection = textDir,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        textDirection = textDir,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        textDirection = textDir,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        textDirection = textDir,
    ),
)

@Composable
fun NabdTheme(
    isRtl: Boolean = true,
    themeMode: AppThemeMode = AppThemeMode.OBSIDIAN,
    content: @Composable () -> Unit,
) {
    val palette = remember(themeMode) { paletteFor(themeMode) }
    currentPalette = palette
    val colorScheme = remember(palette) { colorSchemeFor(palette) }
    val layoutDirection = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    val textDirection = if (isRtl) TextDirection.Rtl else TextDirection.Ltr
    val typography = remember(textDirection) { nabdTypography(textDirection) }

    CompositionLocalProvider(
        LocalLayoutDirection provides layoutDirection,
        LocalThemeMode provides themeMode,
        LocalContentColor provides palette.text,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content,
        )
    }
}
