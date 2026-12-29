@file:OptIn(ExperimentalUuidApi::class)

package com.jmussel.chessgame.server.game

import com.jmussel.chessgame.core.chess.ChessRules
import com.jmussel.chessgame.core.chess.Side
import com.jmussel.chessgame.server.db.DatabaseTestSupport
import com.jmussel.chessgame.server.db.Databases
import com.jmussel.chessgame.server.db.StoredGame
import com.jmussel.chessgame.server.game.PlayedGame.Companion.uci
import com.jmussel.chessgame.server.game.PlayedGame.Companion.withGame
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.uuid.ExperimentalUuidApi

/**
 * Commands and loads that arrive together, now that a save changes only some of a game's rows in
 * `moves` (`M24.9`): no move is lost, doubled or mixed with another command's, and no load returns
 * one version's row with another's history (`D021`, `M10-01`).
 *
 * Skipped when this machine has no test database (see [DatabaseTestSupport]).
 */
class SimultaneousCommandsTest {
    /** Runs [first] and [second] against a fresh game each round, as close together as threads allow. */
    private fun race(
        setUp: (PlayedGame) -> Unit,
        first: (PlayedGame) -> CommandResult,
        second: (PlayedGame) -> CommandResult,
        check: (PlayedGame, CommandResult, CommandResult, String) -> Unit,
    ) = DatabaseTestSupport.withMigratedDatabase { dataSource ->
        val database = Databases.connect(dataSource)
        val pool = Executors.newFixedThreadPool(2)
        try {
            repeat(ROUNDS) { round ->
                val game = PlayedGame(database, "R$round")
                setUp(game)
                val barrier = CyclicBarrier(2)
                val (one, two) =
                    listOf(first, second)
                        .map { command ->
                            pool.submit(
                                Callable {
                                    barrier.await(SECONDS, TimeUnit.SECONDS)
                                    command(game)
                                },
                            )
                        }.map { it.get(SECONDS, TimeUnit.SECONDS) }

                val context = "round $round ($one, $two):"
                game.assertHistoryIsWhole(context)
                check(game, one, two, context)
            }
        } finally {
            pool.shutdownNow()
        }
    }

    private fun assertOneWon(
        one: CommandResult,
        two: CommandResult,
        context: String,
    ) {
        assertEquals(1, listOf(one, two).count { it is CommandResult.Applied }, "$context exactly one applies")
        assertEquals(1, listOf(one, two).count { it is CommandResult.StaleVersion }, "$context the other is stale")
    }

    @Test
    fun ofTwoMovesAtTheSameVersionOneIsPlayed() {
        race(
            setUp = { it.play("e2e4", "e7e5") },
            first = { it.commands.makeMove(it.white, it.gameId, 2, uci("g1f3")) },
            second = { it.commands.makeMove(it.white, it.gameId, 2, uci("b1c3")) },
        ) { game, one, two, context ->
            assertOneWon(one, two, context)
            assertEquals(3, game.version, context)
            val expected = if (one is CommandResult.Applied) "g1f3" else "b1c3"
            assertEquals(listOf("e2e4", "e7e5", expected), game.rows().map { it.move }, context)
        }
    }

    @Test
    fun ofAMoveAndAnUndoOneHappens() {
        race(
            setUp = { it.play("e2e4", "e7e5", "g1f3") },
            first = { it.commands.makeMove(it.black, it.gameId, 3, uci("b8c6")) },
            second = { it.commands.undoMove(it.white, it.gameId, 3) },
        ) { game, one, two, context ->
            assertOneWon(one, two, context)
            assertEquals(4, game.version, context)
            val expected = listOf("e2e4", "e7e5") + if (one is CommandResult.Applied) listOf("g1f3", "b8c6") else emptyList()
            assertEquals(expected, game.rows().map { it.move }, context)
        }
    }

    /** After an undo of White's move, White may redo it and Black may undo the move before it. */
    @Test
    fun ofAnUndoAndARedoOneHappens() {
        race(
            setUp = {
                it.play("e2e4", "e7e5", "g1f3")
                it.undo(Side.WHITE)
            },
            first = { it.commands.undoMove(it.black, it.gameId, 4) },
            second = { it.commands.redo(it.white, it.gameId, 4) },
        ) { game, one, two, context ->
            assertOneWon(one, two, context)
            assertEquals(5, game.version, context)
            val expected = if (one is CommandResult.Applied) listOf("e2e4") else listOf("e2e4", "e7e5", "g1f3")
            assertEquals(expected, game.rows().map { it.move }, context)
        }
    }

    /** They are combined, whichever the server takes first (`D091`). */
    @Test
    fun anUndoRequestAndAnUndoThatCrossTakeBackBothMoves() {
        race(
            setUp = { it.play("e2e4", "e7e5", "g1f3", "b8c6") },
            first = { it.commands.requestUndo(it.white, it.gameId, 4) },
            second = { it.commands.undoMove(it.black, it.gameId, 4) },
        ) { game, one, two, context ->
            assertIs<CommandResult.Applied>(one, context)
            assertIs<CommandResult.Applied>(two, context)
            assertEquals(6, game.version, context)
            assertEquals(listOf("e2e4", "e7e5"), game.rows().map { it.move }, context)
            assertEquals(
                listOf("g1f3", "b8c6").map(::uci),
                game
                    .stored()
                    .game.redoPath
                    .single()
                    .moves,
                context,
            )
        }
    }

    /**
     * One player's moves, undos and redos run while three others keep loading. The commands follow a
     * fixed cycle, so the version alone says how many moves a coherent game has.
     */
    @Test
    fun noLoadMixesTwoVersions() {
        withGame { game ->
            val finished = AtomicBoolean()
            val readers = Executors.newFixedThreadPool(READERS)
            try {
                val reading =
                    List(READERS) {
                        readers.submit(
                            Callable {
                                val seen = mutableSetOf<Long>()
                                while (!finished.get()) seen += assertCoherent(game.stored())
                                seen
                            },
                        )
                    }

                repeat(CYCLES) {
                    game.play("g1f3", "g8f6")
                    game.undo(Side.BLACK)
                    game.redo(Side.BLACK)
                    game.play("e2e3", "e7e6")
                    game.undo(Side.BLACK)
                    game.undo(Side.WHITE)
                    game.requestUndo(Side.WHITE)
                    game.acceptUndo(Side.BLACK)
                }
                finished.set(true)

                val versions = reading.flatMap { it.get(SECONDS, TimeUnit.SECONDS) }.toSet()
                assertTrue(versions.size > CYCLES, "the loads saw only ${versions.size} versions, so they raced nothing")
            } finally {
                finished.set(true)
                readers.shutdownNow()
            }
        }
    }

    private fun assertCoherent(stored: StoredGame): Long {
        val expected = MOVES_IN_CYCLE[(stored.version % MOVES_IN_CYCLE.size).toInt()]
        assertEquals(expected, stored.game.history.size, "version ${stored.version} has $expected moves")
        stored.game.history.lastOrNull()?.let { last ->
            assertEquals(ChessRules.applyMove(last.positionBefore, last.move).board, stored.game.state.board)
        }
        return stored.version
    }

    private companion object {
        const val ROUNDS = 25
        const val SECONDS = 30L
        const val READERS = 3
        const val CYCLES = 12

        /** How many moves the game has after each of the cycle's ten commands, starting from none. */
        val MOVES_IN_CYCLE = listOf(0, 1, 2, 1, 2, 3, 4, 3, 2, 2)
    }
}
