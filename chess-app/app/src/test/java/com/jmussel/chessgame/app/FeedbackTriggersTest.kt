package com.jmussel.chessgame.app

import com.jmussel.chessgame.api.ChessApiClient
import com.jmussel.chessgame.api.ChessServerConfig
import com.jmussel.chessgame.api.CurrentUserDto
import com.jmussel.chessgame.api.DashboardEntryDto
import com.jmussel.chessgame.api.GameViewDto
import com.jmussel.chessgame.api.MoveDto
import com.jmussel.chessgame.api.RealtimeMessageDto
import com.jmussel.chessgame.api.RealtimeSource
import com.jmussel.chessgame.api.SeriesSummaryDto
import com.jmussel.chessgame.api.ServerWakePolicy
import com.jmussel.chessgame.api.UserSummaryDto
import com.jmussel.chessgame.auth.AnonymousSession
import com.jmussel.chessgame.auth.InMemorySessionStore
import com.jmussel.chessgame.auth.SupabaseConfig
import com.jmussel.chessgame.core.chess.ChessGame
import com.jmussel.chessgame.core.chess.ChessRules
import com.jmussel.chessgame.core.chess.Move
import com.jmussel.chessgame.core.chess.Square
import com.jmussel.chessgame.feedback.Cue
import com.jmussel.chessgame.feedback.FeedbackOutput
import com.jmussel.chessgame.local.inMemoryLocalGameStore
import com.jmussel.chessgame.navigation.Destination
import com.jmussel.chessgame.ui.board.BoardUiState
import com.jmussel.chessgame.ui.board.LocalGameUiState
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/**
 * When a cue plays, and when it does not (`M23.7`, `D109` as amended 2026-12-17): online only a
 * command's answer and a read a game-updated hint prompted, compared with what was last known;
 * never for opening a game, a refresh, a reconnect, the background, or a version already known;
 * off the game screen a read compared with the dashboard entry, skipped with both switches off;
 * the read after the player's own Leave, once; and the games on this device.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FeedbackTriggersTest {
    private val dispatcher = StandardTestDispatcher()
    private val heard = CopyOnWriteArrayList<Cue>()
    private val paths = CopyOnWriteArrayList<String>()
    private val hints = Channel<RealtimeMessageDto>(Channel.UNLIMITED)
    private val models = mutableListOf<ChessAppViewModel>()

    private val alex = UserSummaryDto(userId = "user-2", username = "Alex")
    private val e4 = MoveDto(from = "e2", to = "e4", san = "e4")
    private val e5 = MoveDto(from = "e7", to = "e5", san = "e5")
    private val nf3 = MoveDto(from = "g1", to = "f3", san = "Nf3")
    private val d5 = MoveDto(from = "d7", to = "d5", san = "d5")
    private val exd5 =
        MoveDto(
            from = "e4",
            to = "d5",
            san = "exd5",
            captured =
                com.jmussel.chessgame.api
                    .CapturedPieceDto(side = "BLACK", type = "PAWN"),
        )

    /** What the stubbed server answers. */
    private val games = mutableMapOf<String, GameViewDto>()
    private var commandAnswer: GameViewDto? = null
    private var entries: List<DashboardEntryDto> = emptyList()
    private var leftCurrentGame: String? = "game-1"

    private fun view(
        gameId: String,
        version: Long,
        vararg moves: MoveDto,
        result: String? = null,
    ) = GameViewDto(
        gameId = gameId,
        seriesId = "series-1",
        opponent = alex,
        version = version,
        yourSide = "WHITE",
        sideToMove = if (moves.size % 2 == 0) "WHITE" else "BLACK",
        yourTurn = moves.size % 2 == 0 && result == null,
        // Only the starting position is ever tapped on, so it is the only board these games need.
        board = listOf("rnbqkbnr", "pppppppp", "........", "........", "........", "........", "PPPPPPPP", "RNBQKBNR"),
        moves = moves.toList(),
        moveNumber = moves.size / 2 + 1,
        result = result,
        terminationReason = if (result == null) null else "RESIGNATION",
        hasStarted = moves.isNotEmpty(),
    )

    private fun entry(game: GameViewDto) =
        DashboardEntryDto(
            seriesId = game.seriesId,
            opponent = alex,
            gameId = game.gameId,
            version = game.version,
            yourSide = game.yourSide,
            sideToMove = game.sideToMove,
            moveNumber = game.moveNumber,
            yourTurn = game.yourTurn,
            pendingRequests = emptyList(),
        )

    @Before
    fun useTheTestDispatcher() = Dispatchers.setMain(dispatcher)

    @After
    fun stopEverything() {
        models.forEach { listOf(it.startupJob, it.dashboardJob, it.gameJob, it.moveJob, it.updatesJob).forEach { job -> job?.cancel() } }
        Dispatchers.resetMain()
    }

    private fun viewModel(): ChessAppViewModel {
        val engine =
            mockEngineOn(dispatcher.scheduler) { request ->
                val path = request.url.encodedPath
                paths += "${request.method.value} $path"
                val json = ChessApiClient.Json
                val body: String? =
                    when {
                        path == "/me" ->
                            json.encodeToString(
                                CurrentUserDto.serializer(),
                                CurrentUserDto(userId = "user-1", username = "Jordan"),
                            )
                        path == "/dashboard" ->
                            json.encodeToString(
                                kotlinx.serialization.builtins.ListSerializer(DashboardEntryDto.serializer()),
                                entries,
                            )
                        path == "/friends" -> "[]"
                        path.endsWith("/leave") ->
                            json.encodeToString(
                                SeriesSummaryDto.serializer(),
                                SeriesSummaryDto("series-1", alex, "CLOSED", leftCurrentGame),
                            )
                        request.method == HttpMethod.Post -> commandAnswer?.let { json.encodeToString(GameViewDto.serializer(), it) }
                        path.startsWith(
                            "/games/",
                        ) -> games[path.removePrefix("/games/")]?.let { json.encodeToString(GameViewDto.serializer(), it) }
                        else -> null
                    }
                respond(
                    content = body ?: "No such game",
                    status = if (body == null) HttpStatusCode.NotFound else HttpStatusCode.OK,
                    headers = headersOf("Content-Type", ContentType.Application.Json.toString()),
                )
            }
        val dependencies =
            ChessAppDependencies(
                serverConfig = ChessServerConfig("https://chess.example"),
                supabaseConfig = SupabaseConfig(url = "https://supabase.example", anonKey = "publishable-key"),
                httpClient = HttpClient(engine) { install(ContentNegotiation) { json(ChessApiClient.Json) } },
                sessionStore = InMemorySessionStore(AnonymousSession("access-1", "refresh-1", "auth-user-1", Long.MAX_VALUE)),
                localGameStore = inMemoryLocalGameStore(),
                realtime = RealtimeSource { hints.receiveAsFlow() },
                wakePolicy = ServerWakePolicy(deadlineMillis = 10, initialDelayMillis = 1, maxDelayMillis = 1),
                localGameDispatcher = dispatcher,
                feedbackOutput =
                    object : FeedbackOutput {
                        override val canVibrate = true

                        override fun play(
                            cue: Cue,
                            sound: Boolean,
                            haptics: Boolean,
                        ) {
                            heard += cue
                        }
                    },
            )
        return ChessAppViewModel(
            dependencies,
            ServerWakePolicy(deadlineMillis = 10, initialDelayMillis = 1, maxDelayMillis = 1),
        ).also(models::add)
    }

    /** A started model on the dashboard, with the socket open. */
    private fun TestScope.started(): ChessAppViewModel {
        val model = viewModel()
        model.start()
        runCurrent()
        return model
    }

    private fun TestScope.hint(
        gameId: String,
        version: Long,
    ) {
        hints.trySend(RealtimeMessageDto(type = RealtimeMessageDto.GAME_UPDATED, gameId = gameId, version = version))
        runCurrent()
    }

    private fun TestScope.openGame(
        model: ChessAppViewModel,
        game: GameViewDto,
    ) {
        games[game.gameId] = game
        model.openOnlineGame(game.gameId)
        runCurrent()
    }

    @Test
    fun openingAGameIsSilent() =
        runTest(dispatcher) {
            val model = started()
            openGame(model, view("game-1", 4, e4, e5, nf3))

            assertEquals(emptyList<Cue>(), heard)
        }

    @Test
    fun theOwnMovePlaysOnAcceptanceAndItsHintPlaysNothing() =
        runTest(dispatcher) {
            val model = started()
            openGame(model, view("game-1", 1))

            commandAnswer = view("game-1", 2, e4)
            model.tapSquare(Square.parse("e2"))
            assertEquals("a tap plays nothing", emptyList<Cue>(), heard)
            model.tapSquare(Square.parse("e4"))
            runCurrent()
            assertEquals(listOf(Cue.MOVE), heard)

            // The same move, heard again as the server's hint to both players.
            games["game-1"] = view("game-1", 2, e4)
            hint("game-1", 2)
            assertEquals(listOf(Cue.MOVE), heard)
        }

    @Test
    fun theOpponentsMoveArrivingOverAHintPlaysItsCue() =
        runTest(dispatcher) {
            val model = started()
            openGame(model, view("game-1", 2, e4))

            games["game-1"] = view("game-1", 3, e4, d5)
            hint("game-1", 3)
            games["game-1"] = view("game-1", 5, e4, d5, exd5)
            hint("game-1", 5)

            assertEquals(listOf(Cue.MOVE, Cue.CAPTURE), heard)
        }

    @Test
    fun aCommandsAnswerPlaysTheGameEnd() =
        runTest(dispatcher) {
            val model = started()
            openGame(model, view("game-1", 2, e4))

            commandAnswer = view("game-1", 3, e4, result = "BLACK_WINS")
            model.askToResign()
            model.resign()
            runCurrent()

            assertEquals(listOf(Cue.LOSS), heard)
        }

    @Test
    fun aRefreshReconnectAndReturningToTheAppAreSilent() =
        runTest(dispatcher) {
            val model = started()
            openGame(model, view("game-1", 2, e4))

            games["game-1"] = view("game-1", 3, e4, d5)
            hints.trySend(RealtimeMessageDto(type = RealtimeMessageDto.CONNECTED))
            runCurrent()
            games["game-1"] = view("game-1", 4, e4, d5, nf3)
            model.reloadGame()
            runCurrent()
            model.onBackground()
            games["game-1"] = view("game-1", 5, e4, d5, nf3, e5)
            model.onForeground()
            runCurrent()

            assertEquals(emptyList<Cue>(), heard)
        }

    @Test
    fun aMoveArrivingInTheBackgroundIsRecordedSilentlyAndNeverPlayedLater() =
        runTest(dispatcher) {
            val model = started()
            openGame(model, view("game-1", 2, e4))

            model.onBackground()
            games["game-1"] = view("game-1", 3, e4, d5)
            hint("game-1", 3)
            assertEquals((model.game as com.jmussel.chessgame.ui.game.OnlineGameState.Ready).game.version, 3L)
            model.onForeground()
            runCurrent()
            hint("game-1", 3)

            assertEquals(emptyList<Cue>(), heard)
        }

    @Test
    fun offTheGameScreenTheHintedGameIsReadAndComparedWithItsDashboardEntry() =
        runTest(dispatcher) {
            entries = listOf(entry(view("game-2", 3, e4, d5)))
            val model = started()

            games["game-2"] = view("game-2", 4, e4, d5, exd5)
            hint("game-2", 4)
            assertEquals(listOf(Cue.CAPTURE), heard)

            // Heard again, before or after the dashboard catches up: nothing more.
            hint("game-2", 4)
            assertEquals(listOf(Cue.CAPTURE), heard)
        }

    @Test
    fun offTheGameScreenNothingIsReadWithBothSwitchesOff() =
        runTest(dispatcher) {
            entries = listOf(entry(view("game-2", 3, e4, d5)))
            val model = started()
            model.feedbackSettings.turnSound(false)
            model.feedbackSettings.turnHaptics(false)

            games["game-2"] = view("game-2", 4, e4, d5, exd5)
            hint("game-2", 4)

            assertEquals(emptyList<Cue>(), heard)
            assertEquals(0, paths.count { it == "GET /games/game-2" })
        }

    @Test
    fun offTheGameScreenAGoneGameOrOneNotKnownBeforeIsSilent() =
        runTest(dispatcher) {
            val model = started()
            // Not on the dashboard before: only noted.
            games["game-3"] = view("game-3", 2, e4)
            hint("game-3", 2)
            // On the dashboard, but gone: a 404.
            entries = listOf(entry(view("game-4", 1)))
            model.loadDashboard()
            runCurrent()
            hint("game-4", 2)

            assertEquals(emptyList<Cue>(), heard)
        }

    @Test
    fun theReadAfterTheOwnLeavePlaysTheGameEndOnceAndItsHintNothing() =
        runTest(dispatcher) {
            val model = started()
            openGame(model, view("game-1", 2, e4))

            games["game-1"] = view("game-1", 3, e4, result = "BLACK_WINS")
            model.askToLeaveSeries()
            model.leaveSeries()
            runCurrent()
            assertEquals(listOf(Cue.LOSS), heard)

            hint("game-1", 3)
            assertEquals(listOf(Cue.LOSS), heard)
        }

    @Test
    fun leaveDeletingAnUnstartedGameIsSilent() =
        runTest(dispatcher) {
            val model = started()
            openGame(model, view("game-1", 1))

            leftCurrentGame = null
            model.askToLeaveSeries()
            model.leaveSeries()
            runCurrent()

            assertEquals(emptyList<Cue>(), heard)
        }

    @Test
    fun passAndPlayCuesItsMovesAndKeepsItsTakebackAndNewGameSilent() =
        runTest(dispatcher) {
            val model = started()
            model.open(Destination.LocalGame)
            runCurrent()

            val afterE4 = ChessRules.applyMove(ChessGame.newGame(), Move.of("e2", "e4"))
            model.updateLocalGame(LocalGameUiState(boardState = BoardUiState(afterE4)))
            runCurrent()
            val afterD5 = ChessRules.applyMove(afterE4, Move.of("d7", "d5"))
            model.updateLocalGame(LocalGameUiState(boardState = BoardUiState(afterD5)))
            runCurrent()
            val afterExd5 = ChessRules.applyMove(afterD5, Move.of("e4", "d5"))
            model.updateLocalGame(LocalGameUiState(boardState = BoardUiState(afterExd5)))
            runCurrent()
            model.updateLocalGame(
                LocalGameUiState(boardState = BoardUiState(ChessRules.undo(afterExd5, com.jmussel.chessgame.core.chess.Side.WHITE))),
            )
            runCurrent()
            model.startNewLocalGame()
            runCurrent()

            assertEquals(listOf(Cue.MOVE, Cue.MOVE, Cue.CAPTURE), heard)
        }

    // The board moves on the same triggers (`M23.8`, `D112`).

    @Test
    fun theOwnMoveAndTheOpponentsArrivingMoveTheBoardAndOpeningDoesNot() =
        runTest(dispatcher) {
            val model = started()
            openGame(model, view("game-1", 1))
            assertEquals("opening never animates", null, model.onlineMotion)

            commandAnswer = view("game-1", 2, e4)
            model.tapSquare(Square.parse("e2"))
            model.tapSquare(Square.parse("e4"))
            runCurrent()
            assertEquals(listOf(Square.parse("e2") to Square.parse("e4")), model.onlineMotion!!.slides.map { it.from to it.to })

            games["game-1"] = view("game-1", 3, e4, d5)
            hint("game-1", 3)
            assertEquals(listOf(Square.parse("d7") to Square.parse("d5")), model.onlineMotion!!.slides.map { it.from to it.to })

            // A refresh brings the same state: the board does not move again.
            val shown = model.onlineMotion
            model.reloadGame()
            runCurrent()
            assertEquals(shown, model.onlineMotion)
        }

    @Test
    fun undoSlidesBackSilentlyAndTheOwnLeaveGlows() =
        runTest(dispatcher) {
            val model = started()
            openGame(model, view("game-1", 2, e4).copy(canUndo = true))

            commandAnswer = view("game-1", 3)
            model.undoMove()
            runCurrent()
            assertEquals(listOf(Square.parse("e4") to Square.parse("e2")), model.onlineMotion!!.slides.map { it.from to it.to })
            assertEquals("Undo is silent", emptyList<Cue>(), heard)

            games["game-1"] = view("game-1", 4, result = "BLACK_WINS")
            model.askToLeaveSeries()
            model.leaveSeries()
            runCurrent()
            assertEquals("the winner's king glows", listOf(Square.parse("e8")), model.onlineMotion!!.glow)

            // The later hint for the same version does not glow again.
            val glowing = model.onlineMotion
            hint("game-1", 4)
            assertEquals(glowing, model.onlineMotion)
        }

    @Test
    fun repeatedUndoDoesNotQueueAndOnlyTheLatestChangeMoves() =
        runTest(dispatcher) {
            val model = started()
            openGame(model, view("game-1", 3, e4, d5).copy(canUndo = true))

            commandAnswer = view("game-1", 4, e4).copy(canUndo = true)
            model.undoMove()
            commandAnswer = view("game-1", 5)
            model.undoMove()
            runCurrent()

            // Nothing queued: one motion, from the board on screen straight to the latest one,
            // both pieces sliding back together.
            assertEquals(
                setOf(Square.parse("d5") to Square.parse("d7"), Square.parse("e4") to Square.parse("e2")),
                model.onlineMotion!!
                    .slides
                    .map { it.from to it.to }
                    .toSet(),
            )
            assertEquals(ChessGame.newGame().state.board, model.onlineMotion!!.target)
        }

    @Test
    fun aChangeThatCannotBeToldClearlyShowsAtOnce() =
        runTest(dispatcher) {
            val model = started()
            openGame(model, view("game-1", 2, e4))

            // A move list this app cannot replay: the board shows the new state with no motion.
            games["game-1"] = view("game-1", 3, e4, e4)
            hint("game-1", 3)

            assertEquals(null, model.onlineMotion)
        }
}
