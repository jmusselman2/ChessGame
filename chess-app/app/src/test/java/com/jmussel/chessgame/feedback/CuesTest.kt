package com.jmussel.chessgame.feedback

import com.jmussel.chessgame.api.CapturedPieceDto
import com.jmussel.chessgame.api.DashboardEntryDto
import com.jmussel.chessgame.api.DrawOfferDto
import com.jmussel.chessgame.api.GameViewDto
import com.jmussel.chessgame.api.MoveDto
import com.jmussel.chessgame.api.PendingRequestDto
import com.jmussel.chessgame.api.UndoRequestDto
import com.jmussel.chessgame.api.UserSummaryDto
import com.jmussel.chessgame.core.chess.ChessGame
import com.jmussel.chessgame.core.chess.ChessRules
import com.jmussel.chessgame.core.chess.Move
import com.jmussel.chessgame.core.chess.Side
import com.jmussel.chessgame.core.chess.TerminationReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Which cue a change deserves (`M23.7`, `D109` as amended 2026-12-17): trigger classification,
 * precedence, the action rather than the actor, win, loss and draw, the silent cases, Redo, the
 * last-known comparison, a takeback and a different move in one read, the dashboard's ply, a
 * duplicated own move and several changes in one read.
 */
class CuesTest {
    private val e4 = MoveDto(from = "e2", to = "e4", san = "e4")
    private val e5 = MoveDto(from = "e7", to = "e5", san = "e5")
    private val d4 = MoveDto(from = "d2", to = "d4", san = "d4")
    private val d5 = MoveDto(from = "d7", to = "d5", san = "d5")
    private val nf3 = MoveDto(from = "g1", to = "f3", san = "Nf3")
    private val exd5 = MoveDto(from = "e4", to = "d5", san = "exd5", captured = CapturedPieceDto(side = "BLACK", type = "PAWN"))
    private val bb5 = MoveDto(from = "f1", to = "b5", san = "Bb5+")
    private val mate = MoveDto(from = "d8", to = "h4", san = "Qh4#")

    private fun view(
        version: Long,
        vararg moves: MoveDto,
        yourSide: String = "WHITE",
        result: String? = null,
        undoRequest: UndoRequestDto? = null,
        drawOffer: DrawOfferDto? = null,
    ) = GameViewDto(
        gameId = "game-1",
        seriesId = "series-1",
        opponent = UserSummaryDto(userId = "user-2", username = "Alex"),
        version = version,
        yourSide = yourSide,
        sideToMove = if (moves.size % 2 == 0) "WHITE" else "BLACK",
        moves = moves.toList(),
        result = result,
        undoRequest = undoRequest,
        drawOffer = drawOffer,
    )

    private fun undoFrom(you: Boolean) = UndoRequestDto(fromYou = you, requesterMove = e4, replyMove = e5)

    // Online.

    @Test
    fun anOrdinaryMoveCaptureAndCheckEachHaveTheirCue() {
        assertEquals(Cue.MOVE, Cues.online(view(1), view(2, e4)))
        assertEquals(Cue.CAPTURE, Cues.online(view(3, e4, d5), view(4, e4, d5, exd5)))
        assertEquals(Cue.CHECK, Cues.online(view(3, e4, e5), view(4, e4, e5, bb5)))
    }

    @Test
    fun theActionNotTheActorChoosesTheCue() {
        // The same move sounds the same whether this player or the opponent made it.
        assertEquals(Cue.MOVE, Cues.online(view(1, yourSide = "WHITE"), view(2, e4, yourSide = "WHITE")))
        assertEquals(Cue.MOVE, Cues.online(view(1, yourSide = "BLACK"), view(2, e4, yourSide = "BLACK")))
    }

    @Test
    fun gameEndIsAWinALossOrADrawForThisPlayer() {
        assertEquals(Cue.WIN, Cues.online(view(2, e4, e5), view(3, e4, e5, result = "WHITE_WINS")))
        assertEquals(Cue.LOSS, Cues.online(view(2, e4, e5), view(3, e4, e5, result = "BLACK_WINS")))
        assertEquals(Cue.DRAW, Cues.online(view(2, e4, e5), view(3, e4, e5, result = "DRAW")))
        assertEquals(Cue.LOSS, Cues.online(view(2, e4, e5, yourSide = "BLACK"), view(3, e4, e5, yourSide = "BLACK", result = "WHITE_WINS")))
    }

