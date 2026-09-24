package com.shrobon.ui.theme

import androidx.compose.ui.graphics.Color

// Shrobon design tokens
internal val BackgroundLight = Color(0xFFFBF6EF)
internal val SurfaceLight = Color(0xFFFFFFFF)
internal val SunkenLight = Color(0xFFF2ECE3)
internal val ForegroundLight = Color(0xFF1C1D3F)
internal val MutedLight = Color(0xFF55577A)
internal val BorderLight = Color(0xFFE6DFD4)
internal val OutlineLight = Color(0xFF8A8BA6)
internal val AccentLight = Color(0xFF3D42A6)
internal val OnAccentLight = Color(0xFFFFFFFF)
internal val AccentSoftLight = Color(0xFFE7E7FA)
internal val OnAccentSoftLight = Color(0xFF1F2270)
internal val CoralLight = Color(0xFFE0643F)
internal val CoralInkLight = Color(0xFFA63E1F)
internal val CoralSoftLight = Color(0xFFFFE4D9)
internal val OnCoralSoftLight = Color(0xFF5A1E0B)
internal val WarningLight = Color(0xFF8A5A00)
internal val WarningSoftLight = Color(0xFFFFEFC9)
internal val OnWarningLight = Color(0xFF2C1B00)
internal val ErrorLight = Color(0xFFB3261E)
internal val ErrorSoftLight = Color(0xFFFCE4E1)

internal val BackgroundDark = Color(0xFF0E1029)
internal val SurfaceDark = Color(0xFF181A3A)
internal val SunkenDark = Color(0xFF23264C)
internal val ForegroundDark = Color(0xFFF2EFF8)
internal val MutedDark = Color(0xFFBAB9D7)
internal val BorderDark = Color(0xFF2F3262)
internal val OutlineDark = Color(0xFF8184AE)
internal val AccentDark = Color(0xFFB4B8FF)
internal val OnAccentDark = Color(0xFF15175E)
internal val AccentSoftDark = Color(0xFF2C3070)
internal val OnAccentSoftDark = Color(0xFFE3E4FF)
internal val CoralDark = Color(0xFFFF9A7A)
internal val CoralInkDark = Color(0xFFFFB59C)
internal val CoralSoftDark = Color(0xFF4A2418)
internal val OnCoralSoftDark = Color(0xFFFFDBCF)
internal val WarningDark = Color(0xFFF4C66B)
internal val WarningSoftDark = Color(0xFF3B2C10)
internal val OnWarningDark = Color(0xFFFFE2A5)
internal val ErrorDark = Color(0xFFFFB4AB)
internal val ErrorSoftDark = Color(0xFF4A1714)

data class ShrobonColors(
    val bg: Color, val surface: Color, val sunken: Color, val fg: Color, val muted: Color,
    val border: Color, val outline: Color, val accent: Color, val onAccent: Color,
    val accentSoft: Color, val onAccentSoft: Color, val coral: Color, val coralInk: Color,
    val coralSoft: Color, val onCoralSoft: Color, val warning: Color, val warningSoft: Color,
    val onWarning: Color, val error: Color, val errorSoft: Color,
)

val ShrobonLightColors = ShrobonColors(
    BackgroundLight, SurfaceLight, SunkenLight, ForegroundLight, MutedLight, BorderLight,
    OutlineLight, AccentLight, OnAccentLight, AccentSoftLight, OnAccentSoftLight, CoralLight,
    CoralInkLight, CoralSoftLight, OnCoralSoftLight, WarningLight, WarningSoftLight,
    OnWarningLight, ErrorLight, ErrorSoftLight,
)
val ShrobonDarkColors = ShrobonColors(
    BackgroundDark, SurfaceDark, SunkenDark, ForegroundDark, MutedDark, BorderDark,
    OutlineDark, AccentDark, OnAccentDark, AccentSoftDark, OnAccentSoftDark, CoralDark,
    CoralInkDark, CoralSoftDark, OnCoralSoftDark, WarningDark, WarningSoftDark,
    OnWarningDark, ErrorDark, ErrorSoftDark,
)

val ShrobonHighContrastLightColors = ShrobonLightColors.copy(
    bg = Color.White, surface = Color.White, sunken = Color(0xFFEDEDED), fg = Color.Black,
    muted = Color.Black, border = Color.Black, outline = Color.Black, accent = Color(0xFF1A1D80),
    accentSoft = Color(0xFF1A1D80), onAccentSoft = Color.White, coralInk = Color(0xFF7A2410),
)
val ShrobonHighContrastDarkColors = ShrobonDarkColors.copy(
    bg = Color.Black, surface = Color.Black, sunken = Color(0xFF1A1A1A), fg = Color.White,
    muted = Color.White, border = Color.White, outline = Color.White, accent = Color(0xFFC9CCFF),
    onAccent = Color.Black, accentSoft = Color(0xFFC9CCFF), onAccentSoft = Color.Black,
    coralInk = Color(0xFFFFC7B5),
)

// Material aliases retained for existing consumers.
internal val PrimaryLight = AccentLight
internal val OnPrimaryLight = OnAccentLight
internal val PrimaryContainerLight = AccentSoftLight
internal val OnPrimaryContainerLight = OnAccentSoftLight
internal val BackgroundLightLegacy = BackgroundLight
internal val OnBackgroundLight = ForegroundLight
internal val SurfaceLightLegacy = SurfaceLight
internal val OnSurfaceLight = ForegroundLight
internal val SurfaceVariantLight = SunkenLight
internal val OnSurfaceVariantLight = MutedLight
internal val OutlineVariantLight = BorderLight
internal val DividerLight = BorderLight
internal val WarningContainerLight = WarningSoftLight
internal val OnWarningContainerLight = OnWarningLight
internal val OnErrorLight = Color.White
internal val ErrorContainerLight = ErrorSoftLight
internal val OnErrorContainerLight = ForegroundLight
internal val DisabledLight = OutlineLight
internal val PrimaryDark = AccentDark
internal val OnPrimaryDark = OnAccentDark
internal val PrimaryContainerDark = AccentSoftDark
internal val OnPrimaryContainerDark = OnAccentSoftDark
internal val OnBackgroundDark = ForegroundDark
internal val OnSurfaceDark = ForegroundDark
internal val SurfaceVariantDark = SunkenDark
internal val OnSurfaceVariantDark = MutedDark
internal val OutlineVariantDark = BorderDark
internal val DividerDark = BorderDark
internal val WarningContainerDark = WarningSoftDark
internal val OnWarningContainerDark = OnWarningDark
internal val OnErrorDark = OnAccentDark
internal val ErrorContainerDark = ErrorSoftDark
internal val OnErrorContainerDark = OnAccentSoftDark
internal val DisabledDark = OutlineDark
internal val HighContrastPrimaryLight = Color(0xFF1A1D80)
internal val HighContrastPrimaryContainerLight = HighContrastPrimaryLight
internal val HighContrastPrimaryDark = Color(0xFFC9CCFF)
internal val HighContrastPrimaryContainerDark = HighContrastPrimaryDark
