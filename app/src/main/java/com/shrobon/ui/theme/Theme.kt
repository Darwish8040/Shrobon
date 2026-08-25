package com.shrobon.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

data class ShrobonExtraColors(
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val divider: Color,
    val disabled: Color,
)

private val LightExtraColors = ShrobonExtraColors(
    warning = WarningLight,
    warningContainer = WarningContainerLight,
    onWarningContainer = OnWarningContainerLight,
    divider = DividerLight,
    disabled = DisabledLight,
)

private val DarkExtraColors = ShrobonExtraColors(
    warning = WarningDark,
    warningContainer = WarningContainerDark,
    onWarningContainer = OnWarningContainerDark,
    divider = DividerDark,
    disabled = DisabledDark,
)

val LocalShrobonExtraColors = staticCompositionLocalOf { LightExtraColors }

object ShrobonThemeExtended {
    val extraColors: ShrobonExtraColors
        @Composable
        @ReadOnlyComposable
        get() = LocalShrobonExtraColors.current
}

private val DarkColorScheme = darkColorScheme(
    primary = PrimaryDark,
    onPrimary = OnPrimaryDark,
    primaryContainer = PrimaryContainerDark,
    onPrimaryContainer = OnPrimaryContainerDark,
    secondary = OutlineDark,
    onSecondary = OnBackgroundDark,
    secondaryContainer = SurfaceVariantDark,
    onSecondaryContainer = OnBackgroundDark,
    background = BackgroundDark,
    onBackground = OnBackgroundDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
)

private val LightColorScheme = lightColorScheme(
    primary = PrimaryLight,
    onPrimary = OnPrimaryLight,
    primaryContainer = PrimaryContainerLight,
    onPrimaryContainer = OnPrimaryContainerLight,
    secondary = OutlineLight,
    onSecondary = OnBackgroundLight,
    secondaryContainer = SurfaceVariantLight,
    onSecondaryContainer = OnBackgroundLight,
    background = BackgroundLight,
    onBackground = OnBackgroundLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
)

private val HighContrastDarkColorScheme = DarkColorScheme.copy(
    primary = HighContrastPrimaryDark,
    onPrimary = BackgroundDark,
    primaryContainer = HighContrastPrimaryContainerDark,
    onPrimaryContainer = BackgroundDark,
    background = Color.Black,
    surface = Color.Black,
    surfaceVariant = Color(0xFF161A18),
    onBackground = Color.White,
    onSurface = Color.White,
    onSurfaceVariant = Color.White,
    outline = Color.White,
    outlineVariant = Color.White,
)

private val HighContrastLightColorScheme = LightColorScheme.copy(
    primary = HighContrastPrimaryLight,
    primaryContainer = HighContrastPrimaryContainerLight,
    onPrimaryContainer = Color.White,
    background = Color.White,
    surface = Color.White,
    surfaceVariant = Color(0xFFEFEFEF),
    onBackground = Color.Black,
    onSurface = Color.Black,
    onSurfaceVariant = Color.Black,
    outline = Color.Black,
    outlineVariant = Color.Black,
)

enum class ShrobonThemeMode {
    System,
    Light,
    Dark,
}

@Composable
fun ShrobonTheme(
    themeMode: ShrobonThemeMode = ShrobonThemeMode.System,
    highContrast: Boolean = false,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ShrobonThemeMode.System -> isSystemInDarkTheme()
        ShrobonThemeMode.Light -> false
        ShrobonThemeMode.Dark -> true
    }
    val colorScheme = when {
        highContrast && darkTheme -> HighContrastDarkColorScheme
        highContrast -> HighContrastLightColorScheme
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val extraColors = if (darkTheme) DarkExtraColors else LightExtraColors

    CompositionLocalProvider(LocalShrobonExtraColors provides extraColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = ShrobonShapes,
            content = content,
        )
    }
}
