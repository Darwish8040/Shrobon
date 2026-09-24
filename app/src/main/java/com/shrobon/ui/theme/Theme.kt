package com.shrobon.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

// The dusk progress is driven by the sky transition playback position.
val LocalShrobonColors = compositionLocalOf { ShrobonLightColors }
val LocalShrobonDarkTheme = compositionLocalOf { false }
val LocalShrobonHighContrast = compositionLocalOf { false }

data class ShrobonExtraColors(
    val warning: androidx.compose.ui.graphics.Color,
    val warningContainer: androidx.compose.ui.graphics.Color,
    val onWarningContainer: androidx.compose.ui.graphics.Color,
    val divider: androidx.compose.ui.graphics.Color,
    val disabled: androidx.compose.ui.graphics.Color,
)

val LocalShrobonExtraColors = compositionLocalOf {
    ShrobonExtraColors(WarningLight, WarningSoftLight, OnWarningLight, BorderLight, OutlineLight)
}

object ShrobonThemeExtended {
    val colors: ShrobonColors
        @Composable
        @ReadOnlyComposable
        get() = LocalShrobonColors.current
}

private fun materialLight(colors: ShrobonColors) = lightColorScheme(
    primary = colors.accent, onPrimary = colors.onAccent,
    primaryContainer = colors.accentSoft, onPrimaryContainer = colors.onAccentSoft,
    secondary = colors.outline, onSecondary = colors.fg,
    secondaryContainer = colors.sunken, onSecondaryContainer = colors.fg,
    background = colors.bg, onBackground = colors.fg, surface = colors.surface,
    onSurface = colors.fg, surfaceVariant = colors.sunken, onSurfaceVariant = colors.muted,
    outline = colors.outline, outlineVariant = colors.border,
    error = colors.error, onError = colors.surface,
    errorContainer = colors.errorSoft, onErrorContainer = colors.fg,
    surfaceContainerLowest = colors.surface, surfaceContainerLow = colors.surface,
    surfaceContainer = colors.surface, surfaceContainerHigh = colors.surface,
    surfaceContainerHighest = colors.sunken, surfaceTint = colors.accent,
    inverseSurface = colors.fg, inverseOnSurface = colors.bg,
)

private fun materialDark(colors: ShrobonColors) = darkColorScheme(
    primary = colors.accent, onPrimary = colors.onAccent,
    primaryContainer = colors.accentSoft, onPrimaryContainer = colors.onAccentSoft,
    secondary = colors.outline, onSecondary = colors.fg,
    secondaryContainer = colors.sunken, onSecondaryContainer = colors.fg,
    background = colors.bg, onBackground = colors.fg, surface = colors.surface,
    onSurface = colors.fg, surfaceVariant = colors.sunken, onSurfaceVariant = colors.muted,
    outline = colors.outline, outlineVariant = colors.border,
    error = colors.error, onError = colors.onAccent,
    errorContainer = colors.errorSoft, onErrorContainer = colors.onAccentSoft,
    surfaceContainerLowest = colors.surface, surfaceContainerLow = colors.surface,
    surfaceContainer = colors.surface, surfaceContainerHigh = colors.surface,
    surfaceContainerHighest = colors.sunken, surfaceTint = colors.accent,
    inverseSurface = colors.fg, inverseOnSurface = colors.bg,
)

internal fun lerpColors(light: ShrobonColors, dark: ShrobonColors, dusk: Float): ShrobonColors {
    val d = dusk.coerceIn(0f, 1f)
    val window = ((d - .38f) / .24f).coerceIn(0f, 1f)
    val textProgress = window * window * (3f - 2f * window)
    fun c(a: Color, b: Color) = lerp(a, b, d)
    fun text(a: Color, b: Color) = lerp(a, b, textProgress)
    return ShrobonColors(
        c(light.bg, dark.bg), c(light.surface, dark.surface), c(light.sunken, dark.sunken),
        text(light.fg, dark.fg), text(light.muted, dark.muted), c(light.border, dark.border),
        c(light.outline, dark.outline), c(light.accent, dark.accent), text(light.onAccent, dark.onAccent),
        c(light.accentSoft, dark.accentSoft), text(light.onAccentSoft, dark.onAccentSoft),
        c(light.coral, dark.coral), text(light.coralInk, dark.coralInk), c(light.coralSoft, dark.coralSoft),
        text(light.onCoralSoft, dark.onCoralSoft), c(light.warning, dark.warning),
        c(light.warningSoft, dark.warningSoft), text(light.onWarning, dark.onWarning),
        text(light.error, dark.error), c(light.errorSoft, dark.errorSoft),
    )
}

enum class ShrobonThemeMode { System, Light, Dark }

@Composable
internal fun PlaybackShrobonTheme(
    themeMode: ShrobonThemeMode,
    highContrast: Boolean,
    progress: State<Float?>,
    content: @Composable () -> Unit,
) {
    ShrobonTheme(themeMode = themeMode, highContrast = highContrast, transitionDusk = progress.value, content = content)
}

@Composable
fun ShrobonTheme(
    themeMode: ShrobonThemeMode = ShrobonThemeMode.System,
    highContrast: Boolean = false,
    dynamicColor: Boolean = false,
    transitionDusk: Float? = null,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ShrobonThemeMode.System -> isSystemInDarkTheme()
        ShrobonThemeMode.Light -> false
        ShrobonThemeMode.Dark -> true
    }
    // High contrast always wins over transition and uses the endpoint palette.
    val colors = remember(highContrast, darkTheme, transitionDusk) {
        when {
            highContrast && darkTheme -> ShrobonHighContrastDarkColors
            highContrast -> ShrobonHighContrastLightColors
            transitionDusk != null -> lerpColors(ShrobonLightColors, ShrobonDarkColors, transitionDusk)
            darkTheme -> ShrobonDarkColors
            else -> ShrobonLightColors
        }
    }
    val visualDark = if (highContrast) darkTheme else transitionDusk?.let { it >= .5f } ?: darkTheme
    val scheme = remember(colors, visualDark) {
        if (visualDark) materialDark(colors) else materialLight(colors)
    }
    val extra = remember(colors) {
        ShrobonExtraColors(colors.warning, colors.warningSoft, colors.onWarning, colors.border, colors.outline)
    }
    val view = LocalView.current
    DisposableEffect(view, visualDark) {
        val activity = generateSequence(view.context) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<android.app.Activity>().firstOrNull()
        if (!view.isInEditMode && activity != null) {
            WindowCompat.getInsetsController(activity.window, view).apply {
                isAppearanceLightStatusBars = !visualDark
                isAppearanceLightNavigationBars = !visualDark
            }
        }
        onDispose { }
    }
    CompositionLocalProvider(
        LocalShrobonColors provides colors,
        LocalShrobonExtraColors provides extra,
        LocalShrobonDarkTheme provides visualDark,
        LocalShrobonHighContrast provides highContrast,
    ) {
        MaterialTheme(colorScheme = scheme, typography = shrobonTypography(), shapes = ShrobonShapes, content = content)
    }
}
