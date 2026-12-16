package com.jmussel.chessgame.ui.board

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.jmussel.chessgame.core.chess.Square
import com.jmussel.chessgame.ui.theme.ChessGameTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Fresh rendered-screen coverage for the independent M5 re-evaluation. */
class M5IndependentUiReevaluationTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun aCompleteGameCanBePlayedThroughRenderedBoardTapsAndThenLocks() {
        composeRule.setContent { ChessGameTheme { LocalGameScreen() } }

        assertTrue(composeRule.onAllNodes(hasClickAction()).fetchSemanticsNodes().size >= Square.COUNT)

        tap("f2")
        tap("f3")
        composeRule.onNodeWithText("Black to move").assertExists()
        composeRule.onNodeWithText("1. f3").assertExists()

        tap("e7")
        tap("e5")
        tap("g2")
        tap("g4")
        tap("d8")
        tap("h4")

        composeRule.onNodeWithText("Black won by checkmate").assertExists()
        composeRule.onNodeWithText("2. g4 Qh4#").assertExists()
        composeRule.onNodeWithText("Undo", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Resign as White").assertDoesNotExist()
        composeRule.onNodeWithText("Resign as Black").assertDoesNotExist()

        // A terminal board offers no taps at all since `M23.3`, and a touch on it still leaves the
        // final position and history unchanged.
        val squares = Square.ALL.map { hasTestTag(squareTag(it)) }.reduce { either, next -> either or next }
        composeRule.onAllNodes(squares and hasClickAction()).assertCountEquals(0)
        composeRule.onNodeWithTag(squareTag(Square.parse("e2"))).performClick()
        composeRule.onNodeWithText("Black won by checkmate").assertExists()
        composeRule.onNodeWithText("2. g4 Qh4#").assertExists()
    }

    /** Taps [name] on the local board, which always has White at the bottom (`D087`). */
    private fun tap(name: String) {
        val square = Square.parse(name)
        val row = 7 - square.rank
        val column = square.file

        composeRule.onAllNodes(hasClickAction())[row * Square.FILES + column].performClick()
    }
}
