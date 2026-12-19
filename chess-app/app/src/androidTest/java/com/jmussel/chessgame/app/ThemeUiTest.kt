package com.jmussel.chessgame.app

import androidx.activity.ComponentActivity
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.jmussel.chessgame.core.chess.Square
import com.jmussel.chessgame.core.chess.StandardPosition
import com.jmussel.chessgame.navigation.AppNavigation
import com.jmussel.chessgame.navigation.Destination
import com.jmussel.chessgame.ui.board.CHESS_BOARD_TAG
import com.jmussel.chessgame.ui.board.ChessBoard
import com.jmussel.chessgame.ui.board.GameLayoutSpec
import com.jmussel.chessgame.ui.board.InViewport
import com.jmussel.chessgame.ui.board.PIECE_GLYPH_TAG
import com.jmussel.chessgame.ui.board.VIEWPORT_TAG
import com.jmussel.chessgame.ui.board.Viewport
import com.jmussel.chessgame.ui.board.keepScreenOn
import com.jmussel.chessgame.ui.board.squareTag
import com.jmussel.chessgame.ui.settings.SettingsSections
import com.jmussel.chessgame.ui.theme.ChessGameTheme
import com.jmussel.chessgame.ui.theme.THEME_FRAME_TAG
import com.jmussel.chessgame.ui.theme.ThemeBackground
import com.jmussel.chessgame.ui.theme.ThemeFrameLayer
import com.jmussel.chessgame.ui.theme.ThemePreset
import com.jmussel.chessgame.ui.theme.ThemedShell
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Themes (`M23.6`, `D108`): choosing one in Settings, which rethemes Settings at once, the
 * responsive selector, and what no theme may change: what the board says to a screen reader,
 * its marks, and the touches that reach the controls. Not run by CI: see `docs/DEVELOPMENT.md`.
 */
class ThemeUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun keepTheScreenOn() = keepScreenOn(composeRule.activity)

    private val settings = AppNavigation(listOf(Destination.Dashboard)).open(Destination.Settings)

    /** The app as `MainActivity` draws it, in [preset], at [navigation]. */
    @Composable
    private fun App(
        preset: ThemePreset,
        navigation: AppNavigation = settings,
        onChoose: (ThemePreset) -> Unit = {},
        onBack: () -> Unit = {},
    ) {
        ChessGameTheme(preset = preset) {
            ThemedShell {
                ChessApp(navigation = navigation, theme = preset, onChooseTheme = onChoose, onBack = onBack)
            }
        }
    }

    @Test
    fun settingsOffersAllSixThemesInOrderWithClassicChosen() {
        composeRule.setContent { App(ThemePreset.CLASSIC) }

        val options =
            ThemePreset.entries.map { preset ->
                preset to composeRule.onNodeWithTag(SettingsSections.themeTag(preset)).fetchSemanticsNode()
            }
        // In reading order, row by row, as `D108` lists them.
        assertEquals(
            ThemePreset.entries,
            options
                .sortedWith(
                    compareBy({
                        it.second.positionInRoot.y
                            .toInt()
                    }, { it.second.positionInRoot.x }),
                ).map { it.first },
        )
        ThemePreset.entries.forEach { preset ->
            val node = composeRule.onNodeWithTag(SettingsSections.themeTag(preset))
            if (preset == ThemePreset.CLASSIC) node.assertIsSelected() else node.assertIsNotSelected()
            // Each option is one radio choice, named by its title alone.
            assertEquals(preset.title, node.fetchSemanticsNode().config[SemanticsProperties.Text].joinToString(""))
        }
    }

    @Test
    fun textInTheShellTakesTheSchemesColourInEveryTheme() {
        // On a preset's transparent scaffold, text once fell back to black: unreadable on Neon
        // Hologram, Stained Glass and Clockwork Kingdom.
        var preset by mutableStateOf(ThemePreset.CLASSIC)
        var expected: Color? = null
        var seen: Color? = null
        composeRule.setContent {
            ChessGameTheme(preset = preset) {
                expected = MaterialTheme.colorScheme.onBackground
                ThemedShell { seen = LocalContentColor.current }
            }
        }

        ThemePreset.entries.forEach { theme ->
            composeRule.runOnIdle { preset = theme }
            composeRule.waitForIdle()
            composeRule.runOnIdle { assertEquals(theme.title, expected, seen) }
        }
    }

    @Test
    fun choosingAThemeAppliesItAtOnceToSettingsItself() {
        var preset by mutableStateOf(ThemePreset.CLASSIC)
        composeRule.setContent { App(preset, onChoose = { preset = it }) }
        composeRule.onNodeWithTag(THEME_FRAME_TAG).assertDoesNotExist()

        composeRule.onNodeWithTag(SettingsSections.themeTag(ThemePreset.MARBLE_BASALT)).performClick()

        composeRule.runOnIdle { assertEquals(ThemePreset.MARBLE_BASALT, preset) }
        composeRule.onNodeWithTag(SettingsSections.themeTag(ThemePreset.MARBLE_BASALT)).assertIsSelected()
        composeRule.onNodeWithTag(THEME_FRAME_TAG).assertExists()
        // Nothing to save or apply.
        composeRule.onNodeWithText("Save", ignoreCase = true).assertDoesNotExist()
        composeRule.onNodeWithText("Apply", ignoreCase = true).assertDoesNotExist()

        composeRule.onNodeWithTag(SettingsSections.themeTag(ThemePreset.CLASSIC)).performClick()
        composeRule.onNodeWithTag(THEME_FRAME_TAG).assertDoesNotExist()
    }

    @Test
    fun theOptionsAreTwoColumnsAtEveryWidthAndOneAboveLargeText() {
        var viewport by mutableStateOf(Viewport("Pixel 7 stock portrait", 411.dp, 842.dp))
        var fontScale by mutableStateOf(1f)
        composeRule.setContent { InViewport(viewport, fontScale) { App(ThemePreset.CLASSIC) } }
        val bounds = { preset: ThemePreset ->
            composeRule
                .onNodeWithTag(SettingsSections.themeTag(preset))
                .performScrollTo()
                .fetchSemanticsNode()
                .let {
                    androidx.compose.ui.geometry
                        .Rect(it.positionInRoot, it.size.toSize())
                }
        }
        val windows =
            listOf(
                Viewport("Pixel 7 stock portrait", 411.dp, 842.dp),
                Viewport("Fire HD 8 portrait", 601.dp, 890.dp),
                Viewport("Fire HD 8 landscape", 962.dp, 553.dp),
            )

        listOf(1f, 1.3f, 2f).forEach { scale ->
            windows.forEach { window ->
                composeRule.runOnIdle {
                    viewport = window
                    fontScale = scale
                }
                composeRule.waitForIdle()
                // Classic and Neon Hologram, first and second in `D108`'s order.
                val classic = bounds(ThemePreset.CLASSIC)
                val neon = bounds(ThemePreset.NEON_HOLOGRAM)
                if (scale <= 1.3f) {
                    assertEquals("$window at $scale: side by side", classic.top, neon.top, 1f)
                    assertTrue("$window at $scale", neon.left >= classic.right)
                } else {
                    assertEquals("$window at $scale: one column", classic.left, neon.left, 1f)
                    assertTrue("$window at $scale", neon.top >= classic.bottom)
                }
            }
        }
    }

    @Test
    fun largeTextNeverWrapsAThemeNameAndEveryOptionStillSaysItWhole() {
        var shown by mutableStateOf(Viewport("small phone portrait", 360.dp, 640.dp))
        var preset by mutableStateOf(ThemePreset.MARBLE_BASALT)
        composeRule.setContent { InViewport(shown, 2f) { App(preset) } }
        listOf(Viewport("small phone portrait", 360.dp, 640.dp), Viewport("Fire HD 8 portrait", 601.dp, 890.dp)).forEach { viewport ->
            composeRule.runOnIdle { shown = viewport }
            composeRule.waitForIdle()
            ThemePreset.AVAILABLE.forEach { option ->
                val node = composeRule.onNodeWithTag(SettingsSections.themeTag(option)).performScrollTo()
                // A drawn name may end in "…" (`D116`); what is read out is never cut.
                assertEquals(
                    option.title,
                    node.fetchSemanticsNode().config[SemanticsProperties.Text].joinToString(""),
                )
                val layouts = mutableListOf<TextLayoutResult>()
                composeRule
                    .onNodeWithText(option.title, useUnmergedTree = true)
                    .fetchSemanticsNode()
                    .config
                    .getOrNull(SemanticsActions.GetTextLayoutResult)
                    ?.action
                    ?.invoke(layouts)
                val layout = layouts.single()
                assertEquals("$viewport: ${option.title} wraps", 1, layout.lineCount)
                assertTrue("$viewport: ${option.title} is clipped in height", layout.size.height >= layout.getLineBottom(0) - 1)
            }
        }
        composeRule.runOnIdle { preset = ThemePreset.CLASSIC }
    }

    @Test
    fun everyThemeSaysTheSameAboutEverySquareAndAddsNothingToRead() {
        var preset by mutableStateOf(ThemePreset.CLASSIC)
        composeRule.setContent {
            ChessGameTheme(preset = preset) {
                ThemeBackground {
                    ThemeFrameLayer {
                        ChessBoard(
                            board = StandardPosition.BOARD,
                            side = GameLayoutSpec.MIN_BOARD,
                            selectedSquare = Square.parse("g1"),
                            legalDestinations = setOf(Square.parse("f3"), Square.parse("h3")),
                            lastMove = setOf(Square.parse("e2"), Square.parse("e4")),
                            checkedKing = Square.parse("e8"),
                            faceToFace = true,
                            onSquareClick = {},
                        )
                    }
                }
            }
        }

        val said =
            ThemePreset.AVAILABLE.map { theme ->
                composeRule.runOnIdle { preset = theme }
                composeRule.waitForIdle()
                // A piece's picture, like a glyph, has no words of its own.
                composeRule.onAllNodesWithTag(PIECE_GLYPH_TAG, useUnmergedTree = true).fetchSemanticsNodes().forEach { node ->
                    assertTrue("$theme: a piece has words", node.config.getOrNull(SemanticsProperties.ContentDescription).isNullOrEmpty())
                    assertTrue("$theme: a piece has text", node.config.getOrNull(SemanticsProperties.Text).isNullOrEmpty())
                }
                // A frame has nothing to say and nothing to tap.
                composeRule.onAllNodesWithTag(THEME_FRAME_TAG, useUnmergedTree = true).fetchSemanticsNodes().forEach { node ->
                    assertTrue(node.config.getOrNull(SemanticsProperties.ContentDescription).isNullOrEmpty())
                    assertFalse(node.config.contains(SemanticsActions.OnClick))
                }
                Square.ALL.map { square ->
                    val node = composeRule.onNodeWithTag(squareTag(square)).fetchSemanticsNode()
                    Triple(
                        square,
                        node.config.getOrNull(SemanticsProperties.ContentDescription),
                        node.config.getOrNull(SemanticsProperties.StateDescription),
                    )
                }
            }
        assertEquals("every theme reads the board the same", said.first(), said.last())
        assertTrue(said.first().any { it.third != null })
    }

    @Test
    fun theFrameNeverTakesATouchMeantForWhatIsInFrontOfIt() {
        var backs = 0
        composeRule.setContent { App(ThemePreset.MARBLE_BASALT, onBack = { backs++ }) }

        // Back's left edge is over the left column.
        composeRule.onNodeWithText("Back").performTouchInput { click(Offset(2f, height / 2f)) }

        composeRule.runOnIdle { assertEquals(1, backs) }
    }

    @Test
    fun theFrameStopsWhereTheBoardUsesTheWholeWidth() {
        // A stock Pixel 7 drops a one-column board's side margins (`D073`); the frame must not
        // be drawn behind the board or its captured rows there, and the board keeps its size.
        composeRule.setContent {
            InViewport(Viewport("Pixel 7 stock portrait", 411.dp, 914.dp), 1f) {
                App(ThemePreset.MARBLE_BASALT, navigation = AppNavigation(listOf(Destination.LocalGame)))
            }
        }
        val board = composeRule.onNodeWithTag(CHESS_BOARD_TAG).fetchSemanticsNode()
        val viewport = composeRule.onNodeWithTag(VIEWPORT_TAG).fetchSemanticsNode()
        assertEquals("the board is as wide as the window", viewport.size.width.toFloat(), board.size.width.toFloat(), 2f)
        assertEquals(
            "the board keeps the size it has without a frame",
            GameLayoutSpec.forWindow(411.dp, 914.dp, captureRows = true).boardSide.value,
            // In the window's own dp: a forced size larger than the device's scales its density.
            board.size.width * 411f / viewport.size.width,
            1f,
        )
    }
}
