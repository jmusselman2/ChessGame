package com.jmussel.chessgame.app

import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.jmussel.chessgame.core.chess.Square
import com.jmussel.chessgame.navigation.AppNavigation
import com.jmussel.chessgame.navigation.Destination
import com.jmussel.chessgame.ui.board.CAPTURED_BOTTOM_TAG
import com.jmussel.chessgame.ui.board.CAPTURED_TOP_TAG
import com.jmussel.chessgame.ui.board.CHESS_BOARD_TAG
import com.jmussel.chessgame.ui.board.InViewport
import com.jmussel.chessgame.ui.board.VIEWPORT_TAG
import com.jmussel.chessgame.ui.board.Viewport
import com.jmussel.chessgame.ui.board.boundsOf
import com.jmussel.chessgame.ui.board.keepScreenOn
import com.jmussel.chessgame.ui.board.pixelsPerDp
import com.jmussel.chessgame.ui.board.squareTag
import com.jmussel.chessgame.ui.settings.SettingsSections
import com.jmussel.chessgame.ui.theme.ChessGameTheme
import com.jmussel.chessgame.ui.theme.ThemeBackground
import com.jmussel.chessgame.ui.theme.ThemeFrameLayer
import com.jmussel.chessgame.ui.theme.ThemePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * The sample game in Settings and the compact theme options (`M23.22`, `D116`). Not run by CI:
 * see `docs/DEVELOPMENT.md`.
 */
class ThemePreviewUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun keepTheScreenOn() = keepScreenOn(composeRule.activity)

    private val settings = AppNavigation(listOf(Destination.Dashboard)).open(Destination.Settings)

    /**
     * Settings as the app draws it, less the scaffold: a forced window is already what is left after
     * the system bars, and the scaffold would take the device's own out of it again.
     */
    @Composable
    private fun App(
        preset: ThemePreset,
        onChoose: (ThemePreset) -> Unit = {},
    ) {
        ChessGameTheme(preset = preset) {
            ThemeBackground {
                ThemeFrameLayer { ChessApp(navigation = settings, theme = preset, onChooseTheme = onChoose) }
            }
        }
    }

    @Test
    fun thePreviewSitsUnderAppearanceAsOnePictureWithOneDescription() {
        composeRule.setContent { InViewport(PIXEL_7_PORTRAIT, 1f) { App(ThemePreset.MARBLE_BASALT) } }
        // The merged tree is what a screen reader is given; the unmerged one still lists cleared children.
        val preview = composeRule.onNodeWithTag(SettingsSections.PREVIEW_TAG)
        preview.assertIsDisplayed()
        val node = preview.fetchSemanticsNode()

        assertTrue(
            "under Appearance",
            node.boundsInRoot.top >=
                composeRule
                    .onNodeWithText(SettingsSections.APPEARANCE)
                    .fetchSemanticsNode()
                    .boundsInRoot.bottom,
        )
        assertEquals(listOf("Sample game in Marble & Basalt"), node.config[SemanticsProperties.ContentDescription])
        assertTrue("no click action", SemanticsActions.OnClick !in node.config)
        preview.onChildren().assertCountEquals(0)
        listOf(CHESS_BOARD_TAG, CAPTURED_TOP_TAG, CAPTURED_BOTTOM_TAG, squareTag(Square.parse("e1"))).forEach { tag ->
            composeRule.onNodeWithTag(tag).assertDoesNotExist()
        }
        // A stock Pixel 7's board: 38 dp a square.
        assertEquals(304f, node.size.width / composeRule.pixelsPerDp(PIXEL_7_PORTRAIT), 1f)
    }

    @Test
    fun theChosenThemeIsSelectedAndNoOptionDrawsARadioCircle() {
        var preset by mutableStateOf(ThemePreset.CLASSIC)
        composeRule.setContent { InViewport(PIXEL_7_PORTRAIT, 1f) { App(preset) { preset = it } } }

        composeRule.onNodeWithTag(SettingsSections.themeTag(ThemePreset.STAINED_GLASS)).performScrollTo().performClick()
        composeRule.waitForIdle()

        val perDp = composeRule.pixelsPerDp(PIXEL_7_PORTRAIT)
        ThemePreset.AVAILABLE.forEach { option ->
            val node = composeRule.onNodeWithTag(SettingsSections.themeTag(option)).performScrollTo()
            if (option == ThemePreset.STAINED_GLASS) node.assertIsSelected() else node.assertIsNotSelected()
            // The picture starts at the card's padding, so nothing, a circle included, is before it.
            val picture =
                composeRule.onNodeWithTag(SettingsSections.pictureTag(option), useUnmergedTree = true).fetchSemanticsNode()
            assertEquals(option.title, 10f, (picture.positionInRoot.x - node.fetchSemanticsNode().positionInRoot.x) / perDp, 1f)
        }
    }

    @Test
    fun whereThePreviewStaysPutAWholeRowOfOptionsShowsWithoutScrolling() {
        var viewport by mutableStateOf(PIXEL_7_PORTRAIT)
        var fontScale by mutableStateOf(1f)
        composeRule.setContent { InViewport(viewport, fontScale) { App(ThemePreset.CLASSIC) } }

        val cases =
            listOf(
                PIXEL_7_PORTRAIT to 1f,
                PIXEL_7_PORTRAIT to 1.3f,
                Viewport("Pixel 7 at owner's size, portrait", 485.dp, 1006.dp) to 1f,
                FIRE_PORTRAIT to 1f,
                FIRE_PORTRAIT to 1.3f,
                FIRE_LANDSCAPE to 1f,
                FIRE_LANDSCAPE to 2f,
                PIXEL_7_LANDSCAPE to 1f,
                STOCK_LANDSCAPE to 1f,
                STOCK_LANDSCAPE to 2f,
            )
        cases.forEach { (window, scale) ->
            composeRule.runOnIdle {
                viewport = window
                fontScale = scale
            }
            composeRule.waitForIdle()
            val pinned = composeRule.onAllNodesWithTag(SettingsSections.SCROLLING_TAG).fetchSemanticsNodes()
            assertEquals("$window at $scale: the preview stays put", 1, pinned.size)
            val scrolling = pinned.single().boundsInRoot
            val preview = composeRule.onNodeWithTag(SettingsSections.PREVIEW_TAG).assertIsDisplayed().fetchSemanticsNode()
            val first = composeRule.onNodeWithTag(SettingsSections.themeTag(ThemePreset.CLASSIC)).fetchSemanticsNode()

            assertEquals("$window at $scale: the preview is whole", preview.size.height.toFloat(), preview.boundsInRoot.height, 1f)
            assertEquals("$window at $scale: a whole row shows", first.size.height.toFloat(), first.boundsInRoot.height, 1f)
            assertTrue("$window at $scale", first.boundsInRoot.bottom <= scrolling.bottom + 1)
        }
    }

    @Test
    fun everyOptionAndSwitchCanBeReachedInEveryShapeOfWindow() {
        var viewport by mutableStateOf(PIXEL_7_PORTRAIT)
        var fontScale by mutableStateOf(1f)
        composeRule.setContent { InViewport(viewport, fontScale) { App(ThemePreset.CLOCKWORK_KINGDOM) } }

        val windows =
            listOf(
                PIXEL_7_PORTRAIT,
                FIRE_PORTRAIT,
                PIXEL_7_LANDSCAPE,
                STOCK_LANDSCAPE,
                Viewport("small phone portrait", 360.dp, 640.dp),
                // Too short for two panes: one page.
                Viewport("split screen", 616.dp, 320.dp),
            )
        listOf(1f, 2f).forEach { scale ->
            windows.forEach { window ->
                composeRule.runOnIdle {
                    viewport = window
                    fontScale = scale
                }
                composeRule.waitForIdle()
                val outer = composeRule.boundsOf(VIEWPORT_TAG)
                val tags =
                    ThemePreset.AVAILABLE.map { SettingsSections.themeTag(it) } +
                        listOf(SettingsSections.SOUND, SettingsSections.HAPTICS).map { SettingsSections.switchTag(it) }
                tags.forEach { tag ->
                    val node =
                        composeRule
                            .onNodeWithTag(tag)
                            .performScrollTo()
                            .assertIsDisplayed()
                            .fetchSemanticsNode()
                    assertTrue("$window at $scale: $tag is cut off", node.boundsInRoot.bottom <= outer.bottom + 1)
                    assertEquals("$window at $scale: $tag", node.size.height.toFloat(), node.boundsInRoot.height, 1f)
                }
            }
        }
    }

    @Test
    fun thePreviewChangesWithTheTheme() {
        // Reading pixels needs PixelCopy, from API 26: the Pixel 7 runs this, the Fire HD 8 skips it.
        assumeTrue("PixelCopy needs API 26", Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
        var preset by mutableStateOf(ThemePreset.CLASSIC)
        composeRule.setContent { InViewport(PIXEL_7_PORTRAIT, 1f) { App(preset) } }

        val drawn =
            ThemePreset.AVAILABLE.map { theme ->
                composeRule.runOnIdle { preset = theme }
                composeRule.waitForIdle()
                val pixels =
                    composeRule
                        .onNodeWithTag(SettingsSections.PREVIEW_TAG)
                        .captureToImage()
                        .toPixelMap()
                (0 until pixels.height step 4).flatMap { y -> (0 until pixels.width step 4).map { x -> pixels[x, y] } }
            }

        assertEquals("each theme draws its own preview", drawn.size, drawn.toSet().size)
    }

    private companion object {
        val PIXEL_7_PORTRAIT = Viewport("Pixel 7 stock portrait", 411.dp, 842.dp)
        val FIRE_PORTRAIT = Viewport("Fire HD 8 portrait", 601.dp, 890.dp)
        val FIRE_LANDSCAPE = Viewport("Fire HD 8 landscape", 962.dp, 553.dp)
        val PIXEL_7_LANDSCAPE = Viewport("Pixel 7 at owner's size, landscape", 969.dp, 457.dp)
        val STOCK_LANDSCAPE = Viewport("Pixel 7 stock landscape, 3-button", 866.dp, 383.dp)
    }
}
