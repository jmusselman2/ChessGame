@file:OptIn(ExperimentalUuidApi::class)

package com.jmussel.chessgame.server.game

import com.jmussel.chessgame.core.chess.ChessGame
import com.jmussel.chessgame.core.chess.ChessRules
import com.jmussel.chessgame.core.chess.Side
import com.jmussel.chessgame.server.game.PlayedGame.Companion.accepted
import com.jmussel.chessgame.server.game.PlayedGame.Companion.uci
import com.jmussel.chessgame.server.game.PlayedGame.Companion.withGame
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.uuid.ExperimentalUuidApi

/**
 * What each command writes to a game's rows in `moves` (`M24.9`): only what it changed. A row that
 * stays keeps its id and the time it was played at, and a command that plays or takes back no move
 * leaves every row alone.
 *
 * Skipped when this machine has no test database (see `DatabaseTestSupport`).
 */
class MoveHistoryRowsTest {
    // --- moves, Undo and Redo ----------------------------------------------------------------

    @Test
    fun aMoveAddsItsOwnRowAndKeepsTheOthers() {
        withGame { game ->
            game.play("e2e4", "e7e5")
            val before = game.rows()

            game.play("g1f3")

            assertEquals(before, game.rows().dropLast(1))
            assertEquals(listOf(3 to "g1f3"), game.rows().drop(2).map { it.ply to it.move })
            assertEquals(3, game.version)
            game.assertHistoryIsWhole()
        }
    }

    @Test
    fun anUndoDeletesOnlyTheUndoneRow() {
        withGame { game ->
            game.play("e2e4", "e7e5", "g1f3")
            val before = game.rows()

            game.undo(Side.WHITE)

            assertEquals(before.dropLast(1), game.rows())
            assertEquals(4, game.version)
            assertEquals(
                listOf(uci("g1f3")),
                game
                    .stored()
                    .game.redoPath
                    .single()
                    .moves,
            )
            game.assertHistoryIsWhole()
        }
    }

    @Test
    fun aRedoRestoresOneRowAndKeepsTheOthers() {
        withGame { game ->
            game.play("e2e4", "e7e5", "g1f3")
            val before = game.rows()
            val played = game.stored().game
            game.undo(Side.WHITE)

            game.redo(Side.WHITE)

            assertEquals(before.dropLast(1), game.rows().dropLast(1))
            assertEquals(played, game.stored().game)
            assertEquals(5, game.version)
            game.assertHistoryIsWhole()
        }
    }

    @Test
    fun anAcceptedUndoRequestDeletesTwoRowsAndItsRedoRestoresBoth() {
        // The opponent's own Undo counts as accepting (`D091`).
        listOf(PlayedGame::acceptUndo, PlayedGame::undo).forEach { answer ->
            withGame { game ->
                game.play("e2e4", "e7e5", "g1f3", "b8c6")
                val before = game.rows()
                val played = game.stored().game
                game.requestUndo(Side.WHITE)
                assertEquals(before, game.rows(), "asking changes no row")

                answer(game, Side.BLACK)

                assertEquals(before.dropLast(2), game.rows())
                game.assertHistoryIsWhole("after the accept")

                game.redo(Side.WHITE)

                assertEquals(before.dropLast(2), game.rows().dropLast(2))
                assertEquals(played, game.stored().game)
                game.assertHistoryIsWhole("after the redo")
            }
        }
    }

    @Test
    fun aRequestAndAnUndoThatCrossDeleteBothRowsWhicheverComesFirst() {
        withGame { game ->
            game.play("e2e4", "e7e5", "g1f3", "b8c6")
            val before = game.rows()
            accepted(game.commands.requestUndo(game.white, game.gameId, 4))
            accepted(game.commands.undoMove(game.black, game.gameId, 4))

            assertEquals(before.dropLast(2), game.rows())
            game.assertHistoryIsWhole("request first")
        }
        withGame { game ->
            game.play("e2e4", "e7e5", "g1f3", "b8c6")
            val before = game.rows()
            accepted(game.commands.undoMove(game.black, game.gameId, 4))
            assertEquals(before.dropLast(1), game.rows())
            accepted(game.commands.requestUndo(game.white, game.gameId, 4))

            assertEquals(before.dropLast(2), game.rows())
            game.assertHistoryIsWhole("undo first")
        }
    }

    @Test
    fun aDifferentMoveAfterAnUndoBranches() {
        withGame { game ->
            game.play("e2e4", "e7e5", "g1f3")
            val before = game.rows()
            game.undo(Side.WHITE)

            game.play("f1c4")

            assertEquals(before.dropLast(1), game.rows().dropLast(1))
            assertEquals("f1c4", game.rows().last().move)
            assertNotEquals(before.last().id, game.rows().last().id)
            assertTrue(
                game
                    .stored()
                    .game.redoPath
                    .isEmpty(),
                "a branch clears the Redo path (`D102`)",
            )
            assertEquals(5, game.version)
            game.assertHistoryIsWhole()
        }
    }

    @Test
    fun theSameMoveByHandAfterAnUndoAddsOneRowAndKeepsTheRestOfThePath() {
        withGame { game ->
            game.play("e2e4", "e7e5", "g1f3", "b8c6")
            val before = game.rows()
            game.undo(Side.BLACK)
            game.undo(Side.WHITE)

            game.play("g1f3")

            assertEquals(before.take(2), game.rows().dropLast(1))
            assertEquals("g1f3", game.rows().last().move)
            assertEquals(
                listOf(listOf(uci("b8c6"))),
                game
                    .stored()
                    .game.redoPath
                    .map { it.moves },
                "the rest of the path is kept",
            )
            assertEquals(7, game.version)
            game.assertHistoryIsWhole()
        }
    }

