package com.jmussel.chessgame.app

import com.jmussel.chessgame.api.CapturedPieceDto
import com.jmussel.chessgame.api.ChessApiClient
import com.jmussel.chessgame.api.ChessServerConfig
import com.jmussel.chessgame.api.CommandRejectionDto
import com.jmussel.chessgame.api.CurrentUserDto
import com.jmussel.chessgame.api.DashboardEntryDto
import com.jmussel.chessgame.api.DrawOfferDto
import com.jmussel.chessgame.api.GameViewDto
import com.jmussel.chessgame.api.MoveDto
import com.jmussel.chessgame.api.RealtimeMessageDto
import com.jmussel.chessgame.api.RealtimeSource
import com.jmussel.chessgame.api.SeriesSummaryDto
import com.jmussel.chessgame.api.ServerWakePolicy
import com.jmussel.chessgame.api.UndoRequestDto
import com.jmussel.chessgame.api.UserSummaryDto
import com.jmussel.chessgame.auth.AnonymousSession
import com.jmussel.chessgame.auth.InMemorySessionStore
import com.jmussel.chessgame.auth.SupabaseConfig
import com.jmussel.chessgame.core.chess.Square
import com.jmussel.chessgame.feedback.Cue
import com.jmussel.chessgame.feedback.FeedbackOutput
import com.jmussel.chessgame.local.inMemoryLocalGameStore
import com.jmussel.chessgame.navigation.Destination
import com.jmussel.chessgame.ui.game.AfterGame
import com.jmussel.chessgame.ui.game.GameSync
import com.jmussel.chessgame.ui.game.OnlineGameState
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.builtins.ListSerializer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList

