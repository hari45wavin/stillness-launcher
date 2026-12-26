package com.personal.minimalistlauncher.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.personal.minimalistlauncher.data.FontOption
import com.personal.minimalistlauncher.data.ThemePreset

data class StillnessPalette(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val divider: Color,
    val accent: Color,
    val danger: Color,
    val success: Color,
    val isLight: Boolean,
)

fun paletteFor(preset: ThemePreset): StillnessPalette = when (preset) {
    ThemePreset.OLED_BLACK -> StillnessPalette(
        background = Color(0xFF000000),
        surface = Color(0xFF0E0E0E),
        surfaceElevated = Color(0xFF181818),
        textPrimary = Color(0xFFF2F2F2),
        textSecondary = Color(0xFFB3B3B3),
        textMuted = Color(0xFF6B6B6B),
        divider = Color(0xFF1F1F1F),
        accent = Color(0xFFFFFFFF),
        danger = Color(0xFFE57373),
        success = Color(0xFF81C784),
        isLight = false,
    )
    ThemePreset.DARK_CHARCOAL -> StillnessPalette(
        background = Color(0xFF121214),
        surface = Color(0xFF1B1B1F),
        surfaceElevated = Color(0xFF25252A),
        textPrimary = Color(0xFFEBEBEF),
        textSecondary = Color(0xFFAFAFB8),
        textMuted = Color(0xFF6E6E78),
        divider = Color(0xFF2A2A30),
        accent = Color(0xFFDCDCE6),
        danger = Color(0xFFE07A7A),
        success = Color(0xFF85C496),
        isLight = false,
    )
    ThemePreset.WARM_PAPER -> StillnessPalette(
        background = Color(0xFFF5F1E8),
        surface = Color(0xFFECE6D9),
        surfaceElevated = Color(0xFFE2DACB),
        textPrimary = Color(0xFF1C1915),
        textSecondary = Color(0xFF5A5247),
        textMuted = Color(0xFF8C8375),
        divider = Color(0xFFD4CBB9),
        accent = Color(0xFF1C1915),
        danger = Color(0xFFB43E3E),
        success = Color(0xFF2F6E44),
        isLight = true,
    )
    ThemePreset.SOFT_SLATE -> StillnessPalette(
        background = Color(0xFF161A20),
        surface = Color(0xFF1F252E),
        surfaceElevated = Color(0xFF28303B),
        textPrimary = Color(0xFFE8EDF5),
        textSecondary = Color(0xFFA6B2C2),
        textMuted = Color(0xFF677587),
        divider = Color(0xFF2D3642),
        accent = Color(0xFFC5D5EA),
        danger = Color(0xFFEB8A8A),
        success = Color(0xFF8FD1A4),
        isLight = false,
    )
    ThemePreset.HIGH_CONTRAST -> StillnessPalette(
        background = Color(0xFF000000),
        surface = Color(0xFF0A0A0A),
        surfaceElevated = Color(0xFF141414),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFE0E0E0),
        textMuted = Color(0xFFA8A8A8),
        divider = Color(0xFF404040),
        accent = Color(0xFFFFFFFF),
        danger = Color(0xFFFF6B6B),
        success = Color(0xFF6BFF95),
        isLight = false,
    )
}

fun fontFamilyFor(option: FontOption): FontFamily = when (option) {
    FontOption.SANS -> FontFamily.SansSerif
    FontOption.SERIF -> FontFamily.Serif
    FontOption.MONO -> FontFamily.Monospace
}

val LocalStillnessPalette = staticCompositionLocalOf { paletteFor(ThemePreset.OLED_BLACK) }
val LocalFontScale = staticCompositionLocalOf { 1.0f }

@Composable
fun StillnessTheme(
    preset: ThemePreset,
    fontOption: FontOption,
    fontScale: Float = 1.0f,
    content: @Composable () -> Unit,
) {
    val p = paletteFor(preset)
    val family = fontFamilyFor(fontOption)
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = p.isLight
            controller.isAppearanceLightNavigationBars = p.isLight
        }
    }

    val colorScheme = if (p.isLight) {
        lightColorScheme(
            background = p.background,
            surface = p.surface,
            surfaceVariant = p.surfaceElevated,
            onBackground = p.textPrimary,
            onSurface = p.textPrimary,
            onSurfaceVariant = p.textSecondary,
            primary = p.accent,
            onPrimary = p.background,
            outline = p.divider,
            error = p.danger,
        )
    } else {
        darkColorScheme(
            background = p.background,
            surface = p.surface,
            surfaceVariant = p.surfaceElevated,
            onBackground = p.textPrimary,
            onSurface = p.textPrimary,
            onSurfaceVariant = p.textSecondary,
            primary = p.accent,
            onPrimary = p.background,
            outline = p.divider,
            error = p.danger,
        )
    }

    val typography = Typography(
        displayLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Light, fontSize = (56 * fontScale).sp),
        headlineMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = (24 * fontScale).sp),
        titleLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Medium, fontSize = (20 * fontScale).sp),
        titleMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = (17 * fontScale).sp),
        bodyLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = (16 * fontScale).sp),
        bodyMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = (14 * fontScale).sp),
        labelLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Medium, fontSize = (13 * fontScale).sp),
        labelSmall = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = (11 * fontScale).sp),
    )

    CompositionLocalProvider(
        LocalStillnessPalette provides p,
        LocalFontScale provides fontScale,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content,
        )
    }
}
