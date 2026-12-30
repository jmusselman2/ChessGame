@file:OptIn(ExperimentalUuidApi::class)

package com.jmussel.chessgame.server.game

import com.jmussel.chessgame.core.chess.Side
import com.jmussel.chessgame.server.api.CommandRejection
import com.jmussel.chessgame.server.api.GameView
import com.jmussel.chessgame.server.api.RejectionReason
import com.jmussel.chessgame.server.auth.TestTokens
import com.jmussel.chessgame.server.db.CLOSED_SERIES
import com.jmussel.chessgame.server.db.DatabaseTestSupport
import com.jmussel.chessgame.server.db.Databases
import com.jmussel.chessgame.server.db.GameSeriesRepository
import com.jmussel.chessgame.server.testModule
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
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import java.sql.Connection
import java.time.Instant
import javax.sql.DataSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.uuid.ExperimentalUuidApi

/**
 * A command and the other player's Leave at the same moment, in both orders (`M24.9`). An accepted
 * command says from its own locks whether the series goes on, and a refused one reads it again, so
 * neither may show a series that has ended as still being played.
 *
 * The order is forced: both wait for the game's row, which the test holds, one behind the other.
 *
 * Skipped when this machine has no test database (see [DatabaseTestSupport]).
 */
class LeaveRacesCommandsTest {
    private val tokens = TestTokens()

