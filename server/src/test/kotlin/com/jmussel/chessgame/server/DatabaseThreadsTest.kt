package com.jmussel.chessgame.server

import com.jmussel.chessgame.server.api.CurrentUser
import com.jmussel.chessgame.server.api.GameView
import com.jmussel.chessgame.server.api.GroupSummary
import com.jmussel.chessgame.server.api.SeriesSummary
import com.jmussel.chessgame.server.auth.TestTokens
import com.jmussel.chessgame.server.db.DatabaseConfig
import com.jmussel.chessgame.server.db.DatabaseTestSupport
import com.jmussel.chessgame.server.db.DatabaseThreads
import com.jmussel.chessgame.server.db.Databases
import com.jmussel.chessgame.server.realtime.RealtimeMessage
import com.jmussel.chessgame.server.realtime.nextMessage
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.application.Application
import io.ktor.server.routing.RoutingNode
import io.ktor.server.routing.RoutingRoot
import io.ktor.server.routing.getAllRoutes
import io.ktor.server.routing.routing
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import io.ktor.websocket.WebSocketSession
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import java.sql.Connection
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import javax.sql.DataSource
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Every database call goes through [DatabaseThreads], and nothing else does (`M24.9`).
 *
 * Skipped when this machine has no test database (see [DatabaseTestSupport]).
 */
class DatabaseThreadsTest {
    private val tokens = TestTokens()
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Plays through every route the server has, with a [DataSource] that notes any connection taken on
     * a thread that is not one of [DatabaseThreads]'. The routes come from Ktor, so one added later
     * fails this test until it is exercised here.
     */
    @Test
    fun noRouteTakesAConnectionOnAnotherThread() =
        DatabaseTestSupport.withMigratedDatabase { dataSource ->
            Executors.newFixedThreadPool(DatabaseConfig.DEFAULT_POOL_SIZE, ::DatabaseThread).asCoroutineDispatcher().use { dispatcher ->
                val guarded = GuardedDataSource(dataSource)
                val exercised = ConcurrentHashMap.newKeySet<RoutingNode>()
                var all = emptyList<RoutingNode>()

                testApplication {
                    application {
                        testModule(tokens.verifier(), Databases.connect(guarded), onDatabaseThread = DatabaseThreads(dispatcher))
                        exercised.collectFrom(this)
                        all = routing { }.getAllRoutes()
                    }
                    useEveryRoute()
                }

                assertTrue(all.isNotEmpty(), "the server has routes")
                assertEquals(
                    emptyList(),
                    all.filterNot { it in exercised }.map { it.toString() }.sorted(),
                    "routes this test does not exercise",
                )
                assertEquals(emptySet(), guarded.takenElsewhere.toSortedSet(), "connections taken on another thread")
                assertTrue(guarded.taken.get() > 0, "the routes used the guarded data source")
                assertEquals(1, guarded.mostHeldByAThread.get(), "a nested transaction shares its connection")
            }
        }

    /**
     * The opponent hears of a move as soon as it is saved, however long the mover's own answer then
     * waits for a database thread. It needs one when the server has not seen the players' names since it
     * started, so nothing may load the game first.
     */
    @Test
    fun aMoveIsAnnouncedBeforeItsAnswerIsRead() =
        DatabaseTestSupport.withMigratedDatabase { dataSource ->
            Executors.newFixedThreadPool(DatabaseConfig.DEFAULT_POOL_SIZE).asCoroutineDispatcher().use { dispatcher ->
                val held = HoldingDispatcher(dispatcher)
                testApplication {
                    application { testModule(tokens.verifier(), Databases.connect(dataSource), onDatabaseThread = DatabaseThreads(held)) }
                    val series = startSeries()
                    val gameId = assertNotNull(series.currentGameId)
                    val white = subjectOfWhite(dataSource, gameId)
                    val socket = connect(if (white == JORDAN) ALEX else JORDAN)

                    coroutineScope {
                        // The sign-in and the move run; the read of the opponent and the series is held.
                        held.holdAfter(2)
                        val answer = async { command(gameId, white, "moves", 0, MOVE.format("e2", "e4")) }

                        assertEquals(RealtimeMessage.GAME_UPDATED, socket.nextMessage().type)
                        assertFalse(answer.isCompleted, "the mover's answer was still waiting")

                        held.release()
                        assertEquals(HttpStatusCode.OK, answer.await().status)
                    }
                }
            }
        }

