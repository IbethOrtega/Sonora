package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.model.AccentPreset
import com.example.model.CardSurfaceStyle
import com.example.model.GlassStyle
import com.example.model.ThemeMode

val LocalSonoraAccent = staticCompositionLocalOf { SonoraCrimson }
val LocalSonoraAccentSecondary = staticCompositionLocalOf { SonoraPlum }
val LocalSonoraGlassStyle = staticCompositionLocalOf { GlassStyle.LIQUID }
val LocalPerformanceMode = staticCompositionLocalOf { false }
val LocalSonoraPalette = staticCompositionLocalOf {
    computeSonoraPalette(
        accent = SonoraCrimson,
        themeMode = ThemeMode.DARK,
        systemIsDark = true,
        cardSurfaceStyle = CardSurfaceStyle.ACCENT_TINT
    )
}

val SonoraShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun SonoraTheme(
    accentPreset: AccentPreset = AccentPreset.CRIMSON,
    customAccentHex: Long? = null,
    customAccentBrightness: Float = 0.85f,
    themeMode: ThemeMode = ThemeMode.DARK,
    dynamicColorEnabled: Boolean = false,
    artworkAccentEnabled: Boolean = false,
    artworkAccentColor: Color? = null,
    cardSurfaceStyle: CardSurfaceStyle = CardSurfaceStyle.ACCENT_TINT,
    glassStyle: GlassStyle = GlassStyle.LIQUID,
    performanceMode: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemIsDark = isSystemInDarkTheme()
    val effectiveIsDark = when (themeMode) {
        ThemeMode.DARK, ThemeMode.AMOLED -> true
        ThemeMode.LIGHT -> false
        ThemeMode.AUTO -> systemIsDark
    }

    val dynamicPrimary = if (dynamicColorEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (effectiveIsDark) dynamicDarkColorScheme(context).primary
        else dynamicLightColorScheme(context).primary
    } else {
        null
    }

    val primary = when {
        dynamicPrimary != null -> dynamicPrimary
        artworkAccentEnabled && artworkAccentColor != null -> artworkAccentColor
        customAccentHex != null -> applyAccentBrightness(Color(customAccentHex), customAccentBrightness)
        else -> Color(accentPreset.primaryHex)
    }

    val palette = remember(primary, themeMode, systemIsDark, cardSurfaceStyle) {
        computeSonoraPalette(
            accent = primary,
            themeMode = themeMode,
            systemIsDark = systemIsDark,
            cardSurfaceStyle = cardSurfaceStyle
        )
    }

    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.buttonAccent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.elevated,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.accentOnSurface,
            onSecondary = palette.onAccent,
            secondaryContainer = palette.elevated,
            onSecondaryContainer = palette.textPrimary,
            tertiary = palette.pressed,
            onTertiary = palette.textPrimary,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.elevated,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.hairline,
            outlineVariant = palette.hairline
        )
    } else {
        lightColorScheme(
            primary = palette.buttonAccent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.elevated,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.accentOnSurface,
            onSecondary = palette.onAccent,
            secondaryContainer = palette.elevated,
            onSecondaryContainer = palette.textPrimary,
            tertiary = palette.pressed,
            onTertiary = palette.textPrimary,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.elevated,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.hairline,
            outlineVariant = palette.hairline
        )
    }

    CompositionLocalProvider(
        LocalSonoraAccent provides primary,
        LocalSonoraAccentSecondary provides palette.elevated,
        LocalSonoraGlassStyle provides glassStyle,
        LocalPerformanceMode provides performanceMode,
        LocalSonoraPalette provides palette
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SonoraTypography,
            shapes = SonoraShapes,
            content = content
        )
    }
}

