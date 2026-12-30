@file:OptIn(ExperimentalUuidApi::class)

package com.jmussel.chessgame.server.db

import com.jmussel.chessgame.server.api.GameView
import com.jmussel.chessgame.server.auth.TestTokens
import com.jmussel.chessgame.server.game.PlayedGame
import com.jmussel.chessgame.server.testModule
import com.zaxxer.hikari.HikariDataSource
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.sql.Connection
import java.sql.DriverManager
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.uuid.ExperimentalUuidApi

/**
 * A connection is used without a test unless it was idle for 30 seconds (`M24.9`), and one that was
 * cut meanwhile costs the player nothing: not an error, not a move, not a second one.
 *
 * Skipped when this machine has no test database (see [DatabaseTestSupport]).
 */
class IdleConnectionTest {
    private val tokens = TestTokens()

    /** How often HikariCP tests a connection that was idle for [idleMs] before it hands it out. */
    private fun checksAfter(idleMs: Long): Int {
        val config = DatabaseTestSupport.config ?: return 0
        return DatabaseWire(config).use { wire ->
            (wire.config.dataSource() as HikariDataSource).use { pool ->
                fun use() =
                    pool.connection.use { connection ->
                        connection.createStatement().use { it.execute("select 1") }
                        connection.commit()
                    }
                use()
                Thread.sleep(idleMs)
                wire.connectionChecksOf(::use)
            }
        }
    }

    /** Longer than HikariCP's own half a second, so this fails if the setting does not reach the pool. */
    @Test
    fun aConnectionIdleForLessThanThirtySecondsIsNotTested() {
        assertEquals(0, checksAfter(idleMs = 900))
        assertEquals("30000", System.getProperty(IDLE_CHECK_PROPERTY))
    }

    @Test
    fun aValueGivenToTheServerIsKept() {
        if (!DatabaseTestSupport.isAvailable) return
        val before = System.setProperty(IDLE_CHECK_PROPERTY, "100")
        try {
            assertEquals(1, checksAfter(idleMs = 400), "tested after 100 ms, as asked")
            assertEquals("100", System.getProperty(IDLE_CHECK_PROPERTY))
        } finally {
            if (before == null) System.clearProperty(IDLE_CHECK_PROPERTY) else System.setProperty(IDLE_CHECK_PROPERTY, before)
        }
    }

    private inner class Server(
        val app: ApplicationTestBuilder,
        val game: PlayedGame,
        val pool: HikariDataSource,
        val config: DatabaseConfig,
    ) {
        private val nameOf = listOf("One", "Two").associateBy { game.users.resolveBySubject("auth-$it").id }
        val white = tokens.tokenFor("auth-${nameOf.getValue(game.white)}")
        val black = tokens.tokenFor("auth-${nameOf.getValue(game.black)}")

        suspend fun load(token: String = white): HttpResponse =
            app.client.get("/games/${game.gameId}") { header("Authorization", "Bearer $token") }

        suspend fun move(
            token: String,
            version: Int,
            move: String,
        ): HttpResponse =
            app.client.post("/games/${game.gameId}/moves") {
                header("Authorization", "Bearer $token")
                contentType(ContentType.Application.Json)
                setBody("""{"expectedVersion":$version,"from":"${move.take(2)}","to":"${move.drop(2)}"}""")
            }

        /** Uses every connection, so that none is idle long enough to be tested, and cuts them all. */
        fun cutEveryConnection() {
            val all = List(pool.maximumPoolSize) { pool.connection }
            val servers = all.map { it.backend() }
            all.forEach { it.close() }
            assertEquals(DatabaseConfig.DEFAULT_POOL_SIZE, servers.toSet().size)
            outside { connection -> servers.forEach { connection.cut(it) } }
        }

        /** Cuts the connection that waits for the game's row, which [block] holds meanwhile. */
        suspend fun cutWhileWaiting(block: suspend () -> HttpResponse): HttpResponse =
            coroutineScope {
                val holder = DriverManager.getConnection(config.jdbcUrl, config.username, config.password)
                holder.use {
                    holder.autoCommit = false
                    holder.createStatement().use { it.execute("select 1 from games where id = '${game.gameId}' for update") }
                    val answer = async { block() }
                    withContext(Dispatchers.IO) {
                        outside { connection -> connection.awaitOne("$WAITING limit 1").let { connection.cut(it) } }
                    }
                    holder.rollback()
                    answer.await()
                }
            }

        private fun <T> outside(block: (Connection) -> T): T =
            DriverManager.getConnection(config.jdbcUrl, config.username, config.password).use(block)
    }

