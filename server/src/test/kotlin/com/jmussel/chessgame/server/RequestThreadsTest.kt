@file:OptIn(ExperimentalUuidApi::class)

package com.jmussel.chessgame.server

import com.jmussel.chessgame.server.api.CommandRejection
import com.jmussel.chessgame.server.api.GameView
import com.jmussel.chessgame.server.api.RejectionReason
import com.jmussel.chessgame.server.auth.TestTokens
import com.jmussel.chessgame.server.db.DatabaseConfig
import com.jmussel.chessgame.server.db.DatabaseTestSupport
import com.jmussel.chessgame.server.db.DatabaseThreads
import com.jmussel.chessgame.server.db.Databases
import com.jmussel.chessgame.server.db.GameRepository
import com.jmussel.chessgame.server.db.UserRepository
import com.jmussel.chessgame.server.realtime.RealtimeMessage
import com.jmussel.chessgame.server.series.seriesService
import com.jmussel.chessgame.server.series.startSeries
import com.jmussel.chessgame.server.user.Username
import com.zaxxer.hikari.HikariDataSource
import io.ktor.server.engine.EngineConnectorBuilder
import io.ktor.server.engine.applicationEnvironment
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import java.net.Socket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.WebSocket
import java.sql.Connection
import java.sql.DriverManager
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionStage
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * A request that waits for the database holds none of Ktor's request threads (`M24.9`).
 *
 * The VM has two of them. While each was held for as long as its request waited, two slow requests
 * stopped every other one, `/health` included. These tests run the real Netty server, because
 * `testApplication` has no request threads to run out of.
 *
 * Skipped when this machine has no test database (see [DatabaseTestSupport]).
 */
class RequestThreadsTest {
    private val tokens = TestTokens()
    private val json = Json { ignoreUnknownKeys = true }

    /** A game somebody else has locked holds up its own move, and nothing else. */
    @Test
    fun aMoveWaitingForItsGameHoldsUpNoOtherRequest() =
        withServer(requestThreads = 1) { server ->
            val locked = server.newGame("a")
            val other = server.newGame("b")

            val move =
                server.whileLocked(locked) {
                    val move = server.move(locked)
                    server.awaitWaitingForALock(1)

                    assertEquals(OK, server.get("/health").promptly().statusCode())
                    val loaded = server.get("/games/${other.id}", other.white).promptly()
                    assertEquals(OK, loaded.statusCode())
                    assertEquals(other.id.toString(), json.decodeFromString<GameView>(loaded.body()).gameId)

                    assertFalse(move.isDone, "the move was still waiting")
                    move
                }

            assertEquals(OK, move.eventually().statusCode())
        }

    /**
     * More requests than connections: the extra ones wait for a turn, holding neither a request
     * thread nor a place in the pool's queue, and every one of them is answered in the end.
     */
    @Test
    fun requestsBeyondThePoolWaitTheirTurnAndAreAllAnswered() =
        withServer(requestThreads = 8, connections = 2) { server ->
            val locked = server.newGame("a")
            val other = server.newGame("b")
            // The pool fills itself in the background; it is measured once it is full.
            await("a full pool") { server.pool.hikariPoolMXBean.totalConnections == 2 }

            val (moves, loads) =
                server.whileLocked(locked) {
                    val moves = List(5) { server.move(locked) }
                    server.awaitWaitingForALock(2)
                    val loads = List(3) { server.get("/games/${other.id}", other.white) }

                    repeat(SAMPLES) {
                        val pool = server.pool.hikariPoolMXBean
                        assertEquals(0, pool.threadsAwaitingConnection, "threads waiting for the pool")
                        assertTrue(pool.activeConnections <= 2, "${pool.activeConnections} connections in use")
                        Thread.sleep(SAMPLE_EVERY_MS)
                    }
                    assertEquals(OK, server.get("/health").promptly().statusCode())
                    assertTrue((moves + loads).none { it.isDone }, "all of them were still waiting")
                    moves to loads
                }

            val answers = moves.map { it.eventually() }
            assertEquals(1, answers.count { it.statusCode() == OK }, "the move is made once")
            answers.filterNot { it.statusCode() == OK }.forEach { refused ->
                assertEquals(CONFLICT, refused.statusCode())
                val rejection = json.decodeFromString<CommandRejection>(refused.body())
                assertEquals(RejectionReason.STALE_VERSION, rejection.reason)
                assertEquals(1, assertNotNull(rejection.game).version)
            }
            loads.map { it.eventually() }.forEach { loaded ->
                assertEquals(OK, loaded.statusCode())
                assertEquals(other.id.toString(), json.decodeFromString<GameView>(loaded.body()).gameId)
            }
        }

