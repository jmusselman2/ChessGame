@file:OptIn(ExperimentalUuidApi::class)

package com.jmussel.chessgame.server.game

import com.jmussel.chessgame.core.chess.Side
import com.jmussel.chessgame.server.auth.TestTokens
import com.jmussel.chessgame.server.db.DatabaseTestSupport
import com.jmussel.chessgame.server.db.Databases
import com.jmussel.chessgame.server.db.StoredGame
import com.jmussel.chessgame.server.game.PlayedGame.Companion.accepted
import com.jmussel.chessgame.server.game.PlayedGame.Companion.uci
import com.jmussel.chessgame.server.game.PlayedGame.Companion.withGame
import com.jmussel.chessgame.server.series.LeaveOutcome
import com.jmussel.chessgame.server.testModule
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.uuid.ExperimentalUuidApi

/**
 * An accepted command answers with the game it wrote, without reading it back (`M24.9`), so that
 * answer has to be exactly what a fresh load returns: every field, whatever the command.
 *
 * Skipped when this machine has no test database (see [DatabaseTestSupport]).
 */
class CommandAnswerTest {
    private fun PlayedGame.assertFresh(
        answer: StoredGame,
        command: String,
    ) = assertEquals(stored(), answer, "the answer to $command")

    private fun PlayedGame.move(move: String): StoredGame {
        val current = stored()
        return accepted(commands.makeMove(player(current.game.sideToMove), gameId, current.version, uci(move)))
    }

    @Test
    fun everyCommandOfARunningGameAnswersWithWhatAFreshLoadReturns() {
        withGame { game ->
            listOf("e2e4", "e7e5", "g1f3", "b8c6").forEach { game.assertFresh(game.move(it), "move $it") }
            game.assertFresh(game.undo(Side.BLACK), "an undo")
            game.assertFresh(game.undo(Side.WHITE), "a second undo")
            game.assertFresh(game.redo(Side.WHITE), "a redo")
            game.assertFresh(game.move("b8c6"), "a retained move played by hand")
            game.assertFresh(game.requestUndo(Side.WHITE), "an undo request")
            game.assertFresh(game.offerDraw(Side.BLACK), "a draw offer beside it")
            game.assertFresh(game.declineUndo(Side.BLACK), "declining the undo request")
            game.assertFresh(game.declineDraw(Side.WHITE), "declining the draw")
            game.assertFresh(game.requestUndo(Side.WHITE), "asking again")
            game.assertFresh(game.acceptUndo(Side.BLACK), "accepting it")
            game.assertFresh(game.redo(Side.WHITE), "redoing both moves")
            game.assertFresh(game.move("f1c4"), "a move that lifts the block on offers")
        }
    }

    @Test
    fun aRequestAndAnUndoThatCrossAnswerWithWhatAFreshLoadReturns() {
        withGame { game ->
            game.play("e2e4", "e7e5", "g1f3", "b8c6")
            accepted(game.commands.requestUndo(game.white, game.gameId, 4))
            game.assertFresh(accepted(game.commands.undoMove(game.black, game.gameId, 4)), "an undo that crossed a request")
        }
        withGame { game ->
            game.play("e2e4", "e7e5", "g1f3", "b8c6")
            accepted(game.commands.undoMove(game.black, game.gameId, 4))
            game.assertFresh(accepted(game.commands.requestUndo(game.white, game.gameId, 4)), "a request that crossed an undo")
        }
    }