    private suspend fun ApplicationTestBuilder.useEveryRoute() {
        ok(HttpMethod.Get, "/health")
        ok(HttpMethod.Get, "/health/database")

        val series = startSeries()
        ok(HttpMethod.Get, "/users/Alex", JORDAN)
        ok(HttpMethod.Get, "/users", JORDAN)
        ok(HttpMethod.Post, "/friends", JORDAN, "Alex")
        ok(HttpMethod.Get, "/friends", JORDAN)

        val group = json.decodeFromString<GroupSummary>(ok(HttpMethod.Post, "/groups", JORDAN, "Club"))
        ok(HttpMethod.Post, "/groups/${group.groupId}/members", JORDAN, "Alex")
        ok(HttpMethod.Get, "/groups", JORDAN)
        ok(HttpMethod.Get, "/groups/${group.groupId}/members", JORDAN)
        val alex = json.decodeFromString<CurrentUser>(ok(HttpMethod.Get, "/me", ALEX))
        ok(HttpMethod.Get, "/profiles/${alex.userId}", JORDAN)
        ok(HttpMethod.Delete, "/groups/${group.groupId}/members/me", ALEX)
        ok(HttpMethod.Delete, "/friends/Alex", JORDAN)

        val socket = connect(JORDAN)
        val drawn = playToAnAgreedDraw(assertNotNull(series.currentGameId))
        assertEquals(RealtimeMessage.GAME_UPDATED, socket.nextMessage().type)

        val claimed = nextGame()
        assertTrue(claimed != drawn, "the draw started a rematch")
        val (white, black) = sides(claimed)
        repeat(2) {
            play(claimed, white, "g1", "f3")
            play(claimed, black, "g8", "f6")
            play(claimed, white, "f3", "g1")
            play(claimed, black, "f6", "g8")
        }
        applied(claimed, white, "draw-claims", """{"expectedVersion":%d,"claim":"THREEFOLD_REPETITION"}""")
        ok(HttpMethod.Get, "/games/$claimed/review", JORDAN)

        applied(nextGame(), JORDAN, "resignation")

        ok(HttpMethod.Get, "/dashboard", JORDAN)
        ok(HttpMethod.Get, "/history", JORDAN)
        ok(HttpMethod.Post, "/series/${series.seriesId}/leave", JORDAN)
    }

    /** Every undo, redo and draw-offer command, and a refused one, which also reads the opponent. */
    private suspend fun ApplicationTestBuilder.playToAnAgreedDraw(gameId: String): String {
        val (white, black) = sides(gameId)

        play(gameId, white, "e2", "e4")
        assertEquals(HttpStatusCode.Conflict, command(gameId, black, "moves", 0, MOVE.format("e7", "e5")).status)
        applied(gameId, white, "undo")
        applied(gameId, white, "redo")
        play(gameId, black, "e7", "e5")
        applied(gameId, white, "undo-request")
        applied(gameId, black, "undo-request/decline")
        applied(gameId, white, "undo-request")
        applied(gameId, black, "undo-request/accept")
        play(gameId, white, "d2", "d4")
        applied(gameId, white, "draw-offer")
        applied(gameId, black, "draw-offer/decline")
        play(gameId, black, "d7", "d5")
        applied(gameId, black, "draw-offer")
        applied(gameId, white, "draw-offer/accept")

        return gameId
    }

    private suspend fun ApplicationTestBuilder.startSeries(): SeriesSummary {
        ok(HttpMethod.Post, "/username", JORDAN, "Jordan")
        ok(HttpMethod.Post, "/username", ALEX, "Alex")
        return json.decodeFromString(ok(HttpMethod.Post, "/series", JORDAN, "Alex"))
    }

    /** The pair's current game, which a finished one has already been replaced by. */
    private suspend fun ApplicationTestBuilder.nextGame(): String =
        assertNotNull(json.decodeFromString<SeriesSummary>(ok(HttpMethod.Post, "/series", JORDAN, "Alex")).currentGameId)

    private suspend fun ApplicationTestBuilder.view(gameId: String): GameView =
        json.decodeFromString(ok(HttpMethod.Get, "/games/$gameId", JORDAN))

    /** White, then Black. Colours are random (`D014`). */
    private suspend fun ApplicationTestBuilder.sides(gameId: String): Pair<String, String> =
        if (view(gameId).yourSide == "WHITE") JORDAN to ALEX else ALEX to JORDAN

    /** Who plays White, read past the server, which so learns no names from it. */
    private fun subjectOfWhite(
        dataSource: DataSource,
        gameId: String,
    ): String =
        dataSource.connection.use { connection ->
            connection.createStatement().use { statement ->
                statement
                    .executeQuery(
                        "select auth_subject from user_auth_subjects join game_participants using (user_id) " +
                            "where game_id = '$gameId' and seat_index = 0",
                    ).use { rows ->
                        check(rows.next())
                        rows.getString(1)
                    }
            }
        }