    /**
     * A player whose connection breaks while their move waits has still moved, and the opponent still
     * hears of it. Ktor leaves such a request running. If it ever cancelled one, as its
     * `HttpRequestLifecycle` plugin can, the move would be saved and the announcement lost.
     */
    @Test
    fun aMoveIsAnnouncedAlthoughTheMoverIsGone() =
        withServer(requestThreads = 1) { server ->
            val game = server.newGame("a")
            val heard = server.listen(game.black)

            server.whileLocked(game) {
                server.moveAndReset(game) { server.awaitWaitingForALock(1) }
                // Long enough for the server to notice, on the thread the move is not holding.
                assertEquals(OK, server.get("/health").promptly().statusCode())
                Thread.sleep(NOTICED_MS)
            }

            val message =
                json.decodeFromString<RealtimeMessage>(
                    heard.poll(PROMPT_SECONDS, TimeUnit.SECONDS) ?: fail("nothing was announced"),
                )
            assertEquals(game.id.toString(), message.gameId)
            assertEquals(1, message.version)

            // Last, so that the server has also finished the answer nobody is there for before it stops.
            val loaded = server.get("/games/${game.id}", game.black).promptly()
            assertEquals(1, json.decodeFromString<GameView>(loaded.body()).version)
        }

    private class Game(
        val id: Uuid,
        val white: String,
        val black: String,
    )

    /** The real server on a free port, over a pool of its own, and the ways these tests use it. */
    private inner class Server(
        val pool: HikariDataSource,
        val config: DatabaseConfig,
        private val port: Int,
    ) {
        private val client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()

        /** A new game between two new players. */
        fun newGame(pair: String): Game {
            val database = Databases.connect(pool)
            val users = UserRepository(database)
            val subjects =
                listOf("$pair-one", "$pair-two").associateBy { subject ->
                    users.resolveBySubject(subject).id.also { users.claimUsername(it, Username.of(subject)) }
                }
            val (first, second) = subjects.keys.toList()
            val id = assertNotNull(seriesService(database).startSeries(first, second).currentGameId)
            val stored = assertNotNull(GameRepository(database).load(id))
            return Game(
                id = id,
                white = tokens.tokenFor(subjects.getValue(stored.whiteUserId)),
                black = tokens.tokenFor(subjects.getValue(stored.blackUserId)),
            )
        }

        fun get(
            path: String,
            token: String? = null,
        ): CompletableFuture<HttpResponse<String>> = send(path, token) { GET() }

        /** White's first move in [game]. */
        fun move(game: Game): CompletableFuture<HttpResponse<String>> =
            send("/games/${game.id}/moves", game.white) {
                header("Content-Type", "application/json")
                POST(HttpRequest.BodyPublishers.ofString(FIRST_MOVE))
            }

        /** White's first move in [game], over a connection that is reset once [sent] returns. */
        fun moveAndReset(
            game: Game,
            sent: () -> Unit,
        ) = Socket("127.0.0.1", port).use { socket ->
            val request =
                listOf(
                    "POST /games/${game.id}/moves HTTP/1.1",
                    "Host: 127.0.0.1",
                    "Authorization: Bearer ${game.white}",
                    "Content-Type: application/json",
                    "Content-Length: ${FIRST_MOVE.length}",
                    "",
                    FIRST_MOVE,
                )
            socket.getOutputStream().apply { write(request.joinToString("\r\n").toByteArray()) }.flush()
            sent()
            // Closing without lingering sends a reset, as a broken connection does.
            socket.setSoLinger(true, 0)
        }

        /** The messages [token]'s player gets over `/ws` once connected. */
        fun listen(token: String): LinkedBlockingQueue<String> {
            val messages = LinkedBlockingQueue<String>()
            val listener =
                object : WebSocket.Listener {
                    override fun onText(
                        webSocket: WebSocket,
                        data: CharSequence,
                        last: Boolean,
                    ): CompletionStage<*>? {
                        messages += data.toString()
                        webSocket.request(1)
                        return null
                    }
                }
            client
                .newWebSocketBuilder()
                .header("Authorization", "Bearer $token")
                .buildAsync(URI("ws://127.0.0.1:$port/ws"), listener)
                .promptly()
            assertNotNull(messages.poll(PROMPT_SECONDS, TimeUnit.SECONDS), "the greeting")
            return messages
        }

        private fun send(
            path: String,
            token: String?,
            build: HttpRequest.Builder.() -> Unit,
        ): CompletableFuture<HttpResponse<String>> {
            val request = HttpRequest.newBuilder(URI("http://127.0.0.1:$port$path")).apply(build)
            token?.let { request.header("Authorization", "Bearer $it") }
            return client.sendAsync(request.build(), HttpResponse.BodyHandlers.ofString())
        }

        /** Runs [block] while a connection outside the pool holds [game]'s row, as a stuck request would. */
        fun <T> whileLocked(
            game: Game,
            block: () -> T,
        ): T =
            connect().use { holder ->
                holder.autoCommit = false
                holder.createStatement().use { it.execute("select id from games where id = '${game.id}' for update") }
                try {
                    block()
                } finally {
                    holder.rollback()
                }
            }

        /** Returns once [count] of the server's connections are waiting for a lock. */
        fun awaitWaitingForALock(count: Int) =
            connect().use { observer ->
                await("$count connections waiting for a lock") {
                    observer.createStatement().use { statement ->
                        statement.executeQuery(WAITING_FOR_A_LOCK).use { rows -> rows.next() && rows.getInt(1) == count }
                    }
                }
            }

        private fun connect(): Connection = DriverManager.getConnection(config.jdbcUrl, config.username, config.password)
    }

