package com.jmussel.chessgame.app

import com.jmussel.chessgame.api.ChessApiClient
import com.jmussel.chessgame.api.ChessServerConfig
import com.jmussel.chessgame.api.CurrentUserDto
import com.jmussel.chessgame.api.RealtimeMessageDto
import com.jmussel.chessgame.api.RealtimeSource
import com.jmussel.chessgame.api.ServerWakePolicy
import com.jmussel.chessgame.api.UserSummaryDto
import com.jmussel.chessgame.auth.AnonymousSession
import com.jmussel.chessgame.auth.InMemorySessionStore
import com.jmussel.chessgame.auth.SessionStore
import com.jmussel.chessgame.auth.SupabaseConfig
import com.jmussel.chessgame.core.chess.ChessGame
import com.jmussel.chessgame.core.chess.ChessRules
import com.jmussel.chessgame.core.chess.Move
import com.jmussel.chessgame.core.chess.Side
import com.jmussel.chessgame.core.chess.Square
import com.jmussel.chessgame.local.LocalGameKind
import com.jmussel.chessgame.local.LocalGameStore
import com.jmussel.chessgame.local.inMemoryLocalGameStore
import com.jmussel.chessgame.navigation.AppNavigation
import com.jmussel.chessgame.navigation.Destination
import com.jmussel.chessgame.ui.board.BoardInteraction
import com.jmussel.chessgame.ui.board.BoardUiState
import com.jmussel.chessgame.ui.dashboard.DashboardSections
import com.jmussel.chessgame.ui.game.AfterGame
import com.jmussel.chessgame.ui.game.GameSync
import com.jmussel.chessgame.ui.game.OnlineGame
import com.jmussel.chessgame.ui.game.OnlineGameState
import com.jmussel.chessgame.ui.history.HistoryList
import com.jmussel.chessgame.ui.onboarding.UsernameClaim
import com.jmussel.chessgame.ui.review.OnlineReviewState
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The application shell: what it is showing, what the screens are built from, and how
 * startup gets it there.
 *
 * Runs on the JVM against Ktor's `MockEngine`, so there is no Android runtime and no
 * network. The model's coroutines run on a test dispatcher, so "loading" is a state a test
 * can actually observe.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ChessAppTest {
    // Written by the engine from whichever coroutine made the request and read by assertions
    // while another job may still be sending: a snapshot-safe list keeps that honest.
    private val requests = CopyOnWriteArrayList<HttpRequestData>()

    /** Every model this test built, so the jobs they started can be stopped afterwards. */
    private val models = mutableListOf<ChessAppViewModel>()

    private val dispatcher = StandardTestDispatcher()

    /**
     * A connection that stays open and says nothing.
     *
     * The default for tests that are not about realtime: a source that ended would have the
     * model waiting to reconnect for the rest of the test.
     */
    private val silentRealtime = RealtimeSource { flow { awaitCancellation() } }

    private val storedSession =
        AnonymousSession(
            accessToken = "access-1",
            refreshToken = "refresh-1",
            userId = "auth-user-1",
            expiresAtEpochSeconds = Long.MAX_VALUE,
        )

    private val newSession =
        """
        {
          "access_token": "access-2",
          "refresh_token": "refresh-2",
          "expires_in": 3600,
          "expires_at": 9223372036854775807,
          "token_type": "bearer",
          "user": { "id": "auth-user-2", "is_anonymous": true }
        }
        """.trimIndent()

    @Before
    fun useTheTestDispatcher() {
        Dispatchers.setMain(dispatcher)
    }

    /**
     * Stops everything the models under test started.
     *
     * A real model is cleared with its `Activity`; here nothing clears it, and a realtime
     * loop left running would still be using `Dispatchers.Main` when the next test sets it.
     */
    @After
    fun releaseTheTestDispatcher() {
        models.forEach { model ->
            listOf(
                model.startupJob,
                model.usernameClaimJob,
                model.friendsJob,
                model.dashboardJob,
                model.gameJob,
                model.moveJob,
                model.updatesJob,
            ).forEach { job -> job?.cancel() }
        }

        Dispatchers.resetMain()
    }

    /**
     * One engine for both APIs, as the app has one client for both.
     *
     * An auth path hands out [newSession], `/me` reports [username] until a name is claimed
     * and the claimed name after, `/username` accepts the name that was sent, or attaches to
     * [existingName] — with its own casing and its own user id — when the name sent matches
     * it (`D082`), `/friends` lists [friends] or accepts one, a lookup finds whoever
     * was asked for, a removal answers [removalOutcome], and `/series` opens a series on
     * [currentGameId]. The first [refusals] calls — to [refusalPath], or to anything when
     * that is null — are refused instead, which is how a failure and then a retry are
     * staged.
     */
    private fun httpClient(
        username: String? = null,
        friends: List<String> = emptyList(),
        games: List<String> = emptyList(),
        canUndo: Boolean = false,
        canRequestUndo: Boolean = false,
        undoRequestFromYou: Boolean? = null,
        canRedo: Boolean = false,
        claims: List<String> = emptyList(),
        yourTurn: Boolean = true,
        removalOutcome: String = "Removed",
        currentGameId: String? = "game-1",
        nextGameId: String? = null,
        nextSide: String = "WHITE",
        finished: Boolean = false,
        finishedGames: List<String> = emptyList(),
        seriesClosed: Boolean = false,
        finishOnSecondRead: Boolean = false,
        refusals: Int = 0,
        refusalPath: String? = null,
        refusalStatus: HttpStatusCode = HttpStatusCode.ServiceUnavailable,
        refusalBody: String = "nope",
        existingName: String? = null,
        hasStarted: Boolean = false,
        opponentLeftFirst: Boolean = false,
        goneAfterFirstRead: Boolean = false,
        canOfferDraw: Boolean = false,
        drawOfferFromYou: Boolean? = null,
    ): HttpClient {
        var claimed: String? = null
        var refused = 0
        var gameReads = 0
        var leftSeries = false
        val engine =
            mockEngineOn(dispatcher.scheduler) { request ->
                requests += request
                val path = request.url.encodedPath
                val refusable = refusalPath == null || refusalPath == path
                val refuse = refusable && refused < refusals
                if (refusable) refused++
                val gameRead = path.startsWith("/games/") && !path.removePrefix("/games/").contains("/")
                if (gameRead) gameReads++
                // The game was deleted when a player left before anyone moved (`D095`).
                val gone = goneAfterFirstRead && gameRead && gameReads > 1
                if (!refuse && path.endsWith("/leave")) leftSeries = true
                if (!refuse && path == "/username") {
                    claimed = existingName?.takeIf { it.equals(sentText(request), ignoreCase = true) } ?: sentText(request)
                }

                respond(
                    content =
                        if (gone) {
                            "No such game"
                        } else if (refuse) {
                            refusalBody
                        } else {
                            replyTo(
                                request,
                                path,
                                Replies(
                                    username = claimed ?: username,
                                    userId = if (claimed != null && claimed == existingName) "server-existing" else "server-1",
                                    friends = friends,
                                    games = games,
                                    removalOutcome = removalOutcome,
                                    currentGameId = currentGameId,
                                    canUndo = canUndo,
                                    canRequestUndo = canRequestUndo,
                                    undoRequestFromYou = undoRequestFromYou,
                                    canRedo = canRedo,
                                    claims = claims,
                                    yourTurn = yourTurn,
                                    nextGameId = nextGameId,
                                    nextSide = nextSide,
                                    finished = finished || (finishOnSecondRead && gameReads > 1),
                                    finishedGames = finishedGames,
                                    seriesClosed = seriesClosed,
                                    seriesLeft = leftSeries,
                                    hasStarted = hasStarted,
                                    opponentLeftFirst = opponentLeftFirst,
                                    canOfferDraw = canOfferDraw,
                                    drawOfferFromYou = drawOfferFromYou,
                                ),
                            )
                        },
                    status =
                        when {
                            gone -> HttpStatusCode.NotFound
                            refuse -> refusalStatus
                            else -> HttpStatusCode.OK
                        },
                    headers = headersOf("Content-Type", ContentType.Application.Json.toString()),
                )
            }

        return HttpClient(engine) {
            install(ContentNegotiation) { json(ChessApiClient.Json) }
        }
    }

    /** Everything the stubbed server has to say, so one parameter carries it all. */
    private data class Replies(
        val username: String? = "Jordan",
        val userId: String = "server-1",
        val friends: List<String> = emptyList(),
        val games: List<String> = emptyList(),
        val removalOutcome: String = "Removed",
        val currentGameId: String? = "game-1",
        val canUndo: Boolean = false,
        val canRequestUndo: Boolean = false,
        val undoRequestFromYou: Boolean? = null,
        val canRedo: Boolean = false,
        val claims: List<String> = emptyList(),
        val yourTurn: Boolean = true,
        val nextGameId: String? = null,
        val nextSide: String = "WHITE",
        val finished: Boolean = false,
        val finishedGames: List<String> = emptyList(),
        val seriesClosed: Boolean = false,
        val seriesLeft: Boolean = false,
        val hasStarted: Boolean = false,
        val opponentLeftFirst: Boolean = false,
        val canOfferDraw: Boolean = false,
        val drawOfferFromYou: Boolean? = null,
    )

    /** What the server would say to one request. */
    private fun replyTo(
        request: HttpRequestData,
        path: String,
        replies: Replies,
    ): String =
        when {
            path.startsWith("/auth/") -> newSession
            path == "/me" -> identity(replies.username, replies.userId)
            path == "/username" -> replies.username.orEmpty()
            path == "/dashboard" -> dashboard(replies)
            path == "/history" -> historyOf(replies)
            path == "/friends" && request.method == HttpMethod.Get ->
                friendList(replies.friends)
            path == "/friends" -> sentText(request)
            path.startsWith("/friends/") -> replies.removalOutcome
            // The server answers a name in any case with the user's own id and spelling, the caller's included.
            path.startsWith("/users/") && path.removePrefix("/users/").equals(replies.username, ignoreCase = true) ->
                identity(replies.username, replies.userId)
            path.startsWith("/users/") -> user(path.removePrefix("/users/"))
            path == "/series" -> series(sentText(request), replies.currentGameId)
            // Leaving resigns a started game and deletes one nobody moved in, which the series then
            // no longer names (`D095`).
            path.endsWith("/leave") -> series("Alex", "game-7".takeIf { replies.hasStarted }).replace("ACTIVE", "CLOSED")
            path.endsWith("/moves") -> playedGame(path.removePrefix("/games/").removeSuffix("/moves"))
            path.endsWith("/undo") -> gameView(path.removePrefix("/games/").removeSuffix("/undo"), canUndo = false)
            path.endsWith("/redo") -> playedGame(path.removePrefix("/games/").removeSuffix("/redo"))
            path.endsWith("/undo-request") ->
                gameView(path.removePrefix("/games/").removeSuffix("/undo-request"), undoRequestFromYou = true)
            path.contains("/undo-request/") -> gameView(path.removePrefix("/games/").substringBefore("/"))
            path.endsWith("/draw-claims") -> drawnGame(path.removePrefix("/games/").removeSuffix("/draw-claims"))
            path.endsWith("/review") && replies.finished -> reviewOf(path.removePrefix("/games/").removeSuffix("/review"))
            path.endsWith("/draw-offer") -> gameView(path.removePrefix("/games/").removeSuffix("/draw-offer"), drawOfferFromYou = true)
            path.endsWith("/draw-offer/accept") -> agreedDraw(path.removePrefix("/games/").removeSuffix("/draw-offer/accept"))
            path.endsWith("/draw-offer/decline") -> gameView(path.removePrefix("/games/").removeSuffix("/draw-offer/decline"))
            path.endsWith("/resignation") ->
                resignedGame(path.removePrefix("/games/").removeSuffix("/resignation"), seriesActive = !replies.seriesLeft)
            // Alex left first, resigning the game in this player's favour; this leave changed nothing (`M23.10`).
            path.startsWith("/games/") && replies.seriesLeft && replies.hasStarted && replies.opponentLeftFirst ->
                resignedGame(path.removePrefix("/games/"), seriesActive = false, hasStarted = true, result = "WHITE_WINS")
            path.startsWith("/games/") && replies.seriesLeft && replies.hasStarted ->
                resignedGame(path.removePrefix("/games/"), seriesActive = false, hasStarted = true)
            path.startsWith("/games/") ->
                gameView(
                    gameId = path.removePrefix("/games/"),
                    canUndo = replies.canUndo,
                    canRequestUndo = replies.canRequestUndo,
                    undoRequestFromYou = replies.undoRequestFromYou,
                    canRedo = replies.canRedo,
                    claims = replies.claims,
                    yourTurn = replies.yourTurn,
                    yourSide =
                        if (path.endsWith(replies.nextGameId.orEmpty()) && replies.nextGameId != null) {
                            replies.nextSide
                        } else {
                            "WHITE"
                        },
                    finished = replies.finished,
                    seriesActive = !replies.seriesLeft,
                    hasStarted = replies.hasStarted,
                    canOfferDraw = replies.canOfferDraw,
                    drawOfferFromYou = replies.drawOfferFromYou,
                )
            else -> "[]"
        }

    /**
     * The dashboard: one line per game in [Replies.games], plus the series this game belongs
     * to when the server has moved it on to a new game.
     */
    private fun dashboard(replies: Replies): String {
        val nextGame = replies.nextGameId?.let { listOf(seriesLine(it)) }.orEmpty()

        return (replies.games.map(::entry) + nextGame).joinToString(",", "[", "]")
    }

    /** The finished games, as `/history` lists them: one series against Alex. */
    private fun historyOf(replies: Replies): String {
        if (replies.finishedGames.isEmpty()) return "[]"

        val games =
            replies.finishedGames.mapIndexed { index, gameId ->
                """
                {"gameId":"$gameId","sequenceNumber":${index + 1},"yourSide":"WHITE",
                 "result":"WHITE_WINS","terminationReason":"CHECKMATE","moveNumber":31}
                """.trimIndent()
            }
        val status = if (replies.seriesClosed) "CLOSED" else "ACTIVE"

        return """
            [{"seriesId":"series-1","opponent":${user("Alex")},"status":"$status",
              "games":${games.joinToString(",", "[", "]")}}]
            """.trimIndent()
    }

    /** One dashboard line: a game with [opponent] that is waiting on the player. */

    private fun entry(opponent: String): String =
        """
        {"seriesId":"series-$opponent","opponent":${user(opponent)},"gameId":"game-$opponent",
         "version":1,"yourSide":"WHITE","sideToMove":"WHITE","moveNumber":3,"yourTurn":true,"pendingRequests":[]}
        """.trimIndent()

    /** The series the stubbed games belong to, now at [gameId]. */
    private fun seriesLine(gameId: String): String =
        """
        {"seriesId":"series-1","opponent":${user("Alex")},"gameId":"$gameId",
         "version":1,"yourSide":"BLACK","sideToMove":"WHITE","moveNumber":1,"yourTurn":false,"pendingRequests":[]}
        """.trimIndent()

    /** One game, as the stubbed server has it: a fresh board against Alex. */
    private fun gameView(
        gameId: String,
        canUndo: Boolean = false,
        canRequestUndo: Boolean = false,
        undoRequestFromYou: Boolean? = null,
        canRedo: Boolean = false,
        claims: List<String> = emptyList(),
        yourTurn: Boolean = true,
        yourSide: String = "WHITE",
        finished: Boolean = false,
        seriesActive: Boolean = true,
        hasStarted: Boolean = false,
        canOfferDraw: Boolean = false,
        drawOfferFromYou: Boolean? = null,
    ): String {
        val ending = if (finished) ""","result":"WHITE_WINS","terminationReason":"CHECKMATE"""" else ""
        val request =
            undoRequestFromYou
                ?.let { fromYou ->
                    ""","undoRequest":{"fromYou":$fromYou,"requesterMove":{"from":"g1","to":"f3","san":"Nf3"},""" +
                        """"replyMove":{"from":"b8","to":"c6","san":"Nc6"}}"""
                }.orEmpty()
        val offer = drawOfferFromYou?.let { ""","drawOffer":{"fromYou":$it}""" }.orEmpty()

        return """
            {"gameId":"$gameId","seriesId":"series-1","opponent":${user("Alex")},"version":1,
             "yourSide":"$yourSide","sideToMove":"WHITE","yourTurn":${yourTurn && !finished},"inCheck":false,
             "board":["rnbqkbnr","pppppppp","........","........","........","........","PPPPPPPP","RNBQKBNR"],
             "moves":[],"moveNumber":1,"halfmoveClock":0,"canUndo":${canUndo && !finished},
             "availableDrawClaims":${claims.joinToString(",", "[", "]") { "\"$it\"" }},"seriesActive":$seriesActive,
             "hasStarted":$hasStarted,"canOfferDraw":${canOfferDraw && !finished},
             "canRequestUndo":${canRequestUndo && !finished},"canRedo":${canRedo && !finished}$request$offer$ending}
            """.trimIndent()
    }

    /** The same game once its White player has resigned, or its Black player when [result] says White won. */
    private fun resignedGame(
        gameId: String,
        seriesActive: Boolean = true,
        hasStarted: Boolean = false,
        result: String = "BLACK_WINS",
    ): String =
        """
        {"gameId":"$gameId","seriesId":"series-1","opponent":${user("Alex")},"version":2,
         "yourSide":"WHITE","sideToMove":"WHITE","yourTurn":false,"inCheck":false,
         "board":["rnbqkbnr","pppppppp","........","........","........","........","PPPPPPPP","RNBQKBNR"],
         "moves":[],"moveNumber":1,"halfmoveClock":0,"seriesActive":$seriesActive,"hasStarted":$hasStarted,
         "result":"$result","terminationReason":"RESIGNATION"}
        """.trimIndent()

    /** The stubbed server's review of a finished game: one ply, `1. e4`, then checkmate on the board. */
    private fun reviewOf(gameId: String): String =
        """
        {"gameId":"$gameId","version":2,
         "plies":[{"move":{"from":"e2","to":"e4","san":"e4"},
                   "positionBefore":{"board":["rnbqkbnr","pppppppp","........","........","........","........","PPPPPPPP","RNBQKBNR"],
                                     "sideToMove":"WHITE","inCheck":false}}],
         "finalPosition":{"board":["rnbqkbnr","pppppppp","........","........","....P...","........","PPPP.PPP","RNBQKBNR"],
                          "sideToMove":"BLACK","inCheck":false},
         "result":"WHITE_WINS","terminationReason":"CHECKMATE"}
        """.trimIndent()

    /** The same game once both players have agreed to a draw (`D097`). */
    private fun agreedDraw(gameId: String): String =
        """
        {"gameId":"$gameId","seriesId":"series-1","opponent":${user("Alex")},"version":2,
         "yourSide":"WHITE","sideToMove":"WHITE","yourTurn":false,"inCheck":false,
         "board":["rnbqkbnr","pppppppp","........","........","........","........","PPPPPPPP","RNBQKBNR"],
         "moves":[],"moveNumber":1,"halfmoveClock":0,
         "result":"DRAW","terminationReason":"AGREEMENT"}
        """.trimIndent()

    /** The same game once a claimed draw has ended it. */

    private fun drawnGame(gameId: String): String =
        """
        {"gameId":"$gameId","seriesId":"series-1","opponent":${user("Alex")},"version":2,
         "yourSide":"WHITE","sideToMove":"WHITE","yourTurn":false,"inCheck":false,
         "board":["rnbqkbnr","pppppppp","........","........","........","........","PPPPPPPP","RNBQKBNR"],
         "moves":[],"moveNumber":1,"halfmoveClock":0,
         "result":"DRAW","terminationReason":"THREEFOLD_REPETITION_CLAIM"}
        """.trimIndent()

    /** The same game after 1. e2e4, which is what the stubbed server answers a move with. */
    private fun playedGame(gameId: String): String =
        """
        {"gameId":"$gameId","seriesId":"series-1","opponent":${user("Alex")},"version":2,
         "yourSide":"WHITE","sideToMove":"BLACK","yourTurn":false,"inCheck":false,
         "board":["rnbqkbnr","pppppppp","........","........","....P...","........","PPPP.PPP","RNBQKBNR"],
         "moves":[{"from":"e2","to":"e4","san":"e4"}],"lastMove":{"from":"e2","to":"e4","san":"e4"},"moveNumber":1,"halfmoveClock":0}
        """.trimIndent()

    /** A refusal carrying the canonical state, as the server sends one for a stale command. */
    private val staleRejection =
        """
        {"reason":"STALE_VERSION","message":"This game is at version 9","game":
         {"gameId":"game-7","seriesId":"series-1","opponent":{"userId":"user-Alex","username":"Alex"},
          "version":9,"yourSide":"WHITE","sideToMove":"WHITE","yourTurn":true,"inCheck":false,
          "board":["rnbqkbnr","pppp.ppp","........","....p...","....P...","........","PPPP.PPP","RNBQKBNR"],
          "moves":[{"from":"e2","to":"e4","san":"e4"},{"from":"e7","to":"e5","san":"e5"}],""" +
            """
            "lastMove":{"from":"e7","to":"e5","san":"e5"},"moveNumber":2,"halfmoveClock":0}}
            """.trimIndent()

    private fun sentText(request: HttpRequestData): String = (request.body as TextContent).text

    /** A new local game with [squares] tapped in turn. */
    private fun localMoves(vararg squares: String): BoardUiState =
        squares.fold(BoardUiState.newGame()) { state, square -> BoardInteraction.onSquareTapped(state, Square.parse(square)) }

    /** What `/me` says about a player with, or without, a name. */
    private fun identity(
        username: String?,
        userId: String = "server-1",
    ): String = if (username == null) """{"userId":"$userId"}""" else """{"userId":"$userId","username":"$username"}"""

    /** [names] as `/friends` lists them: each with a record, which the server always sends (`D096`). */
    private fun friendList(names: List<String>): String =
        names.joinToString(",", "[", "]") { """{"userId":"user-$it","username":"$it","record":{"wins":0,"losses":0,"draws":0}}""" }

    private fun user(username: String): String = """{"userId":"user-$username","username":"$username"}"""

    private fun series(
        opponent: String,
        currentGameId: String?,
    ): String {
        val game = currentGameId?.let { ""","currentGameId":"$it"""" }.orEmpty()

        return """{"seriesId":"series-1","opponent":${user(opponent)},"status":"ACTIVE"$game}"""
    }

    private val paths: List<String>
        get() = requests.map { it.url.encodedPath }

    /** What was actually sent, for the assertions about versions travelling with commands. */
    private val sentBodies: List<String>
        get() = requests.mapNotNull { (it.body as? TextContent)?.text }

    /**
     * A wake policy that still genuinely retries, but does not sit through a beta cold start.
     *
     * The shipped policy waits out roughly a minute on purpose (`M15.4`); here the interest
     * is in what the model does, not how long it is prepared to wait.
     *
     * The deadline is measured against the real clock even under `runTest`, which skips the
     * `delay` itself — so it has to be comfortably longer than the requests a test makes,
     * or the policy gives up after a single attempt and every "is this retried?" assertion
     * passes without meaning anything. Two seconds is far more than a `MockEngine` call
     * needs and still bounds a test that goes wrong.
     */
    private val impatientWake =
        ServerWakePolicy(deadlineMillis = 2_000, initialDelayMillis = 1, maxDelayMillis = 2)

    private fun dependencies(
        httpClient: HttpClient = httpClient(),
        sessionStore: SessionStore = InMemorySessionStore(storedSession),
        supabaseConfig: SupabaseConfig = SupabaseConfig(url = "https://supabase.example", anonKey = "publishable-key"),
        realtime: RealtimeSource = silentRealtime,
        wakePolicy: ServerWakePolicy = impatientWake,
        localGameStore: LocalGameStore = inMemoryLocalGameStore(),
    ) = ChessAppDependencies(
        serverConfig = ChessServerConfig("https://chess.example"),
        localGameStore = localGameStore,
        localGameDispatcher = dispatcher,
        supabaseConfig = supabaseConfig,
        httpClient = httpClient,
        sessionStore = sessionStore,
        realtime = realtime,
        wakePolicy = wakePolicy,
    )

    @Test
    fun theChessServerIsCalledWithTheStoredSessionsToken() {
        val dependencies = dependencies()

        runBlocking { dependencies.chessApi.dashboard() }

        assertEquals("Bearer access-1", requests.single().headers[HttpHeaders.Authorization])
    }

    @Test
    fun oneTokenProviderServesEverythingThatAuthenticates() {
        val dependencies = dependencies()

        assertEquals("access-1", runBlocking { dependencies.accessToken() })
    }

    @Test
    fun closingTheDependenciesReleasesTheHttpClient() {
        val httpClient = httpClient()

        dependencies(httpClient).close()

        assertFalse(httpClient.isActive)
    }

    @Test
    fun theAppStartsAtStartup() {
        assertEquals(Destination.Startup, viewModel().navigation.current)
    }

    @Test
    fun startupHandsOverToTheDashboardWithNothingBehindIt() {
        val viewModel = viewModel()

        viewModel.restartAt(Destination.Dashboard)

        assertEquals(AppNavigation(listOf(Destination.Dashboard)), viewModel.navigation)
    }

    @Test
    fun openingAScreenAndGoingBackReturnsToTheOneBehindIt() {
        val viewModel = viewModel()
        viewModel.restartAt(Destination.Dashboard)

        viewModel.open(Destination.History)
        assertEquals(Destination.History, viewModel.navigation.current)

        assertTrue(viewModel.back())
        assertEquals(Destination.Dashboard, viewModel.navigation.current)
    }

    @Test
    fun goingBackWithNothingBehindTheScreenBelongsToTheSystem() {
        val viewModel = viewModel()
        viewModel.restartAt(Destination.Dashboard)

        assertFalse(viewModel.back())
        assertEquals(Destination.Dashboard, viewModel.navigation.current)
    }

    // The local game's tests are in LocalGamePersistenceTest: since M21.2 it is saved on the
    // device, so Back no longer discards it (D084 superseded D073's "Back throws it away").

    @Test
    fun theScreensAreBuiltFromOneSetOfDependencies() {
        val dependencies = dependencies()
        val viewModel = ChessAppViewModel(dependencies)

        assertEquals(dependencies, viewModel.app)
    }

    @Test
    fun theModelAndItsDependenciesAreBuiltOnlyWhenThereIsNotOneAlready() {
        var built = 0
        val factory =
            ChessAppViewModel.factory {
                built++
                dependencies()
            }

        assertEquals(0, built)
        factory.create(ChessAppViewModel::class.java)
        assertEquals(1, built)
    }

    @Test
    fun startupIsLoadingUntilThereIsAnIdentityAndThenTheDashboard() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan"))

            viewModel.start()

            assertEquals(StartupState.Loading, viewModel.startup)
            assertEquals("nothing is opened before the server answers", Destination.Startup, viewModel.navigation.current)

            viewModel.startupJob?.join()

            assertEquals("Jordan", viewModel.currentUser?.username)
            assertEquals(AppNavigation(listOf(Destination.Dashboard)), viewModel.navigation)
        }

    @Test
    fun aReturningNamedPlayerSkipsOnboarding() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan"))

            viewModel.start()
            viewModel.startupJob?.join()

            // The dashboard load that follows is another job; only the startup calls matter here.
            assertEquals("restoring a valid session must not call Supabase", listOf("/me"), paths.take(1))
            assertFalse(paths.any { it.startsWith("/auth/") })
            assertEquals(Destination.Dashboard, viewModel.navigation.current)
        }

    @Test
    fun aFirstRunSignsUpAndIsSentToChooseAUsername() =
        runTest(dispatcher) {
            val viewModel = viewModel(sessionStore = InMemorySessionStore())

            viewModel.start()
            viewModel.startupJob?.join()

            assertEquals(listOf("/auth/v1/signup", "/me"), paths)
            assertEquals(AppNavigation(listOf(Destination.UsernameOnboarding)), viewModel.navigation)
        }

    @Test
    fun startingTwiceDoesNotCreateTwoAnonymousAccounts() =
        runTest(dispatcher) {
            val viewModel = viewModel(sessionStore = InMemorySessionStore())

            viewModel.start()
            viewModel.start()
            viewModel.startupJob?.join()
            viewModel.start()
            viewModel.startupJob?.join()

            assertEquals(listOf("/auth/v1/signup", "/me"), paths)
        }

    @Test
    fun aFailedStartupStaysOnTheStartupScreenAndCanBeTriedAgain() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient = httpClient(username = "Jordan", refusals = 1),
                    sessionStore = InMemorySessionStore(),
                )

            viewModel.start()
            viewModel.startupJob?.join()

            val failure = viewModel.startup as StartupState.Failed
            assertTrue(failure.canRetry)
            assertEquals(Destination.Startup, viewModel.navigation.current)

            viewModel.start()
            viewModel.startupJob?.join()

            assertEquals("Jordan", viewModel.currentUser?.username)
            assertEquals(AppNavigation(listOf(Destination.Dashboard)), viewModel.navigation)
        }

    /** A store holding one finished pass-and-play game and one unfinished one, after 1. e4. */
    private fun storeWithLocalGames(): LocalGameStore =
        inMemoryLocalGameStore().apply {
            val finished = startGame().id
            recordResult(finished, ChessRules.resign(ChessGame.newGame(), Side.WHITE))
            val unfinished = startGame().id
            recordMove(unfinished, ChessRules.applyMove(ChessGame.newGame(), Move.of("e2", "e4")))
        }

    @Test
    fun aFailedStartupStillReachesTheUnfinishedLocalGameANewOneAndPastLocalGames() =
        runTest(dispatcher) {
            val store = storeWithLocalGames()
            val viewModel =
                viewModel(
                    httpClient = httpClient(username = "Jordan", refusals = 100),
                    sessionStore = InMemorySessionStore(),
                    localGameStore = store,
                )
            viewModel.start()
            viewModel.startupJob?.join()
            assertTrue(viewModel.startup is StartupState.Failed)

            // The unfinished local game.
            viewModel.open(Destination.LocalGame)
            dispatcher.scheduler.runCurrent()
            assertEquals(listOf(Move.of("e2", "e4")), viewModel.localGame.boardState.game.moves)
            assertEquals(listOf(Destination.Startup, Destination.LocalGame), viewModel.navigation.stack)

            // A new local game in its place.
            viewModel.startNewLocalGame()
            dispatcher.scheduler.runCurrent()
            assertEquals(ChessGame.newGame(), viewModel.localGame.boardState.game)
            assertEquals(ChessGame.newGame(), store.activeGame(LocalGameKind.PASS_AND_PLAY)!!.game)

            // Past local games, back on the startup screen.
            assertTrue(viewModel.back())
            assertEquals(Destination.Startup, viewModel.navigation.current)
            viewModel.openPastLocalGames()
            dispatcher.scheduler.runCurrent()
            assertEquals(Destination.PastLocalGames, viewModel.navigation.current)
            assertEquals(1, viewModel.pastLocalGames.games.size)

            // Online play stays out of reach: nobody is signed in and no online screen opened.
            assertNull(viewModel.currentUser)
            assertTrue(viewModel.navigation.stack.none { it == Destination.Dashboard || it is Destination.OnlineGame })
        }

    @Test
    fun localGamesDoNotWaitForAStartupStillInProgress() =
        runTest(dispatcher) {
            // A server that never answers: startup waits for as long as the test lets it.
            val silentServer = HttpClient(mockEngineOn(dispatcher.scheduler) { awaitCancellation() })
            val viewModel = viewModel(httpClient = silentServer, localGameStore = storeWithLocalGames())
            viewModel.start()
            dispatcher.scheduler.runCurrent()
            assertEquals(StartupState.Loading, viewModel.startup)

            viewModel.open(Destination.LocalGame)
            dispatcher.scheduler.runCurrent()

            assertFalse(viewModel.localGame.loading)
            assertEquals(listOf(Move.of("e2", "e4")), viewModel.localGame.boardState.game.moves)
            assertEquals(StartupState.Loading, viewModel.startup)
        }

    @Test
    fun startupFinishingDuringALocalGameLeavesThePlayerInIt() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan"), localGameStore = storeWithLocalGames())
            viewModel.start()
            viewModel.open(Destination.LocalGame)

            viewModel.startupJob?.join()
            dispatcher.scheduler.runCurrent()

            assertEquals("Jordan", viewModel.currentUser?.username)
            assertEquals(listOf(Destination.Dashboard, Destination.LocalGame), viewModel.navigation.stack)
            assertEquals(listOf(Move.of("e2", "e4")), viewModel.localGame.boardState.game.moves)

            // Back now leads to the dashboard startup reached, not to the startup screen.
            assertTrue(viewModel.back())
            assertEquals(AppNavigation(listOf(Destination.Dashboard)), viewModel.navigation)
        }

    // Settings (`M23.5`, `D109` as amended 2026-12-17): Back goes where it was opened from,
    // and from the startup screen it follows the hand-over the local game already uses.

    @Test
    fun settingsOpenedFromTheDashboardGoesBackToIt() {
        val viewModel = viewModel()
        viewModel.restartAt(Destination.Dashboard)

        viewModel.open(Destination.Settings)
        assertEquals(listOf(Destination.Dashboard, Destination.Settings), viewModel.navigation.stack)

        assertTrue(viewModel.back())
        assertEquals(AppNavigation(listOf(Destination.Dashboard)), viewModel.navigation)
    }

    @Test
    fun settingsOpenedDuringStartupStaysOpenWhenStartupReachesTheDashboard() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan"))
            viewModel.start()
            viewModel.open(Destination.Settings)

            viewModel.startupJob?.join()

            assertEquals(listOf(Destination.Dashboard, Destination.Settings), viewModel.navigation.stack)
            assertTrue(viewModel.back())
            assertEquals(AppNavigation(listOf(Destination.Dashboard)), viewModel.navigation)
        }

    @Test
    fun settingsOpenedDuringStartupStaysOpenWhenStartupReachesOnboarding() =
        runTest(dispatcher) {
            val viewModel = viewModel(sessionStore = InMemorySessionStore())
            viewModel.start()
            viewModel.open(Destination.Settings)

            viewModel.startupJob?.join()

            assertEquals(listOf(Destination.UsernameOnboarding, Destination.Settings), viewModel.navigation.stack)
            assertTrue(viewModel.back())
            assertEquals(AppNavigation(listOf(Destination.UsernameOnboarding)), viewModel.navigation)
        }

    @Test
    fun settingsOpenedWhileStartupIsStillWaitingGoesBackToTheStartupScreen() =
        runTest(dispatcher) {
            // A server that never answers: startup is still under way when the player leaves Settings.
            val silentServer = HttpClient(mockEngineOn(dispatcher.scheduler) { awaitCancellation() })
            val viewModel = viewModel(httpClient = silentServer)
            viewModel.start()
            runCurrent()
            viewModel.open(Destination.Settings)
            runCurrent()

            assertEquals(StartupState.Loading, viewModel.startup)
            assertEquals(listOf(Destination.Startup, Destination.Settings), viewModel.navigation.stack)
            assertTrue(viewModel.back())
            assertEquals(AppNavigation(), viewModel.navigation)
        }

    @Test
    fun settingsOpenedWhileTheServerIsWakingGoesBackToTheStartupScreen() =
        runTest(dispatcher) {
            val viewModel = modelWaitingOutASleepingServer()
            viewModel.open(Destination.Settings)
            runCurrent()

            assertTrue(viewModel.startup is StartupState.Waking)
            assertTrue(viewModel.back())
            assertEquals(AppNavigation(), viewModel.navigation)

            viewModel.startupJob?.cancel()
        }

    @Test
    fun settingsOpenedAfterAFailedStartupGoesBackToTheStartupScreen() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient = httpClient(username = "Jordan", refusals = 100),
                    sessionStore = InMemorySessionStore(),
                )
            viewModel.start()
            viewModel.startupJob?.join()
            assertTrue(viewModel.startup is StartupState.Failed)

            viewModel.open(Destination.Settings)
            assertEquals(listOf(Destination.Startup, Destination.Settings), viewModel.navigation.stack)

            assertTrue(viewModel.back())
            assertEquals(AppNavigation(), viewModel.navigation)
        }

    @Test
    fun claimingAUsernameGoesStraightOnToTheDashboard() =
        runTest(dispatcher) {
            val viewModel = viewModel(sessionStore = InMemorySessionStore())
            viewModel.start()
            viewModel.startupJob?.join()

            viewModel.claimUsername("Jordan")
            viewModel.usernameClaimJob?.join()

            assertEquals(UsernameClaim.Idle, viewModel.usernameClaim)
            assertEquals("Jordan", viewModel.currentUser?.username)
            assertEquals(AppNavigation(listOf(Destination.Dashboard)), viewModel.navigation)
            // Who the installation is after a claim is asked, not assumed (`D082`).
            assertEquals(listOf("/auth/v1/signup", "/me", "/username", "/me"), paths.take(4))
        }

    @Test
    fun claimingANameSomeoneHasCarriesOnAsThatPlayer() =
        runTest(dispatcher) {
            var connections = 0
            val countingRealtime =
                RealtimeSource {
                    flow {
                        connections++
                        awaitCancellation()
                    }
                }
            val viewModel =
                viewModel(
                    httpClient = httpClient(existingName = "Jordan", friends = listOf("Alex")),
                    sessionStore = InMemorySessionStore(),
                    realtime = countingRealtime,
                )
            viewModel.start()
            viewModel.startupJob?.join()
            dispatcher.scheduler.runCurrent()
            assertEquals(1, connections)

            viewModel.claimUsername("jordan")
            viewModel.usernameClaimJob?.join()
            viewModel.dashboardJob?.join()
            dispatcher.scheduler.runCurrent()

            assertEquals("not refused as taken", UsernameClaim.Idle, viewModel.usernameClaim)
            assertEquals(CurrentUserDto(userId = "server-existing", username = "Jordan"), viewModel.currentUser)
            assertEquals(Destination.Dashboard, viewModel.navigation.current)
            assertEquals(listOf("Alex"), viewModel.friends.friends.map { it.username })
            assertEquals("the socket opened for the nameless account is opened again as Jordan", 2, connections)
        }

    @Test
    fun claimingANewNameKeepsTheSocketItHas() =
        runTest(dispatcher) {
            var connections = 0
            val countingRealtime =
                RealtimeSource {
                    flow {
                        connections++
                        awaitCancellation()
                    }
                }
            val viewModel = viewModel(sessionStore = InMemorySessionStore(), realtime = countingRealtime)
            viewModel.start()
            viewModel.startupJob?.join()
            dispatcher.scheduler.runCurrent()

            viewModel.claimUsername("Jordan")
            viewModel.usernameClaimJob?.join()
            dispatcher.scheduler.runCurrent()

            assertEquals(CurrentUserDto(userId = "server-1", username = "Jordan"), viewModel.currentUser)
            assertEquals("still the same user, so still the same connection", 1, connections)
        }

    @Test
    fun aNameTheServerRefusesIsExplainedAndAnotherCanBeTried() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            refusals = 1,
                            refusalPath = "/username",
                            refusalStatus = HttpStatusCode.BadRequest,
                            refusalBody = "A username can use letters, numbers, underscore, and hyphen only",
                        ),
                    sessionStore = InMemorySessionStore(storedSession),
                )
            viewModel.start()
            viewModel.startupJob?.join()

            viewModel.claimUsername("Jordan")
            viewModel.usernameClaimJob?.join()

            assertEquals(
                "the server's own words are what the player reads",
                UsernameClaim.Rejected("A username can use letters, numbers, underscore, and hyphen only"),
                viewModel.usernameClaim,
            )
            assertEquals(Destination.UsernameOnboarding, viewModel.navigation.current)

            viewModel.claimUsername("Jordan2")
            viewModel.usernameClaimJob?.join()

            assertEquals(UsernameClaim.Idle, viewModel.usernameClaim)
            assertEquals("Jordan2", viewModel.currentUser?.username)
            assertEquals(Destination.Dashboard, viewModel.navigation.current)
        }

    @Test
    fun anEmptyNameIsNotSentAnywhere() =
        runTest(dispatcher) {
            val viewModel = viewModel(sessionStore = InMemorySessionStore())
            viewModel.start()
            viewModel.startupJob?.join()

            viewModel.claimUsername("   ")
            viewModel.usernameClaimJob?.join()

            assertEquals(listOf("/auth/v1/signup", "/me"), paths)
            assertEquals(Destination.UsernameOnboarding, viewModel.navigation.current)
        }

    @Test
    fun aServerThatSaysNothingUsefulStillLeavesSomethingToRead() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            refusals = 1,
                            refusalPath = "/username",
                            refusalStatus = HttpStatusCode.BadGateway,
                            refusalBody = "",
                        ),
                    sessionStore = InMemorySessionStore(storedSession),
                )
            viewModel.start()
            viewModel.startupJob?.join()

            viewModel.claimUsername("Jordan")
            viewModel.usernameClaimJob?.join()

            val rejected = viewModel.usernameClaim as UsernameClaim.Rejected
            assertTrue(rejected.message.isNotBlank())
            assertEquals(Destination.UsernameOnboarding, viewModel.navigation.current)
        }

    @Test
    fun aBuildWithoutASupabaseKeyStopsAtAnExplanation() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    supabaseConfig = SupabaseConfig(url = "https://supabase.example", anonKey = ""),
                    sessionStore = InMemorySessionStore(),
                )

            viewModel.start()
            viewModel.startupJob?.join()

            val failure = viewModel.startup as StartupState.Failed
            assertFalse(failure.canRetry)
            assertEquals(Destination.Startup, viewModel.navigation.current)
            assertTrue("a build that cannot sign in must not try", requests.isEmpty())
        }

    @Test
    fun openingFriendsShowsTheScreenAndLoadsTheList() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(friends = listOf("Alex", "Sam")))

            viewModel.openFriends()
            viewModel.friendsJob?.join()

            assertEquals(Destination.Friends, viewModel.navigation.current)
            assertEquals(listOf("Alex", "Sam"), viewModel.friends.friends.map { it.username })
            assertTrue(viewModel.friends.loaded)
            assertFalse(viewModel.friends.loading)
        }

    @Test
    fun anAccountWithNoFriendsIsLoadedAndEmptyRatherThanStillWaiting() =
        runTest(dispatcher) {
            val viewModel = viewModel()

            viewModel.loadFriends()
            viewModel.friendsJob?.join()

            assertTrue(viewModel.friends.friends.isEmpty())
            assertTrue("an empty list is an answer", viewModel.friends.loaded)
        }

    @Test
    fun aListThatCannotBeLoadedLeavesSomethingToReadAndCanBeTriedAgain() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient = httpClient(friends = listOf("Alex"), refusals = 1, refusalPath = "/friends"),
                )

            viewModel.loadFriends()
            viewModel.friendsJob?.join()

            assertFalse("nothing arrived, so nothing is claimed to have", viewModel.friends.loaded)
            assertTrue(
                viewModel.friends.message
                    .orEmpty()
                    .isNotBlank(),
            )

            viewModel.loadFriends()
            viewModel.friendsJob?.join()

            assertEquals(listOf("Alex"), viewModel.friends.friends.map { it.username })
        }

    @Test
    fun aUsernameIsLookedUpBeforeItIsAdded() =
        runTest(dispatcher) {
            val viewModel = viewModel()

            viewModel.findUser("  Alex ")
            viewModel.friendsJob?.join()

            assertEquals("Alex", viewModel.friends.found?.username)
            assertEquals(listOf("/users/Alex"), paths)
        }

    @Test
    fun lookingUpYourOwnNameSaysItIsYouAndOffersNoAdd() =
        runTest(dispatcher) {
            // Finding F5 of the 2026-10-22 adversarial UI test: "Found <you>." with Add friend,
            // which the server then refused (`M23.16`).
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan"))
            viewModel.start()
            viewModel.startupJob?.join()
            viewModel.dashboardJob?.join()
            viewModel.friendsJob?.join()
            val before = paths.size

            viewModel.findUser("  jORDAN ")
            viewModel.friendsJob?.join()

            assertNull("nobody to add", viewModel.friends.found)
            assertEquals("Jordan is you.", viewModel.friends.message)
            assertEquals("asked once, and nothing was added", listOf("/users/jORDAN"), paths.drop(before))
        }

    @Test
    fun aNameThatBelongsToNobodyIsExplainedAndFindsNobody() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            refusals = 1,
                            refusalPath = "/users/Nobody",
                            refusalStatus = HttpStatusCode.NotFound,
                            refusalBody = "No such user",
                        ),
                )

            viewModel.findUser("Nobody")
            viewModel.friendsJob?.join()

            assertEquals("No such user", viewModel.friends.message)
            assertNull(viewModel.friends.found)
        }

    @Test
    fun addingTheFoundUserRefreshesTheList() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(friends = listOf("Alex")))

            viewModel.findUser("Alex")
            viewModel.friendsJob?.join()

            viewModel.addFriend("Alex")
            viewModel.friendsJob?.join()

            assertNull("the found user has been dealt with", viewModel.friends.found)
            assertEquals(listOf("Alex"), viewModel.friends.friends.map { it.username })
            assertEquals(listOf("/users/Alex", "/friends", "/friends"), paths)
        }

    @Test
    fun addingSomeoneAlreadyAFriendIsExplainedInTheServersWords() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            refusals = 1,
                            refusalPath = "/friends",
                            refusalStatus = HttpStatusCode.Conflict,
                            refusalBody = "Already friends with Alex",
                        ),
                )

            viewModel.addFriend("Alex")
            viewModel.friendsJob?.join()

            assertEquals("Already friends with Alex", viewModel.friends.message)
        }

    @Test
    fun addingYourselfIsExplainedInTheServersWords() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            refusals = 1,
                            refusalPath = "/friends",
                            refusalStatus = HttpStatusCode.BadRequest,
                            refusalBody = "You cannot add yourself",
                        ),
                )

            viewModel.addFriend("Jordan")
            viewModel.friendsJob?.join()

            assertEquals("You cannot add yourself", viewModel.friends.message)
        }

    @Test
    fun anEmptyNameIsNeitherLookedUpNorAdded() =
        runTest(dispatcher) {
            val viewModel = viewModel()

            viewModel.findUser("   ")
            viewModel.addFriend("")
            viewModel.friendsJob?.join()

            assertTrue(paths.isEmpty())
        }

    @Test
    fun aRemovalIsConfirmedBeforeItHappens() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            val alex = UserSummaryDto(userId = "user-1", username = "Alex")

            viewModel.askToRemoveFriend(alex)

            assertEquals(alex, viewModel.friends.removing)
            assertTrue("nothing is sent until it is confirmed", paths.isEmpty())

            viewModel.cancelRemoveFriend()

            assertNull(viewModel.friends.removing)
            assertTrue(paths.isEmpty())
        }

    @Test
    fun aConfirmedRemovalSaysWhatItDidAndRefreshesTheList() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            friends = emptyList(),
                            removalOutcome = "Removed Alex",
                        ),
                )
            val alex = UserSummaryDto(userId = "user-1", username = "Alex")

            viewModel.askToRemoveFriend(alex)
            viewModel.removeFriend(alex)
            viewModel.friendsJob?.join()

            assertNull(viewModel.friends.removing)
            assertEquals("Removed Alex", viewModel.friends.message)
            assertEquals(listOf("/friends/Alex", "/friends"), paths)
        }

    @Test
    fun playingAFriendAsksTheServerForTheSeriesAndOpensItsGame() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(currentGameId = "game-7"))
            viewModel.restartAt(Destination.Friends)

            viewModel.playFriend(UserSummaryDto(userId = "user-1", username = "Alex"))
            viewModel.friendsJob?.join()
            viewModel.gameJob?.join()

            assertEquals("the series is asked for first", "/series", paths.first())
            assertEquals(Destination.OnlineGame("game-7"), viewModel.navigation.current)
            assertTrue("and the game it named is loaded", paths.contains("/games/game-7"))
        }

    @Test
    fun aSeriesWithNoGameYetOpensNothingAndSaysSo() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(currentGameId = null))
            viewModel.restartAt(Destination.Friends)

            viewModel.playFriend(UserSummaryDto(userId = "user-1", username = "Alex"))
            viewModel.friendsJob?.join()

            assertEquals(Destination.Friends, viewModel.navigation.current)
            assertTrue(
                viewModel.friends.message
                    .orEmpty()
                    .contains("Alex"),
            )
        }

    @Test
    fun landingOnTheDashboardLoadsTheGamesAndTheFriendsTogether() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(httpClient = httpClient(username = "Jordan", friends = listOf("Alex"), games = listOf("Alex")))

            viewModel.start()
            viewModel.startupJob?.join()
            viewModel.dashboardJob?.join()

            assertEquals(Destination.Dashboard, viewModel.navigation.current)
            assertEquals(listOf("Alex"), viewModel.dashboard.entries.map { it.opponent.username })
            assertEquals(listOf("Alex"), viewModel.friends.friends.map { it.username })
            assertTrue(viewModel.dashboard.loaded)
            assertFalse(viewModel.dashboard.loading)
            assertTrue(paths.containsAll(listOf("/me", "/dashboard", "/friends")))
        }

    @Test
    fun aPlayerWithNothingToPlayHasALoadedEmptyDashboard() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan"))

            viewModel.start()
            viewModel.startupJob?.join()
            viewModel.dashboardJob?.join()

            assertTrue(viewModel.dashboard.entries.isEmpty())
            assertTrue("an empty dashboard is an answer", viewModel.dashboard.loaded)
            assertNull(viewModel.dashboard.message)
        }

    @Test
    fun aDashboardThatCannotBeLoadedSaysSoAndCanBeTriedAgain() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            username = "Jordan",
                            games = listOf("Alex"),
                            refusals = 1,
                            refusalPath = "/dashboard",
                        ),
                )

            viewModel.start()
            viewModel.startupJob?.join()
            viewModel.dashboardJob?.join()

            assertFalse("nothing arrived, so nothing is claimed to have", viewModel.dashboard.loaded)
            assertTrue(
                viewModel.dashboard.message
                    .orEmpty()
                    .isNotBlank(),
            )
            assertEquals("the player is still at home", Destination.Dashboard, viewModel.navigation.current)

            viewModel.loadDashboard()
            viewModel.dashboardJob?.join()

            assertTrue(viewModel.dashboard.loaded)
            assertEquals(listOf("Alex"), viewModel.dashboard.entries.map { it.opponent.username })
            assertNull(viewModel.dashboard.message)
        }

    @Test
    fun aNewPlayerSeesOnboardingAndNoDashboardRequest() =
        runTest(dispatcher) {
            val viewModel = viewModel(sessionStore = InMemorySessionStore())

            viewModel.start()
            viewModel.startupJob?.join()
            viewModel.dashboardJob?.join()

            assertEquals(Destination.UsernameOnboarding, viewModel.navigation.current)
            assertFalse("there is nothing to show a player without a name", paths.contains("/dashboard"))
        }

    @Test
    fun claimingAUsernameLandsOnALoadedDashboard() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(httpClient = httpClient(friends = listOf("Alex")), sessionStore = InMemorySessionStore())
            viewModel.start()
            viewModel.startupJob?.join()

            viewModel.claimUsername("Jordan")
            viewModel.usernameClaimJob?.join()
            viewModel.dashboardJob?.join()

            assertEquals(Destination.Dashboard, viewModel.navigation.current)
            assertEquals(listOf("Alex"), viewModel.friends.friends.map { it.username })
            assertTrue(viewModel.dashboard.loaded)
        }

    @Test
    fun selectingAGameOpensTheIdTheServerGaveIt() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan", games = listOf("Alex")))
            viewModel.start()
            viewModel.startupJob?.join()
            viewModel.dashboardJob?.join()

            val row = DashboardSections.yourTurn(viewModel.dashboard.entries).single()
            viewModel.openGame(row)

            assertEquals(Destination.OnlineGame("game-Alex"), viewModel.navigation.current)
            assertEquals(Destination.Dashboard, viewModel.navigation.back()?.current)
        }

    @Test
    fun playingAFriendFromTheDashboardAsksTheServerRefreshesAndOpensTheGame() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient = httpClient(username = "Jordan", friends = listOf("Alex"), currentGameId = "game-7"),
                )
            viewModel.start()
            viewModel.startupJob?.join()
            viewModel.dashboardJob?.join()

            val row = DashboardSections.friends(viewModel.friends.friends, viewModel.dashboard.entries).single()
            assertEquals("Play", row.action)

            viewModel.playFriend(row)
            viewModel.dashboardJob?.join()

            assertEquals(Destination.OnlineGame("game-7"), viewModel.navigation.current)
            assertEquals("the dashboard is reloaded after a series is opened", 2, paths.count { it == "/dashboard" })
        }

    @Test
    fun openingAFriendWithAGameUnderWayGoesThroughTheServerToo() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            username = "Jordan",
                            friends = listOf("Alex"),
                            games = listOf("Alex"),
                            currentGameId = "game-Alex",
                        ),
                )
            viewModel.start()
            viewModel.startupJob?.join()
            viewModel.dashboardJob?.join()

            val row = DashboardSections.friends(viewModel.friends.friends, viewModel.dashboard.entries).single()
            assertEquals("Open", row.action)

            viewModel.playFriend(row)
            viewModel.dashboardJob?.join()

            assertTrue("the server decides which game that is", paths.contains("/series"))
            assertEquals(Destination.OnlineGame("game-Alex"), viewModel.navigation.current)
        }

    /**
     * Whatever the server refuses with, the player reads it and stays put.
     *
     * The refusal below is a stand-in for any of them: the app shows
     * `ChessApiException.explanation` verbatim and has no opinion about the reason
     * (`DashboardMessages`), so what matters is that a refused `/series` is rendered at all.
     * It used to stub `403 "Not friends with Alex"`, which `D046` deleted along with the
     * friendship check at series creation; it now stubs a refusal `POST /series` still
     * answers, so nothing here depends on a response the server cannot make.
     */
    @Test
    fun aSeriesThatWillNotOpenLeavesThePlayerOnTheDashboardWithSomethingToRead() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            username = "Jordan",
                            friends = listOf("Alex"),
                            refusals = 1,
                            refusalPath = "/series",
                            refusalStatus = HttpStatusCode.NotFound,
                            refusalBody = "No such user",
                        ),
                )
            viewModel.start()
            viewModel.startupJob?.join()
            viewModel.dashboardJob?.join()

            val row = DashboardSections.friends(viewModel.friends.friends, viewModel.dashboard.entries).single()
            viewModel.playFriend(row)
            viewModel.dashboardJob?.join()

            assertEquals(Destination.Dashboard, viewModel.navigation.current)
            assertEquals("No such user", viewModel.dashboard.message)
        }

    @Test
    fun playingAFriendYouAlreadyPlayOpensTheirGame() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(httpClient = httpClient(username = "Jordan", friends = listOf("Alex"), currentGameId = "game-Alex"))
            viewModel.start()
            viewModel.startupJob?.join()
            viewModel.dashboardJob?.join()

            val row = DashboardSections.friends(viewModel.friends.friends, viewModel.dashboard.entries).single()
            viewModel.playFriend(row)
            viewModel.dashboardJob?.join()
            viewModel.gameJob?.join()

            // `D095`: no offer and no second series. The server's one series is opened.
            assertEquals(Destination.OnlineGame("game-Alex"), viewModel.navigation.current)
            assertTrue(requests.filter { it.url.encodedPath == "/series" }.none { it.url.parameters.contains("another") })
        }

    @Test
    fun anObsoleteConflictFromPlayIsShownAsARefusal() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            username = "Jordan",
                            refusals = 1,
                            refusalPath = "/series",
                            refusalStatus = HttpStatusCode.Conflict,
                            refusalBody = "Update the app",
                        ),
                )
            viewModel.restartAt(Destination.Friends)

            viewModel.playFriend(UserSummaryDto(userId = "user-1", username = "Alex"))
            viewModel.friendsJob?.join()

            assertEquals(Destination.Friends, viewModel.navigation.current)
            assertEquals("Update the app", viewModel.friends.message)
        }

    @Test
    fun openingAGameLoadsItFromTheServerWithNothingButItsId() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan"))

            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            assertEquals(Destination.OnlineGame("game-7"), viewModel.navigation.current)

            val ready = viewModel.game as OnlineGameState.Ready
            assertEquals("game-7", ready.game.gameId)
            assertEquals("Alex", ready.game.opponent.username)
            assertEquals(listOf("/games/game-7"), paths)
        }

    @Test
    fun aGameIsLoadingUntilTheServerHasAnswered() =
        runTest(dispatcher) {
            val viewModel = viewModel()

            viewModel.openOnlineGame("game-7")

            assertEquals(OnlineGameState.Loading("game-7"), viewModel.game)

            viewModel.gameJob?.join()

            assertTrue(viewModel.game is OnlineGameState.Ready)
        }

    @Test
    fun aGameThatIsNotYoursSaysSoAndOffersNoRetry() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            refusals = 1,
                            refusalPath = "/games/game-7",
                            refusalStatus = HttpStatusCode.Forbidden,
                            refusalBody = "You are not playing this game",
                        ),
                )

            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            val failed = viewModel.game as OnlineGameState.Failed
            assertFalse(failed.canRetry)
            assertTrue(failed.message.isNotBlank())
        }

    @Test
    fun aGameThatDoesNotExistSaysSoAndOffersNoRetry() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            refusals = 1,
                            refusalPath = "/games/game-7",
                            refusalStatus = HttpStatusCode.NotFound,
                            refusalBody = "No such game",
                        ),
                )

            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            assertFalse((viewModel.game as OnlineGameState.Failed).canRetry)
        }

    @Test
    fun aGameThatFailedToLoadCanBeTriedAgain() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            refusals = 1,
                            refusalPath = "/games/game-7",
                            refusalStatus = HttpStatusCode.ServiceUnavailable,
                            refusalBody = "later",
                        ),
                )

            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            assertTrue((viewModel.game as OnlineGameState.Failed).canRetry)

            viewModel.reloadGame()
            viewModel.gameJob?.join()

            assertEquals("game-7", (viewModel.game as OnlineGameState.Ready).game.gameId)
        }

    @Test
    fun aGameOpenedFromTheDashboardIsLoadedTheSameWay() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan", games = listOf("Alex")))
            viewModel.start()
            viewModel.startupJob?.join()
            viewModel.dashboardJob?.join()

            viewModel.openGame(DashboardSections.yourTurn(viewModel.dashboard.entries).single())
            viewModel.gameJob?.join()

            assertEquals(Destination.OnlineGame("game-Alex"), viewModel.navigation.current)
            assertEquals("game-Alex", (viewModel.game as OnlineGameState.Ready).game.gameId)
        }

    @Test
    fun goingBackFromAGameReturnsToTheDashboard() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan", games = listOf("Alex")))
            viewModel.start()
            viewModel.startupJob?.join()
            viewModel.dashboardJob?.join()

            viewModel.openGame(DashboardSections.yourTurn(viewModel.dashboard.entries).single())
            viewModel.gameJob?.join()

            assertTrue(viewModel.back())
            assertEquals(Destination.Dashboard, viewModel.navigation.current)
        }

    @Test
    fun playingAMoveSendsItAndShowsWhatCameBack() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.tapSquare(Square.parse("e2"))
            assertEquals(Square.parse("e2"), (viewModel.game as OnlineGameState.Ready).selected)

            viewModel.tapSquare(Square.parse("e4"))
            assertTrue("input is closed while the server decides", (viewModel.game as OnlineGameState.Ready).submitting)

            viewModel.moveJob?.join()

            val ready = viewModel.game as OnlineGameState.Ready
            assertEquals(listOf("e4"), ready.game.moves.map { it.san })
            assertFalse(ready.submitting)
            assertEquals(listOf("/games/game-7", "/games/game-7/moves"), paths)
        }

    @Test
    fun theBoardDoesNotMoveUntilTheServerSaysSo() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            val before = (viewModel.game as OnlineGameState.Ready).game.board

            viewModel.tapSquare(Square.parse("e2"))
            viewModel.tapSquare(Square.parse("e4"))

            assertEquals("nothing moves on the way out", before, (viewModel.game as OnlineGameState.Ready).game.board)

            viewModel.moveJob?.join()

            assertNotEquals(before, (viewModel.game as OnlineGameState.Ready).game.board)
        }

    @Test
    fun aSecondTapWhileAMoveIsInFlightSendsNothing() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.tapSquare(Square.parse("e2"))
            viewModel.tapSquare(Square.parse("e4"))
            viewModel.tapSquare(Square.parse("d2"))
            viewModel.tapSquare(Square.parse("d4"))
            viewModel.moveJob?.join()

            assertEquals("exactly one move was sent", 1, paths.count { it.endsWith("/moves") })
        }

    @Test
    fun aStaleRefusalReplacesTheScreenWithTheStateItCarried() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            refusals = 1,
                            refusalPath = "/games/game-7/moves",
                            refusalStatus = HttpStatusCode.Conflict,
                            refusalBody = staleRejection,
                        ),
                )
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.tapSquare(Square.parse("e2"))
            viewModel.tapSquare(Square.parse("e4"))
            viewModel.moveJob?.join()

            val ready = viewModel.game as OnlineGameState.Ready
            assertEquals("the canonical state came back with the refusal", 9, ready.game.version.toInt())
            assertEquals(listOf("e4", "e5"), ready.game.moves.map { it.san })
            assertTrue(ready.message.orEmpty().contains("moved on"))
            assertFalse(ready.submitting)
        }

    @Test
    fun aRefusedMoveLeavesTheGameWhereItWasAndSaysWhy() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            refusals = 1,
                            refusalPath = "/games/game-7/moves",
                            refusalStatus = HttpStatusCode.UnprocessableEntity,
                            refusalBody = """{"reason":"ILLEGAL_MOVE","message":"e2e4 is not legal here"}""",
                        ),
                )
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()
            val before = (viewModel.game as OnlineGameState.Ready).game

            viewModel.tapSquare(Square.parse("e2"))
            viewModel.tapSquare(Square.parse("e4"))
            viewModel.moveJob?.join()

            val ready = viewModel.game as OnlineGameState.Ready
            assertEquals(before, ready.game)
            assertTrue(ready.message.orEmpty().contains("not legal"))
        }

    @Test
    fun aMoveThatNeverReachesTheServerLeavesSomethingToRead() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            refusals = 1,
                            refusalPath = "/games/game-7/moves",
                            refusalStatus = HttpStatusCode.BadGateway,
                            refusalBody = "",
                        ),
                )
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.tapSquare(Square.parse("e2"))
            viewModel.tapSquare(Square.parse("e4"))
            viewModel.moveJob?.join()

            val ready = viewModel.game as OnlineGameState.Ready
            assertTrue(ready.message.orEmpty().isNotBlank())
            assertFalse(ready.submitting)
        }

    @Test
    fun aFreshConnectionRefreshesWhatIsOnScreen() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan"))
            viewModel.start()
            viewModel.startupJob?.join()
            viewModel.dashboardJob?.join()
            val before = paths.size

            viewModel.onRealtimeMessage(RealtimeMessageDto(type = RealtimeMessageDto.CONNECTED))
            viewModel.dashboardJob?.join()

            assertTrue("a live connection means what is on screen may be old", paths.size > before)
            assertTrue(paths.drop(before).contains("/dashboard"))
        }

    @Test
    fun anUpdateForTheOpenGameReloadsItOverHttps() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan"))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.onRealtimeMessage(
                RealtimeMessageDto(type = RealtimeMessageDto.GAME_UPDATED, gameId = "game-7", version = 12),
            )
            viewModel.gameJob?.join()

            assertEquals(listOf("/games/game-7", "/games/game-7"), paths)
            assertEquals(
                "the version pushed is not the version shown; the reload decides that",
                1,
                (viewModel.game as OnlineGameState.Ready).game.version.toInt(),
            )
        }

    @Test
    fun anUpdateForAnotherGameLeavesTheOpenGameAlone() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan", games = listOf("Alex")))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()
            val showing = viewModel.game
            // With either feedback switch on, the other game is also read once, for its cue, and the
            // open game is still untouched (`M23.7`, `D109` amended 2026-12-17, rule 5;
            // `FeedbackTriggersTest`). With both off, it is not read at all.
            viewModel.feedbackSettings.turnSound(false)
            viewModel.feedbackSettings.turnHaptics(false)

            viewModel.onRealtimeMessage(
                RealtimeMessageDto(type = RealtimeMessageDto.GAME_UPDATED, gameId = "game-other", version = 3),
            )
            viewModel.dashboardJob?.join()
            viewModel.gameJob?.join()

            assertEquals("the open game is untouched", showing, viewModel.game)
            assertTrue(paths.contains("/dashboard"))
            assertFalse(paths.contains("/games/game-other"))
        }

    @Test
    fun theSameUpdateTwiceIsHarmless() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan"))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            val update = RealtimeMessageDto(type = RealtimeMessageDto.GAME_UPDATED, gameId = "game-7", version = 12)
            viewModel.onRealtimeMessage(update)
            viewModel.gameJob?.join()
            viewModel.onRealtimeMessage(update)
            viewModel.gameJob?.join()

            assertTrue(viewModel.game is OnlineGameState.Ready)
            assertEquals(3, paths.count { it == "/games/game-7" })
        }

    @Test
    fun aMessageThisAppDoesNotKnowIsIgnored() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan"))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()
            val before = paths.size

            viewModel.onRealtimeMessage(RealtimeMessageDto(type = "something-new"))

            assertEquals(before, paths.size)
        }

    @Test
    fun theConnectionIsOpenedAndReopenedWhileTheAppLives() =
        runTest(dispatcher) {
            var connections = 0
            val source =
                RealtimeSource {
                    flow {
                        connections++
                        emit(RealtimeMessageDto(type = RealtimeMessageDto.CONNECTED))
                        // The socket drops, which ends the flow.
                    }
                }
            val viewModel = viewModel(realtime = source)

            viewModel.watchUpdates()
            advanceTimeBy(10_000)

            assertTrue("a dropped connection is opened again", connections > 1)

            viewModel.updatesJob?.cancel()
        }

    @Test
    fun aConnectionThatFailsIsTriedAgainRatherThanGivingUp() =
        runTest(dispatcher) {
            var attempts = 0
            val source =
                RealtimeSource {
                    flow {
                        attempts++
                        throw IOException("no route to host")
                    }
                }
            val viewModel = viewModel(realtime = source)

            viewModel.watchUpdates()
            advanceTimeBy(10_000)

            assertTrue(attempts > 1)

            viewModel.updatesJob?.cancel()
        }

    @Test
    fun theSocketAddressFollowsTheServersScheme() {
        assertEquals("wss://chess.example/ws", ChessServerConfig("https://chess.example").webSocketUrl("/ws"))
        assertEquals("ws://10.0.2.2:8080/ws", ChessServerConfig("http://10.0.2.2:8080").webSocketUrl("/ws"))
    }

    /**
     * An Android 16/17 emulator cannot reach the host through `10.0.2.2`, so a development
     * build there is pointed at `http://localhost:8080` with `adb reverse` behind it
     * (`M14.18`, `docs/DEVELOPMENT.md`). Whichever address is supplied has to carry through
     * to both the HTTP calls and the socket.
     */
    @Test
    fun aBuildCanBePointedAtADifferentDevelopmentServer() {
        val localhost = ChessServerConfig("http://localhost:8080")

        assertEquals("http://localhost:8080/me", localhost.url("/me"))
        assertEquals("ws://localhost:8080/ws", localhost.webSocketUrl("/ws"))
        assertEquals(
            "the compiled-in default stays the ordinary emulator address",
            "http://10.0.2.2:8080",
            ChessServerConfig().baseUrl,
        )
    }

    @Test
    fun redoIsSentOnlyWhenTheServerSaysThisPlayerMay() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.redo()
            viewModel.moveJob?.join()

            assertEquals(listOf("/games/game-7"), paths)
        }

    @Test
    fun anEligibleRedoIsSentOnceWithItsVersionAndTheAnswerBecomesTheScreen() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(canRedo = true))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.redo()
            assertTrue((viewModel.game as OnlineGameState.Ready).submitting)
            // A second tap while the first is on its way sends nothing.
            viewModel.redo()
            viewModel.moveJob?.join()

            val ready = viewModel.game as OnlineGameState.Ready
            assertEquals(listOf("/games/game-7", "/games/game-7/redo"), paths)
            assertTrue(sentBodies.last().contains("\"expectedVersion\":1"))
            assertEquals("the restored move is the server's", listOf("e4"), ready.game.moves.map { it.san })
            assertFalse(ready.submitting)
        }

    @Test
    fun aRefusedRedoIsExplainedAndNotSentAgain() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            canRedo = true,
                            refusals = 1,
                            refusalPath = "/games/game-7/redo",
                            refusalStatus = HttpStatusCode.Conflict,
                            refusalBody = """{"reason":"NOTHING_TO_REDO","message":"You have nothing to redo"}""",
                        ),
                )
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.redo()
            viewModel.moveJob?.join()

            assertEquals("There is nothing to redo.", (viewModel.game as OnlineGameState.Ready).message)
            assertEquals(1, paths.count { it.endsWith("/redo") })
        }

    @Test
    fun aRedoWhoseAnswerIsLostIsReportedAndNeverResent() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            canRedo = true,
                            refusals = 1,
                            refusalPath = "/games/game-7/redo",
                            refusalStatus = HttpStatusCode.ServiceUnavailable,
                        ),
                )
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.redo()
            viewModel.moveJob?.join()
            runCurrent()

            assertEquals("never sent again on its own", 1, paths.count { it.endsWith("/redo") })
            assertFalse((viewModel.game as OnlineGameState.Ready).submitting)
        }

    @Test
    fun anUndoRequestIsSentOnlyWhenTheServerSaysThisPlayerMayAsk() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.requestUndo()
            viewModel.moveJob?.join()

            assertEquals(listOf("/games/game-7"), paths)
        }

    @Test
    fun anUndoRequestIsSentWithItsVersionAndTheAnswerBecomesTheScreen() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(canRequestUndo = true))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.requestUndo()
            assertTrue((viewModel.game as OnlineGameState.Ready).submitting)
            viewModel.moveJob?.join()

            val ready = viewModel.game as OnlineGameState.Ready
            assertEquals(listOf("/games/game-7", "/games/game-7/undo-request"), paths)
            assertTrue(sentBodies.last().contains("\"expectedVersion\":1"))
            assertEquals(true, ready.game.undoRequest?.fromYou)
            assertEquals("Undo requested. Waiting for Alex.", OnlineGame.undoRequestText(ready.game))
            assertFalse(ready.submitting)
        }

    @Test
    fun acceptAndDeclineAreSentOnlyByThePlayerTheRequestWaitsOn() =
        runTest(dispatcher) {
            val asker = viewModel(httpClient = httpClient(undoRequestFromYou = true))
            asker.openOnlineGame("game-7")
            asker.gameJob?.join()

            asker.acceptUndo()
            asker.declineUndo()
            asker.moveJob?.join()

            assertEquals("the requester has nothing to answer", listOf("/games/game-7"), paths)
        }

    @Test
    fun acceptIsSentInOneTapWithItsVersion() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(undoRequestFromYou = false))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.acceptUndo()
            viewModel.moveJob?.join()

            assertEquals(listOf("/games/game-7", "/games/game-7/undo-request/accept"), paths)
            assertTrue(sentBodies.last().contains("\"expectedVersion\":1"))
            assertEquals(null, (viewModel.game as OnlineGameState.Ready).game.undoRequest)
        }

    @Test
    fun declineIsSentInOneTapWithItsVersion() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(undoRequestFromYou = false))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.declineUndo()
            viewModel.moveJob?.join()

            assertEquals(listOf("/games/game-7", "/games/game-7/undo-request/decline"), paths)
            assertTrue(sentBodies.last().contains("\"expectedVersion\":1"))
        }

    @Test
    fun aFinishedGameOpensItsReviewFromTheServersProjection() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan", finished = true))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.openOnlineReview()
            viewModel.onlineReviewJob?.join()

            assertEquals(Destination.OnlineReview("game-7"), viewModel.navigation.current)
            val review = viewModel.onlineReview.review!!
            assertEquals(listOf("1. e4"), review.moveListLines())
            assertEquals("You won by checkmate", review.status)
            viewModel.stepOnlineReview(0)
            assertEquals("Start of the game", viewModel.onlineReview.review!!.positionText)
            assertTrue(viewModel.back())
            assertEquals("the finished game is where it was", Destination.OnlineGame("game-7"), viewModel.navigation.current)
        }

    @Test
    fun aGameStillBeingPlayedOffersNoReview() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan"))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.openOnlineReview()

            assertEquals(Destination.OnlineGame("game-7"), viewModel.navigation.current)
            assertFalse(paths.any { it.endsWith("/review") })
        }

    @Test
    fun aReviewTheServerCannotProjectSaysSoAndLeavesTheGameAlone() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            username = "Jordan",
                            finished = true,
                            refusals = 1,
                            refusalPath = "/games/game-7/review",
                            refusalStatus = HttpStatusCode.InternalServerError,
                            refusalBody = "Review is not available for this game",
                        ),
                )
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()
            val shown = viewModel.game

            viewModel.openOnlineReview()
            viewModel.onlineReviewJob?.join()

            assertNull(viewModel.onlineReview.review)
            assertEquals(OnlineReviewState.UNAVAILABLE, viewModel.onlineReview.unavailable)
            assertEquals("the finished game's screen is untouched", shown, viewModel.game)
        }

    @Test
    fun aDrawIsOfferedOnlyWhenTheServerSaysThisPlayerMay() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.offerDraw()
            viewModel.moveJob?.join()

            assertEquals(listOf("/games/game-7"), paths)
        }

    @Test
    fun aDrawOfferIsSentWithItsVersionOnEitherTurn() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(canOfferDraw = true, yourTurn = false))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.offerDraw()
            viewModel.moveJob?.join()

            val ready = viewModel.game as OnlineGameState.Ready
            assertEquals(listOf("/games/game-7", "/games/game-7/draw-offer"), paths)
            assertTrue(sentBodies.last().contains("\"expectedVersion\":1"))
            assertEquals("Draw offered. Waiting for Alex.", OnlineGame.drawOfferText(ready.game))
        }

    @Test
    fun theOffererHasNothingToAnswer() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(drawOfferFromYou = true))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.acceptDraw()
            viewModel.declineDraw()
            viewModel.moveJob?.join()

            assertEquals(listOf("/games/game-7"), paths)
        }

    @Test
    fun acceptingADrawEndsTheGameAsTheServerSays() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(drawOfferFromYou = false))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()
            assertEquals("Alex offers a draw", OnlineGame.drawOfferText((viewModel.game as OnlineGameState.Ready).game))

            viewModel.acceptDraw()
            viewModel.moveJob?.join()

            val ready = viewModel.game as OnlineGameState.Ready
            assertEquals("/games/game-7/draw-offer/accept", paths[1])
            assertEquals("AGREEMENT", ready.game.terminationReason)
            assertEquals("Drawn by agreement", OnlineGame.statusFor(ready.game))
        }

    @Test
    fun decliningADrawIsSentInOneTap() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(drawOfferFromYou = false))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.declineDraw()
            viewModel.moveJob?.join()

            assertEquals(listOf("/games/game-7", "/games/game-7/draw-offer/decline"), paths)
            assertNull((viewModel.game as OnlineGameState.Ready).game.drawOffer)
        }

    @Test
    fun aRefusedUndoRequestIsExplained() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            canRequestUndo = true,
                            refusals = 1,
                            refusalPath = "/games/game-7/undo-request",
                            refusalStatus = HttpStatusCode.Conflict,
                            refusalBody = """{"reason":"CANNOT_REQUEST_UNDO","message":"You cannot ask to undo now"}""",
                        ),
                )
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.requestUndo()
            viewModel.moveJob?.join()

            assertEquals("You cannot ask to undo now.", (viewModel.game as OnlineGameState.Ready).message)
        }

    @Test
    fun undoIsSentOnlyWhenTheServerSaysThisPlayerMay() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            assertFalse("a game with nothing to take back offers nothing", (viewModel.game as OnlineGameState.Ready).game.canUndo)

            viewModel.undoMove()
            viewModel.moveJob?.join()

            assertEquals(listOf("/games/game-7"), paths)
        }

    @Test
    fun anEligibleUndoIsSentWithItsVersionAndTheAnswerBecomesTheScreen() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(canUndo = true))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.undoMove()
            assertTrue((viewModel.game as OnlineGameState.Ready).submitting)

            viewModel.moveJob?.join()

            val ready = viewModel.game as OnlineGameState.Ready
            assertEquals(listOf("/games/game-7", "/games/game-7/undo"), paths)
            assertTrue("the version travels with the command", sentBodies.last().contains("\"expectedVersion\":1"))
            assertEquals("the board is whatever came back", emptyList<String>(), ready.game.moves)
            assertFalse(ready.submitting)
        }

    @Test
    fun anUndoWithNothingToTakeBackIsExplainedAndChangesNothing() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            canUndo = true,
                            refusals = 1,
                            refusalPath = "/games/game-7/undo",
                            refusalStatus = HttpStatusCode.Conflict,
                            refusalBody = """{"reason":"NOTHING_TO_UNDO","message":"There is nothing to take back"}""",
                        ),
                )
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()
            val before = (viewModel.game as OnlineGameState.Ready).game

            viewModel.undoMove()
            viewModel.moveJob?.join()

            val ready = viewModel.game as OnlineGameState.Ready
            assertEquals(before, ready.game)
            assertTrue(ready.message.orEmpty().contains("nothing to take back"))
        }

    @Test
    fun aStaleUndoIsRecoveredFromTheStateTheRefusalCarried() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            canUndo = true,
                            refusals = 1,
                            refusalPath = "/games/game-7/undo",
                            refusalStatus = HttpStatusCode.Conflict,
                            refusalBody = staleRejection,
                        ),
                )
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.undoMove()
            viewModel.moveJob?.join()

            val ready = viewModel.game as OnlineGameState.Ready
            assertEquals(9, ready.game.version.toInt())
            assertEquals(listOf("e4", "e5"), ready.game.moves.map { it.san })
            assertTrue(ready.message.orEmpty().contains("moved on"))
        }

    @Test
    fun anUndoInAFinishedGameIsExplained() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            canUndo = true,
                            refusals = 1,
                            refusalPath = "/games/game-7/undo",
                            refusalStatus = HttpStatusCode.Conflict,
                            refusalBody = """{"reason":"GAME_OVER","message":"This game has finished"}""",
                        ),
                )
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.undoMove()
            viewModel.moveJob?.join()

            assertTrue((viewModel.game as OnlineGameState.Ready).message.orEmpty().contains("finished"))
        }

    @Test
    fun anUndoAnnouncedOverTheSocketIsJustAnotherReload() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(canUndo = true))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.onRealtimeMessage(
                RealtimeMessageDto(type = RealtimeMessageDto.GAME_UPDATED, gameId = "game-7", version = 4),
            )
            viewModel.gameJob?.join()

            assertEquals(2, paths.count { it == "/games/game-7" })
        }

    @Test
    fun onlyTheClaimsTheServerListedCanBeMade() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.claimDraw("THREEFOLD_REPETITION")
            viewModel.moveJob?.join()

            assertEquals("a game with no claim available sends nothing", listOf("/games/game-7"), paths)
        }

    @Test
    fun aThreefoldClaimIsSentWithItsVersionAndTheResultComesBack() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(claims = listOf("THREEFOLD_REPETITION")))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.claimDraw("THREEFOLD_REPETITION")
            assertTrue((viewModel.game as OnlineGameState.Ready).submitting)
            viewModel.moveJob?.join()

            val ready = viewModel.game as OnlineGameState.Ready
            assertEquals(listOf("/games/game-7", "/games/game-7/draw-claims"), paths)
            assertTrue(sentBodies.last().contains("\"expectedVersion\":1"))
            assertTrue(sentBodies.last().contains("THREEFOLD_REPETITION"))
            assertEquals("DRAW", ready.game.result)
            assertEquals("THREEFOLD_REPETITION_CLAIM", ready.game.terminationReason)
        }

    @Test
    fun aFiftyMoveClaimIsSentAsItsOwnRule() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(claims = listOf("FIFTY_MOVE_RULE")))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.claimDraw("FIFTY_MOVE_RULE")
            viewModel.moveJob?.join()

            assertTrue(sentBodies.last().contains("FIFTY_MOVE_RULE"))
            assertEquals("DRAW", (viewModel.game as OnlineGameState.Ready).game.result)
        }

    @Test
    fun theTwoClaimsAreLabelledApart() {
        assertEquals("Claim draw (threefold repetition)", OnlineGame.claimLabel("THREEFOLD_REPETITION"))
        assertEquals("Claim draw (fifty-move rule)", OnlineGame.claimLabel("FIFTY_MOVE_RULE"))
    }

    @Test
    fun aClaimTheServerRefusesLeavesTheGameRunning() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            claims = listOf("THREEFOLD_REPETITION"),
                            refusals = 1,
                            refusalPath = "/games/game-7/draw-claims",
                            refusalStatus = HttpStatusCode.Conflict,
                            refusalBody = """{"reason":"NO_SUCH_CLAIM","message":"No such claim"}""",
                        ),
                )
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()
            val before = (viewModel.game as OnlineGameState.Ready).game

            viewModel.claimDraw("THREEFOLD_REPETITION")
            viewModel.moveJob?.join()

            val ready = viewModel.game as OnlineGameState.Ready
            assertEquals("the app never decides a game is drawn", before, ready.game)
            assertTrue(ready.message.orEmpty().contains("no draw to claim"))
        }

    @Test
    fun aStaleClaimIsRecoveredFromTheStateTheRefusalCarried() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            claims = listOf("THREEFOLD_REPETITION"),
                            refusals = 1,
                            refusalPath = "/games/game-7/draw-claims",
                            refusalStatus = HttpStatusCode.Conflict,
                            refusalBody = staleRejection,
                        ),
                )
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.claimDraw("THREEFOLD_REPETITION")
            viewModel.moveJob?.join()

            val ready = viewModel.game as OnlineGameState.Ready
            assertEquals(9, ready.game.version.toInt())
            assertTrue(ready.message.orEmpty().contains("moved on"))
        }

    @Test
    fun aClaimInAFinishedGameIsExplained() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            claims = listOf("THREEFOLD_REPETITION"),
                            refusals = 1,
                            refusalPath = "/games/game-7/draw-claims",
                            refusalStatus = HttpStatusCode.Conflict,
                            refusalBody = """{"reason":"GAME_OVER","message":"This game has finished"}""",
                        ),
                )
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.claimDraw("THREEFOLD_REPETITION")
            viewModel.moveJob?.join()

            assertTrue((viewModel.game as OnlineGameState.Ready).message.orEmpty().contains("finished"))
        }

    @Test
    fun leavingTheSeriesIsAskedAboutBeforeAnythingIsSent() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.askToLeaveSeries()

            assertTrue((viewModel.game as OnlineGameState.Ready).confirmingLeave)
            assertEquals("nothing is sent until it is confirmed", listOf("/games/game-7"), paths)

            viewModel.cancelLeaveSeries()

            assertFalse((viewModel.game as OnlineGameState.Ready).confirmingLeave)
            assertEquals(listOf("/games/game-7"), paths)
        }

    @Test
    fun aConfirmedLeaveOfAStartedGameShowsItResignedWithNoNextGame() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan", hasStarted = true, nextGameId = "game-2"))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.askToLeaveSeries()
            viewModel.leaveSeries()
            assertTrue((viewModel.game as OnlineGameState.Ready).submitting)
            viewModel.moveJob?.join()
            viewModel.dashboardJob?.join()

            val ready = viewModel.game as OnlineGameState.Ready
            assertEquals("/series/series-1/leave", paths[1])
            assertTrue("the game is read again, not rewritten locally", paths.drop(2).contains("/games/game-7"))
            assertTrue(paths.contains("/dashboard"))
            assertFalse("the server resigned it; the app sent no resignation", paths.any { it.endsWith("/resignation") })
            assertFalse(ready.game.seriesActive)
            assertEquals("RESIGNATION", ready.game.terminationReason)
            assertEquals("whatever the dashboard says, nothing follows (`D095`)", AfterGame.SeriesOver, ready.after)
            assertFalse(ready.submitting)
            assertFalse(ready.confirmingLeave)
            assertEquals("You left the series and resigned this game.", ready.message)
        }

    @Test
    fun leavingJustAfterTheOtherPlayerLeftDoesNotSayYouResigned() =
        runTest(dispatcher) {
            // Both confirmed Leave series about a second apart: Alex's leave resigned the started game
            // in this player's favour, and this player's leave was accepted idempotently (`D095`, `M23.10`).
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan", hasStarted = true, opponentLeftFirst = true))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.askToLeaveSeries()
            viewModel.leaveSeries()
            viewModel.moveJob?.join()
            viewModel.dashboardJob?.join()

            val ready = viewModel.game as OnlineGameState.Ready
            assertEquals("WHITE_WINS", ready.game.result)
            assertEquals("RESIGNATION", ready.game.terminationReason)
            assertEquals("You won by resignation", OnlineGame.statusFor(ready.game))
            assertEquals(AfterGame.SeriesOver, ready.after)
            assertEquals("You left the series. No more games with Alex will start.", ready.message)
        }

    @Test
    fun aConfirmedLeaveOfAGameNobodyMovedInClosesItsScreen() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan"))
            viewModel.restartAt(Destination.Dashboard)
            viewModel.dashboardJob?.join()
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()
            val readsBefore = paths.count { it == "/games/game-7" }

            viewModel.askToLeaveSeries()
            viewModel.leaveSeries()
            viewModel.moveJob?.join()

            assertEquals(Destination.Dashboard, viewModel.navigation.current)
            assertEquals("the deleted game is not read again", readsBefore, paths.count { it == "/games/game-7" })
            assertEquals(
                "You left the series with Alex. The game had not started, so it was removed.",
                viewModel.dashboard.message,
            )
        }

    @Test
    fun aGameDeletedUnderTheOtherPlayerSaysSoInsteadOfKeepingItsBoard() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan", goneAfterFirstRead = true))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.onRealtimeMessage(RealtimeMessageDto(type = RealtimeMessageDto.GAME_UPDATED, gameId = "game-7", version = 2))
            viewModel.gameJob?.join()

            val failed = viewModel.game as OnlineGameState.Failed
            assertEquals("This game was removed: the series with Alex was left before anyone moved.", failed.message)
            assertFalse(failed.canRetry)
        }

    @Test
    fun aLeaveTheServerRefusesIsExplained() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            refusals = 1,
                            refusalPath = "/series/series-1/leave",
                            refusalStatus = HttpStatusCode.NotFound,
                            refusalBody = "No such series",
                        ),
                )
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.askToLeaveSeries()
            viewModel.leaveSeries()
            viewModel.moveJob?.join()

            val ready = viewModel.game as OnlineGameState.Ready
            assertEquals("No such series", ready.message)
            assertTrue(ready.game.seriesActive)
        }

    @Test
    fun aSeriesAlreadyLeftOffersNoLeave() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(hasStarted = true))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()
            viewModel.askToLeaveSeries()
            viewModel.leaveSeries()
            viewModel.moveJob?.join()
            val sent = paths.size

            viewModel.askToLeaveSeries()
            viewModel.leaveSeries()

            assertFalse((viewModel.game as OnlineGameState.Ready).confirmingLeave)
            assertEquals(sent, paths.size)
        }

    @Test
    fun resigningIsAskedAboutBeforeAnythingIsSent() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.askToResign()

            assertTrue((viewModel.game as OnlineGameState.Ready).confirmingResignation)
            assertEquals("nothing is sent until it is confirmed", listOf("/games/game-7"), paths)
        }

    @Test
    fun cancellingLeavesTheGameExactlyAsItWas() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()
            val before = (viewModel.game as OnlineGameState.Ready).game

            viewModel.askToResign()
            viewModel.cancelResignation()

            val ready = viewModel.game as OnlineGameState.Ready
            assertFalse(ready.confirmingResignation)
            assertEquals(before, ready.game)
            assertEquals(listOf("/games/game-7"), paths)
        }

    @Test
    fun aConfirmedResignationIsSentWithItsVersionAndTheResultComesBack() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.askToResign()
            viewModel.resign()
            assertTrue((viewModel.game as OnlineGameState.Ready).submitting)
            viewModel.moveJob?.join()

            val ready = viewModel.game as OnlineGameState.Ready
            assertEquals(listOf("/games/game-7", "/games/game-7/resignation"), paths)
            assertTrue(sentBodies.last().contains("\"expectedVersion\":1"))
            assertEquals("BLACK_WINS", ready.game.result)
            assertEquals("RESIGNATION", ready.game.terminationReason)
            assertFalse(ready.confirmingResignation)
        }

    @Test
    fun resigningIsOfferedWhenItIsTheOpponentsMoveToo() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(yourTurn = false))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.askToResign()
            viewModel.resign()
            viewModel.moveJob?.join()

            assertEquals("BLACK_WINS", (viewModel.game as OnlineGameState.Ready).game.result)
        }

    @Test
    fun resigningAGameThatHasAlreadyFinishedIsExplained() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            refusals = 1,
                            refusalPath = "/games/game-7/resignation",
                            refusalStatus = HttpStatusCode.Conflict,
                            refusalBody = """{"reason":"GAME_OVER","message":"This game has finished"}""",
                        ),
                )
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.askToResign()
            viewModel.resign()
            viewModel.moveJob?.join()

            assertTrue((viewModel.game as OnlineGameState.Ready).message.orEmpty().contains("finished"))
        }

    @Test
    fun aStaleResignationRecoversFromTheStateTheRefusalCarried() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            refusals = 1,
                            refusalPath = "/games/game-7/resignation",
                            refusalStatus = HttpStatusCode.Conflict,
                            refusalBody = staleRejection,
                        ),
                )
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.askToResign()
            viewModel.resign()
            viewModel.moveJob?.join()

            assertEquals(9, (viewModel.game as OnlineGameState.Ready).game.version.toInt())
        }

    @Test
    fun aGameThatIsNotYoursCannotBeResigned() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            refusals = 1,
                            refusalPath = "/games/game-7/resignation",
                            refusalStatus = HttpStatusCode.Forbidden,
                            refusalBody = "You are not playing this game",
                        ),
                )
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.askToResign()
            viewModel.resign()
            viewModel.moveJob?.join()

            val ready = viewModel.game as OnlineGameState.Ready
            assertTrue(ready.message.orEmpty().isNotBlank())
            assertNull("nothing was decided locally", ready.game.result)
        }

    @Test
    fun aGameThatEndsUnderThePlayerAsksWhatTheSeriesDidNext() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan", nextGameId = "game-2"))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.askToResign()
            viewModel.resign()
            viewModel.moveJob?.join()
            viewModel.dashboardJob?.join()

            val ready = viewModel.game as OnlineGameState.Ready
            assertEquals(AfterGame.NextGame("game-2"), ready.after)
            assertTrue("the client never creates a rematch", paths.none { it == "/series" })
            assertEquals("the series is read once", 1, paths.count { it == "/dashboard" })
        }

    @Test
    fun theNextGameOpensWithTheColoursTheServerChose() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan", nextGameId = "game-2", nextSide = "BLACK"))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()
            viewModel.askToResign()
            viewModel.resign()
            viewModel.moveJob?.join()
            viewModel.dashboardJob?.join()

            viewModel.openNextGame()
            viewModel.gameJob?.join()

            val ready = viewModel.game as OnlineGameState.Ready
            assertEquals(Destination.OnlineGame("game-2"), viewModel.navigation.current)
            assertEquals("the side comes from canonical data, not from the game before", "BLACK", ready.game.yourSide)
            assertEquals(Side.BLACK, OnlineGame.sideOf(ready.game))
        }

    @Test
    fun theNextGameTakesTheFinishedGamesPlaceSoOneBackLeavesIt() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan", nextGameId = "game-2"))
            viewModel.restartAt(Destination.Dashboard)
            viewModel.loadDashboard()
            viewModel.dashboardJob?.join()
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()
            viewModel.askToResign()
            viewModel.resign()
            viewModel.moveJob?.join()
            viewModel.dashboardJob?.join()

            viewModel.openNextGame()
            viewModel.gameJob?.join()

            assertEquals(
                "the finished game is not kept behind the next one (`D106`)",
                listOf(Destination.Dashboard, Destination.OnlineGame("game-2")),
                viewModel.navigation.stack,
            )
            assertEquals("game-2", (viewModel.game as OnlineGameState.Ready).game.gameId)

            val gameReads = paths.count { it.startsWith("/games/") }
            val dashboardReads = paths.count { it == "/dashboard" }
            assertTrue(viewModel.back())
            viewModel.dashboardJob?.join()

            assertEquals("one Back leaves the next game for the dashboard", Destination.Dashboard, viewModel.navigation.current)
            assertFalse("there is nothing behind the dashboard", viewModel.navigation.canGoBack)
            assertEquals("the dashboard is read again", dashboardReads + 1, paths.count { it == "/dashboard" })
            assertEquals("no game is read on the way back", gameReads, paths.count { it.startsWith("/games/") })
        }

    @Test
    fun backFromTheNextGameReturnsToTheScreenTheFinishedGameWasOpenedFrom() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan", nextGameId = "game-2"))
            viewModel.restartAt(Destination.Dashboard)
            viewModel.open(Destination.Friends)
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()
            viewModel.askToResign()
            viewModel.resign()
            viewModel.moveJob?.join()
            viewModel.dashboardJob?.join()

            viewModel.openNextGame()
            viewModel.gameJob?.join()
            assertTrue(viewModel.back())

            assertEquals(listOf(Destination.Dashboard, Destination.Friends), viewModel.navigation.stack)
        }

    @Test
    fun aSeriesThatHasClosedOffersNoNextGame() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan"))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.askToResign()
            viewModel.resign()
            viewModel.moveJob?.join()
            viewModel.dashboardJob?.join()

            assertEquals(AfterGame.SeriesOver, (viewModel.game as OnlineGameState.Ready).after)
        }

    @Test
    fun aClosedSeriesLeadsBackToTheDashboardWithoutWaiting() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan"))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()
            viewModel.askToResign()
            viewModel.resign()
            viewModel.moveJob?.join()
            viewModel.dashboardJob?.join()

            viewModel.returnToDashboard()
            viewModel.dashboardJob?.join()

            assertEquals(AppNavigation(listOf(Destination.Dashboard)), viewModel.navigation)
        }

    @Test
    fun aClaimedDrawEndsTheGameAndFollowsTheSeriesToo() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(username = "Jordan", claims = listOf("THREEFOLD_REPETITION"), nextGameId = "game-2"),
                )
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.claimDraw("THREEFOLD_REPETITION")
            viewModel.moveJob?.join()
            viewModel.dashboardJob?.join()

            val ready = viewModel.game as OnlineGameState.Ready
            assertEquals("DRAW", ready.game.result)
            assertEquals(AfterGame.NextGame("game-2"), ready.after)
        }

    @Test
    fun whileTheSeriesIsCheckedTheScreenSaysItIsFindingTheNextGame() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan", nextGameId = "game-2"))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.askToResign()
            viewModel.resign()
            viewModel.moveJob?.join()

            val looking = viewModel.game as OnlineGameState.Ready
            assertEquals("the dashboard is being asked", AfterGame.Looking, looking.after)
            assertTrue(OnlineGame.afterGameText(looking.after!!, looking.game).contains("automatically"))

            viewModel.dashboardJob?.join()
            assertEquals(AfterGame.NextGame("game-2"), (viewModel.game as OnlineGameState.Ready).after)
        }

    @Test
    fun aNextGameThatCouldNotBeLookedUpIsNotMistakenForAnEndedSeries() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(
                            username = "Jordan",
                            nextGameId = "game-2",
                            refusals = 1,
                            refusalPath = "/dashboard",
                            refusalStatus = HttpStatusCode.ServiceUnavailable,
                        ),
                )
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            viewModel.askToResign()
            viewModel.resign()
            viewModel.moveJob?.join()
            viewModel.dashboardJob?.join()

            assertEquals(
                "an unanswered look says it could not find the next game, not that the series is over",
                AfterGame.NotFound,
                (viewModel.game as OnlineGameState.Ready).after,
            )

            viewModel.findNextGame()
            viewModel.dashboardJob?.join()

            assertEquals(
                "looking again finds the game the server started",
                AfterGame.NextGame("game-2"),
                (viewModel.game as OnlineGameState.Ready).after,
            )
            assertTrue("and nothing asked for a rematch", paths.none { it == "/series" })
        }

    @Test
    fun aGameThatEndsWhileTheOpponentMovesIsFollowedTheSameWay() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient = httpClient(username = "Jordan", nextGameId = "game-2", finishOnSecondRead = true),
                )
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()

            // The opponent's checkmate arrives as an ordinary invalidation; the reload brings
            // back a finished game.
            viewModel.onRealtimeMessage(
                RealtimeMessageDto(type = RealtimeMessageDto.GAME_UPDATED, gameId = "game-7", version = 5),
            )
            viewModel.gameJob?.join()
            viewModel.dashboardJob?.join()

            assertEquals(AfterGame.NextGame("game-2"), (viewModel.game as OnlineGameState.Ready).after)
        }

    @Test
    fun aFinishedGameThatIsOnlyBeingLookedAtDoesNotChaseTheSeries() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan", finished = true))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()
            viewModel.dashboardJob?.join()

            val ready = viewModel.game as OnlineGameState.Ready
            assertTrue(ready.game.isOver)
            assertEquals("looking at a game that was already over asks nothing", null, ready.after)
            assertFalse(paths.contains("/dashboard"))
        }

    @Test
    fun nothingCanBePlayedInAGameThatIsOver() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan", finished = true))
            viewModel.openOnlineGame("game-7")
            viewModel.gameJob?.join()
            val before = viewModel.game

            viewModel.tapSquare(Square.parse("e2"))
            viewModel.undoMove()
            viewModel.claimDraw("THREEFOLD_REPETITION")
            viewModel.askToResign()
            viewModel.resign()
            viewModel.moveJob?.join()

            assertEquals(before, viewModel.game)
            assertEquals(listOf("/games/game-7"), paths)
        }

    @Test
    fun openingHistoryShowsTheScreenAndLoadsWhatHasBeenPlayed() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan", finishedGames = listOf("game-3")))

            viewModel.openHistory()
            viewModel.historyJob?.join()

            assertEquals(Destination.History, viewModel.navigation.current)
            assertEquals(
                listOf("game-3"),
                viewModel.history.series
                    .single()
                    .games
                    .map { it.gameId },
            )
            assertTrue(viewModel.history.loaded)
            assertFalse(viewModel.history.loading)
            assertEquals(listOf("/history"), paths)
        }

    @Test
    fun aPlayerWhoHasFinishedNothingHasLoadedEmptyHistory() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan"))

            viewModel.openHistory()
            viewModel.historyJob?.join()

            assertTrue(viewModel.history.series.isEmpty())
            assertTrue("an empty history is an answer", viewModel.history.loaded)
            assertNull(viewModel.history.message)
        }

    @Test
    fun aHistoryThatCannotBeLoadedSaysSoAndCanBeTriedAgain() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(
                    httpClient =
                        httpClient(username = "Jordan", finishedGames = listOf("game-3"), refusals = 1, refusalPath = "/history"),
                )

            viewModel.openHistory()
            viewModel.historyJob?.join()

            assertFalse("nothing arrived, so nothing is claimed to have", viewModel.history.loaded)
            assertTrue(
                viewModel.history.message
                    .orEmpty()
                    .isNotBlank(),
            )

            viewModel.loadHistory()
            viewModel.historyJob?.join()

            assertTrue(viewModel.history.loaded)
            assertEquals(
                listOf("game-3"),
                viewModel.history.series
                    .single()
                    .games
                    .map { it.gameId },
            )
        }

    @Test
    fun aFinishedGameFromHistoryOpensAndShowsItsResult() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan", finished = true))
            viewModel.openHistory()
            viewModel.historyJob?.join()

            viewModel.openOnlineGame("game-3")
            viewModel.gameJob?.join()

            val ready = viewModel.game as OnlineGameState.Ready
            assertEquals(Destination.OnlineGame("game-3"), viewModel.navigation.current)
            assertTrue(ready.game.isOver)
            assertEquals("WHITE_WINS", ready.game.result)
        }

    @Test
    fun aGameOpenedFromHistoryOffersNothingToChangeIt() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan", finished = true))
            viewModel.openOnlineGame("game-3")
            viewModel.gameJob?.join()
            val before = viewModel.game as OnlineGameState.Ready

            viewModel.tapSquare(Square.parse("e2"))
            viewModel.undoMove()
            viewModel.claimDraw("THREEFOLD_REPETITION")
            viewModel.askToResign()
            viewModel.resign()
            viewModel.moveJob?.join()

            assertEquals(before, viewModel.game)
            assertFalse("a game being looked at has nothing to take back", before.game.canUndo)
            assertTrue(before.game.availableDrawClaims.isEmpty())
            assertEquals(listOf("/games/game-3"), paths)
        }

    @Test
    fun aClosedSeriesStaysReadableInHistory() =
        runTest(dispatcher) {
            val viewModel =
                viewModel(httpClient = httpClient(username = "Jordan", finishedGames = listOf("game-3"), seriesClosed = true))

            viewModel.openHistory()
            viewModel.historyJob?.join()

            val section = HistoryList.sections(viewModel.history.series).single()
            assertEquals("Alex (closed)", section.heading)
            assertEquals(1, section.games.size)
        }

    @Test
    fun historyIsFetchedAgainEachTimeItIsOpened() =
        runTest(dispatcher) {
            val viewModel = viewModel(httpClient = httpClient(username = "Jordan", finishedGames = listOf("game-3")))

            viewModel.openHistory()
            viewModel.historyJob?.join()
            viewModel.back()
            viewModel.openHistory()
            viewModel.historyJob?.join()

            assertEquals(2, paths.count { it == "/history" })
        }

    /**
     * A model left waiting out a sleeping server.
     *
     * The failure comes from the session store rather than the HTTP engine on purpose:
     * Ktor's engine runs on its own dispatcher, so a request that fails there is invisible
     * to this test's virtual clock and the model would still read `Loading`. The store is
     * read on the calling coroutine, so the failure — and the `Waking` that follows it —
     * land under `runCurrent`.
     */
    private fun TestScope.modelWaitingOutASleepingServer(): ChessAppViewModel {
        val unreachableStore =
            object : SessionStore {
                override suspend fun read(): AnonymousSession? = throw IOException("server asleep")

                override suspend fun write(session: AnonymousSession) = Unit

                override suspend fun clear() = Unit
            }
        val viewModel =
            viewModel(
                sessionStore = unreachableStore,
                wakePolicy = ServerWakePolicy(deadlineMillis = 5_000, initialDelayMillis = 50, maxDelayMillis = 50),
            )

        viewModel.start()
        runCurrent()

        assertTrue("precondition: expected Waking but was ${viewModel.startup}", viewModel.startup is StartupState.Waking)

        return viewModel
    }

    /**
     * `MainActivity` calls `start()` from `onCreate`, so a recreated activity must not
     * restart a wake that is already running: the deadline would reset every time, and a
     * device that recreates the activity repeatedly would never finish waking. Only the
     * retry button interrupts a wake. The emulator play-through in `M15.4` found this.
     */
    @Test
    fun startingAgainDoesNotInterruptAWakeInProgress() =
        runTest(dispatcher) {
            val viewModel = modelWaitingOutASleepingServer()
            val jobWhileWaking = viewModel.startupJob

            viewModel.start()

            assertTrue("the wake should still be the same run", viewModel.startupJob === jobWhileWaking)
            assertTrue("and it should still be running", jobWhileWaking?.isActive == true)

            viewModel.startupJob?.cancel()
        }

    @Test
    fun theRetryButtonRestartsAWakeThePlayerHasWaitedLongEnoughFor() =
        runTest(dispatcher) {
            val viewModel = modelWaitingOutASleepingServer()
            val waking = viewModel.startupJob

            viewModel.retryStartup()

            // A dead button would be worse than none, so this really does start again.
            assertNotEquals(waking, viewModel.startupJob)
            assertFalse("the interrupted run should be cancelled", waking?.isActive == true)

            viewModel.startupJob?.cancel()
        }

    /**
     * The rule that keeps the wake retry safe: it is for reads only.
     *
     * A move carries the version it was decided against, and re-sending it is settled by the
     * server's version guard rather than by a client loop (`D021`). If a transport failure
     * were waited through here, the app would be re-sending a command whose first attempt
     * may well have been applied — the exact thing the version rules exist to make
     * unnecessary. So the move is attempted once and the failure is reported.
     */
    @Test
    fun commandsAreNotRetriedBlindly() =
        runTest(dispatcher) {
            var moveAttempts = 0
            val engine =
                mockEngineOn(dispatcher.scheduler) { request ->
                    requests += request
                    val path = request.url.encodedPath

                    if (request.method == HttpMethod.Post && path.endsWith("/moves")) {
                        moveAttempts++
                        throw IOException("connection reset")
                    }

                    respond(
                        content = replyTo(request, path, Replies()),
                        status = HttpStatusCode.OK,
                        headers = headersOf("Content-Type", ContentType.Application.Json.toString()),
                    )
                }
            val client = HttpClient(engine) { install(ContentNegotiation) { json(ChessApiClient.Json) } }
            val viewModel = viewModel(httpClient = client)

            viewModel.openOnlineGame("game-1")
            viewModel.gameJob?.join()

            viewModel.tapSquare(Square.parse("e2"))
            viewModel.tapSquare(Square.parse("e4"))
            viewModel.moveJob?.join()

            assertEquals("a command must be sent exactly once", 1, moveAttempts)

            // The player is told the outcome is unknown, and the board is still the canonical
            // one they decided against rather than a guess about what the server did with the
            // lost request (`M21.15`).
            val ready = viewModel.game as OnlineGameState.Ready
            assertEquals(GameSync.CommandOutcomeUnknown, ready.sync)
            assertEquals(emptyList<String>(), ready.game.moves)
        }

    private fun viewModel(
        httpClient: HttpClient = httpClient(),
        sessionStore: SessionStore = InMemorySessionStore(storedSession),
        supabaseConfig: SupabaseConfig = SupabaseConfig(url = "https://supabase.example", anonKey = "publishable-key"),
        realtime: RealtimeSource = silentRealtime,
        wakePolicy: ServerWakePolicy = impatientWake,
        localGameStore: LocalGameStore = inMemoryLocalGameStore(),
    ) = ChessAppViewModel(
        dependencies(
            httpClient = httpClient,
            sessionStore = sessionStore,
            supabaseConfig = supabaseConfig,
            realtime = realtime,
            wakePolicy = wakePolicy,
            localGameStore = localGameStore,
        ),
        wakePolicy = wakePolicy,
    ).also(models::add)
}