/**
 * When a `game-updated` message about the game on screen leads to a read, and when it does not
 * (`D121`, `M24.9`).
 *
 * The server tells both players about every change before it answers the command that made it, so a
 * player who has just moved is told of a version the answer brings anyway. Every test counts the
 * game reads as well as checking the screen.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GameUpdateReadsTest {
    private val dispatcher = StandardTestDispatcher()
    private val models = mutableListOf<ChessAppViewModel>()

    /** Requests as the stubbed server saw them, and the cues the app played. */
    private val requests = CopyOnWriteArrayList<String>()
    private val heard = CopyOnWriteArrayList<Cue>()

    /** The games as the stubbed server has them now; one it does not have is a `404`. */
    private val games = mutableMapOf<String, GameViewDto>()
    private var entries: List<DashboardEntryDto> = emptyList()

    /** The answer to the command in flight, held back until the test completes it. */
    private var answer = CompletableDeferred<Answer>()

    /** Held to keep one game read on its way. What it will answer is decided when it arrives. */
    private var holdRead: CompletableDeferred<Unit>? = null
    private var holdLeave: CompletableDeferred<Unit>? = null
    private var offline = false

    private sealed interface Answer {
        data class Accepted(
            val game: GameViewDto,
        ) : Answer

        /** A refusal with the canonical game attached. */
        data class Refused(
            val game: GameViewDto,
        ) : Answer

        /** A refusal with nothing attached. */
        data object NotFound : Answer

        data object Lost : Answer
    }

    @Before
    fun useTheTestDispatcher() = Dispatchers.setMain(dispatcher)

    @After
    fun stopEverything() {
        models.forEach { listOf(it.startupJob, it.dashboardJob, it.gameJob, it.moveJob, it.updatesJob).forEach { job -> job?.cancel() } }
        Dispatchers.resetMain()
    }

    // --- The player's own command -----------------------------------------------------

    @Test
    fun aMessageBeforeTheAnswerReadsNothing() =
        runTest(dispatcher) {
            val model = opened(START)

            play(model)
            message(model, 2)
            answer(AFTER_E4)
            advance(LIMIT * 2)

            assertEquals(2L, shown(model).game.version)
            assertEquals(listOf(Cue.MOVE), heard)
            assertEquals(listOf("e2" to "e4"), slides(model))
            assertEquals("the answer brought what the message announced", 0, reads())
        }

    @Test
    fun aMessageAfterTheAnswerReadsNothing() =
        runTest(dispatcher) {
            val model = opened(START)

            play(model)
            answer(AFTER_E4)
            message(model, 2)
            advance(LIMIT * 2)

            assertEquals(2L, shown(model).game.version)
            assertEquals(listOf(Cue.MOVE), heard)
            assertEquals(0, reads())
        }

    @Test
    fun aRepeatedMessageReadsNothing() =
        runTest(dispatcher) {
            val model = opened(START)

            play(model)
            message(model, 2)
            message(model, 2)
            answer(AFTER_E4)
            message(model, 2)
            advance(LIMIT * 2)

            assertEquals(2L, shown(model).game.version)
            assertEquals(listOf(Cue.MOVE), heard)
            assertEquals(0, reads())
        }

    @Test
    fun anOlderAnswerReadsOnceAndStraightAway() =
        runTest(dispatcher) {
            val model = opened(START)

            // The opponent's reply is saved before this player's own answer arrives.
            play(model)
            message(model, 2)
            games[GAME] = AFTER_E5
            message(model, 3)
            assertEquals("nothing is read while the answer is on its way", 0, reads())
            answer(AFTER_E4)

            assertEquals("no waiting for the limit", 1, reads())
            assertEquals(3L, shown(model).game.version)
            assertEquals("both moves are heard", listOf(Cue.MOVE, Cue.MOVE), heard)
            assertEquals(listOf("e7" to "e5"), slides(model))
            advance(LIMIT * 2)
            assertEquals("and only once", 1, reads())
        }

    @Test
    fun theHighestVersionHeldIsTheOneThatCounts() =
        runTest(dispatcher) {
            val model = opened(START)

            // The two messages overtake each other.
            play(model)
            games[GAME] = AFTER_E5
            message(model, 3)
            message(model, 2)
            answer(AFTER_E4)

            assertEquals(1, reads())
            assertEquals(3L, shown(model).game.version)
        }

    @Test
    fun anAnswerNewerThanTheOwnMoveIsShownWithoutARead() =
        runTest(dispatcher) {
            val model = opened(START)

            play(model)
            message(model, 2)
            answer(AFTER_E5)
            message(model, 3)
            advance(LIMIT * 2)

            assertEquals(3L, shown(model).game.version)
            assertEquals(0, reads())
        }

    @Test
    fun aRefusedCommandReadsOnce() =
        runTest(dispatcher) {
            listOf(Answer.Refused(AFTER_E4), Answer.NotFound).forEach { refusal ->
                val model = opened(START)

                play(model)
                games[GAME] = AFTER_E4
                message(model, 2)
                assertEquals("$refusal", 0, reads())
                answer.complete(refusal)
                runCurrent()

                assertEquals("$refusal", 1, reads())
                assertEquals("$refusal", 2L, shown(model).game.version)
                assertFalse(shown(model).submitting)
                advance(LIMIT * 2)
                assertEquals("$refusal", 1, reads())
            }
        }

    @Test
    fun aLostAnswerReadsOnceWhichSettlesIt() =
        runTest(dispatcher) {
            val model = opened(START)

            play(model)
            games[GAME] = AFTER_E4
            message(model, 2)
            assertEquals(0, reads())
            answer.complete(Answer.Lost)
            runCurrent()

            assertEquals(1, reads())
            assertEquals(2L, shown(model).game.version)
            assertNull("the read says what became of the move", shown(model).sync)
            assertEquals(listOf(Cue.MOVE), heard)
            assertEquals("the move is never sent again (D037)", 1, requests.count { it == "POST /games/$GAME/moves" })
            advance(LIMIT * 2)
            assertEquals(1, reads())
        }

    @Test
    fun aSlowAnswerReadsOnceAtTheLimitAndLandsLateWithoutGoingBack() =
        runTest(dispatcher) {
            val model = opened(START)

            // The limit starts at the first message, however long ago the move was sent.
            play(model)
            advance(LIMIT * 3)
            assertEquals(0, reads())
            games[GAME] = AFTER_E5
            message(model, 2)
            advance(LIMIT - 1)
            assertEquals("not before the limit", 0, reads())
            advance(1)
            assertEquals("once at the limit", 1, reads())
            assertEquals(3L, shown(model).game.version)

            answer(AFTER_E4)
            assertEquals("the late answer is older than the screen", 3L, shown(model).game.version)
            assertFalse(shown(model).submitting)
            advance(LIMIT * 2)
            assertEquals(1, reads())
        }

    @Test
    fun aLateAnswerNewerThanTheScreenIsStillShown() =
        runTest(dispatcher) {
            val model = opened(START)

            play(model)
            games[GAME] = AFTER_E4
            message(model, 2)
            advance(LIMIT)
            assertEquals(2L, shown(model).game.version)

            answer(AFTER_E5)
            assertEquals(3L, shown(model).game.version)
            assertEquals(1, reads())
        }

    @Test
    fun aSecondMessageRaisesTheVersionWithoutRestartingTheLimit() =
        runTest(dispatcher) {
            val model = opened(START)

            play(model)
            message(model, 2)
            advance(1_000)
            games[GAME] = AFTER_E5
            message(model, 3)
            advance(LIMIT - 1_000 - 1)
            assertEquals(0, reads())
            advance(1)

            assertEquals(1, reads())
            assertEquals(3L, shown(model).game.version)
        }

    // --- No command waiting -------------------------------------------------------------

    @Test
    fun theOpponentsMoveIsReadOnceStraightAway() =
        runTest(dispatcher) {
            val model = opened(AFTER_E4)

            games[GAME] = AFTER_E5
            message(model, 3)

            assertEquals(1, reads())
            assertEquals(3L, shown(model).game.version)
            assertEquals(listOf(Cue.MOVE), heard)
        }

    @Test
    fun aSecondDeviceOnAnOlderVersionReads() =
        runTest(dispatcher) {
            val model = opened(START)

            // The same player moved on another device.
            games[GAME] = AFTER_E4
            message(model, 2)

            assertEquals(1, reads())
            assertEquals(2L, shown(model).game.version)
        }

    @Test
    fun aMessageDuringAReloadReadsAgainOnlyIfThatReloadDoesNotBringItsVersion() =
        runTest(dispatcher) {
            // The reload on its way was answered after the move the message announces.
            val upToDate = opened(AFTER_E4)
            games[GAME] = AFTER_E5
            val first = holdNextRead()
            message(upToDate, 3)
            assertEquals(GameSync.Refreshing(), shown(upToDate).sync)
            message(upToDate, 3)
            first.complete(Unit)
            runCurrent()
            assertEquals("the reload brought it", 1, reads())
            assertEquals(3L, shown(upToDate).game.version)

            // The reload on its way was answered before it.
            val behind = opened(AFTER_E4)
            val second = holdNextRead()
            behind.reloadGame()
            runCurrent()
            games[GAME] = AFTER_E5
            message(behind, 3)
            message(behind, 3)
            second.complete(Unit)
            runCurrent()
            assertEquals("one more, for both messages", 2, reads())
            assertEquals(3L, shown(behind).game.version)
        }

    @Test
    fun aMessageDuringAReloadLeadsToOneMoreReadAndNoLoop() =
        runTest(dispatcher) {
            val model = opened(AFTER_E4)

            // The server never answers with the version it announced.
            val read = holdNextRead()
            model.reloadGame()
            runCurrent()
            message(model, 9)
            read.complete(Unit)
            runCurrent()

            assertEquals(2, reads())
        }

    // --- A message with the game in it (`D123`) ---------------------------------------------

    @Test
    fun theOpponentsMoveIsShownFromItsMessageWithoutARead() =
        runTest(dispatcher) {
            val model = opened(AFTER_E4)

            pushed(model, AFTER_E5)

            assertEquals(AFTER_E5, shown(model).game)
            assertNull(shown(model).sync)
            assertEquals("heard and seen as a read would have been", listOf(Cue.MOVE), heard)
            assertEquals(listOf("e7" to "e5"), slides(model))
            assertEquals(emptyList<String>(), requests)
        }

    @Test
    fun theSameGameTwiceIsShownAndHeardOnce() =
        runTest(dispatcher) {
            val model = opened(AFTER_E4)

            pushed(model, AFTER_E5)
            pushed(model, AFTER_E5)
            message(model, 3)

            assertEquals(AFTER_E5, shown(model).game)
            assertEquals(listOf(Cue.MOVE), heard)
            assertEquals(0, reads())
        }

    @Test
    fun messagesThatOvertakeEachOtherNeverTakeTheBoardBack() =
        runTest(dispatcher) {
            val model = opened(START)

            pushed(model, AFTER_E5)
            pushed(model, AFTER_E4)

            assertEquals(AFTER_E5, shown(model).game)
            assertEquals("the later one was heard", listOf(Cue.MOVE), heard)
            assertEquals(0, reads())
        }

    @Test
    fun aGameInAMessageDuringAReloadIsShownAtOnceAndTheReloadChangesNothing() =
        runTest(dispatcher) {
            val model = opened(AFTER_E4)
            val read = holdNextRead()
            model.reloadGame()
            runCurrent()

            pushed(model, AFTER_E5)
            assertEquals("not after the reload", AFTER_E5, shown(model).game)
            assertEquals("which is still on its way", GameSync.Refreshing(), shown(model).sync)
            read.complete(Unit)
            runCurrent()

            assertEquals("its older answer is not shown", AFTER_E5, shown(model).game)
            assertNull(shown(model).sync)
            assertEquals(listOf(Cue.MOVE), heard)
            assertEquals("the reload itself, and no other", 1, reads())
        }

    @Test
    fun aGameInAMessageWaitsForTheAnswerToTheOwnCommandAsAnyMessageDoes() =
        runTest(dispatcher) {
            // The answer brings the version announced: nothing is read.
            val settled = opened(START)
            play(settled)
            pushed(settled, AFTER_E5)
            assertEquals("held", START, shown(settled).game)
            answer(AFTER_E5)
            advance(LIMIT * 2)
            assertEquals(AFTER_E5, shown(settled).game)
            assertEquals(0, reads())
        }

    @Test
    fun aGameHeldBehindAnOlderAnswerIsReadOnce() =
        runTest(dispatcher) {
            val model = opened(START)

            play(model)
            message(model, 2)
            pushed(model, AFTER_E5)
            answer(AFTER_E4)

            assertEquals(1, reads())
            assertEquals(AFTER_E5, shown(model).game)
            assertEquals(listOf(Cue.MOVE, Cue.MOVE), heard)
        }

    @Test
    fun theOpponentsGameEndingMoveIsShownFromItsMessageAndTheNextGameIsFound() =
        runTest(dispatcher) {
            // Seen from Black's side, so White's mate is the opponent's.
            val model = opened(BEFORE_MATE.copy(yourSide = "BLACK", yourTurn = false))
            val mated = MATE.copy(yourSide = "BLACK")

            pushed(model, mated)

            assertEquals(mated, shown(model).game)
            assertEquals(listOf(Cue.LOSS), heard)
            assertEquals(0, reads())
            assertEquals("the series is still asked about", 1, requests.count { it == "GET /dashboard" })
            assertEquals(NEXT_GAME, (shown(model).after as AfterGame.NextGame).gameId)
        }

    /** Everything `D121` always read, it still reads, although the message has the game. */
    @Test
    fun aGameInAMessageDoesNotReplaceTheReadsThatSettleSomethingElse() =
        runTest(dispatcher) {
            val finished = opened(MATE)
            pushed(finished, MATE)
            assertEquals("a finished game's series can end without a new version", 1, reads())

            val failed = opened(AFTER_E4)
            offline = true
            failed.reloadGame()
            advance(1_000)
            assertTrue(shown(failed).sync is GameSync.RefreshFailed)
            offline = false
            requests.clear()
            pushed(failed, AFTER_E5)
            assertEquals("a game in doubt", 1, reads())
            assertNull(shown(failed).sync)

            val lost = opened(START)
            play(lost)
            answer.complete(Answer.Lost)
            runCurrent()
            assertEquals(GameSync.CommandOutcomeUnknown, shown(lost).sync)
            requests.clear()
            pushed(lost, AFTER_E5)
            assertEquals("a command whose outcome is unknown", 1, reads())
            assertNull(shown(lost).sync)
        }

    @Test
    fun aGameInAMessageWhileLeavingItsSeriesIsReadAsBefore() =
        runTest(dispatcher) {
            val model = opened(AFTER_E4)
            val leave = CompletableDeferred<Unit>().also { holdLeave = it }
            model.askToLeaveSeries()
            model.leaveSeries()
            runCurrent()

            pushed(model, AFTER_E5)

            assertEquals(1, reads())
            leave.complete(Unit)
            runCurrent()
        }

    @Test
    fun aGameStillOpeningIsReadAgainAlthoughTheMessageHasIt() =
        runTest(dispatcher) {
            games[GAME] = AFTER_E4
            val model = viewModel()
            val read = holdNextRead()
            model.openOnlineGame(GAME)
            runCurrent()

            pushed(model, AFTER_E5)
            assertTrue("nothing is drawn before the game's own read", model.game is OnlineGameState.Loading)
            read.complete(Unit)
            runCurrent()

            assertEquals(2, reads())
            assertEquals(AFTER_E5, shown(model).game)
            assertEquals("opening a game is silent", emptyList<Cue>(), heard.dropLastWhile { it == Cue.MOVE })
        }

    /** What this app cannot vouch for it reads: another game's state, or one older than announced. */
    @Test
    fun aGameThatDoesNotFitItsMessageIsRead() =
        runTest(dispatcher) {
            val other = opened(AFTER_E4)
            games[GAME] = AFTER_E5
            message(other, 3, game = OTHER.copy(version = 3))
            assertEquals(1, reads())
            assertEquals(AFTER_E5, shown(other).game)

            val older = opened(START)
            games[GAME] = AFTER_E5
            message(older, 3, game = AFTER_E4)
            assertEquals(1, reads())
            assertEquals(AFTER_E5, shown(older).game)
        }

    @Test
    fun aServerFromBeforeThisSendsNoGameAndItIsRead() =
        runTest(dispatcher) {
            val model = opened(AFTER_E4)
            games[GAME] = AFTER_E5

            val message = """{"type":"game-updated","gameId":"$GAME","version":3}"""
            model.onRealtimeMessage(RealtimeMessageDto.parse(message)!!)
            runCurrent()

            assertEquals(1, reads())
            assertEquals(AFTER_E5, shown(model).game)
        }

    // --- A message without a version ------------------------------------------------------

    @Test
    fun aMessageWithoutAVersionIsAlwaysRead() =
        runTest(dispatcher) {
            val model = opened(AFTER_E4)

            message(model, null)
            assertEquals(1, reads())

            val read = holdNextRead()
            model.reloadGame()
            runCurrent()
            message(model, null)
            read.complete(Unit)
            runCurrent()
            assertEquals("the reload under way, and one more", 3, reads())
        }

    @Test
    fun aMessageWithoutAVersionIsHeldAndReadOnceWhenTheAnswerArrives() =
        runTest(dispatcher) {
            val model = opened(START)

            play(model)
            message(model, null)
            message(model, 2)
            assertEquals(0, reads())
            games[GAME] = AFTER_E4
            answer(AFTER_E4)

            assertEquals("no answer can show that it brought it", 1, reads())
            advance(LIMIT * 2)
            assertEquals(1, reads())
            assertEquals(2L, shown(model).game.version)
        }

    @Test
    fun aMessageWithoutAVersionIsReadOnceAtTheLimit() =
        runTest(dispatcher) {
            val model = opened(START)

            play(model)
            message(model, null)
            advance(LIMIT - 1)
            assertEquals(0, reads())
            games[GAME] = AFTER_E4
            advance(1)
            assertEquals(1, reads())

            answer(AFTER_E4)
            advance(LIMIT * 2)
            assertEquals(1, reads())
        }

    // --- What always reads ------------------------------------------------------------------

    @Test
    fun connectingAndAskingAlwaysRead() =
        runTest(dispatcher) {
            val model = opened(START)

            connected(model)
            assertEquals(1, reads())
            model.reloadGame()
            runCurrent()
            assertEquals(2, reads())

            // A command waiting for its answer holds back neither.
            play(model)
            connected(model)
            assertEquals(3, reads())
            model.reloadGame()
            runCurrent()
            assertEquals(4, reads())
        }

    @Test
    fun aFinishedGameIsAlwaysRead() =
        runTest(dispatcher) {
            val finished = AFTER_E4.copy(version = 3, result = "BLACK_WINS", terminationReason = "RESIGNATION")
            val model = opened(finished)

            // Its series can end without a new version.
            games[GAME] = finished.copy(seriesActive = false)
            message(model, 3)

            assertEquals(1, reads())
            assertFalse(shown(model).game.seriesActive)
        }

    @Test
    fun aMessageHeldThroughTheOwnGameEndingMoveIsDroppedAndALaterOneRead() =
        runTest(dispatcher) {
            val model = opened(BEFORE_MATE)

            tap(model, "h5", "f7")
            message(model, 8)
            answer(MATE)
            advance(LIMIT * 2)
            assertTrue(shown(model).game.isOver)
            assertEquals("the answer brought the end of the game", 0, reads())

            games[GAME] = MATE
            message(model, 8)
            assertEquals("a finished game is always read", 1, reads())
            assertEquals(AfterGame.NextGame(NEXT_GAME), shown(model).after)
            assertEquals("and its end is heard once", listOf(Cue.WIN), heard)
        }

    @Test
    fun aDeletedGameIsReadAndSaysSo() =
        runTest(dispatcher) {
            val model = opened(START)

            games.remove(GAME)
            message(model, 2)

            assertEquals(1, reads())
            assertTrue(model.game is OnlineGameState.Failed)
        }

    @Test
    fun aGameDeletedUnderAWaitingMoveStaysGone() =
        runTest(dispatcher) {
            // The refusal first, and then the read it leads to.
            val model = opened(START)
            play(model)
            games.remove(GAME)
            message(model, 2)
            answer.complete(Answer.NotFound)
            runCurrent()
            assertEquals(1, reads())
            assertTrue(model.game is OnlineGameState.Failed)

            // The limit first, and then a refusal that has only the old board to show.
            val slow = opened(START)
            play(slow)
            games.remove(GAME)
            message(slow, 2)
            advance(LIMIT)
            assertTrue(slow.game is OnlineGameState.Failed)
            answer.complete(Answer.NotFound)
            runCurrent()
            assertTrue("the late refusal does not bring the board back", slow.game is OnlineGameState.Failed)
        }

    @Test
    fun aGameWhoseLastRefreshFailedIsAlwaysRead() =
        runTest(dispatcher) {
            val model = opened(START)
            offline = true
            model.reloadGame()
            advance(1_000)
            assertTrue(shown(model).sync is GameSync.RefreshFailed)
            offline = false
            requests.clear()

            message(model, 1)
            assertEquals(1, reads())
            assertNull(shown(model).sync)
        }

    @Test
    fun aGameWhoseLastRefreshFailedIsReadEvenWhileACommandWaits() =
        runTest(dispatcher) {
            val model = opened(START)
            offline = true
            model.reloadGame()
            advance(1_000)
            offline = false
            requests.clear()

            play(model)
            message(model, 2)
            assertEquals(1, reads())
        }

    @Test
    fun aGameWhoseCommandOutcomeIsUnknownIsAlwaysRead() =
        runTest(dispatcher) {
            val model = opened(START)
            play(model)
            answer.complete(Answer.Lost)
            runCurrent()
            assertEquals(GameSync.CommandOutcomeUnknown, shown(model).sync)
            assertEquals("a lost answer alone reads nothing, as before", 0, reads())

            message(model, 1)
            assertEquals(1, reads())
            assertNull(shown(model).sync)
        }

    @Test
    fun aGameStillOpeningIsAlwaysReadAgain() =
        runTest(dispatcher) {
            games[GAME] = AFTER_E5
            val model = viewModel()
            val read = holdNextRead()
            model.openOnlineGame(GAME)
            runCurrent()

            message(model, 3)
            read.complete(Unit)
            runCurrent()

            assertEquals(2, reads())
        }

    // --- Leaving a series is not a game command -----------------------------------------------

    @Test
    fun aMessageWhileLeavingASeriesReadsStraightAwayAsBefore() =
        runTest(dispatcher) {
            val model = opened(AFTER_E4)
            val left = CompletableDeferred<Unit>()
            holdLeave = left
            model.askToLeaveSeries()
            model.leaveSeries()
            runCurrent()

            message(model, 2)
            assertEquals("not held, and not skipped", 1, reads())

            val ended = AFTER_E4.copy(version = 3, result = "BLACK_WINS", terminationReason = "RESIGNATION", seriesActive = false)
            games[GAME] = ended
            message(model, 3)
            assertEquals(2, reads())

            left.complete(Unit)
            runCurrent()
            assertEquals("the leave reads the game back", 3, reads())
            assertEquals(AfterGame.SeriesOver, shown(model).after)
            assertEquals(listOf(Cue.LOSS), heard)
        }

    // --- Another game, or another screen --------------------------------------------------------

    @Test
    fun aHeldMessageIsForgottenOffTheGameScreen() =
        runTest(dispatcher) {
            entries = listOf(entry(START))
            val model = opened(START)
            play(model)
            message(model, 2)

            model.back()
            runCurrent()
            assertTrue("the dashboard is read on the way back", "GET /dashboard" in requests)
            advance(LIMIT * 2)

            assertEquals("a game nobody can see is not reloaded", 0, reads())
            assertEquals(Destination.Dashboard, model.navigation.current)
        }

    @Test
    fun aHeldMessageNeverReloadsAnotherGame() =
        runTest(dispatcher) {
            games[OTHER_GAME] = OTHER
            val model = opened(START)
            play(model)
            message(model, 2)

            model.openOnlineGame(OTHER_GAME)
            runCurrent()
            advance(LIMIT * 2)

            assertEquals(OTHER, shown(model).game)
            assertEquals(0, reads())
            assertEquals("only the read that opened it", 1, reads(OTHER_GAME))
        }

    @Test
    fun aMessageAboutTheGameOnScreenIsNotHeldForAnotherGamesCommand() =
        runTest(dispatcher) {
            games[OTHER_GAME] = OTHER
            val model = opened(START)
            play(model)
            model.openOnlineGame(OTHER_GAME)
            runCurrent()

            games[OTHER_GAME] = OTHER.copy(version = 6)
            message(model, 6, OTHER_GAME)

            assertEquals(2, reads(OTHER_GAME))
            assertEquals(6L, shown(model).game.version)
        }

    @Test
    fun aLateAnswerIsNeverDrawnOnAnotherGamesScreenAndItsVersionIsKnown() =
        runTest(dispatcher) {
            listOf(Answer.Accepted(AFTER_E4), Answer.Refused(AFTER_E4)).forEach { late ->
                games[OTHER_GAME] = OTHER
                entries = listOf(entry(START), entry(OTHER))
                val model = opened(START)
                play(model)
                model.openOnlineGame(OTHER_GAME)
                runCurrent()

                games[GAME] = AFTER_E4
                answer.complete(late)
                runCurrent()
                assertEquals("$late", OTHER, shown(model).game)
                assertNull(shown(model).message)

                // The message about the player's own move comes after it, off that game's screen.
                message(model, 2)
                assertEquals("$late", emptyList<Cue>(), heard)
                assertEquals("$late", OTHER, shown(model).game)
            }
        }

    @Test
    fun aRefusalWithNoGameAttachedIsNeverDrawnOnAnotherGamesScreen() =
        runTest(dispatcher) {
            games[OTHER_GAME] = OTHER
            val model = opened(START)
            play(model)
            model.openOnlineGame(OTHER_GAME)
            runCurrent()

            answer.complete(Answer.NotFound)
            runCurrent()

            assertEquals(OTHER, shown(model).game)
            assertNull(shown(model).message)
        }

    @Test
    fun aMoveTriedWhileAnotherGamesCommandWaitsDoesNotLockTheBoard() =
        runTest(dispatcher) {
            val other = START.copy(gameId = OTHER_GAME, seriesId = "series-2")
            games[OTHER_GAME] = other
            val model = opened(START)
            play(model)
            model.openOnlineGame(OTHER_GAME)
            runCurrent()

            // One command is sent at a time, so this one is not sent.
            play(model)
            answer(AFTER_E4)
            assertEquals(OTHER_GAME, shown(model).game.gameId)
            assertFalse("the board can be played again", shown(model).submitting)

            answer = CompletableDeferred()
            play(model)
            answer(other.copy(version = 2, moves = listOf(E4), sideToMove = "BLACK", yourTurn = false))
            assertEquals(2L, shown(model).game.version)
        }

    // --- Every command ----------------------------------------------------------------------------

    private class Case(
        val name: String,
        val before: GameViewDto,
        val after: GameViewDto,
        val cues: List<Cue> = emptyList(),
        val slides: List<Pair<String, String>> = emptyList(),
        val glows: Boolean = false,
        val send: (ChessAppViewModel) -> Unit,
    )

    @Test
    fun everyCommandShowsItsAnswerWithNoReadAndSoundsAndMovesAsBefore() =
        runTest(dispatcher) {
            val asked = AFTER_E5.copy(undoRequest = UndoRequestDto(fromYou = false, requesterMove = E5, replyMove = E4))
            val offered = AFTER_E5.copy(drawOffer = DrawOfferDto(fromYou = false))
            val draw = AFTER_E5.copy(version = 4, result = "DRAW", yourTurn = false)

            listOf(
                Case(
                    name = "undo",
                    before = AFTER_E4.copy(canUndo = true),
                    after = START.copy(version = 3, canRedo = true),
                    slides = listOf("e4" to "e2"),
                ) { it.undoMove() },
                Case(
                    name = "redo",
                    before = START.copy(version = 3, canRedo = true),
                    after = AFTER_E4.copy(version = 4),
                    cues = listOf(Cue.MOVE),
                    slides = listOf("e2" to "e4"),
                ) { it.redo() },
                Case("ask to undo", AFTER_E5.copy(canRequestUndo = true), AFTER_E5.copy(version = 4)) { it.requestUndo() },
                Case(
                    name = "accept an undo request",
                    before = asked,
                    after = START.copy(version = 4),
                    slides = listOf("e5" to "e7", "e4" to "e2"),
                ) { it.acceptUndo() },
                Case("decline an undo request", asked, AFTER_E5.copy(version = 4)) { it.declineUndo() },
                Case("offer a draw", AFTER_E5.copy(canOfferDraw = true), AFTER_E5.copy(version = 4)) { it.offerDraw() },
                Case(
                    name = "accept a draw",
                    before = offered,
                    after = draw.copy(terminationReason = "AGREEMENT"),
                    cues = listOf(Cue.DRAW),
                    glows = true,
                ) { it.acceptDraw() },
                Case("decline a draw", offered, AFTER_E5.copy(version = 4)) { it.declineDraw() },
                Case(
                    name = "claim a draw",
                    before = AFTER_E5.copy(availableDrawClaims = listOf("THREEFOLD_REPETITION")),
                    after = draw.copy(terminationReason = "THREEFOLD_REPETITION"),
                    cues = listOf(Cue.DRAW),
                    glows = true,
                ) { it.claimDraw("THREEFOLD_REPETITION") },
                Case(
                    name = "resign",
                    before = AFTER_E5,
                    after = AFTER_E5.copy(version = 4, result = "BLACK_WINS", terminationReason = "RESIGNATION", yourTurn = false),
                    cues = listOf(Cue.LOSS),
                    glows = true,
                ) { it.resign() },
                Case(
                    name = "checkmate",
                    before = BEFORE_MATE,
                    after = MATE,
                    cues = listOf(Cue.WIN),
                    slides = listOf("h5" to "f7"),
                    glows = true,
                ) { tap(it, "h5", "f7") },
            ).forEach { case ->
                val model = opened(case.before)

                case.send(model)
                runCurrent()
                message(model, case.after.version)
                answer(case.after)
                advance(LIMIT * 2)

                val ready = shown(model)
                assertEquals(case.name, case.after, ready.game)
                assertFalse(case.name, ready.submitting)
                assertNull(case.name, ready.sync)
                assertEquals(case.name, if (case.after.isOver) AfterGame.NextGame(NEXT_GAME) else null, ready.after)
                assertEquals(case.name, case.cues, heard)
                assertEquals(case.name, case.slides.toSet(), slides(model).toSet())
                assertEquals(
                    case.name,
                    case.glows,
                    model.onlineMotion
                        ?.glow
                        .orEmpty()
                        .isNotEmpty(),
                )
                assertEquals("one command is sent: ${case.name}", 1, requests.count { it.startsWith("POST /games/") })
                assertEquals("reads after: ${case.name}", 0, reads())
            }
        }

    // --- The stubbed server and the app -------------------------------------------------------------

    private fun reads(gameId: String = GAME): Int = requests.count { it == "GET /games/$gameId" }

    private fun shown(model: ChessAppViewModel) = model.game as OnlineGameState.Ready

    private fun slides(model: ChessAppViewModel): List<Pair<String, String>> =
        model.onlineMotion
            ?.slides
            .orEmpty()
            .map { it.from.toString() to it.to.toString() }

    /** A new app showing [game], with everything before this moment forgotten. */
    private fun TestScope.opened(game: GameViewDto): ChessAppViewModel {
        games[game.gameId] = game
        answer = CompletableDeferred()
        val model = viewModel()
        model.start()
        runCurrent()
        model.openOnlineGame(game.gameId)
        runCurrent()
        assertEquals(game, shown(model).game)
        requests.clear()
        heard.clear()
        return model
    }

    private fun tap(
        model: ChessAppViewModel,
        from: String,
        to: String,
    ) {
        model.tapSquare(Square.parse(from))
        model.tapSquare(Square.parse(to))
    }

    private fun TestScope.play(model: ChessAppViewModel) {
        tap(model, "e2", "e4")
        runCurrent()
    }

    private fun TestScope.message(
        model: ChessAppViewModel,
        version: Long?,
        gameId: String = GAME,
        game: GameViewDto? = null,
    ) {
        model.onRealtimeMessage(RealtimeMessageDto(type = RealtimeMessageDto.GAME_UPDATED, gameId = gameId, version = version, game = game))
        runCurrent()
    }

    /** A message with the game in it (`D123`). The server has that game too, for whoever reads it. */
    private fun TestScope.pushed(
        model: ChessAppViewModel,
        game: GameViewDto,
    ) {
        games[game.gameId] = listOfNotNull(games[game.gameId], game).maxBy { it.version }
        message(model, game.version, game.gameId, game)
    }

    private fun TestScope.connected(model: ChessAppViewModel) {
        model.onRealtimeMessage(RealtimeMessageDto(type = RealtimeMessageDto.CONNECTED))
        runCurrent()
    }

    private fun TestScope.answer(game: GameViewDto) {
        answer.complete(Answer.Accepted(game))
        runCurrent()
    }

    private fun TestScope.advance(millis: Long) {
        advanceTimeBy(millis)
        runCurrent()
    }

    private fun holdNextRead(): CompletableDeferred<Unit> = CompletableDeferred<Unit>().also { holdRead = it }

    private fun viewModel(): ChessAppViewModel {
        val json = ChessApiClient.Json
        val engine =
            mockEngineOn(dispatcher.scheduler) { request ->
                val path = request.url.encodedPath
                requests += "${request.method.value} $path"

                fun reply(
                    body: String?,
                    status: HttpStatusCode = HttpStatusCode.OK,
                ) = respond(
                    content = body ?: "No such game",
                    status = if (body == null) HttpStatusCode.NotFound else status,
                    headers = headersOf("Content-Type", ContentType.Application.Json.toString()),
                )

                fun written(game: GameViewDto) = json.encodeToString(GameViewDto.serializer(), game)

                when {
                    path == "/me" -> reply(json.encodeToString(CurrentUserDto.serializer(), CurrentUserDto("user-1", "Jordan")))
                    path == "/dashboard" -> reply(json.encodeToString(ListSerializer(DashboardEntryDto.serializer()), dashboard()))
                    path.endsWith("/leave") -> {
                        holdLeave?.await()
                        reply(json.encodeToString(SeriesSummaryDto.serializer(), SeriesSummaryDto("series-1", ALEX, "CLOSED", GAME)))
                    }
                    request.method == HttpMethod.Post && path.startsWith("/games/") ->
                        when (val decided = answer.await()) {
                            is Answer.Accepted -> {
                                games[decided.game.gameId] =
                                    listOfNotNull(games[decided.game.gameId], decided.game).maxBy { it.version }
                                reply(written(decided.game))
                            }
                            is Answer.Refused ->
                                reply(
                                    json.encodeToString(
                                        CommandRejectionDto.serializer(),
                                        CommandRejectionDto("STALE_VERSION", "The game has moved on", decided.game),
                                    ),
                                    HttpStatusCode.Conflict,
                                )
                            Answer.NotFound -> reply(null)
                            Answer.Lost -> throw IOException("connection reset by peer")
                        }
                    path.startsWith("/games/") -> {
                        if (offline) throw IOException("no route to host")
                        val now = games[path.removePrefix("/games/")]?.let(::written)
                        holdRead?.let {
                            holdRead = null
                            it.await()
                        }
                        reply(now)
                    }
                    else -> reply("[]")
                }
            }

        return ChessAppViewModel(
            ChessAppDependencies(
                serverConfig = ChessServerConfig("https://chess.example"),
                supabaseConfig = SupabaseConfig(url = "https://supabase.example", anonKey = "publishable-key"),
                httpClient = HttpClient(engine) { install(ContentNegotiation) { json(json) } },
                sessionStore = InMemorySessionStore(AnonymousSession("access-1", "refresh-1", "auth-user-1", Long.MAX_VALUE)),
                localGameStore = inMemoryLocalGameStore(),
                realtime = RealtimeSource { flow { awaitCancellation() } },
                wakePolicy = IMPATIENT_WAKE,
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
            ),
            IMPATIENT_WAKE,
        ).also(models::add)
    }

    /** A finished game's series has moved on to [NEXT_GAME]. */
    private fun dashboard(): List<DashboardEntryDto> =
        if (games[GAME]?.isOver == true) listOf(entry(START.copy(gameId = NEXT_GAME))) else entries

    private fun entry(game: GameViewDto) =
        DashboardEntryDto(
            seriesId = game.seriesId,
            opponent = ALEX,
            gameId = game.gameId,
            version = game.version,
            yourSide = game.yourSide,
            sideToMove = game.sideToMove,
            moveNumber = game.moveNumber,
            yourTurn = game.yourTurn,
            pendingRequests = emptyList(),
        )

    private companion object {
        const val GAME = "game-1"
        const val OTHER_GAME = "game-2"
        const val NEXT_GAME = "game-9"

        /** How long a message waits for a command's answer (`D121`). */
        const val LIMIT = 1_500L

        val IMPATIENT_WAKE = ServerWakePolicy(deadlineMillis = 10, initialDelayMillis = 1, maxDelayMillis = 1)

        val ALEX = UserSummaryDto(userId = "user-2", username = "Alex")
        val E4 = MoveDto(from = "e2", to = "e4", san = "e4")
        val E5 = MoveDto(from = "e7", to = "e5", san = "e5")

        val START =
            GameViewDto(
                gameId = GAME,
                seriesId = "series-1",
                opponent = ALEX,
                version = 1,
                yourSide = "WHITE",
                sideToMove = "WHITE",
                yourTurn = true,
                board = listOf("rnbqkbnr", "pppppppp", "........", "........", "........", "........", "PPPPPPPP", "RNBQKBNR"),
            )
        val AFTER_E4 =
            START.copy(
                version = 2,
                sideToMove = "BLACK",
                yourTurn = false,
                board = listOf("rnbqkbnr", "pppppppp", "........", "........", "....P...", "........", "PPPP.PPP", "RNBQKBNR"),
                moves = listOf(E4),
                hasStarted = true,
            )
        val AFTER_E5 =
            START.copy(
                version = 3,
                board = listOf("rnbqkbnr", "pppp.ppp", "........", "....p...", "....P...", "........", "PPPP.PPP", "RNBQKBNR"),
                moves = listOf(E4, E5),
                moveNumber = 2,
                hasStarted = true,
            )

        /** Another game, with the opponent to move. */
        val OTHER = AFTER_E4.copy(gameId = OTHER_GAME, seriesId = "series-2", version = 5)

        /** 1. e4 e5 2. Bc4 Nc6 3. Qh5 Nf6, and White mates on f7. */
        val BEFORE_MATE =
            START.copy(
                version = 7,
                board = listOf("r.bqkb.r", "pppp.ppp", "..n..n..", "....p..Q", "..B.P...", "........", "PPPP.PPP", "RNB.K.NR"),
                moves =
                    listOf(
                        E4,
                        E5,
                        MoveDto(from = "f1", to = "c4", san = "Bc4"),
                        MoveDto(from = "b8", to = "c6", san = "Nc6"),
                        MoveDto(from = "d1", to = "h5", san = "Qh5"),
                        MoveDto(from = "g8", to = "f6", san = "Nf6"),
                    ),
                moveNumber = 4,
                hasStarted = true,
            )
        val MATE =
            BEFORE_MATE.copy(
                version = 8,
                sideToMove = "BLACK",
                yourTurn = false,
                inCheck = true,
                board = listOf("r.bqkb.r", "pppp.Qpp", "..n..n..", "....p...", "..B.P...", "........", "PPPP.PPP", "RNB.K.NR"),
                moves =
                    BEFORE_MATE.moves +
                        MoveDto(from = "h5", to = "f7", san = "Qxf7#", captured = CapturedPieceDto(side = "BLACK", type = "PAWN")),
                result = "WHITE_WINS",
                terminationReason = "CHECKMATE",
            )
    }
}
