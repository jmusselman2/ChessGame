package com.jmussel.chessgame.ui.board

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.jmussel.chessgame.core.chess.ChessGame
import com.jmussel.chessgame.core.chess.ChessRules
import com.jmussel.chessgame.core.chess.Move
import com.jmussel.chessgame.core.chess.Square
import com.jmussel.chessgame.ui.theme.ChessGameTheme
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * A motion on the board (`M23.8`, `D112`): it runs and ends on its own, a screen reader hears the
 * new position from the start, a touch ends it at once without swallowing the touch, and newer
 * state ends it. With the device's animations off nothing moves; that is checked on the devices.
 * Not run by CI: see `docs/DEVELOPMENT.md`.
 */
class BoardMotionUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun keepTheScreenOn() = keepScreenOn(composeRule.activity)

    private val afterE4 = ChessRules.applyMove(ChessGame.newGame(), Move.of("e2", "e4"))

    private fun motionLayer() = composeRule.onNodeWithTag(BOARD_MOTION_TAG, useUnmergedTree = true)

    @Test
    fun aMotionRunsThenEndsAndTheSquaresSayTheNewPositionThroughout() {
        composeRule.mainClock.autoAdvance = false
        val motion = BoardMotions.between(ChessGame.newGame(), afterE4)!!
        composeRule.setContent {
            ChessGameTheme { ChessBoard(board = afterE4.state.board, side = GameLayoutSpec.MIN_BOARD, motion = motion) }
        }

        composeRule.mainClock.advanceTimeBy(80)
        motionLayer().assertExists()
        assertEquals(
            "the pawn is already on e4 for a screen reader",
            listOf("e4, White pawn"),
            composeRule.onNodeWithTag(squareTag(Square.parse("e4"))).fetchSemanticsNode().config[SemanticsProperties.ContentDescription],
        )

        composeRule.mainClock.advanceTimeBy(400)
        motionLayer().assertDoesNotExist()
    }

    @Test
    fun aTapEndsTheMotionAtOnceAndStillReachesItsSquare() {
        composeRule.mainClock.autoAdvance = false
        val tapped = mutableListOf<Square>()
        val motion = BoardMotions.between(ChessGame.newGame(), afterE4)!!
        composeRule.setContent {
            ChessGameTheme {
                ChessBoard(board = afterE4.state.board, side = GameLayoutSpec.MIN_BOARD, motion = motion, onSquareClick = { tapped += it })
            }
        }
        composeRule.mainClock.advanceTimeBy(40)
        motionLayer().assertExists()

        composeRule.onNodeWithTag(squareTag(Square.parse("g1"))).performClick()
        composeRule.mainClock.advanceTimeByFrame()

        motionLayer().assertDoesNotExist()
        assertEquals(listOf(Square.parse("g1")), tapped)
    }

    @Test
    fun newerStateEndsTheMotionAndShowsTheLatestBoard() {
        composeRule.mainClock.autoAdvance = false
        val afterE5 = ChessRules.applyMove(afterE4, Move.of("e7", "e5"))
        var board by mutableStateOf(afterE4.state.board)
        val motion = BoardMotions.between(ChessGame.newGame(), afterE4)!!
        composeRule.setContent {
            ChessGameTheme { ChessBoard(board = board, side = GameLayoutSpec.MIN_BOARD, motion = motion) }
        }
        composeRule.mainClock.advanceTimeBy(40)
        motionLayer().assertExists()

        composeRule.runOnIdle { board = afterE5.state.board }
        composeRule.mainClock.advanceTimeByFrame()

        motionLayer().assertDoesNotExist()
    }

    @Test
    fun aDragEndsTheMotionAtOnce() {
        composeRule.mainClock.autoAdvance = false
        var touched = 0
        val motion = BoardMotions.between(ChessGame.newGame(), afterE4)!!
        composeRule.setContent {
            ChessGameTheme {
                ChessBoard(
                    board = afterE4.state.board,
                    side = GameLayoutSpec.MIN_BOARD,
                    motion = motion,
                    onSquareClick = {},
                    onTouch = { touched++ },
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(40)
        motionLayer().assertExists()

        composeRule.onNodeWithTag(squareTag(Square.parse("g8"))).performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeByFrame()

        motionLayer().assertDoesNotExist()
        assertEquals(1, touched)
        composeRule.onNodeWithTag(squareTag(Square.parse("g8"))).performTouchInput { up() }
    }

    @Test
    fun aNewMotionIsDrawnAtItsStartFromTheFirstFrame() {
        // The frame that first shows the new board already holds the moving piece back.
        composeRule.mainClock.autoAdvance = false
        var board by mutableStateOf(ChessGame.newGame().state.board)
        var motion by mutableStateOf<BoardMotion?>(null)
        composeRule.setContent {
            ChessGameTheme { ChessBoard(board = board, side = GameLayoutSpec.MIN_BOARD, motion = motion) }
        }
        composeRule.mainClock.advanceTimeByFrame()
        motionLayer().assertDoesNotExist()

        composeRule.runOnUiThread {
            motion = BoardMotions.between(ChessGame.newGame(), afterE4)
            board = afterE4.state.board
        }
        composeRule.mainClock.advanceTimeByFrame()

        motionLayer().assertExists()
    }

    @Test
    fun aBoardWithNoMotionNeverMoves() {
        // Review, and every board opened or refreshed, passes no motion.
        composeRule.setContent { ChessGameTheme { ChessBoard(board = afterE4.state.board, side = GameLayoutSpec.MIN_BOARD) } }
        motionLayer().assertDoesNotExist()
    }
}