    private suspend fun ApplicationTestBuilder.play(
        gameId: String,
        player: String,
        from: String,
        to: String,
    ) = applied(gameId, player, "moves", MOVE.format(from, to))

    /** Sends a command at the game's current version, which must be accepted. */
    private suspend fun ApplicationTestBuilder.applied(
        gameId: String,
        player: String,
        command: String,
        body: String = """{"expectedVersion":%d}""",
    ) {
        val response = command(gameId, player, command, view(gameId).version, body)
        assertEquals(HttpStatusCode.OK, response.status, "$command: ${response.bodyAsText()}")
    }

    /** [body] has a `%d` where the version goes. */
    private suspend fun ApplicationTestBuilder.command(
        gameId: String,
        player: String,
        command: String,
        version: Long,
        body: String,
    ): HttpResponse =
        client.request("/games/$gameId/$command") {
            method = HttpMethod.Post
            header("Authorization", "Bearer ${tokens.tokenFor(player)}")
            contentType(ContentType.Application.Json)
            setBody(body.format(version))
        }

    private suspend fun ApplicationTestBuilder.ok(
        method: HttpMethod,
        path: String,
        player: String? = null,
        body: String? = null,
    ): String {
        val response =
            client.request(path) {
                this.method = method
                player?.let { header("Authorization", "Bearer ${tokens.tokenFor(it)}") }
                body?.let { setBody(it) }
            }
        assertTrue(response.status.value in 200..299, "${method.value} $path: ${response.status} ${response.bodyAsText()}")
        return response.bodyAsText()
    }

    private suspend fun ApplicationTestBuilder.connect(player: String): WebSocketSession =
        createClient { install(WebSockets) }
            .webSocketSession("/ws") { header("Authorization", "Bearer ${tokens.tokenFor(player)}") }
            .also { assertEquals(RealtimeMessage.CONNECTED, it.nextMessage().type) }

    private fun MutableSet<RoutingNode>.collectFrom(application: Application) =
        application.monitor.subscribe(RoutingRoot.RoutingCallStarted) { add(it.route) }

    /** A thread a connection may be taken on. */
    private class DatabaseThread(
        task: java.lang.Runnable,
    ) : Thread(task)

    /** [target], noting who takes a connection on the wrong thread and how many one thread holds at once. */
    private class GuardedDataSource(
        private val target: DataSource,
    ) : DataSource by target {
        val taken = AtomicInteger()
        val takenElsewhere = ConcurrentLinkedQueue<String>()
        val mostHeldByAThread = AtomicInteger()
        private val held = ThreadLocal.withInitial { 0 }

        override fun getConnection(): Connection {
            taken.incrementAndGet()
            if (Thread.currentThread() !is DatabaseThread) takenElsewhere += caller()
            held.set(held.get() + 1)
            mostHeldByAThread.accumulateAndGet(held.get(), ::maxOf)

            val connection = target.connection
            return object : Connection by connection {
                override fun close() {
                    held.set(held.get() - 1)
                    connection.close()
                }
            }
        }

        /** The outermost of the server's own calls that led here: a route, or the sign-in. */
        private fun caller(): String =
            Thread
                .currentThread()
                .stackTrace
                .last { it.className.startsWith(SERVER_PACKAGE) && it.lineNumber > 0 }
                .let { "${it.className.removePrefix(SERVER_PACKAGE)}:${it.lineNumber}" }
    }

    /** Runs what it is given, until it is told to hold everything after the next few. */
    private class HoldingDispatcher(
        private val target: CoroutineDispatcher,
    ) : CoroutineDispatcher() {
        private val waiting = mutableListOf<Pair<CoroutineContext, Runnable>>()
        private var allowed = Int.MAX_VALUE

        fun holdAfter(count: Int) = synchronized(this) { allowed = count }

        fun release() =
            synchronized(this) {
                allowed = Int.MAX_VALUE
                waiting.forEach { (context, block) -> target.dispatch(context, block) }
                waiting.clear()
            }

        override fun dispatch(
            context: CoroutineContext,
            block: Runnable,
        ) = synchronized(this) {
            if (allowed > 0) {
                allowed -= 1
                target.dispatch(context, block)
            } else {
                waiting += context to block
            }
        }
    }

    private companion object {
        const val JORDAN = "auth-jordan"
        const val ALEX = "auth-alex"
        const val MOVE = """{"expectedVersion":%%d,"from":"%s","to":"%s"}"""
        const val SERVER_PACKAGE = "com.jmussel.chessgame.server."
    }
}
