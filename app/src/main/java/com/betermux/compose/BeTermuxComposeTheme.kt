package com.betermux.compose

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.betermux.features.BeTermuxColorTheme
import com.betermux.features.BeTermuxSettings
import com.betermux.features.BeTermuxTheme
import com.betermux.theme.CuratedThemes
import com.betermux.theme.LocalWarpPalette
import com.betermux.theme.WarpPalette

/** Observable invalidation counter so XML/Java theme changes recompose Compose screens live. */
object WarpThemeState {
    var version by mutableIntStateOf(0)
        private set

    @JvmStatic
    fun notifyChanged() {
        version++
    }
}

private val WarpTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.25).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.2).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.15).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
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
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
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
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp,
    ),
)

/**
 * Pure helper building the complete Material 3 [ColorScheme] from a [WarpPalette] and [accent].
 * Populates every container/scrim slot to prevent default M3 purple fallbacks and computes
 * WCAG-compliant foreground colors for both solid accents and translucent containers.
 */
internal fun buildWarpColorScheme(palette: WarpPalette, accent: Color): ColorScheme {
    val darkOn = palette.background
    val lightOn = palette.textPrimary
    val onAccent = CuratedThemes.pickOnColor(accent, darkOption = darkOn, lightOption = lightOn)
    val primaryContainer = accent.copy(alpha = 0.18f)
    val onPrimaryContainer = CuratedThemes.resolveOnContainer(
        containerTint = primaryContainer,
        backdrop = palette.surfaceElevated,
        lightText = lightOn,
        darkText = darkOn,
    )
    val onSecondary = CuratedThemes.pickOnColor(palette.info, darkOption = darkOn, lightOption = lightOn)
    val onTertiary = CuratedThemes.pickOnColor(palette.success, darkOption = darkOn, lightOption = lightOn)
    val onError = CuratedThemes.pickOnColor(palette.error, darkOption = darkOn, lightOption = lightOn)
    val errorContainer = palette.error.copy(alpha = 0.18f)
    val onErrorContainer = CuratedThemes.resolveOnContainer(
        containerTint = errorContainer,
        backdrop = palette.surfaceElevated,
        lightText = lightOn,
        darkText = darkOn,
    )

    return darkColorScheme(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = palette.info,
        onSecondary = onSecondary,
        secondaryContainer = palette.surfaceInteractive,
        onSecondaryContainer = palette.textPrimary,
        tertiary = palette.success,
        onTertiary = onTertiary,
        tertiaryContainer = palette.surfaceElevated,
        onTertiaryContainer = palette.success,
        background = palette.background,
        onBackground = palette.textPrimary,
        surface = palette.surface,
        onSurface = palette.textPrimary,
        surfaceVariant = palette.surfaceElevated,
        onSurfaceVariant = palette.textSecondary,
        surfaceContainerLowest = palette.background,
        surfaceContainerLow = palette.surface,
        surfaceContainer = palette.surfaceElevated,
        surfaceContainerHigh = palette.surfaceInteractive,
        surfaceContainerHighest = palette.surfaceInteractive,
        outline = palette.borderStrong,
        outlineVariant = palette.borderSubtle,
        error = palette.error,
        onError = onError,
        errorContainer = errorContainer,
        onErrorContainer = onErrorContainer,
        scrim = Color(0xCC000000),
    )
}

/**
 * Shared Warp-inspired Compose theme for all BeTermux overlays, tools, and activities.
 * Derives surfaces and text hierarchy from the active curated palette
 * ([CuratedThemes]) and binds [BeTermuxTheme.getAccentColor] as primary accent.
 */
@Composable
fun BeTermuxComposeTheme(
    context: Context,
    themeKey: String? = null,
    accentOverride: Int? = null,
    content: @Composable () -> Unit,
) {
    WarpThemeState.version
    val resolvedKey = themeKey ?: BeTermuxColorTheme.getCurrentTheme(context)
    val palette = CuratedThemes.resolve(resolvedKey)
    val accent = Color(accentOverride ?: BeTermuxTheme.getAccentColor(context))
    val colorScheme = buildWarpColorScheme(palette, accent)

    val zoomPercent = BeTermuxSettings.getUiZoomPercent(context)
    val zoomedDensity = UiZoomMath.computeZoomedDensity(LocalDensity.current, zoomPercent)

    CompositionLocalProvider(
        LocalWarpPalette provides palette,
        LocalDensity provides zoomedDensity,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = WarpTypography,
        ) {
            CompositionLocalProvider(LocalContentColor provides palette.textPrimary) {
                content()
            }
        }
    }
}

object UiZoomMath {
    fun clampZoomPercent(percent: Int): Int =
        percent.coerceIn(BeTermuxSettings.UI_ZOOM_MIN_PERCENT, BeTermuxSettings.UI_ZOOM_MAX_PERCENT)

    /**
     * Applies UI zoom (85%..130%) to layout density while preserving OS accessibility {@code fontScale}.
     */
    fun computeZoomedDensity(base: Density, zoomPercent: Int): Density {
        val factor = clampZoomPercent(zoomPercent) / 100f
        return Density(
            density = base.density * factor,
            fontScale = base.fontScale
        )
    }
}
