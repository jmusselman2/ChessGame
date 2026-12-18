package com.jmussel.chessgame.app

import androidx.activity.ComponentActivity
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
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
 * What no theme may change (`M23.6`, `D108`): that text can be read, what the board says to a
 * screen reader, its marks and its size. Not run by CI: see `docs/DEVELOPMENT.md`.
 */
class ThemeUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun keepTheScreenOn() = keepScreenOn(composeRule.activity)

    /** The app as `MainActivity` draws it, in [preset], at [navigation]. */
    @Composable
    private fun App(
        preset: ThemePreset,
        navigation: AppNavigation,
    ) {
        ChessGameTheme(preset = preset) {
            ThemedShell { ChessApp(navigation = navigation) }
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
            ThemePreset.entries.map { theme ->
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
