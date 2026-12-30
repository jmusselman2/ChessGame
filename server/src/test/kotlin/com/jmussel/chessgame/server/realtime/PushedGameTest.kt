@file:OptIn(ExperimentalUuidApi::class)

package com.jmussel.chessgame.server.realtime

import com.jmussel.chessgame.server.api.GameView
import com.jmussel.chessgame.server.auth.TestTokens
import com.jmussel.chessgame.server.db.DatabaseTestSupport
import com.jmussel.chessgame.server.db.Databases
import com.jmussel.chessgame.server.game.PlayedGame
import com.jmussel.chessgame.server.testModule
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import io.ktor.websocket.Frame
import io.ktor.websocket.WebSocketSession
import io.ktor.websocket.readText
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.ExperimentalUuidApi

/**
 * An accepted command's `game-updated` brings the opponent the game as they may see it (`D123`): the
 * same projection, key for key, as their own `GET`. The player who sent it hears only that the game
 * changed, because their answer has it.
 *
 * Skipped when this machine has no test database (see [DatabaseTestSupport]).
 */
class PushedGameTest {
    private val tokens = TestTokens()

    /** What an app from before `D123` knows of a message. */
    @Serializable
    private data class OlderMessage(
        val type: String,
        val gameId: String? = null,
        val version: Long? = null,
    )

    private inner class Player(
        private val app: ApplicationTestBuilder,
        private val game: PlayedGame,
        private val token: String,
    ) {
        lateinit var socket: WebSocketSession

        suspend fun listen(token: String = this.token) {
            socket = app.createClient { install(WebSockets) }.webSocketSession("/ws") { header("Authorization", "Bearer $token") }
            assertEquals(setOf("type"), next().keys, "the greeting is unchanged")
        }

        suspend fun next(): JsonObject =
            withTimeout(WAIT_MILLIS) { Json.parseToJsonElement((socket.incoming.receive() as Frame.Text).readText()).jsonObject }

        suspend fun view(): JsonElement =
            app.client.get("/games/${game.gameId}") { header("Authorization", "Bearer $token") }.let {
                assertEquals(HttpStatusCode.OK, it.status)
                Json.parseToJsonElement(it.bodyAsText())
            }

        suspend fun send(
            command: String,
            more: String = "",
        ): HttpResponse =
            app.client.post("/games/${game.gameId}/$command") {
                header("Authorization", "Bearer $token")
                contentType(ContentType.Application.Json)
                setBody("""{"expectedVersion":${game.version}$more}""")
            }

        suspend fun leave(): HttpResponse =
            app.client.post("/series/${game.stored().seriesId}/leave") { header("Authorization", "Bearer $token") }
    }

    /** Two players of one game, each listening, as after they have opened it unless [opened] is false. */
    private fun atATable(
        opened: Boolean = true,
        block: suspend ApplicationTestBuilder.(PlayedGame, Player, Player) -> Unit,
    ) = DatabaseTestSupport.withMigratedDatabase { dataSource ->
        val database = Databases.connect(dataSource)
        val game = PlayedGame(database)
        val nameOf = listOf("One", "Two").associateBy { game.users.resolveBySubject("auth-$it").id }
        testApplication {
            application { testModule(tokens.verifier(), database) }
            val (white, black) =
                listOf(game.white, game.black).map { Player(this, game, tokens.tokenFor("auth-${nameOf.getValue(it)}")) }
            listOf(white, black).forEach {
                it.listen()
                if (opened) it.view()
            }
            block(game, white, black)
        }
    }

    private fun move(move: String) = ""","from":"${move.take(2)}","to":"${move.drop(2)}""""

    @Test
    fun everyAcceptedCommandBringsTheOpponentTheirOwnViewAndTheSenderNone() =
        atATable { game, white, black ->
            suspend fun assertPushed(
                sender: Player,
                other: Player,
                command: String,
                more: String = "",
            ) {
                val answer = sender.send(command, more)
                assertEquals(HttpStatusCode.OK, answer.status, "$command: ${answer.bodyAsText()}")

                val heard = other.next()
                assertEquals(setOf("type", "gameId", "version", "game"), heard.keys, command)
                assertEquals(other.view(), heard["game"], "$command: what the opponent's own GET returns, key for key")
                assertEquals(game.version.toString(), heard.getValue("version").jsonPrimitive.content)
                assertEquals(game.gameId.toString(), heard.getValue("gameId").jsonPrimitive.content)

                val own = sender.next()
                assertEquals(setOf("type", "gameId", "version"), own.keys, "$command: the sender's own message")
                assertEquals(heard["version"], own["version"])
            }

            assertPushed(white, black, "moves", move("e2e4"))
            assertPushed(black, white, "moves", move("e7e5"))
            assertPushed(black, white, "undo")
            assertPushed(black, white, "redo")
            assertPushed(white, black, "undo-request")
            assertPushed(black, white, "undo-request/decline")
            assertPushed(white, black, "undo-request")
            assertPushed(black, white, "undo-request/accept")
            assertPushed(white, black, "draw-offer")
            assertPushed(black, white, "draw-offer/decline")
            assertPushed(white, black, "moves", move("d2d4"))
            assertPushed(black, white, "draw-offer")
            assertPushed(white, black, "draw-offer/accept")
        }

