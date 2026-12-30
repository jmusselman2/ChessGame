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
import kotlin.test.assertTrue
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
        val whiteSubject: String,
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
            status: HttpStatusCode = HttpStatusCode.OK,
        ): List<RoundTrip> =
            wire.roundTripsOf {
                runBlocking {
                    val response =
                        app.client.post("/games/$gameId/$command") {
                            header("Authorization", "Bearer $token")
                            contentType(ContentType.Application.Json)
                            setBody(body)
                        }
                    assertEquals(status, response.status, response.bodyAsText())
                }
            }

        fun load(token: String = white): List<RoundTrip> =
            wire.roundTripsOf {
                runBlocking {
                    val response = app.client.get("/games/$gameId") { header("Authorization", "Bearer $token") }
                    assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
                }
            }
    }

    /** Unless [opened], nobody has loaded the game yet, so the server has not seen the players' names. */
    private fun atATable(
        opened: Boolean = true,
        block: suspend (Table) -> Unit,
    ) = DatabaseTestSupport.withMigratedDatabase {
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
                    val table = Table(this, wire, gameId, tokens.tokenFor("auth-$white"), tokens.tokenFor("auth-$black"), "auth-$white")
                    // Each player's first request checks who they are and records that they were seen (`D010`).
                    listOf(table.white, table.black).forEach { token ->
                        client.get(if (opened) "/games/$gameId" else "/me") { header("Authorization", "Bearer $token") }
                    }
                    block(table)
                }
            } finally {
                (dataSource as AutoCloseable).close()
            }
        }
    }

    /**
     * One transaction: lock the series, lock the game, read its seats and
     * its moves, write the game, the move, the audit event and the player's activity in one statement
     * ([writeMove][com.jmussel.chessgame.server.db.writeMove]), and commit. The answer reads nothing more.
     */
    @Test
    fun aMoveMakesTheSameTripsHoweverLongTheGameIs() {
        atATable { table ->
            for (ply in 1..80) {
                val trips = table.playNext()
                if (ply in MEASURED_MOVES) {
                    assertEquals(MOVE_TRIPS_THROUGH_COMMIT, trips.throughTheSave(), "move $ply, up to its commit: ${trips.show()}")
                    assertEquals(MOVE_TRIPS_THROUGH_COMMIT, trips.size, "move $ply in all: ${trips.show()}")
                }
            }
        }
    }

    /** The game with everyone in it, its moves, and a commit. */
    @Test
    fun aLoadMakesTheSameTripsHoweverLongTheGameIs() {
        atATable { table ->
            table.load().let { assertEquals(LOAD_TRIPS, it.size, "before a move: ${it.show()}") }
            for (ply in 1..80) {
                table.playNext()
                if (ply in MEASURED_MOVES) table.load().let { assertEquals(LOAD_TRIPS, it.size, "after move $ply: ${it.show()}") }
            }
        }
    }

    /** Every other count here is of a caller whose sign-in is remembered. */
    @Test
    fun aTokenTheServerHasNotJustCheckedCostsTwoTripsOnce() {
        atATable { table ->
            val another = tokens.tokenFor(table.whiteSubject)
            table.load(another).let { assertEquals(LOAD_TRIPS + SIGN_IN_TRIPS, it.size, it.show()) }
            table.load(another).let { assertEquals(LOAD_TRIPS, it.size, it.show()) }
        }
    }

    @Test
    fun undoingAndRedoingMakeNoMoreTripsForTwoMovesThanForOne() {
        atATable { table ->
            repeat(4) { table.playNext() }
            val undo = table.post(table.black, "undo")
            table.version += 1
            val redo = table.post(table.black, "redo")
            table.version += 1
            table.post(table.white, "undo-request")
            table.version += 1
            val undoOfTwo = table.post(table.black, "undo-request/accept")
            table.version += 1
            val redoOfTwo = table.post(table.white, "redo")

            assertEquals(2, redoOfTwo.sumOf { it.count("INSERT INTO", "moves") }, "both moves are restored")
            assertEquals(1, undoOfTwo.sumOf { it.count("DELETE FROM", "moves") }, "both moves go in one delete")
            listOf(undo, redo, undoOfTwo, redoOfTwo).forEach { trips ->
                assertEquals(UNDO_TRIPS_THROUGH_COMMIT, trips.throughTheSave(), trips.show())
                assertEquals(UNDO_TRIPS_THROUGH_COMMIT, trips.size, trips.show())
            }
        }
    }

    /** What nobody can know without reading: a name not seen since the server started, and a refusal's series. */
    @Test
    fun anAnswerReadsTheNamesOnceAndARefusalReadsTheSeriesEveryTime() {
        atATable(opened = false) { table ->
            assertEquals(MOVE_TRIPS_THROUGH_COMMIT + SURROUNDINGS_TRIPS, table.playNext().size, "names not known yet")
            assertEquals(MOVE_TRIPS_THROUGH_COMMIT, table.playNext().size, "names known")

            repeat(2) {
                val refused = table.post(table.white, "moves", """{"expectedVersion":0,"from":"e2","to":"e4"}""", HttpStatusCode.Conflict)
                assertEquals(REFUSED_MOVE_TRIPS + SURROUNDINGS_TRIPS, refused.size, refused.show())
            }
        }
    }

    /** Leave takes the two rows in this order too, so the two can never wait for each other (`D095`). */
    @Test
    fun aMoveLocksItsSeriesBeforeItsGame() {
        atATable { table ->
            val statements = table.playNext().flatMap { it.statements }
            val series = statements.indexOfFirst { "FROM game_series" in it && it.endsWith("FOR NO KEY UPDATE") }
            val game = statements.indexOfFirst { "FROM games" in it && it.endsWith("FOR UPDATE") }

            assertTrue(series in 0 until game, statements.joinToString("\n"))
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

        const val MOVE_TRIPS_THROUGH_COMMIT = 6

        /** An undo or a redo locks its game's row alone. */
        const val UNDO_TRIPS_THROUGH_COMMIT = 8

        /** Both locks, the seats and the moves, and a commit with nothing written. */
        const val REFUSED_MOVE_TRIPS = 5

        /** After the commit and the announcement: who the players are and whether the series goes on. */
        const val SURROUNDINGS_TRIPS = 2
        const val LOAD_TRIPS = 3

        /** Reading who a token's subject is, and a commit, when its sign-in is not remembered (`D122`). */
        const val SIGN_IN_TRIPS = 2

        fun List<RoundTrip>.show(): String = joinToString("") { "\n  " + it.statements.joinToString("; ") { sql -> sql.take(90) } }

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
