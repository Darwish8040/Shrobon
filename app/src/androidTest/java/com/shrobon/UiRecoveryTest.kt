package com.shrobon

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isDialog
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
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.semantics.Role
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.shrobon.audio.HearingSessionSnapshot
import com.shrobon.audio.HearingSessionState
import com.shrobon.audio.NativeAudioEngine
import com.shrobon.data.AppSettings
import com.shrobon.data.LanguagePreference
import com.shrobon.data.SettingsRepository
import com.shrobon.data.SpeechEnhancementModel
import com.shrobon.data.SpeechTuningControl
import com.shrobon.data.TextSizePreference
import com.shrobon.data.ThemePreference
import com.shrobon.ui.HomeScreen
import com.shrobon.ui.LocalizedAppContent
import com.shrobon.ui.SettingsScreen
import com.shrobon.ui.SettingsEvent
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
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class UiRecoveryTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun themeNavigationVolumeAndHeadphoneGuardWorkTogether() {
        runBlocking {
            SettingsRepository(compose.activity).apply {
                resetAll()
                setSpeechEnhancementModel(SpeechEnhancementModel.Gtcrn)
            }
        }
        compose.setContent { ShrobonApp() }
        compose.onNodeWithText("Shrobon").assertIsDisplayed()
        capture("home-light")
        compose.onNode(hasScrollAction()).performScrollToNode(androidx.compose.ui.test.hasContentDescription("Increase hearing volume"))
        compose.onNodeWithContentDescription("Increase hearing volume").performClick()
        compose.waitUntil(6000) {
            runBlocking { SettingsRepository(compose.activity).settings.first().hearingVolume == 80 }
        }
        compose.onNodeWithText("80%").performScrollTo().assertIsDisplayed()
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
        var settings by mutableStateOf(AppSettings(theme = ThemePreference.Light, speechEnhancementModel = SpeechEnhancementModel.Gtcrn))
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

    @Test
    fun modelIconsAndBadgesRemainVisibleAcrossThemesAndRtl() {
        var settings by mutableStateOf(AppSettings(language = LanguagePreference.EnglishUS))
        compose.setContent {
            LocalizedAppContent(settings.language, TextSizePreference.ExtraLarge) {
                ShrobonTheme(
                    themeMode = if (settings.theme == ThemePreference.Dark) ShrobonThemeMode.Dark else ShrobonThemeMode.Light,
                    highContrast = settings.highContrast,
                ) {
                    SettingsScreen(settings, {}, {}, {}, {}, {})
                }
            }
        }
        for (dark in listOf(false, true)) {
            for (contrast in listOf(false, true)) {
                compose.runOnIdle {
                    settings = settings.copy(theme = if (dark) ThemePreference.Dark else ThemePreference.Light, highContrast = contrast)
                }
                compose.onNode(hasText("Nira", substring = true) and hasClickAction()).performScrollTo().performClick()
                compose.onNodeWithTag("nira-quality-icon", useUnmergedTree = true).assertIsDisplayed()
                compose.onNodeWithTag("gtcrn-fast-icon", useUnmergedTree = true).assertIsDisplayed()
                compose.onNode(isSelectable() and hasText("Nira")).assert(hasText("Quality"))
                compose.onNode(isSelectable() and hasText("GTCRN")).assert(hasText("Fast"))
                capture("models-$dark-$contrast", dialog = true)
                compose.onNode(isSelectable() and hasText("GTCRN")).performClick()
            }
        }
        compose.runOnIdle { settings = settings.copy(language = LanguagePreference.Arabic) }
        compose.onNode(hasText("Nira", substring = true) and hasClickAction()).performScrollTo().performClick()
        compose.onNodeWithTag("nira-quality-icon", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("gtcrn-fast-icon", useUnmergedTree = true).assertIsDisplayed()
        compose.onNode(isSelectable() and hasText("Nira")).assert(hasText("جودة"))
        compose.onNode(isSelectable() and hasText("GTCRN")).assert(hasText("سريع"))
        compose.onNodeWithText("إلغاء").assertIsDisplayed()
        capture("models-arabic", dialog = true)
    }

    @Test
    fun freshSettingsPreferNiraOnSupportedPhones() = runBlocking {
        val repository = SettingsRepository(compose.activity)
        try {
            repository.resetAll()
            val expected = SpeechEnhancementModel.defaultForSupport(NativeAudioEngine.isNiraSupported())
            assertEquals(expected, repository.settings.first().speechEnhancementModel)
            repository.setSpeechEnhancementModel(SpeechEnhancementModel.Gtcrn)
            assertEquals(SpeechEnhancementModel.Gtcrn, repository.settings.first().speechEnhancementModel)
            repository.resetAll()
            assertEquals(expected, repository.settings.first().speechEnhancementModel)
        } finally {
            repository.resetAll()
        }
    }

    @Test
    fun niraSettingsExposeVolumeAndSuppressionWithoutChangingSavedGtcrnTuning() {
        val saved = AppSettings(
            language = LanguagePreference.EnglishUS,
            speechEnhancementModel = SpeechEnhancementModel.Gtcrn,
            hearingVolume = 65, advancedMode = true, volumeBooster = true,
            volumeBoosterLevel = 5, distantVoiceBoost = 400,
        )
        var settings by mutableStateOf(saved.copy(speechEnhancementModel = SpeechEnhancementModel.Nira))
        val volumes = mutableListOf<Int>()
        compose.setContent {
            LocalizedAppContent(settings.language, settings.textSize) {
                ShrobonTheme(themeMode = ShrobonThemeMode.Light) {
                    SettingsScreen(settings = settings, onEvent = { event ->
                        when (event) {
                            is SettingsEvent.SpeechEnhancementModelChanged -> settings = settings.copy(speechEnhancementModel = event.value)
                            is SettingsEvent.HearingVolumeChanged -> {
                                volumes += event.value
                                settings = settings.copy(niraHearingVolume = event.value)
                            }
                            is SettingsEvent.SpeechTuningChanged -> {
                                assertEquals(SpeechTuningControl.Suppression, event.control)
                                settings = settings.copy(noiseSuppressionLevel = event.value)
                            }
                            else -> error("Unexpected audio change: $event")
                        }
                    }, onBack = {}, onLicenses = {}, onPrivacy = {}, onOpenDiagnosticConsole = {})
                }
            }
        }
        val volume = compose.onNodeWithContentDescription("Hearing volume")
        volume.performScrollTo().assertIsDisplayed()
        val range = volume.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(0f, range.range.start, 0f)
        assertEquals(300f, range.range.endInclusive, 0f)
        assertEquals(300f, range.current, 0f)
        for (value in listOf(0, 300, 135)) {
            volume.performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(value.toFloat())) }
            compose.runOnIdle {
                assertEquals(value, settings.niraHearingVolume)
                assertEquals(value, settings.playbackVolume)
                assertEquals(65, settings.hearingVolume)
            }
        }
        val noise = compose.onNodeWithContentDescription("Noise reduction preference").performScrollTo().assertIsDisplayed()
        assertEquals(90f, noise.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current, 0f)
        noise.performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(95f)) }
        compose.onNodeWithText("Speech clarity").assertDoesNotExist()
        compose.onNodeWithText("Left / right balance").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(90, saved.noiseSuppressionLevel)
            assertEquals(listOf(0, 300, 135), volumes)
            assertEquals(saved.copy(
                speechEnhancementModel = SpeechEnhancementModel.Nira,
                niraHearingVolume = 135,
                noiseSuppressionLevel = 95,
            ), settings)
        }
        compose.onNodeWithText("Audio devices").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Extra volume").assertDoesNotExist()
        val modelRow = hasText("Noise cancellation model") and hasClickAction()
        compose.onNode(hasScrollAction()).performScrollToNode(modelRow)
        compose.onNode(modelRow).performClick()
        compose.onNode(isSelectable() and hasText("GTCRN")).performScrollTo().performClick()
        compose.onNodeWithText("Hearing volume").performScrollTo().assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(65, settings.playbackVolume)
            assertEquals(saved.copy(niraHearingVolume = 135, noiseSuppressionLevel = 95), settings)
        }
        compose.onNodeWithText("Left / right balance").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Speech clarity").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun niraHomeVolumeAndNoiseCallbacksPreserveSavedGtcrnTuning() {
        val saved = AppSettings(
            language = LanguagePreference.EnglishUS,
            speechEnhancementModel = SpeechEnhancementModel.Gtcrn,
            hearingVolume = 65, advancedMode = true, volumeBooster = true,
            volumeBoosterLevel = 5, distantVoiceBoost = 400,
        )
        var settings by mutableStateOf(saved.copy(speechEnhancementModel = SpeechEnhancementModel.Nira))
        val volumes = mutableListOf<Int>()
        val suppression = mutableListOf<Int>()
        compose.setContent {
            LocalizedAppContent(settings.language, settings.textSize) {
                ShrobonTheme(themeMode = ShrobonThemeMode.Light) {
                    HomeScreen(
                        settings = settings,
                        onHearingVolumeChange = {
                            volumes += it
                            settings = settings.copy(niraHearingVolume = it)
                        },
                        onNoiseSuppressionLevelChange = {
                            suppression += it
                            settings = settings.copy(noiseSuppressionLevel = it)
                        },
                    )
                }
            }
        }
        val volumeMatcher = hasContentDescription("Hearing volume")
        compose.onNode(hasScrollAction()).performScrollToNode(volumeMatcher)
        val volume = compose.onNode(volumeMatcher)
        val range = volume.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(0f, range.range.start, 0f)
        assertEquals(300f, range.range.endInclusive, 0f)
        assertEquals(300f, range.current, 0f)
        volume.performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(0f)) }
        volume.performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(300f)) }
        compose.onNodeWithContentDescription("Decrease hearing volume").performClick()
        compose.onNodeWithContentDescription("Increase hearing volume").performClick()
        volume.performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(145f)) }
        compose.onNode(hasScrollAction()).performScrollToNode(
            androidx.compose.ui.test.hasContentDescription("Noise reduction preference"),
        )
        val noise = compose.onNodeWithContentDescription("Noise reduction preference").assertIsDisplayed()
        assertEquals(90f, noise.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current, 0f)
        noise.performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(95f)) }
        compose.onNodeWithText("Automatic voice preferences").assertDoesNotExist()
        compose.onNodeWithText("Speech clarity").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(listOf(0, 300, 295, 300, 145), volumes)
            assertEquals(listOf(95), suppression)
            assertEquals(saved.copy(
                speechEnhancementModel = SpeechEnhancementModel.Nira,
                niraHearingVolume = 145,
                noiseSuppressionLevel = 95,
            ), settings)
        }
    }

    @Test
    fun homeModelPickerPersistsIndependentModelVolumes() {
        val repository = SettingsRepository(compose.activity)
        var showApp by mutableStateOf(true)
        try {
            runBlocking {
                repository.resetAll()
                repository.setLanguage(LanguagePreference.EnglishUS)
                repository.setTheme(ThemePreference.Dark)
                repository.setSpeechEnhancementModel(SpeechEnhancementModel.Gtcrn)
                repository.setHearingVolume(65)
                repository.setSpeechEnhancementModel(SpeechEnhancementModel.Nira)
                repository.setHearingVolume(240)
                assertEquals(90, repository.settings.first().noiseSuppressionLevel)
            }
            compose.setContent { if (showApp) ShrobonApp() }
            val volumeMatcher = hasContentDescription("Hearing volume")
            val modelRow = hasText("Noise cancellation model") and hasClickAction()
            compose.onNode(hasScrollAction()).performScrollToNode(volumeMatcher)
            val volume = compose.onNode(volumeMatcher)
            compose.waitUntil(6000) {
                volume.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current == 240f
            }
            for (value in listOf(0, 300, 145)) {
                volume.performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(value.toFloat())) }
                compose.waitUntil(6000) {
                    settingsStored { it.niraHearingVolume == value && it.hearingVolume == 65 }
                }
            }
            compose.onNode(hasScrollAction()).performScrollToNode(modelRow)
            compose.onNode(modelRow).assert(hasText("Nira")).performClick()
            compose.onNode(isSelectable() and hasText("GTCRN")).performClick()
            compose.waitUntil(6000) {
                settingsStored { it.speechEnhancementModel == SpeechEnhancementModel.Gtcrn && it.niraHearingVolume == 145 }
            }
            compose.onNode(hasScrollAction()).performScrollToNode(volumeMatcher)
            volume.assertIsDisplayed()
            compose.waitUntil(6000) {
                volume.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current == 65f
            }
            compose.onNodeWithContentDescription("Increase hearing volume").performClick()
            compose.waitUntil(6000) { settingsStored { it.hearingVolume == 70 && it.niraHearingVolume == 145 } }
            compose.onNode(hasScrollAction()).performScrollToNode(modelRow)
            compose.onNode(modelRow).performClick()
            val nira = compose.onNode(isSelectable() and hasText("Nira"))
            if (NativeAudioEngine.isNiraSupported()) {
                nira.assertIsEnabled().performClick()
                compose.waitUntil(6000) { settingsStored { it.speechEnhancementModel == SpeechEnhancementModel.Nira } }
            } else {
                nira.assertIsNotEnabled()
                compose.onNodeWithText("Cancel").performClick()
            }
            val persisted = runBlocking { SettingsRepository(compose.activity).settings.first() }
            compose.runOnIdle { showApp = false }
            compose.waitForIdle()
            compose.runOnIdle { showApp = true }
            compose.onNode(hasScrollAction()).performScrollToNode(modelRow)
            val selectedName = if (persisted.speechEnhancementModel == SpeechEnhancementModel.Nira) "Nira" else "GTCRN"
            compose.waitUntil(6000) {
                compose.onAllNodes(modelRow and hasText(selectedName)).fetchSemanticsNodes().size == 1
            }
            compose.onNode(hasScrollAction()).performScrollToNode(volumeMatcher)
            compose.waitUntil(6000) {
                volume.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current == persisted.playbackVolume.toFloat()
            }
            assertEquals(70, persisted.hearingVolume)
            assertEquals(145, persisted.niraHearingVolume)
            assertEquals(persisted, runBlocking { SettingsRepository(compose.activity).settings.first() })
        } finally {
            runBlocking { repository.resetAll() }
        }
    }

    @Test
    fun modelBadgesAndSwitchesStayInlineAtDefaultExtraLargeText() {
        val settings = AppSettings(
            language = LanguagePreference.EnglishUS,
            theme = ThemePreference.Dark,
            speechEnhancementModel = SpeechEnhancementModel.Gtcrn,
        )
        assertEquals(TextSizePreference.ExtraLarge, settings.textSize)
        compose.setContent {
            LocalizedAppContent(settings.language, settings.textSize) {
                ShrobonTheme(themeMode = ShrobonThemeMode.Dark) {
                    SettingsScreen(settings, {}, {}, {}, {}, {})
                }
            }
        }
        val switchRow = hasText("Speech clarity") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)
        compose.onNode(hasScrollAction()).performScrollToNode(switchRow)
        val row = compose.onNode(switchRow).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val label = compose.onNodeWithText("Speech clarity", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val density = compose.activity.resources.displayMetrics.density
        assertTrue(abs(row.center.y - label.center.y) <= 2f * density)
        assertTrue(row.right - label.right >= 58f * density)
        capture("settings-english-dark-inline-switch")
        val modelRow = hasText("Noise cancellation model") and hasClickAction()
        compose.onNode(hasScrollAction()).performScrollToNode(modelRow)
        assertInline(
            compose.onNodeWithText("GTCRN", useUnmergedTree = true),
            compose.onNodeWithText("Fast", useUnmergedTree = true),
        )
        capture("settings-english-dark-inline-model")
        compose.onNode(modelRow).performClick()
        for ((name, badge) in listOf("GTCRN" to "Fast", "Nira" to "Quality")) {
            compose.onNode(isSelectable() and hasText(name)).performScrollTo()
            assertInline(
                compose.onNode(hasText(name) and hasAnyAncestor(isSelectable()), useUnmergedTree = true),
                compose.onNode(hasText(badge) and hasAnyAncestor(isSelectable()), useUnmergedTree = true),
            )
        }
        capture("models-english-dark-inline-badges", dialog = true)
    }

    @Test
    fun noiseCancellationModelSelectorRespectsNativeSupport() {
        val nativeSupportsNira = NativeAudioEngine.isNiraSupported()
        var settings by mutableStateOf(AppSettings(language = LanguagePreference.EnglishUS, speechEnhancementModel = SpeechEnhancementModel.Gtcrn))
        val modelChoices = mutableListOf<SpeechEnhancementModel>()
        compose.setContent {
            LocalizedAppContent(settings.language, settings.textSize) {
                ShrobonTheme(themeMode = ShrobonThemeMode.Light) {
                    SettingsScreen(
                        settings = settings,
                        onEvent = { event ->
                            if (event is SettingsEvent.SpeechEnhancementModelChanged) {
                                modelChoices += event.value
                                settings = settings.copy(speechEnhancementModel = event.value)
                            }
                        },
                        onBack = {},
                        onLicenses = {},
                        onPrivacy = {},
                        onOpenDiagnosticConsole = {},
                    )
                }
            }
        }
        val modelRow = hasText("Noise cancellation model") and hasClickAction()
        compose.onNode(hasScrollAction()).performScrollToNode(modelRow)
        compose.onNode(modelRow).assert(hasText("GTCRN")).performClick()
        compose.onNode(isSelectable() and hasText("GTCRN"))
            .assertIsSelected().assertIsEnabled()
        val niraOption = compose.onNode(isSelectable() and hasText("Nira"))
        niraOption.assert(hasText("Quality"))
        compose.onNode(isSelectable() and hasText("GTCRN")).assert(hasText("Fast"))
        niraOption.performScrollTo().assertIsDisplayed().assertIsNotSelected()
        if (nativeSupportsNira) {
            niraOption.assertIsEnabled().performClick()
            compose.onNode(modelRow).assert(hasText("Nira")).assertIsDisplayed()
            compose.runOnIdle {
                assertEquals(listOf(SpeechEnhancementModel.Nira), modelChoices)
                assertEquals(SpeechEnhancementModel.Nira, settings.speechEnhancementModel)
            }
            compose.onNode(modelRow).performClick()
            compose.onNode(isSelectable() and hasText("Nira")).assertIsSelected()
            compose.onNode(isSelectable() and hasText("GTCRN")).assertIsNotSelected()
        } else {
            niraOption.assertIsNotEnabled()
            compose.onNodeWithText("Nira requires Android 10 or later on an ARM64 device.")
                .assertIsDisplayed()
            compose.onNodeWithText("Cancel").performClick()
            compose.onNode(modelRow).assert(hasText("GTCRN")).assertIsDisplayed()
            compose.runOnIdle {
                assertTrue(modelChoices.isEmpty())
                assertEquals(SpeechEnhancementModel.Gtcrn, settings.speechEnhancementModel)
            }
        }
    }

    @Test
    fun savedNiraModelRemainsSelectedUntilGtcrnChosen() {
        val nativeSupportsNira = NativeAudioEngine.isNiraSupported()
        var settings by mutableStateOf(
            AppSettings(
                language = LanguagePreference.EnglishUS,
                speechEnhancementModel = SpeechEnhancementModel.Nira,
            ),
        )
        val modelChoices = mutableListOf<SpeechEnhancementModel>()
        compose.setContent {
            LocalizedAppContent(settings.language, settings.textSize) {
                ShrobonTheme(themeMode = ShrobonThemeMode.Light) {
                    SettingsScreen(
                        settings = settings,
                        onEvent = { event ->
                            if (event is SettingsEvent.SpeechEnhancementModelChanged) {
                                modelChoices += event.value
                                settings = settings.copy(speechEnhancementModel = event.value)
                            }
                        },
                        onBack = {},
                        onLicenses = {},
                        onPrivacy = {},
                        onOpenDiagnosticConsole = {},
                    )
                }
            }
        }
        val modelRow = hasText("Noise cancellation model") and hasClickAction()
        compose.onNode(hasScrollAction()).performScrollToNode(modelRow)
        compose.onNode(modelRow).assert(hasText("Nira", substring = true)).assertIsDisplayed()
        if (!nativeSupportsNira) {
            compose.onNode(modelRow).assert(
                hasText("Nira requires Android 10 or later on an ARM64 device.", substring = true),
            )
        }
        compose.onNode(modelRow).performClick()
        val niraOption = compose.onNode(isSelectable() and hasText("Nira"))
        niraOption.performScrollTo().assertIsSelected()
        if (nativeSupportsNira) niraOption.assertIsEnabled() else niraOption.assertIsNotEnabled()
        compose.runOnIdle {
            assertTrue(modelChoices.isEmpty())
            assertEquals(SpeechEnhancementModel.Nira, settings.speechEnhancementModel)
        }
        compose.onNode(isSelectable() and hasText("GTCRN"))
            .performScrollTo().assertIsNotSelected().assertIsEnabled().performClick()
        compose.onNode(modelRow).assert(hasText("GTCRN")).assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(listOf(SpeechEnhancementModel.Gtcrn), modelChoices)
            assertEquals(SpeechEnhancementModel.Gtcrn, settings.speechEnhancementModel)
        }
        compose.onNode(modelRow).performClick()
        compose.onNode(isSelectable() and hasText("GTCRN")).assertIsSelected()
        compose.onNode(isSelectable() and hasText("Nira")).assertIsNotSelected()
    }

    private fun themeStored(theme: ThemePreference): Boolean = runBlocking {
        SettingsRepository(compose.activity).settings.first().theme == theme
    }

    private fun settingsStored(predicate: (AppSettings) -> Boolean): Boolean = runBlocking {
        predicate(SettingsRepository(compose.activity).settings.first())
    }

    private fun assertInline(label: SemanticsNodeInteraction, trailing: SemanticsNodeInteraction) {
        val name = label.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val badge = trailing.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(badge.top < name.bottom && badge.bottom > name.top)
        assertTrue(badge.left >= name.right)
    }

    private fun capture(name: String, dialog: Boolean = false) {
        compose.waitForIdle()
        val node = if (dialog) compose.onNode(isDialog()) else compose.onRoot()
        val bitmap = node.captureToImage().asAndroidBitmap()
        val directory = File(compose.activity.getExternalFilesDir(null), "ui-recovery").apply { mkdirs() }
        File(directory, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