    @Test
    fun aLongMixOfCommandsLeavesTheHistoryWhole() {
        withGame { game ->
            game.play("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "f8c5")
            game.undo(Side.BLACK)
            game.undo(Side.WHITE)
            game.redo(Side.WHITE)
            game.play("g8f6")
            game.assertHistoryIsWhole("branched")
            game.requestUndo(Side.WHITE)
            game.acceptUndo(Side.BLACK)
            game.play("d2d4", "e5d4")
            game.undo(Side.BLACK)
            game.play("e5d4", "f3d4")
            game.assertHistoryIsWhole("at the end")
            assertEquals(
                listOf("e2e4", "e7e5", "g1f3", "b8c6", "d2d4", "e5d4", "f3d4"),
                game.rows().map { it.move },
            )
        }
    }

    // --- commands that play no move ----------------------------------------------------------

    @Test
    fun requestsAndTheirDeclinesLeaveTheRowsAlone() {
        withGame { game ->
            game.play("e2e4", "e7e5", "g1f3", "b8c6")
            val before = game.rows()

            game.requestUndo(Side.WHITE)
            game.offerDraw(Side.BLACK)
            game.declineUndo(Side.BLACK)
            game.declineDraw(Side.WHITE)

            assertEquals(8, game.version)
            assertEquals(before, game.rows())
            game.assertHistoryIsWhole()
        }
    }

    @Test
    fun anEndingThatIsNotAMoveLeavesTheRowsAlone() {
        val endings =
            mapOf<String, (PlayedGame) -> Unit>(
                "claim" to { it.claimRepetition(Side.WHITE) },
                "agreement" to {
                    it.offerDraw(Side.WHITE)
                    it.acceptDraw(Side.BLACK)
                },
                "resignation" to { it.resign(Side.BLACK) },
                "leaving the series" to { it.series.leave(it.white, it.stored().seriesId) },
            )

        endings.forEach { (name, end) ->
            withGame { game ->
                repeat(2) { game.play("g1f3", "g8f6", "f3g1", "f6g8") }
                val before = game.rows()

                end(game)

                assertTrue(game.stored().isComplete, name)
                assertEquals(before, game.rows(), name)
            }
        }
    }

    // --- failures ----------------------------------------------------------------------------

    /** The audit event is written after the history, so refusing it fails the save partway. */
    @Test
    fun aSaveThatFailsPartwayChangesNothing() {
        withGame { game ->
            game.play("e2e4", "e7e5", "g1f3", "b8c6")
            game.undo(Side.BLACK)
            game.undo(Side.WHITE)
            game.redo(Side.WHITE)
            game.requestUndo(Side.BLACK)
            val before = game.stored()
            val rows = game.rows()
            val audit = game.games.auditTrail(game.gameId)
            game.refuse("game_events")

            assertFails { game.redo(Side.BLACK) }
            assertFails { game.play("d7d6") }
            assertFails { game.acceptUndo(Side.WHITE) }
            assertFails { game.undo(Side.WHITE) }
            assertFails { game.resign(Side.WHITE) }

            assertEquals(before, game.stored())
            assertEquals(rows, game.rows())
            assertEquals(audit, game.games.auditTrail(game.gameId))
        }
    }

    /** A two-move Redo whose second row is refused must not leave the first. */
    @Test
    fun aRedoThatFailsOnItsSecondRowChangesNothing() {
        withGame { game ->
            game.play("e2e4", "e7e5", "g1f3", "b8c6")
            game.requestUndo(Side.WHITE)
            game.acceptUndo(Side.BLACK)
            val before = game.stored()
            val rows = game.rows()
            game.refuse("moves", "new.ply = 4")

            assertFails { game.redo(Side.WHITE) }

            assertEquals(before, game.stored())
            assertEquals(rows, game.rows())
        }
    }

    /** A history that neither continues the stored one nor is its beginning is never written. */
    @Test
    fun aHistoryThatDoesNotFollowFromTheStoredOneIsRefused() {
        withGame { game ->
            game.play("e2e4", "e7e5")
            val before = game.stored()
            val rows = game.rows()
            val other = listOf("d2d4", "d7d5", "c2c4").fold(ChessGame.newGame()) { played, move -> ChessRules.applyMove(played, uci(move)) }

            assertFailsWith<IllegalStateException> { game.games.save(before, other) }
            assertFailsWith<IllegalStateException> { game.games.save(before, ChessRules.undoLastMoves(other, 2)) }

            assertEquals(before, game.stored())
            assertEquals(rows, game.rows())
        }
    }

    /** Makes every insert into [table], or those where [condition] holds, fail. */
    private fun PlayedGame.refuse(
        table: String,
        condition: String = "true",
    ) = transaction(database) {
        exec(
            """
            create function refuse_row() returns trigger language plpgsql as
            ${'$'}body${'$'} begin if $condition then raise exception 'refused by the test'; end if; return new; end ${'$'}body${'$'};
            """.trimIndent(),
        )
        exec("create trigger refuse_row before insert on $table for each row execute function refuse_row()")
    }
}