    /** The end is timed to the microsecond, as the database keeps it, and the rematch exists by then. */
    @Test
    fun everyEndingAnswersWithWhatAFreshLoadReturnsAfterItsRematch() {
        val endings =
            mapOf<String, (PlayedGame) -> StoredGame>(
                "checkmate" to { game ->
                    game.play("f2f3", "e7e5", "g2g4")
                    game.move("d8h4")
                },
                "a claim" to { game ->
                    repeat(2) { game.play("g1f3", "g8f6", "f3g1", "f6g8") }
                    game.claimRepetition(Side.WHITE)
                },
                "an agreed draw" to { game ->
                    game.play("e2e4")
                    game.offerDraw(Side.WHITE)
                    game.acceptDraw(Side.BLACK)
                },
                "a resignation" to { game ->
                    game.play("e2e4")
                    game.resign(Side.WHITE)
                },
            )

        endings.forEach { (name, end) ->
            withGame { game ->
                val answer = end(game)

                assertTrue(answer.isComplete, name)
                game.assertFresh(answer, name)
                val current = game.games.inSeries(answer.seriesId).last()
                assertNotEquals(game.gameId, current.id, "$name is followed by its rematch")
            }
        }
    }

    @Test
    fun leavingASeriesAnswersWithTheGameAFreshLoadReturns() {
        withGame { game ->
            game.play("e2e4")

            val left = assertIs<LeaveOutcome.Left>(game.series.leave(game.white, game.stored().seriesId))

            assertEquals(game.stored(), left.currentGame)
        }
    }

    /**
     * What the player is really sent: the opponent, whether the series goes on, and a refusal's game
     * too. Each answer is compared with the same player's `GET` straight after it.
     */
    @Test
    fun theResponseToEveryRequestIsTheViewAFreshGetReturns() {
        val tokens = TestTokens()
        DatabaseTestSupport.withMigratedDatabase { dataSource ->
            val database = Databases.connect(dataSource)
            val game = PlayedGame(database)
            val names = listOf("One", "Two").associateBy { game.users.resolveBySubject("auth-$it").id }
            val white = tokens.tokenFor("auth-${names.getValue(game.white)}")
            val black = tokens.tokenFor("auth-${names.getValue(game.black)}")

            testApplication {
                application { testModule(tokens.verifier(), database) }

                suspend fun view(token: String): JsonElement =
                    client.get("/games/${game.gameId}") { header("Authorization", "Bearer $token") }.let {
                        assertEquals(HttpStatusCode.OK, it.status)
                        Json.parseToJsonElement(it.bodyAsText())
                    }

                suspend fun send(
                    token: String,
                    command: String,
                    version: Int,
                    more: String = "",
                    status: HttpStatusCode = HttpStatusCode.OK,
                ): JsonElement {
                    val response =
                        client.post("/games/${game.gameId}/$command") {
                            header("Authorization", "Bearer $token")
                            contentType(ContentType.Application.Json)
                            setBody("""{"expectedVersion":$version$more}""")
                        }
                    val body = Json.parseToJsonElement(response.bodyAsText())
                    assertEquals(status, response.status, "$command: $body")
                    val shown = if (status == HttpStatusCode.OK) body else body.jsonObject.getValue("game")
                    assertEquals(view(token), shown, "the answer to $command")
                    return shown
                }

                fun move(uci: String) = ""","from":"${uci.take(2)}","to":"${uci.drop(2)}""""

                send(white, "moves", 0, move("e2e4"))
                send(black, "moves", 1, move("e7e5"))
                send(black, "undo", 2)
                send(black, "redo", 3)
                send(white, "undo-request", 4)
                send(black, "undo-request/decline", 5)
                send(white, "draw-offer", 6)
                send(black, "moves", 7, move("d7d5"), HttpStatusCode.Conflict)
                send(white, "moves", 3, move("g1f3"), HttpStatusCode.Conflict)
                send(white, "moves", 7, move("e2e5"), HttpStatusCode.UnprocessableEntity)
                val ended = send(black, "draw-offer/accept", 7)
                assertEquals(
                    "true",
                    ended.jsonObject
                        .getValue("seriesActive")
                        .jsonPrimitive.content,
                )

                // Read afresh each time: leaving the series shows at once.
                game.series.leave(game.white, game.stored().seriesId)
                assertEquals(
                    "false",
                    view(black)
                        .jsonObject
                        .getValue("seriesActive")
                        .jsonPrimitive.content,
                )
            }
        }
    }
}
