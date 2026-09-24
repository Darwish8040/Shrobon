package com.shrobon.ui

import android.content.Context
import android.content.res.Configuration
import android.text.TextUtils
import android.view.View
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.shrobon.data.LanguagePreference
import com.shrobon.data.TextSizePreference
import java.util.Locale

@Composable
fun LocalizedAppContent(
    language: LanguagePreference,
    textSize: TextSizePreference,
    content: @Composable () -> Unit,
) {
    val baseContext = LocalContext.current
    val baseConfiguration = LocalConfiguration.current
    val baseDensity = LocalDensity.current
    val localizedContext = remember(baseContext, language, baseConfiguration) {
        baseContext.localizedContext(language)
    }
    val locale = localizedContext.resources.configuration.locales[0]
    val layoutDirection = if (
        TextUtils.getLayoutDirectionFromLocale(locale) == View.LAYOUT_DIRECTION_RTL
    ) {
        LayoutDirection.Rtl
    } else {
        LayoutDirection.Ltr
    }
    val scaledDensity = Density(
        density = baseDensity.density,
        fontScale = baseDensity.fontScale * textSize.scale,
    )

    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedContext.resources.configuration,
        LocalLayoutDirection provides layoutDirection,
        LocalDensity provides scaledDensity,
        content = content,
    )
}

@Composable
fun localizedStringResource(@StringRes id: Int): String =
    LocalContext.current.resources.getString(id)

@Composable
fun localizedStringResource(@StringRes id: Int, vararg formatArgs: Any): String =
    LocalContext.current.resources.getString(id, *formatArgs)

private fun Context.localizedContext(language: LanguagePreference): Context {
    val languageTag = language.languageTag ?: return this
    val locale = Locale.forLanguageTag(languageTag)
    val configuration = Configuration(resources.configuration).apply {
        setLocale(locale)
        setLayoutDirection(locale)
    }
    return createConfigurationContext(configuration)
}
