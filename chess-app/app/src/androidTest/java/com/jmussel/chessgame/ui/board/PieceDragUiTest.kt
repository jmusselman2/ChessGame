package com.jmussel.chessgame.ui.board

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.jmussel.chessgame.api.GameViewDto
import com.jmussel.chessgame.api.UserSummaryDto
import com.jmussel.chessgame.core.chess.Move
import com.jmussel.chessgame.core.chess.PieceType
import com.jmussel.chessgame.core.chess.Side
import com.jmussel.chessgame.core.chess.Square
import com.jmussel.chessgame.ui.game.GameSync
import com.jmussel.chessgame.ui.game.OnlineGameScreen
import com.jmussel.chessgame.ui.game.OnlineGameState
import com.jmussel.chessgame.ui.theme.ChessGameTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Dragging a piece to move it (`M22.12`, `D113`): picked up as soon as the finger moves, or by a
 * long press where the board scrolls, then dropped. A legal drop plays the move a tap would, an
 * illegal or cancelled one slides back and changes nothing, a promotion still asks first with
 * the piece on its new square, a swipe across the board scrolls a short screen without touching
 * the game, and an online drop waits, faded, for the server. Not run by CI: see
 * `docs/DEVELOPMENT.md`.
 */
class PieceDragUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var state by mutableStateOf(LocalGameUiState())

    @Before
    fun keepTheScreenOn() = keepScreenOn(composeRule.activity)

    private fun showLocalGame(
        initial: BoardUiState,
        viewport: Viewport = ONE_COLUMN_VIEWPORTS.first(),
    ) {
        state = LocalGameUiState(boardState = initial)
        composeRule.setContent {
            ChessGameTheme {
                InViewport(viewport, 1f) { LocalGameScreen(state = state, onStateChange = { state = it }, onBack = {}) }
            }
        }
    }

    private fun TouchInjectionScope.centreOf(square: String): Offset = squareCentre(Square.parse(square), Side.WHITE, width.toFloat())

    /**
     * Where the finger must be so the held piece's drawn centre lands on [square] (`D115`): the
     * finger sits the lift below that centre for a piece drawn upright, and above it for an
     * upside-down one.
     */
    private fun TouchInjectionScope.fingerAimedAt(
        square: String,
        upsideDown: Boolean,
    ): Offset = centreOf(square) - heldPieceCentre(Offset.Zero, width.toFloat() / Square.FILES, upsideDown)

    /** Whether [square] is outlined as the drop target right now (`D115`). */
    private fun dropTargetAt(square: String): Boolean =
        composeRule
            .onNodeWithTag(squareTag(Square.parse(square)), useUnmergedTree = true)
            .fetchSemanticsNode()
            .config
            .contains(DropTargetKey)

    /** Presses [from] past the long press, moves in steps to [to] and, unless [cancel], lets go there. */
    private fun dragOnBoard(
        from: String,
        to: String,
        cancel: Boolean = false,
        upsideDown: Boolean = false,
    ) {
        composeRule.onNodeWithTag(CHESS_BOARD_TAG).performTouchInput {
            val start = centreOf(from)
            val end = fingerAimedAt(to, upsideDown)
            down(start)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            (1..5).forEach { step -> moveTo(start + (end - start) * (step / 5f)) }
            if (cancel) cancel() else up()
        }
        composeRule.waitForIdle()
    }

    @Test
    fun aLegalDropPlaysTheMoveForEitherPlayerOfAFaceToFaceGame() {
        showLocalGame(BoardUiState.newGame())

        dragOnBoard("e2", "e4")
        composeRule.runOnIdle { assertEquals(Move.of("e2", "e4"), state.boardState.game.lastMove) }

        // Black's pieces are drawn upside down for the player opposite (`D087`); theirs drag too.
        dragOnBoard("e7", "e5", upsideDown = true)
        composeRule.runOnIdle {
            assertEquals(Move.of("e7", "e5"), state.boardState.game.lastMove)
            assertNull(state.boardState.selectedSquare)
        }
    }

    @Test
    fun anIllegalDropReturnsThePieceAndChangesNothing() {
        val initial = localMoves("g1")
        showLocalGame(initial)

        dragOnBoard("e2", "e5")
        composeRule.runOnIdle { assertEquals(initial, state.boardState) }

        dragOnBoard("e7", "e5", upsideDown = true)
        composeRule.runOnIdle { assertEquals("the other side's piece is not picked up", initial, state.boardState) }
    }

    @Test
    fun aCancelledDragOrOneLetGoWhereItStartedChangesNothing() {
        val initial = BoardUiState.newGame()
        showLocalGame(initial)

        dragOnBoard("e2", "e4", cancel = true)
        composeRule.runOnIdle { assertEquals(initial, state.boardState) }

        // Moved away and brought back: let go where it started, it changes nothing. (Held still
        // and let go, it is a tap, which selects: `D113` replaced the long press.)
        composeRule.onNodeWithTag(CHESS_BOARD_TAG).performTouchInput {
            val start = centreOf("e2")
            down(start)
            (1..5).forEach { step -> moveTo(start + (centreOf("e4") - start) * (step / 5f)) }
            (1..5).forEach { step -> moveTo(centreOf("e4") + (start - centreOf("e4")) * (step / 5f)) }
            up()
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertEquals("not even a selection, as a tap would make", initial, state.boardState) }
    }

    @Test
    fun aDragOntoTheLastRankAsksForThePromotionFirst() {
        // `1. h4 g5 2. hxg5 h6 3. gxh6 Bg7 4. hxg7 a6`: White's pawn on g7 takes on h8.
        val ready = localMoves("h2", "h4", "g7", "g5", "h4", "g5", "h7", "h6", "g5", "h6", "f8", "g7", "h6", "g7", "a7", "a6")
        showLocalGame(ready)

        dragOnBoard("g7", "h8")
        composeRule.runOnIdle {
            assertNotNull(state.boardState.pendingPromotion)
            assertEquals("nothing is played before the piece is chosen", ready.game, state.boardState.game)
        }

        composeRule.onNodeWithContentDescription("Knight").performClick()
        composeRule.runOnIdle { assertEquals(Move.of("g7", "h8", PieceType.KNIGHT), state.boardState.game.lastMove) }
    }

    @Test
    fun aSwipeStartingOnAPieceScrollsAShortScreenAndMakesNoMove() {
        val initial = BoardUiState.newGame()
        val short = SHORT_VIEWPORTS.first()
        assertTrue("$short scrolls", short.liveSpec.scrolls)
        showLocalGame(initial, short)
        val topBefore = composeRule.boundsOf(CHESS_BOARD_TAG).top

        composeRule.onNodeWithTag(CHESS_BOARD_TAG).performTouchInput {
            val start = centreOf("e2")
            swipe(start = start, end = start - Offset(0f, height * 0.6f), durationMillis = 200)
        }
        composeRule.waitForIdle()

        assertTrue("the screen scrolled", composeRule.boundsOf(CHESS_BOARD_TAG).top < topBefore)
        composeRule.runOnIdle { assertEquals("no move and no selection", initial, state.boardState) }
    }

    /** Presses [from] and moves at once, with no hold, to [to], then lets go there. */
    private fun quickDrag(
        from: String,
        to: String,
    ) {
        composeRule.onNodeWithTag(CHESS_BOARD_TAG).performTouchInput {
            val start = centreOf(from)
            val end = fingerAimedAt(to, upsideDown = false)
            down(start)
            (1..5).forEach { step -> moveTo(start + (end - start) * (step / 5f)) }
            up()
        }
    }

    private fun exists(tag: String): Boolean = composeRule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun aPieceIsPickedUpAsSoonAsTheFingerMovesWithNoHold() {
        showLocalGame(BoardUiState.newGame())

        composeRule.onNodeWithTag(CHESS_BOARD_TAG).performTouchInput {
            val start = centreOf("g1")
            down(start)
            moveTo(start + (centreOf("f3") - start) * 0.5f)
        }
        composeRule.waitForIdle()
        assertTrue("the piece is held, larger, above the finger", exists(HELD_PIECE_TAG))

        composeRule.onNodeWithTag(CHESS_BOARD_TAG).performTouchInput {
            moveTo(fingerAimedAt("f3", upsideDown = false))
            up()
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertEquals(Move.of("g1", "f3"), state.boardState.game.lastMove) }
        assertTrue(!exists(HELD_PIECE_TAG))
    }

    /** Where the held piece's centre is drawn, relative to the finger, partway from [from] to [to]. */
    private fun heldPieceOffsetFromFinger(
        from: String,
        to: String,
    ): Float {
        var finger = Offset.Zero
        composeRule.onNodeWithTag(CHESS_BOARD_TAG).performTouchInput {
            val start = centreOf(from)
            down(start)
            finger = start + (centreOf(to) - start) * 0.5f
            moveTo(finger)
        }
        composeRule.waitForIdle()
        val board = composeRule.onNodeWithTag(CHESS_BOARD_TAG).fetchSemanticsNode()
        val held = composeRule.onNodeWithTag(HELD_PIECE_TAG, useUnmergedTree = true).fetchSemanticsNode()
        val heldCentre = held.positionOnScreen.y + held.size.height / 2f
        composeRule.onNodeWithTag(CHESS_BOARD_TAG).performTouchInput { up() }
        composeRule.waitForIdle()
        return heldCentre - (board.positionOnScreen.y + finger.y)
    }

    @Test
    fun aHeldPieceRisesTowardsItsOwnPlayersFarSide() {
        showLocalGame(BoardUiState.newGame())

        assertTrue("White's piece is drawn above the finger", heldPieceOffsetFromFinger("e2", "e4") < 0f)
        // Black's pieces are upside down for the player opposite (`D087`): theirs rise downwards.
        assertTrue("Black's piece is drawn below the finger", heldPieceOffsetFromFinger("e7", "e5") > 0f)
    }

    @Test
    fun aDropLandsOnTheSquareUnderThePieceNotUnderTheFinger() {
        showLocalGame(BoardUiState.newGame())

        // The finger is over e3, but the pawn is drawn on e4: e4 is the target and where it lands (`D115`).
        composeRule.onNodeWithTag(CHESS_BOARD_TAG).performTouchInput {
            val start = centreOf("e2")
            down(start)
            moveTo(start + (centreOf("e3") - start) * 0.5f)
            moveTo(centreOf("e3"))
        }
        composeRule.waitForIdle()
        assertTrue("e4 is outlined as the target", dropTargetAt("e4"))
        assertTrue("e3, under the finger, is not", !dropTargetAt("e3"))

        composeRule.onNodeWithTag(CHESS_BOARD_TAG).performTouchInput { up() }
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertEquals(Move.of("e2", "e4"), state.boardState.game.lastMove) }
    }

    @Test
    fun anUpsideDownPieceDropsOnTheSquareBelowTheFinger() {
        showLocalGame(localMoves("e2", "e4"))

        // Black's pawn is drawn upside down, so it is lifted downwards: the finger over e6 puts its centre on e5 (`D115`, `D087`).
        composeRule.onNodeWithTag(CHESS_BOARD_TAG).performTouchInput {
            val start = centreOf("e7")
            down(start)
            moveTo(start + (centreOf("e6") - start) * 0.5f)
            moveTo(centreOf("e6"))
        }
        composeRule.waitForIdle()
        assertTrue("e5 is outlined as the target", dropTargetAt("e5"))
        assertTrue("e6, under the finger, is not", !dropTargetAt("e6"))

        composeRule.onNodeWithTag(CHESS_BOARD_TAG).performTouchInput { up() }
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertEquals(Move.of("e7", "e5"), state.boardState.game.lastMove) }
    }

    @Test
    fun aPieceLiftedOffTheBoardHasNoTargetAndSlidesBack() {
        val initial = BoardUiState.newGame()
        showLocalGame(initial)

        // The finger over e8 lifts the pawn's centre above the top edge, so there is nowhere to drop it.
        composeRule.onNodeWithTag(CHESS_BOARD_TAG).performTouchInput {
            val start = centreOf("e2")
            down(start)
            (1..5).forEach { step -> moveTo(start + (centreOf("e8") - start) * (step / 5f)) }
        }
        composeRule.waitForIdle()
        assertTrue("no square is outlined", listOf("e3", "e4", "e5", "e6", "e7", "e8").none { dropTargetAt(it) })

        composeRule.onNodeWithTag(CHESS_BOARD_TAG).performTouchInput { up() }
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertEquals("nothing moves", initial, state.boardState) }
    }

    @Test
    fun aPressThatMovesOnlyALittleIsStillATapAndHoldingStillPicksNothingUp() {
        showLocalGame(BoardUiState.newGame())

        composeRule.onNodeWithTag(CHESS_BOARD_TAG).performTouchInput {
            val start = centreOf("e2")
            down(start)
            moveTo(start + Offset(viewConfiguration.touchSlop / 3, 0f))
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
        }
        composeRule.waitForIdle()
        assertTrue("nothing is picked up", !exists(HELD_PIECE_TAG))

        composeRule.onNodeWithTag(CHESS_BOARD_TAG).performTouchInput { up() }
        composeRule.runOnIdle {
            assertEquals("a tap: the pawn is selected", Square.parse("e2"), state.boardState.selectedSquare)
            assertEquals("and nothing is played", 0, state.boardState.game.moves.size)
        }
    }

    @Test
    fun aShortScreenStillPicksAPieceUpByALongPress() {
        // Black's move, near the top of the board, so it is in sight before anything scrolls.
        showLocalGame(localMoves("e2", "e4"), SHORT_VIEWPORTS.first())

        dragOnBoard("e7", "e5", upsideDown = true)

        composeRule.runOnIdle { assertEquals(Move.of("e7", "e5"), state.boardState.game.lastMove) }
    }

    @Test
    fun anIllegalDropSlidesBackToItsSquare() {
        val initial = BoardUiState.newGame()
        showLocalGame(initial)
        composeRule.mainClock.autoAdvance = false

        quickDrag("e2", "e5")
        composeRule.mainClock.advanceTimeByFrame()
        assertTrue("it slides back", exists(RETURNING_PIECE_TAG))

        composeRule.mainClock.advanceTimeBy(500)
        assertTrue("and is home", !exists(RETURNING_PIECE_TAG))
        composeRule.runOnIdle { assertEquals(initial, state.boardState) }
    }

    @Test
    fun aPromotionPromptKeepsTheDroppedPieceOnItsNewSquareAndCancelSlidesItBack() {
        val ready = localMoves("h2", "h4", "g7", "g5", "h4", "g5", "h7", "h6", "g5", "h6", "f8", "g7", "h6", "g7", "a7", "a6")
        showLocalGame(ready)

        quickDrag("g7", "h8")
        composeRule.waitForIdle()
        assertTrue("on its new square while the prompt is open", exists(HELD_DROP_TAG))

        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithText(PROMOTION_CANCEL).performClick()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeByFrame()
        assertTrue(!exists(HELD_DROP_TAG))
        assertTrue("Cancel slides it back", exists(RETURNING_PIECE_TAG))
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.runOnIdle { assertEquals(ready.game, state.boardState.game) }
    }

    private var online by mutableStateOf(OnlineGameState.Ready(onlineGame(yourTurn = true)))

    /** An online game where a drop sets `submitting`, as the view model does, and the test answers. */
    private fun showOnlineGame() {
        online = OnlineGameState.Ready(onlineGame(yourTurn = true))
        composeRule.setContent {
            ChessGameTheme {
                InViewport(ONE_COLUMN_VIEWPORTS.first(), 1f) {
                    OnlineGameScreen(
                        state = online,
                        onBack = {},
                        onPieceDropped = { _, _ -> online = online.copy(submitting = true) },
                    )
                }
            }
        }
    }

    private val afterE4 =
        listOf("rnbqkbnr", "pppppppp", "........", "........", "....P...", "........", "PPPP.PPP", "RNBQKBNR")

    @Test
    fun anAcceptedOnlineDropWaitsFadedThenBecomesSolidWithoutSlidingAgain() {
        showOnlineGame()

        quickDrag("e2", "e4")
        composeRule.waitForIdle()
        assertTrue("waiting on its new square", exists(HELD_DROP_TAG))
        composeRule.runOnIdle { assertEquals("the game is unchanged until the server answers", 1L, online.game.version) }

        composeRule.mainClock.autoAdvance = false
        composeRule.runOnIdle {
            online = OnlineGameState.Ready(online.game.copy(version = 2, board = afterE4, sideToMove = "BLACK", yourTurn = false))
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeByFrame()
        assertTrue(!exists(HELD_DROP_TAG))
        assertTrue("nothing slides back", !exists(RETURNING_PIECE_TAG))
    }

    @Test
    fun aRefusedOrLostOnlineDropSlidesBackOverTheServersBoard() {
        showOnlineGame()
        quickDrag("e2", "e4")
        composeRule.waitForIdle()
        assertTrue(exists(HELD_DROP_TAG))

        composeRule.mainClock.autoAdvance = false
        composeRule.runOnIdle { online = online.copy(submitting = false, message = "Refused") }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeByFrame()
        assertTrue(!exists(HELD_DROP_TAG))
        assertTrue("refused: it slides back", exists(RETURNING_PIECE_TAG))
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.mainClock.autoAdvance = true

        quickDrag("e2", "e4")
        composeRule.waitForIdle()
        assertTrue(exists(HELD_DROP_TAG))
        composeRule.mainClock.autoAdvance = false
        composeRule.runOnIdle { online = online.copy(submitting = false, sync = GameSync.CommandOutcomeUnknown) }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeByFrame()
        assertTrue("no answer: the last server board, and the piece slides back", exists(RETURNING_PIECE_TAG))
    }

    @Test
    fun newerServerStateEndsAWaitingDropAtOnce() {
        showOnlineGame()
        quickDrag("e2", "e4")
        composeRule.waitForIdle()
        assertTrue(exists(HELD_DROP_TAG))

        // A newer game arrives while the command is still on its way: the server's board wins.
        val newer = listOf("rnbqkbnr", "pppppppp", "........", "........", "...P....", "........", "PPP.PPPP", "RNBQKBNR")
        composeRule.runOnIdle { online = online.copy(game = online.game.copy(version = 2, board = newer)) }
        composeRule.waitForIdle()

        assertTrue(!exists(HELD_DROP_TAG))
    }

    @Test
    fun anOnlineDropIsHandedOnForTheServerToDecide() {
        val dropped = mutableStateListOf<Pair<Square, Square>>()
        composeRule.setContent {
            ChessGameTheme {
                InViewport(ONE_COLUMN_VIEWPORTS.first(), 1f) {
                    OnlineGameScreen(
                        state = OnlineGameState.Ready(onlineGame(yourTurn = true)),
                        onBack = {},
                        onPieceDropped = { from, to -> dropped += from to to },
                    )
                }
            }
        }

        dragOnBoard("e2", "e4")
        dragOnBoard("e7", "e5")

        composeRule.runOnIdle {
            assertEquals("only the player's own piece is picked up", listOf(Square.parse("e2") to Square.parse("e4")), dropped.toList())
        }
    }

    @Test
    fun noOnlinePieceIsPickedUpWhenItIsNotThePlayersTurn() {
        val dropped = mutableStateListOf<Pair<Square, Square>>()
        composeRule.setContent {
            ChessGameTheme {
                InViewport(ONE_COLUMN_VIEWPORTS.first(), 1f) {
                    OnlineGameScreen(
                        state = OnlineGameState.Ready(onlineGame(yourTurn = false)),
                        onBack = {},
                        onPieceDropped = { from, to -> dropped += from to to },
                    )
                }
            }
        }

        dragOnBoard("e2", "e4")

        composeRule.runOnIdle { assertTrue(dropped.isEmpty()) }
    }

    private fun onlineGame(yourTurn: Boolean) =
        GameViewDto(
            gameId = "game-1",
            seriesId = "series-1",
            opponent = UserSummaryDto(userId = "user-1", username = "Alex"),
            version = 1,
            yourSide = "WHITE",
            sideToMove = if (yourTurn) "WHITE" else "BLACK",
            yourTurn = yourTurn,
            board = listOf("rnbqkbnr", "pppppppp", "........", "........", "........", "........", "PPPPPPPP", "RNBQKBNR"),
        )
}
