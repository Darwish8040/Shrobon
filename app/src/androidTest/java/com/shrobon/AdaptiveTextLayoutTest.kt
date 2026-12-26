package com.shrobon

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.shrobon.data.AppSettings
import com.shrobon.data.LanguagePreference
import com.shrobon.data.TextSizePreference
import com.shrobon.data.ThemePreference
import com.shrobon.ui.HomeScreen
import com.shrobon.ui.LocalizedAppContent
import com.shrobon.ui.components.ShrobonLabelValue
import com.shrobon.ui.theme.ShrobonTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class AdaptiveTextLayoutTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun labelAndValueStackWithoutClippingAtLargeTextInBothDirections() {
        var direction by mutableStateOf(LayoutDirection.Ltr)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, 2f),
                LocalLayoutDirection provides direction,
            ) {
                ShrobonTheme {
                    Box(Modifier.width(280.dp)) {
                        ShrobonLabelValue(
                            title = "Noise reduction preference", value = "100%",
                            titleStyle = MaterialTheme.typography.bodyLarge,
                            valueStyle = MaterialTheme.typography.titleSmall,
                            titleColor = MaterialTheme.colorScheme.onSurface,
                            valueColor = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
        for (layoutDirection in listOf(LayoutDirection.Ltr, LayoutDirection.Rtl)) {
            compose.runOnIdle { direction = layoutDirection }
            val title = compose.onNodeWithText("Noise reduction preference")
            val value = compose.onNodeWithText("100%")
            title.assertIsDisplayed()
            value.assertIsDisplayed()
            assertTrue(value.fetchSemanticsNode().boundsInRoot.top >= title.fetchSemanticsNode().boundsInRoot.bottom)
            for (node in listOf(title, value)) {
                val layouts = mutableListOf<TextLayoutResult>()
                node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                assertTrue(layouts.isNotEmpty())
                assertTextFits(layouts)
            }
        }
    }

    @Test
    fun largeHearingControlFitsCompactScreen() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                LocalizedAppContent(LanguagePreference.EnglishUS, TextSizePreference.Normal) {
                    ShrobonTheme {
                        Box(Modifier.width(320.dp).testTag("compact-home")) {
                            HomeScreen(settings = AppSettings(theme = ThemePreference.Light))
                        }
                    }
                }
            }
        }
        val container = compose.onNodeWithTag("compact-home").fetchSemanticsNode().boundsInRoot
        val control = compose.onNodeWithContentDescription("Hearing assistance")
        control.assertIsDisplayed()
        val bounds = control.fetchSemanticsNode().boundsInRoot
        assertTrue(bounds.left >= container.left && bounds.right <= container.right)
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val directory = File(compose.activity.getExternalFilesDir(null), "ui-recovery").apply { mkdirs() }
        File(directory, "home-compact-200.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        for (text in listOf("Hearing is off", "Tap to start")) {
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(text, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertTrue(layouts.isNotEmpty())
            assertTextFits(layouts)
        }
    }

    private fun assertTextFits(layouts: List<TextLayoutResult>) {
        for (layout in layouts) {
            assertTrue("Text height: ${layout.layoutInput.text}", !layout.didOverflowHeight)
            for (line in 0 until layout.lineCount) {
                val lineWidth = layout.getLineRight(line) - layout.getLineLeft(line)
                assertTrue("Text width: ${layout.layoutInput.text}, $lineWidth > ${layout.size.width}", lineWidth <= layout.size.width + 1f)
                assertTrue("Truncated text: ${layout.layoutInput.text}", !layout.isLineEllipsized(line))
            }
        }
    }
}