    @Test
    fun gameEndOutranksCheckWhichOutranksCaptureMoveAndRequest() {
        // Mate: a checking move that ends the game is the game end.
        assertEquals(Cue.LOSS, Cues.online(view(3, e4, e5), view(4, e4, e5, mate, result = "BLACK_WINS")))
        // A move and a request in one read: the move.
        assertEquals(Cue.MOVE, Cues.online(view(1), view(3, e4, drawOffer = DrawOfferDto(fromYou = false))))
        // A capture and a request: the capture.
        assertEquals(Cue.CAPTURE, Cues.online(view(3, e4, d5), view(5, e4, d5, exd5, undoRequest = undoFrom(false))))
    }

    @Test
    fun aRequestArrivingPlaysOnlyWhenItNowWaitsOnThisPlayer() {
        assertEquals(Cue.REQUEST, Cues.online(view(2, e4, e5), view(3, e4, e5, undoRequest = undoFrom(false))))
        assertEquals(Cue.REQUEST, Cues.online(view(2, e4, e5), view(3, e4, e5, drawOffer = DrawOfferDto(fromYou = false))))
        // Sending one is silent, and so is one already waiting.
        assertNull(Cues.online(view(2, e4, e5), view(3, e4, e5, undoRequest = undoFrom(true))))
        assertNull(
            Cues.online(
                view(2, e4, e5, drawOffer = DrawOfferDto(fromYou = false)),
                view(3, e4, e5, drawOffer = DrawOfferDto(fromYou = false)),
            ),
        )
    }

    @Test
    fun undoDecliningAcceptingAndCrossedRequestsAreSilent() {
        // Undo: a shorter history with nothing new.
        assertNull(Cues.online(view(2, e4, e5), view(3, e4)))
        // An accepted or crossed undo request takes two plies back.
        assertNull(Cues.online(view(3, e4, e5, undoRequest = undoFrom(false)), view(4)))
        // Declining a request, or one withdrawn.
        assertNull(Cues.online(view(3, e4, e5, drawOffer = DrawOfferDto(fromYou = false)), view(4, e4, e5)))
    }

    @Test
    fun redoPlaysTheCueOfTheLatestMoveItRestoresOnce() {
        assertEquals(Cue.CAPTURE, Cues.online(view(5, e4, d5), view(6, e4, d5, exd5)))
        assertEquals(Cue.CHECK, Cues.online(view(5, e4), view(6, e4, e5, bb5)))
    }

    @Test
    fun aTakebackAndADifferentMoveInOneReadPlayTheNewMove() {
        // One ply: e4 taken back and d4 played, the same length.
        assertEquals(Cue.MOVE, Cues.online(view(1, e4), view(3, d4)))
        // Two plies: e4 e5 taken back and two others played, a history of the same length that
        // differs from its first move; the latest new move gives check.
        assertEquals(Cue.CHECK, Cues.online(view(2, e4, e5), view(5, d4, bb5)))
        // And a shorter history whose last move is new.
        assertEquals(Cue.MOVE, Cues.online(view(3, e4, e5, nf3), view(5, e4, d5)))
    }

    @Test
    fun aVersionAtOrBelowTheLastKnownPlaysNothing() {
        // The player's own move arrives twice, as the command's answer and as a hint; it plays once.
        val afterMove = view(2, e4)
        assertEquals(Cue.MOVE, Cues.online(view(1), afterMove))
        assertNull(Cues.online(afterMove, afterMove))
        assertNull(Cues.online(view(3, e4, e5), view(2, e4)))
    }

    @Test
    fun severalChangesInOneReadPlayOneCueByPrecedence() {
        assertEquals(Cue.CHECK, Cues.online(view(1), view(4, e4, e5, bb5)))
        assertEquals(Cue.WIN, Cues.online(view(1), view(5, e4, e5, bb5, result = "WHITE_WINS", drawOffer = DrawOfferDto(fromYou = false))))
    }

    @Test
    fun aDifferentGamePlaysNothing() {
        assertNull(Cues.online(view(1), view(2, e4).copy(gameId = "game-2")))
    }

    // The dashboard.

    private fun entry(
        version: Long,
        moveNumber: Int,
        sideToMove: String,
        vararg pending: PendingRequestDto,
    ) = DashboardEntryDto(
        seriesId = "series-1",
        opponent = UserSummaryDto(userId = "user-2", username = "Alex"),
        gameId = "game-1",
        version = version,
        yourSide = "WHITE",
        sideToMove = sideToMove,
        moveNumber = moveNumber,
        pendingRequests = pending.toList(),
    )