    private fun withServer(
        requestThreads: Int,
        connections: Int = DatabaseConfig.DEFAULT_POOL_SIZE,
        block: (Server) -> Unit,
    ) = DatabaseTestSupport.withMigratedDatabase {
        val config = assertNotNull(DatabaseTestSupport.config).copy(maximumPoolSize = connections)

        (config.dataSource() as HikariDataSource).use { pool ->
            val engine =
                embeddedServer(
                    factory = Netty,
                    environment = applicationEnvironment(),
                    configure = {
                        callGroupSize = requestThreads
                        connectors +=
                            EngineConnectorBuilder().apply {
                                host = "127.0.0.1"
                                port = 0
                            }
                    },
                ) {
                    testModule(tokens.verifier(), Databases.connect(pool), onDatabaseThread = DatabaseThreads(config))
                }
            engine.start(wait = false)
            try {
                val port =
                    runBlocking {
                        engine.engine
                            .resolvedConnectors()
                            .single()
                            .port
                    }
                block(Server(pool, config, port))
            } finally {
                engine.stop(gracePeriodMillis = 0, timeoutMillis = STOP_TIMEOUT_MS)
            }
        }
    }

    private companion object {
        const val OK = 200
        const val CONFLICT = 409

        /** Far longer than an answer takes, and far shorter than the lock is held for a request stuck behind it. */
        const val PROMPT_SECONDS = 3L

        /** Within the lock limit the server's connections have (`D077`). */
        const val EVENTUAL_SECONDS = 9L

        const val NOTICED_MS = 300L

        const val FIRST_MOVE = """{"expectedVersion":0,"from":"e2","to":"e4"}"""

        const val SAMPLES = 50
        const val SAMPLE_EVERY_MS = 10L
        const val STOP_TIMEOUT_MS = 2_000L

        const val WAITING_FOR_A_LOCK =
            "select count(*) from pg_stat_activity where datname = current_database() and wait_event_type = 'Lock'"

        fun <T> CompletableFuture<T>.promptly(): T = get(PROMPT_SECONDS, TimeUnit.SECONDS)

        fun <T> CompletableFuture<T>.eventually(): T = get(EVENTUAL_SECONDS, TimeUnit.SECONDS)

        fun await(
            what: String,
            condition: () -> Boolean,
        ) {
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(PROMPT_SECONDS)
            while (!condition()) {
                check(System.nanoTime() < deadline) { "Gave up waiting for $what" }
                Thread.sleep(SAMPLE_EVERY_MS)
            }
        }
    }
}
