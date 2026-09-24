package com.shrobon

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.shrobon.audio.HearingSessionSnapshot
import com.shrobon.audio.HearingSessionState
import com.shrobon.data.AppSettings
import com.shrobon.data.LanguagePreference
import com.shrobon.data.SettingsRepository
import com.shrobon.data.TextSizePreference
import com.shrobon.data.ThemePreference
import com.shrobon.ui.HomeScreen
import com.shrobon.ui.LocalizedAppContent
import com.shrobon.ui.SettingsScreen
import com.shrobon.ui.ShrobonApp
import com.shrobon.ui.theme.ShrobonTheme
import com.shrobon.ui.theme.ShrobonThemeMode
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class UiRecoveryTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun themeNavigationVolumeAndHeadphoneGuardWorkTogether() {
        runBlocking { SettingsRepository(compose.activity).resetAll() }
        compose.setContent { ShrobonApp() }
        compose.onNodeWithText("Shrobon").assertIsDisplayed()
        capture("home-light")
        compose.onNode(hasScrollAction()).performScrollToNode(androidx.compose.ui.test.hasContentDescription("Increase hearing volume"))
        compose.onNodeWithContentDescription("Increase hearing volume").performClick()
        compose.onNodeWithText("80%").assertIsDisplayed()
        compose.onNode(hasScrollAction()).performScrollToNode(androidx.compose.ui.test.hasContentDescription("Appearance: Light"))
        compose.onNodeWithContentDescription("Appearance: Light").performClick()
        compose.waitUntil(6000) { themeStored(ThemePreference.Dark) }
        Thread.sleep(2200)
        compose.waitForIdle()
        capture("home-dark")
        compose.onNodeWithContentDescription("Appearance: Dark").performClick()
        Thread.sleep(2200)
        compose.onNodeWithContentDescription("Appearance: Light").assertIsDisplayed()
        compose.onNodeWithContentDescription("Appearance: Light").performClick()
        compose.onNodeWithContentDescription("Open settings").performClick()
        compose.onNodeWithText("Settings").assertIsDisplayed()
        capture("settings-dark")
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithContentDescription("Appearance: Dark").performClick()
        Thread.sleep(2200)
        compose.onNodeWithContentDescription("Open settings").performClick()
        compose.onNodeWithText("Settings").assertIsDisplayed()
        capture("settings-light")
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithContentDescription("Hearing assistance").performClick()
        compose.onAllNodesWithText(compose.activity.getString(R.string.headphones_required))[0].assertIsDisplayed()
    }

    @Test
    fun highContrastHearingIconRemainsVisibleWhenStartingAndActive() {
        var dark by mutableStateOf(true)
        var state by mutableStateOf(HearingSessionState.ACTIVE)
        compose.setContent {
            ShrobonTheme(themeMode = if (dark) ShrobonThemeMode.Dark else ShrobonThemeMode.Light, highContrast = true) {
                HomeScreen(settings = AppSettings(highContrast = true, theme = if (dark) ThemePreference.Dark else ThemePreference.Light),
                    hearingSession = HearingSessionSnapshot(state = state))
            }
        }
        for (isDark in listOf(true, false)) {
            for (sessionState in listOf(HearingSessionState.ACTIVE, HearingSessionState.STARTING)) {
                compose.runOnIdle { dark = isDark; state = sessionState }
                val icon = compose.onNodeWithTag("hearing-icon", useUnmergedTree = true).captureToImage().asAndroidBitmap()
                var visiblePixels = 0
                for (y in 0 until icon.height) for (x in 0 until icon.width) {
                    val pixel = icon.getPixel(x, y)
                    val red = android.graphics.Color.red(pixel)
                    val green = android.graphics.Color.green(pixel)
                    val blue = android.graphics.Color.blue(pixel)
                    if (if (isDark) maxOf(red, green, blue) < 50 else minOf(red, green, blue) > 230) visiblePixels++
                }
                assertTrue("The ear glyph must contrast with its filled button", visiblePixels > icon.width * icon.height / 20)
                capture("hearing-contrast-$isDark-${sessionState.name}")
            }
        }
    }

    @Test
    fun reducedMotionAndRapidThemeTapsPersistFinalChoice() {
        val automation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation
        val resolver = compose.activity.contentResolver
        val original = android.provider.Settings.Global.getFloat(resolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        automation.adoptShellPermissionIdentity("android.permission.WRITE_SECURE_SETTINGS")
        try {
            android.provider.Settings.Global.putFloat(resolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
            runBlocking { SettingsRepository(compose.activity).resetAll() }
            compose.setContent { ShrobonApp() }
            compose.onNodeWithContentDescription("Appearance: Light").performClick()
            compose.waitUntil(5000) { themeStored(ThemePreference.Dark) }
            compose.onNodeWithContentDescription("Appearance: Dark").performClick()
            compose.waitUntil(5000) { themeStored(ThemePreference.Light) }
            android.provider.Settings.Global.putFloat(resolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
            compose.waitForIdle()
            compose.onNodeWithContentDescription("Appearance: Light").performClick()
            compose.onNodeWithContentDescription("Appearance: Dark").performClick()
            compose.waitUntil(5000) { themeStored(ThemePreference.Light) }
            Thread.sleep(2200)
            compose.onNodeWithContentDescription("Appearance: Light").assertIsDisplayed()
        } finally {
            android.provider.Settings.Global.putFloat(resolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, original)
            automation.dropShellPermissionIdentity()
        }
    }

    @Test
    fun hearingControlStartsStopsAndRetriesFromPausedStates() {
        var state by mutableStateOf(HearingSessionState.OFF)
        val actions = mutableListOf<Boolean>()
        compose.setContent {
            ShrobonTheme(themeMode = ShrobonThemeMode.Light) {
                HomeScreen(hearingSession = HearingSessionSnapshot(state = state),
                    onHearingEnabledChange = { actions += it })
            }
        }
        compose.onNodeWithContentDescription("Hearing assistance").performClick()
        compose.runOnIdle { state = HearingSessionState.STARTING }
        compose.onNodeWithContentDescription("Hearing assistance").performClick()
        compose.runOnIdle { state = HearingSessionState.ACTIVE }
        compose.onNodeWithContentDescription("Hearing assistance").performClick()
        compose.runOnIdle { state = HearingSessionState.PAUSED_MIC_CONFLICT }
        compose.onNodeWithContentDescription("Hearing assistance").performClick()
        assertEquals(listOf(true, false, false, true), actions)
    }

    @Test
    fun largeTextLocalesAndHighContrastKeepControlsReachable() {
        var settings by mutableStateOf(AppSettings(theme = ThemePreference.Light))
        var showSettings by mutableStateOf(false)
        compose.setContent {
            LocalizedAppContent(settings.language, TextSizePreference.ExtraLarge) {
                ShrobonTheme(
                    themeMode = if (settings.theme == ThemePreference.Dark) ShrobonThemeMode.Dark else ShrobonThemeMode.Light,
                    highContrast = settings.highContrast,
                ) {
                    if (showSettings) SettingsScreen(settings, {}, {}, {}, {}, {})
                    else HomeScreen(settings = settings, onSettingsClick = {})
                }
            }
        }
        for (language in listOf(LanguagePreference.Arabic, LanguagePreference.Bengali, LanguagePreference.Japanese)) {
            compose.runOnIdle { settings = settings.copy(language = language); showSettings = false }
            compose.waitForIdle()
            capture("home-${language.name}")
            compose.runOnIdle { showSettings = true }
            compose.waitForIdle()
            capture("settings-${language.name}")
        }
        for (theme in listOf(ThemePreference.Light, ThemePreference.Dark)) {
            compose.runOnIdle { settings = settings.copy(language = LanguagePreference.EnglishUS, theme = theme, highContrast = true); showSettings = false }
            compose.onNodeWithContentDescription("Hearing assistance").assertIsDisplayed()
            capture("home-contrast-${theme.name}")
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("Automatic voice preferences"))
            compose.onNodeWithText("Automatic voice preferences").performClick()
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("Reset to default settings"))
            compose.onNodeWithText("Reset to default settings").assertIsDisplayed()
            compose.runOnIdle { showSettings = true }
            capture("settings-contrast-${theme.name}")
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("Advanced speech tuning") and hasClickAction())
            compose.onNode(hasText("Advanced speech tuning") and hasClickAction()).performClick()
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("Output gain"))
            compose.onNodeWithText("Output gain").assertIsDisplayed()
        }
    }

    private fun themeStored(theme: ThemePreference): Boolean = runBlocking {
        SettingsRepository(compose.activity).settings.first().theme == theme
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val directory = File(compose.activity.getExternalFilesDir(null), "ui-recovery").apply { mkdirs() }
        File(directory, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