    private fun Connection.backend(): Int = one("select pg_backend_pid()") ?: error("no backend")

    /** Ends that connection as a restarting database does, and waits until it is gone. */
    private fun Connection.cut(backend: Int) {
        one("select 1 from pg_terminate_backend($backend, ${TimeUnit.SECONDS.toMillis(LIMIT_SECONDS)}) as gone where gone")
            ?: error("backend $backend is still there")
    }

    private fun Connection.awaitOne(sql: String): Int {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(LIMIT_SECONDS)
        while (true) {
            one(sql)?.let { return it }
            check(System.nanoTime() < deadline) { "Nothing for: $sql" }
            Thread.sleep(EVERY_MS)
        }
    }

    private fun Connection.one(sql: String): Int? =
        createStatement().use { statement -> statement.executeQuery(sql).use { if (it.next()) it.getInt(1) else null } }

    private fun withServer(block: suspend Server.() -> Unit) =
        DatabaseTestSupport.withMigratedDatabase { dataSource ->
            val config = assertNotNull(DatabaseTestSupport.config)
            val game = PlayedGame(Databases.connect(dataSource))
            (config.dataSource() as HikariDataSource).use { pool ->
                testApplication {
                    application { testModule(tokens.verifier(), Databases.connect(pool)) }
                    Server(this, game, pool, config).block()
                }
            }
        }

    @Test
    fun theNextReadAndTheNextMoveSucceedAfterEveryConnectionIsCut() =
        withServer {
            assertEquals(HttpStatusCode.OK, load().status)

            cutEveryConnection()
            val read = load()
            assertEquals(HttpStatusCode.OK, read.status, read.bodyAsText())

            cutEveryConnection()
            val moved = move(white, 0, "e2e4")
            assertEquals(HttpStatusCode.OK, moved.status, moved.bodyAsText())

            cutEveryConnection()
            val answered = move(black, 1, "e7e5")
            assertEquals(HttpStatusCode.OK, answered.status, answered.bodyAsText())

            assertPlayed("e2e4", "e7e5")
        }

    @Test
    fun requestsThatMeetTheCutTogetherAllSucceed() =
        withServer {
            assertEquals(HttpStatusCode.OK, load().status)
            cutEveryConnection()

            coroutineScope {
                val move = async { move(white, 0, "e2e4") }
                val loads = List(pool.maximumPoolSize * 2) { async { load(if (it % 2 == 0) white else black) } }
                assertEquals(HttpStatusCode.OK, move.await().status)
                loads.forEach { assertEquals(HttpStatusCode.OK, it.await().status) }
            }

            assertPlayed("e2e4")
        }

    @Test
    fun aMoveWhoseConnectionIsCutWhileItWaitsIsMadeOnce() =
        withServer {
            assertEquals(HttpStatusCode.OK, load().status)

            val moved = cutWhileWaiting { move(white, 0, "e2e4") }

            assertEquals(HttpStatusCode.OK, moved.status, moved.bodyAsText())
            assertPlayed("e2e4")
        }

    /** Each move is there once: in the history, in the version and in the audit trail. */
    private suspend fun Server.assertPlayed(vararg moves: String) {
        assertEquals(moves.toList(), game.rows().map { it.move })
        assertEquals(moves.size.toLong(), json.decodeFromString<GameView>(load().bodyAsText()).version)
        assertEquals(moves.size, game.games.auditTrail(game.gameId).count { it == "MoveMade" })
    }

    private companion object {
        const val IDLE_CHECK_PROPERTY = "com.zaxxer.hikari.aliveBypassWindowMs"
        const val LIMIT_SECONDS = 5L
        const val EVERY_MS = 10L
        const val WAITING =
            "select pid from pg_stat_activity where datname = current_database() and wait_event_type = 'Lock'"

        val json = Json { ignoreUnknownKeys = true }
    }
}