    /** What is true of one player alone, so a view given to the wrong one could not pass. */
    @Test
    fun aPlayerNeverReceivesTheOthersView() =
        atATable { _, white, black ->
            white.send("moves", move("e2e4"))

            val pushed = json.decodeFromString<GameView>(black.next().getValue("game").toString())
            assertEquals("BLACK", pushed.yourSide)
            assertTrue(pushed.yourTurn)
            assertFalse(pushed.canUndo, "White's to take back")
            assertTrue(pushed.opponent.username in setOf("One", "Two"))
            assertFalse(pushed == json.decodeFromString<GameView>(white.view().toString()))
            assertNull(white.next()["game"])
        }

    /** Nothing the projection leaves out reaches the socket: no stored state, user record or token (`D069`). */
    @Test
    fun theMessageHasTheViewsKeysAndNoOthers() =
        atATable { _, white, black ->
            white.send("moves", move("e2e4"))

            val heard = black.next()
            assertEquals(VIEW_KEYS, heard.getValue("game").jsonObject.keys)
            assertEquals(
                setOf("userId", "username"),
                heard
                    .getValue("game")
                    .jsonObject
                    .getValue("opponent")
                    .jsonObject.keys,
            )
        }

    @Test
    fun aGameEndingCommandBringsTheFinishedGameAndNoWordOfTheRematch() =
        atATable { game, white, black ->
            white.send("moves", move("e2e4"))
            black.next()
            white.next()

            assertEquals(HttpStatusCode.OK, white.send("resignation").status)

            val finished = json.decodeFromString<GameView>(black.next().getValue("game").toString())
            assertEquals("BLACK_WINS", finished.result)
            assertTrue(finished.seriesActive, "the rematch follows")
            assertEquals(2, game.games.inSeries(game.stored().seriesId).size)
            assertNull(white.next()["game"])
            assertNull(withTimeoutOrNull(QUIET_MILLIS) { black.next() }, "one message for one command")
        }

    @Test
    fun aRefusedCommandSendsNothing() =
        atATable { _, white, black ->
            assertEquals(HttpStatusCode.Conflict, black.send("moves", move("e7e5")).status)

            assertNull(withTimeoutOrNull(QUIET_MILLIS) { white.next() })
        }

    @Test
    fun aLeftSeriesIsAnnouncedWithoutAGameAsBefore() =
        atATable { _, white, black ->
            white.send("moves", move("e2e4"))
            black.next()

            assertEquals(HttpStatusCode.OK, white.leave().status)

            assertEquals(setOf("type", "gameId", "version"), black.next().keys)
        }

    /** A server that has just started: the opponent hears at once and reads the game, as before. */
    @Test
    fun aNameTheServerHasNotSeenYetLeavesTheGameOutRatherThanDelayTheMessage() =
        atATable(opened = false) { _, white, black ->
            white.send("moves", move("e2e4"))
            assertEquals(setOf("type", "gameId", "version"), black.next().keys)

            black.send("moves", move("e7e5"))
            assertEquals(setOf("type", "gameId", "version"), white.next().keys, "White's own move")
            assertTrue("game" in white.next(), "the answer to that move read the names")
        }

    @Test
    fun anAppFromBeforeThisReadsTheMessageAsItAlwaysDid() =
        atATable { game, white, black ->
            white.send("moves", move("e2e4"))

            assertEquals(
                OlderMessage(RealtimeMessage.GAME_UPDATED, game.gameId.toString(), 1),
                json.decodeFromString<OlderMessage>(black.next().toString()),
            )
        }

    /** The owner's choice (`D123`): the socket was opened with a good token, and goes on. */
    @Test
    fun aSocketStillBringsTheGameAfterItsTokenHasExpired() =
        atATable { game, white, black ->
            val expiresAt = Instant.now().plusSeconds(2)
            black.listen(tokens.tokenFor("auth-${game.users.find(game.black)?.username}", expiresAt = expiresAt))
            delay(Duration.between(Instant.now(), expiresAt).toMillis() + 1_100)

            white.send("moves", move("e2e4"))

            assertTrue("game" in black.next())
        }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }

        val VIEW_KEYS =
            setOf(
                "gameId",
                "seriesId",
                "opponent",
                "version",
                "yourSide",
                "sideToMove",
                "yourTurn",
                "inCheck",
                "board",
                "moves",
                "lastMove",
                "moveNumber",
                "halfmoveClock",
                "result",
                "terminationReason",
                "availableDrawClaims",
                "canUndo",
                "canRequestUndo",
                "canRedo",
                "undoRequest",
                "undoNote",
                "canOfferDraw",
                "drawOffer",
                "seriesActive",
                "hasStarted",
                "whiteMaterialBalanceQuarterPoints",
            )
    }
}