    @Test
    fun aDashboardEntrysPlyComesFromItsMoveNumberAndSideToMove() {
        assertEquals(0, Cues.plyOf(entry(1, moveNumber = 1, sideToMove = "WHITE")))
        assertEquals(1, Cues.plyOf(entry(1, moveNumber = 1, sideToMove = "BLACK")))
        assertEquals(4, Cues.plyOf(entry(1, moveNumber = 3, sideToMove = "WHITE")))
        assertEquals(5, Cues.plyOf(entry(1, moveNumber = 3, sideToMove = "BLACK")))
    }

    @Test
    fun offTheGameScreenOnlyALongerHistoryPlaysAMove() {
        val known = entry(4, moveNumber = 2, sideToMove = "WHITE")
        assertEquals(Cue.CHECK, Cues.fromDashboard(known, view(5, e4, e5, bb5)))
        // The same length, or shorter: unclear without the list, so silent.
        assertNull(Cues.fromDashboard(known, view(5, d4, d5)))
        assertNull(Cues.fromDashboard(known, view(5, e4)))
        // A version not past the entry's.
        assertNull(Cues.fromDashboard(known, view(4, e4, e5, bb5)))
    }

    @Test
    fun offTheGameScreenAGameEndAndANewRequestPlay() {
        val known = entry(4, moveNumber = 2, sideToMove = "WHITE")
        assertEquals(Cue.LOSS, Cues.fromDashboard(known, view(5, e4, e5, result = "BLACK_WINS")))
        assertEquals(Cue.REQUEST, Cues.fromDashboard(known, view(5, e4, e5, drawOffer = DrawOfferDto(fromYou = false))))
        val waiting = entry(4, 2, "WHITE", PendingRequestDto(kind = PendingRequestDto.DRAW, waitingOnYou = true))
        assertNull(Cues.fromDashboard(waiting, view(5, e4, e5, drawOffer = DrawOfferDto(fromYou = false))))
    }

    // Games on this device.

    private fun played(vararg moves: String): ChessGame =
        moves.fold(ChessGame.newGame()) { game, move ->
            val (from, to) = move.split("-")
            ChessRules.applyMove(game, Move.of(from, to))
        }

    @Test
    fun aLocalMoveCaptureAndCheckEachHaveTheirCue() {
        val ending = Cues::passAndPlayEnding
        assertEquals(Cue.MOVE, Cues.local(ChessGame.newGame(), played("e2-e4"), ending))
        assertEquals(Cue.CAPTURE, Cues.local(played("e2-e4", "d7-d5"), played("e2-e4", "d7-d5", "e4-d5"), ending))
        assertEquals(Cue.CHECK, Cues.local(played("e2-e4", "d7-d5"), played("e2-e4", "d7-d5", "f1-b5"), ending))
    }

    @Test
    fun passAndPlayWinsForEitherSideAndTheComputerTellsAWinFromALoss() {
        val foolsMate = played("f2-f3", "e7-e5", "g2-g4", "d8-h4")
        val before = played("f2-f3", "e7-e5", "g2-g4")
        assertEquals(Cue.WIN, Cues.local(before, foolsMate, Cues::passAndPlayEnding))
        assertEquals(Cue.LOSS, Cues.local(before, foolsMate, Cues.computerEnding(Side.WHITE)))
        assertEquals(Cue.WIN, Cues.local(before, foolsMate, Cues.computerEnding(Side.BLACK)))
        // Resignation, with no move, still ends the game.
        val resigned = ChessRules.resign(played("e2-e4"), Side.BLACK)
        assertEquals(Cue.WIN, Cues.local(played("e2-e4"), resigned, Cues::passAndPlayEnding))
        assertEquals(TerminationReason.RESIGNATION, resigned.result?.reason)
    }

    @Test
    fun aLocalTakebackIsSilentAndRedoPlaysTheMoveItRestores() {
        val before = played("e2-e4", "d7-d5", "e4-d5")
        val takenBack = ChessRules.undo(before, Side.WHITE)
        assertNull(Cues.local(before, takenBack, Cues::passAndPlayEnding))
        assertEquals(Cue.CAPTURE, Cues.local(takenBack, ChessRules.redo(takenBack), Cues::passAndPlayEnding))
    }

    @Test
    fun aNewLocalGameIsSilent() {
        assertNull(Cues.local(played("e2-e4", "e7-e5"), ChessGame.newGame(), Cues::passAndPlayEnding))
    }
}
