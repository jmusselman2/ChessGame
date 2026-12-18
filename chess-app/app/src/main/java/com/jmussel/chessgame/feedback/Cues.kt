package com.jmussel.chessgame.feedback

import com.jmussel.chessgame.api.DashboardEntryDto
import com.jmussel.chessgame.api.GameViewDto
import com.jmussel.chessgame.api.MoveDto
import com.jmussel.chessgame.api.PendingRequestDto
import com.jmussel.chessgame.core.chess.ChessGame
import com.jmussel.chessgame.core.chess.ChessRules
import com.jmussel.chessgame.core.chess.GameResult
import com.jmussel.chessgame.core.chess.MoveRecord
import com.jmussel.chessgame.core.chess.Side

/**
 * One response to one newly occurring event (`M23.7`, `D109` as amended 2026-12-17): a sound
 * and a haptic pattern, each played if its switch is on.
 *
 * [rank] is the precedence: when one change holds several events, the highest wins: game end,
 * then check, then capture, then an ordinary move, then a request arriving.
 */
enum class Cue(
    val rank: Int,
) {
    REQUEST(0),
    MOVE(1),
    CAPTURE(2),
    CHECK(3),
    WIN(4),
    LOSS(4),
    DRAW(4),
}

/**
 * Which cue, if any, a change deserves, worked out by comparing what was last known with what is
 * known now. Decided without Android, so every rule is tested on the JVM.
 *
 * The action, not the actor, chooses the cue: an opponent's move sounds like one's own. What is
 * silent is silent because no rule here gives it a cue: Undo, a takeback, an accepted or crossed
 * undo request, sending or declining a request, a new game.
 */
object Cues {
    /** The strongest of [cues] by precedence, or `null` when there are none. */
    fun strongest(vararg cues: Cue?): Cue? = cues.filterNotNull().maxByOrNull { it.rank }

    /**
     * What [now] brings that [known] did not, for one online game. Both are the server's own
     * views (`D004`), so only their words are compared: never the rules run again here.
     *
     * - Nothing plays for a version at or below the one known.
     * - The move lists are compared, not their lengths: the moves after the first place they
     *   differ are new, even in a history of the same length or shorter, and the latest of them
     *   chooses the move cue. A shorter list with nothing new is an Undo, and silent.
     * - Game end plays only for a game known to be unfinished.
     * - A request plays only when one of its kind now waits on this player and did not before.
     */
    fun online(
        known: GameViewDto,
        now: GameViewDto,
    ): Cue? {
        if (now.gameId != known.gameId || now.version <= known.version) return null

        val ending = if (now.isOver && !known.isOver) ending(now) else null
        val firstNew =
            known.moves.zip(now.moves).indexOfFirst { (before, after) -> before != after }.let {
                if (it <
                    0
                ) {
                    minOf(known.moves.size, now.moves.size)
                } else {
                    it
                }
            }
        val move =
            now.moves
                .drop(firstNew)
                .lastOrNull()
                ?.let(::forMove)
        val undoArrived = now.undoRequest?.fromYou == false && known.undoRequest?.fromYou != false
        val drawArrived = now.drawOffer?.fromYou == false && known.drawOffer?.fromYou != false

        return strongest(ending, move, if (undoArrived || drawArrived) Cue.REQUEST else null)
    }

    /**
     * What [now] brings, for a game known only as its dashboard entry [known] (`D109`, amended
     * 2026-12-17, rule 5). An entry has no move list, so only a longer history plays a move cue,
     * and anything less clear is silent. Its ply is 2 × (`moveNumber` − 1), plus 1 when Black is to
     * move. The dashboard lists unfinished games only, so a finished [now] is a game end.
     */
    fun fromDashboard(
        known: DashboardEntryDto,
        now: GameViewDto,
    ): Cue? {
        val knownVersion = known.version ?: return null
        if (known.gameId != now.gameId || now.version <= knownVersion) return null

        val ending = if (now.isOver) ending(now) else null
        val move =
            now.moves
                .takeIf { it.size > plyOf(known) }
                ?.lastOrNull()
                ?.let(::forMove)
        val arrived =
            listOf(PendingRequestDto.UNDO, PendingRequestDto.DRAW).any { kind ->
                val waitingNow =
                    when (kind) {
                        PendingRequestDto.UNDO -> now.undoRequest?.fromYou == false
                        else -> now.drawOffer?.fromYou == false
                    }
                waitingNow && known.pendingRequests.none { it.kind == kind && it.waitingOnYou }
            }

        return strongest(ending, move, if (arrived) Cue.REQUEST else null)
    }

    /** How many plies a dashboard entry's game has: 2 × (`moveNumber` − 1), plus 1 with Black to move. */
    fun plyOf(entry: DashboardEntryDto): Int = 2 * ((entry.moveNumber ?: 1) - 1) + if (entry.sideToMove == BLACK) 1 else 0

    /**
     * What [after] brings that [before] did not, for a game on this device: pass-and-play or the
     * computer. [ending] says how this game's result sounds: in pass-and-play a decisive result for
     * either side wins (`D109`); against the computer it is the human's win or loss.
     */
    fun local(
        before: ChessGame,
        after: ChessGame,
        ending: (GameResult) -> Cue,
    ): Cue? {
        val end = after.result?.takeIf { !before.isOver }?.let(ending)
        val firstNew =
            before.history.zip(after.history).indexOfFirst { (was, now) -> was != now }.let {
                if (it < 0) minOf(before.history.size, after.history.size) else it
            }
        val newMoves = after.history.drop(firstNew)
        // The newest move is the last in the history, so the position it left is the game's own.
        val move = newMoves.lastOrNull()?.let { latest -> forLocalMove(latest, givesCheck = ChessRules.isInCheck(after.state)) }

        return strongest(end, move)
    }

    /** Pass-and-play: a decisive result for either side is a win, a draw a draw. */
    fun passAndPlayEnding(result: GameResult): Cue = if (result.winner == null) Cue.DRAW else Cue.WIN

    /** Against the computer: the [human]'s win or loss, or a draw. */
    fun computerEnding(human: Side): (GameResult) -> Cue =
        { result ->
            when (result.winner) {
                null -> Cue.DRAW
                human -> Cue.WIN
                else -> Cue.LOSS
            }
        }

    private fun forMove(move: MoveDto): Cue =
        when {
            move.san.endsWith("+") || move.san.endsWith("#") -> Cue.CHECK
            move.captured != null -> Cue.CAPTURE
            else -> Cue.MOVE
        }

    private fun forLocalMove(
        record: MoveRecord,
        givesCheck: Boolean,
    ): Cue =
        when {
            givesCheck -> Cue.CHECK
            ChessRules.capturedPiece(record) != null -> Cue.CAPTURE
            else -> Cue.MOVE
        }

    private fun ending(game: GameViewDto): Cue =
        when (game.result) {
            DRAW_RESULT -> Cue.DRAW
            "${game.yourSide}_WINS" -> Cue.WIN
            else -> Cue.LOSS
        }

    private const val BLACK = "BLACK"
    private const val DRAW_RESULT = "DRAW"
}
