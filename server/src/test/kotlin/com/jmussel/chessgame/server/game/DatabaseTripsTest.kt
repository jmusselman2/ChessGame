@file:OptIn(ExperimentalUuidApi::class)

package com.jmussel.chessgame.server.game

import com.jmussel.chessgame.core.chess.Move
import com.jmussel.chessgame.server.auth.TestTokens
import com.jmussel.chessgame.server.db.DatabaseTestSupport
import com.jmussel.chessgame.server.db.DatabaseWire
import com.jmussel.chessgame.server.db.Databases
import com.jmussel.chessgame.server.db.FriendshipRepository
import com.jmussel.chessgame.server.db.GameRepository
import com.jmussel.chessgame.server.db.RoundTrip
import com.jmussel.chessgame.server.db.UserRepository
import com.jmussel.chessgame.server.series.seriesService
import com.jmussel.chessgame.server.series.startSeries
import com.jmussel.chessgame.server.testModule
import com.jmussel.chessgame.server.user.Username
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * How many times a request goes to the database and back (`M24.9`).
 *
 * The server and its database are in different regions, so each round trip costs about 28 ms, and
 * a move that made more of them as the game went on took seconds. These counts are exact, commits
 * included, and are read from the wire ([DatabaseWire]). One going up is a real cost to every
 * player: raise a number here only for something worth it.
 *
 * Skipped when this machine has no test database (see [DatabaseTestSupport]).
 */
class DatabaseTripsTest {
    private val tokens = TestTokens()

    private class Table(
        val app: ApplicationTestBuilder,
        val wire: DatabaseWire,
        val gameId: Uuid,
        val white: String,
        val black: String,
    ) {
        var version = 0L

        /** The round trips of the next move of [LONG_GAME], over HTTP. */
        fun playNext(): List<RoundTrip> {
            val move = LONG_GAME[version.toInt()]
            val body = """{"expectedVersion":$version,"from":"${move.from}","to":"${move.to}"}"""
            val trips = post(if (version % 2 == 0L) white else black, "moves", body)
            version += 1
            return trips
        }

        fun post(
            token: String,
            command: String,
            body: String = """{"expectedVersion":$version}""",
        ): List<RoundTrip> =
            wire.roundTripsOf {
                runBlocking {
                    val response =
                        app.client.post("/games/$gameId/$command") {
                            header("Authorization", "Bearer $token")
                            contentType(ContentType.Application.Json)
                            setBody(body)
                        }
                    assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
                }
            }

        fun load(): List<RoundTrip> =
            wire.roundTripsOf {
                runBlocking {
                    val response = app.client.get("/games/$gameId") { header("Authorization", "Bearer $white") }
                    assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
                }
            }
    }

    private fun atATable(block: suspend (Table) -> Unit) =
        DatabaseTestSupport.withMigratedDatabase {
            DatabaseWire(assertNotNull(DatabaseTestSupport.config)).use { wire ->
                val dataSource = wire.config.dataSource()
                try {
                    val database = Databases.connect(dataSource)
                    val users = UserRepository(database)
                    val (first, second) =
                        listOf("One", "Two").map { name ->
                            val id = users.resolveBySubject("auth-$name").id
                            users.claimUsername(id, Username.of("Player$name"))
                            id
                        }
                    FriendshipRepository(database).add(first, second)
                    val gameId = assertNotNull(seriesService(database).startSeries(first, second).currentGameId)
                    val firstIsWhite = assertNotNull(GameRepository(database).load(gameId)).whiteUserId == first
                    val (white, black) = if (firstIsWhite) "One" to "Two" else "Two" to "One"

                    testApplication {
                        application { testModule(tokens.verifier(), database) }
                        val table = Table(this, wire, gameId, tokens.tokenFor("auth-$white"), tokens.tokenFor("auth-$black"))
                        // Each player's first request also records that they were seen (`D010`).
                        listOf(table.white, table.black).forEach { token ->
                            client.get("/games/$gameId") { header("Authorization", "Bearer $token") }
                        }
                        block(table)
                    }
                } finally {
                    (dataSource as AutoCloseable).close()
                }
            }
        }

    /** The number of moves already played must not matter: the first, the tenth and the eightieth. */
    @Test
    fun aMoveInsertsOneRowIntoTheHistoryAndDeletesNone() {
        atATable { table ->
            for (ply in 1..80) {
                val trips = table.playNext()
                if (ply in MEASURED_MOVES) {
                    assertEquals(1, trips.sumOf { it.count("INSERT INTO", "moves") }, "rows move $ply inserts")
                    assertEquals(0, trips.sumOf { it.count("DELETE FROM", "moves") }, "deletes move $ply sends")
                }
            }
        }
    }

    private companion object {
        val MEASURED_MOVES = listOf(1, 10, 80)

        /** How many of these trips happen up to and including the commit that saves the game. */
        fun List<RoundTrip>.throughTheSave(): Int {
            val update = indexOfFirst { it.count("UPDATE", "games") > 0 }
            return (update until size).first { this[it].isCommit } + 1
        }

        /** A legal game of 84 plies with no capture, check or draw: the load tool's script. */
        val LONG_GAME: List<Move> =
            listOf("2" to "7", "3" to "6").flatMap { (white, black) ->
                "bcdefgh".flatMap { file ->
                    listOf(
                        Move.of("$file$white", "$file${white.toInt() + 1}"),
                        Move.of("$file$black", "$file${black.toInt() - 1}"),
                        Move.of("b1", "a3"),
                        Move.of("b8", "a6"),
                        Move.of("a3", "b1"),
                        Move.of("a6", "b8"),
                    )
                }
            }
    }
}
