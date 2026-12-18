package com.jmussel.chessgame.computer

import com.jmussel.chessgame.ai.ChessEngine
import com.jmussel.chessgame.ai.Difficulty
import com.jmussel.chessgame.core.chess.ChessRules
import com.jmussel.chessgame.core.chess.GameState
import com.jmussel.chessgame.core.chess.Move
import com.jmussel.chessgame.core.chess.Side
import com.jmussel.chessgame.core.chess.Square
import com.jmussel.chessgame.feedback.Cue
import com.jmussel.chessgame.feedback.Cues
import com.jmussel.chessgame.local.ComputerOpponent
import com.jmussel.chessgame.local.LocalGameKind
import com.jmussel.chessgame.local.LocalGameSession
import com.jmussel.chessgame.local.inMemoryLocalGameStore
import com.jmussel.chessgame.ui.board.BoardInteraction
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The cues of a game against the computer (`M23.7`, `D109` as amended 2026-12-17): the human's
 * move and the computer's reply each play theirs, the reply at once, a computer win is the
 * human's loss, a takeback is silent, and a recorded reply restored with no search plays once.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ComputerFeedbackTest {
    private val dispatcher = StandardTestDispatcher()
    private val store = inMemoryLocalGameStore()
    private val session = LocalGameSession(store, dispatcher)
    private val heard = mutableListOf<Cue>()

    private class ScriptedEngine(
        vararg replies: String,
    ) : ChessEngine {
        private val script = ArrayDeque(replies.map { Move.of(it.substring(0, 2), it.substring(2, 4)) })
        var calls = 0

        override fun chooseMove(
            state: GameState,
            difficulty: Difficulty,
            isCancelled: () -> Boolean,
        ): Move? {
            calls++
            return script.removeFirstOrNull() ?: ChessRules.legalMoves(state).minBy { it.toString() }
        }
    }

    private fun TestScope.started(
        engine: ChessEngine,
        slideMillis: Long = 0L,
    ): ComputerGame =
        ComputerGame(
            session,
            engine,
            this,
            dispatcher,
            chooseSide = { Side.WHITE },
            onChange = { before, after, human -> Cues.local(before, after, Cues.computerEnding(human))?.let { heard += it } },
            humanSlideMillis = { slideMillis },
        ).also {
            it.start(ComputerOpponent(Side.WHITE, 2))
            advanceUntilIdle()
        }

    private fun ComputerGame.tap(vararg squares: String) {
        squares.forEach { square -> update(BoardInteraction.onSquareTapped(state!!.boardState, Square.parse(square))) }
    }

    @Test
    fun theHumansMoveAndTheComputersReplyEachPlayTheirCue() =
        runTest(dispatcher) {
            val game = started(ScriptedEngine("d7d5"))

            game.tap("e2", "e4")
            assertEquals("the human's move, before the reply", listOf(Cue.MOVE), heard)
            advanceUntilIdle()
            game.tap("e4", "d5")
            advanceUntilIdle()

            assertEquals(listOf(Cue.MOVE, Cue.MOVE, Cue.CAPTURE, Cue.MOVE), heard)
        }

    @Test
    fun theComputersWinIsTheHumansLoss() =
        runTest(dispatcher) {
            val game = started(ScriptedEngine("e7e5", "d8h4"))

            game.tap("f2", "f3")
            advanceUntilIdle()
            game.tap("g2", "g4")
            advanceUntilIdle()

            assertEquals(Cue.LOSS, heard.last())
        }

    @Test
    fun aTakebackIsSilentAndARecordedReplyRestoredWithNoSearchPlaysOnce() =
        runTest(dispatcher) {
            val engine = ScriptedEngine("e7e5")
            val game = started(engine)
            game.tap("e2", "e4")
            advanceUntilIdle()
            heard.clear()

            game.takeBack()
            advanceUntilIdle()
            assertEquals("a takeback is silent", emptyList<Cue>(), heard)

            // The same move by hand restores the recorded reply at once, with no search (`D102`).
            game.tap("e2", "e4")
            advanceUntilIdle()
            assertEquals(listOf(Cue.MOVE, Cue.MOVE), heard)
            assertEquals("no search for the recorded reply", 1, engine.calls)
        }

    // The reply waits for the human's slide (`M23.8`, `D112`).

    @Test
    fun aReplyReadyDuringTheHumansSlideIsSavedAtOnceButDrawnAndCuedWhenItEnds() =
        runTest(dispatcher) {
            val game = started(ScriptedEngine("e7e5"), slideMillis = 200)

            game.tap("e2", "e4")
            runCurrent()
            assertEquals(
                "the reply is not drawn yet",
                1,
                game.state!!
                    .game.moves.size,
            )
            assertEquals(listOf(Cue.MOVE), heard)
            assertEquals(
                "but it is saved",
                2,
                store
                    .activeGame(LocalGameKind.COMPUTER)!!
                    .game.moves.size,
            )

            advanceTimeBy(201)
            runCurrent()
            assertEquals(
                2,
                game.state!!
                    .game.moves.size,
            )
            assertEquals(listOf(Cue.MOVE, Cue.MOVE), heard)
        }

    @Test
    fun anInstantReplayedReplyWaitsForTheSlideAndPlaysItsCueOnce() =
        runTest(dispatcher) {
            val engine = ScriptedEngine("e7e5")
            val game = started(engine, slideMillis = 200)
            game.tap("e2", "e4")
            advanceUntilIdle()
            game.takeBack()
            advanceUntilIdle()
            heard.clear()

            game.tap("e2", "e4")
            runCurrent()
            assertEquals(
                1,
                game.state!!
                    .game.moves.size,
            )
            advanceTimeBy(201)
            runCurrent()

            assertEquals(listOf(Cue.MOVE, Cue.MOVE), heard)
            assertEquals("the recorded reply needed no search", 1, engine.calls)
        }

    @Test
    fun aTouchOrTakebackEndsTheWaitAtOnce() =
        runTest(dispatcher) {
            val game = started(ScriptedEngine("e7e5", "d7d5"), slideMillis = 200)
            game.tap("e2", "e4")
            runCurrent()

            game.interrupt()
            assertEquals(
                "a touch draws the waiting reply at once",
                2,
                game.state!!
                    .game.moves.size,
            )

            game.tap("d2", "d4")
            runCurrent()
            game.takeBack()
            assertEquals(
                "Undo draws the reply, then takes back the reply and the move",
                2,
                game.state!!
                    .game.moves.size,
            )
        }
}
