package com.shrobon.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.shrobon.R

private val ShrobonFontFamily = FontFamily(
    androidx.compose.ui.text.font.Font(R.font.nunito_regular, FontWeight.Normal),
    androidx.compose.ui.text.font.Font(R.font.nunito_semibold, FontWeight.SemiBold),
    androidx.compose.ui.text.font.Font(R.font.nunito_bold, FontWeight.Bold),
    androidx.compose.ui.text.font.Font(R.font.nunito_extrabold, FontWeight.ExtraBold),
)
private fun style(size: Float, weight: FontWeight, line: Float = size * 1.3f) = TextStyle(
    fontFamily = ShrobonFontFamily, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp,
)

val Typography = Typography(
    displaySmall = style(30f, FontWeight.ExtraBold, 33f),
    headlineLarge = style(30f, FontWeight.ExtraBold, 33f),
    headlineMedium = style(25f, FontWeight.ExtraBold, 30f),
    headlineSmall = style(19f, FontWeight.Bold, 25f),
    titleLarge = style(20f, FontWeight.ExtraBold, 23f),
    titleMedium = style(19f, FontWeight.Bold, 25f),
    titleSmall = style(15f, FontWeight.ExtraBold, 20f),
    bodyLarge = style(17f, FontWeight.Normal, 25f),
    bodyMedium = style(14.5f, FontWeight.Normal, 21f),
    bodySmall = style(14.5f, FontWeight.Normal, 21f),
    labelLarge = style(17f, FontWeight.Bold, 23f),
    labelMedium = style(14.5f, FontWeight.SemiBold, 19f),
    labelSmall = style(13.5f, FontWeight.Bold, 18f),
)

@Composable
internal fun shrobonTypography(): Typography {
    val language = LocalConfiguration.current.locales[0].language
    if (language !in setOf("ar", "bn", "hi", "ja", "ko", "zh")) return Typography
    fun TextStyle.systemFont() = copy(fontFamily = FontFamily.SansSerif)
    return remember { Typography.copy(
        displaySmall = Typography.displaySmall.systemFont(),
        headlineLarge = Typography.headlineLarge.systemFont(),
        headlineMedium = Typography.headlineMedium.systemFont(),
        headlineSmall = Typography.headlineSmall.systemFont(),
        titleLarge = Typography.titleLarge.systemFont(),
        titleMedium = Typography.titleMedium.systemFont(),
        titleSmall = Typography.titleSmall.systemFont(),
        bodyLarge = Typography.bodyLarge.systemFont(),
        bodyMedium = Typography.bodyMedium.systemFont(),
        bodySmall = Typography.bodySmall.systemFont(),
        labelLarge = Typography.labelLarge.systemFont(),
        labelMedium = Typography.labelMedium.systemFont(),
        labelSmall = Typography.labelSmall.systemFont(),
    ) }
}