    /** A command White sends once [moves] are played, and what makes it White's to send. */
    private enum class Racer(
        val path: String,
        val moves: List<String>,
        val more: String = "",
    ) {
        MOVE("moves", listOf("e2e4", "e7e5"), ""","from":"g1","to":"f3""""),
        UNDO("undo", listOf("e2e4")),
        UNDO_REQUEST("undo-request", listOf("e2e4", "e7e5")),
    }

    private inner class Table(
        val app: ApplicationTestBuilder,
        val dataSource: DataSource,
        val game: PlayedGame,
    ) {
        private val nameOf = listOf("One", "Two").associateBy { game.users.resolveBySubject("auth-$it").id }
        val white = tokens.tokenFor("auth-${nameOf.getValue(game.white)}")
        val black = tokens.tokenFor("auth-${nameOf.getValue(game.black)}")

        suspend fun send(racer: Racer): HttpResponse =
            app.client.post("/games/${game.gameId}/${racer.path}") {
                header("Authorization", "Bearer $white")
                contentType(ContentType.Application.Json)
                setBody("""{"expectedVersion":${racer.moves.size}${racer.more}}""")
            }

        suspend fun leave(): HttpResponse =
            app.client.post("/series/${game.stored().seriesId}/leave") { header("Authorization", "Bearer $black") }

        suspend fun view(): GameView = app.client.get("/games/${game.gameId}") { header("Authorization", "Bearer $white") }.read()

        /** Starts [first] and then [second] while the game's row is held, each once the one before it waits. */
        suspend fun inOrder(
            first: suspend () -> HttpResponse,
            second: suspend () -> HttpResponse,
        ): Pair<HttpResponse, HttpResponse> =
            coroutineScope {
                lateinit var answers: List<Deferred<HttpResponse>>
                dataSource.connection.use { holder ->
                    holder.execute("select 1 from games where id = '${game.gameId}' for update")
                    val one = async { first() }
                    awaitWaiting(1)
                    val two = async { second() }
                    awaitWaiting(2)
                    answers = listOf(one, two)
                    holder.rollback()
                }
                answers[0].await() to answers[1].await()
            }

        private suspend fun awaitWaiting(count: Int) {
            repeat(ATTEMPTS) {
                val waiting =
                    DatabaseTestSupport.count(
                        dataSource,
                        "select count(*) from pg_stat_activity where datname = current_database() and wait_event_type = 'Lock'",
                    )
                if (waiting == count) return
                delay(EVERY_MS)
            }
            error("$count requests never waited for a lock")
        }
    }

    private fun Connection.execute(sql: String) = createStatement().use { it.execute(sql) }

    private suspend inline fun <reified T> HttpResponse.read(): T = json.decodeFromString(bodyAsText())

    private fun atEachTable(block: suspend Table.(Racer) -> Unit) =
        Racer.entries.forEach { racer ->
            DatabaseTestSupport.withMigratedDatabase { dataSource ->
                val database = Databases.connect(dataSource)
                val game = PlayedGame(database)
                game.play(*racer.moves.toTypedArray())
                testApplication {
                    application { testModule(tokens.verifier(), database) }
                    Table(this, dataSource, game).apply {
                        // Opening the game is what a player does before anything else in it.
                        assertTrue(view().seriesActive)
                        block(racer)
                    }
                }
            }
        }

    @Test
    fun aCommandThatComesAfterTheLeaveIsRefusedAndShowsTheSeriesOver() =
        atEachTable { racer ->
            val (left, answer) = inOrder({ leave() }, { send(racer) })

            assertEquals(HttpStatusCode.OK, left.status, "$racer")
            assertEquals(HttpStatusCode.Conflict, answer.status, "$racer")
            val refusal = answer.read<CommandRejection>()
            assertEquals(RejectionReason.STALE_VERSION, refusal.reason, "$racer")
            val shown = assertNotNull(refusal.game)
            assertFalse(shown.seriesActive, "$racer")
            assertEquals("WHITE_WINS", shown.result, "$racer: Black resigned by leaving")
            assertEquals(view(), shown, "$racer")
            assertEquals(racer.moves.size, game.rows().size, "$racer changed nothing")
        }

    @Test
    fun aCommandThatComesBeforeTheLeaveIsAcceptedAndTheLeaveEndsWhatItLeft() =
        atEachTable { racer ->
            val (answer, left) = inOrder({ send(racer) }, { leave() })

            assertEquals(HttpStatusCode.OK, answer.status, "$racer")
            val shown = answer.read<GameView>()
            assertTrue(shown.seriesActive, "$racer")
            assertEquals(racer.moves.size + 1L, shown.version, "$racer")
            assertEquals(HttpStatusCode.OK, left.status, "$racer")
            val after = view()
            assertFalse(after.seriesActive, "$racer")
            assertEquals("WHITE_WINS", after.result, "$racer")
            assertEquals(racer.moves.size + 2L, after.version, "$racer")
            assertEquals(1, game.games.inSeries(game.stored().seriesId).size, "$racer: no rematch")
        }

    /** Nothing the server does leaves this behind today; an old series could be like it. */
    @Test
    fun aGameStillRunningInASeriesThatEndedSaysSoWhateverTheCommand() =
        DatabaseTestSupport.withMigratedDatabase { dataSource ->
            val database = Databases.connect(dataSource)
            val game = PlayedGame(database)
            game.play("e2e4", "e7e5")
            assertEquals(true, answerOf(game) { commands.redoAfterUndo(this) })
            GameSeriesRepository(database).close(game.stored().seriesId, at = Instant.now())
            assertEquals(CLOSED_SERIES, assertNotNull(GameSeriesRepository(database).find(game.stored().seriesId)).status)

            assertEquals(false, answerOf(game) { commands.makeMove(white, gameId, version, PlayedGame.uci("g1f3")) }, "a move")
            assertEquals(false, answerOf(game) { commands.undoMove(white, gameId, version) }, "an undo")
            assertEquals(false, answerOf(game) { commands.redo(white, gameId, version) }, "a redo")
            assertEquals(false, answerOf(game) { commands.offerDraw(white, gameId, version) }, "a draw offer")
            assertEquals(false, answerOf(game) { commands.declineDraw(black, gameId, version) }, "a declined draw")
        }

    private fun GameCommandService.redoAfterUndo(game: PlayedGame): CommandResult {
        game.undo(Side.BLACK)
        return redo(game.black, game.gameId, game.version)
    }

    /** Whether the answer to [command] says that the series goes on, without a read for it. */
    private fun answerOf(
        game: PlayedGame,
        command: PlayedGame.() -> CommandResult,
    ): Boolean {
        // A load is what the service learns the players' names from.
        game.commands.load(game.white, game.gameId)
        val applied = game.command() as CommandResult.Applied
        return assertNotNull(applied.surroundings, "the answer needs another read").seriesActive
    }

    private companion object {
        const val ATTEMPTS = 300
        const val EVERY_MS = 10L

        val json = Json { ignoreUnknownKeys = true }
    }
}
