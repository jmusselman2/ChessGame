package com.jmussel.chessgame.ui.board

import com.jmussel.chessgame.core.chess.Board
import com.jmussel.chessgame.core.chess.ChessGame
import com.jmussel.chessgame.core.chess.Piece
import com.jmussel.chessgame.core.chess.PieceType
import com.jmussel.chessgame.core.chess.Side
import com.jmussel.chessgame.core.chess.Square
import kotlin.math.abs

/**
 * One piece moving while a motion runs: drawn as [piece] from [from] to [to], then as [becomes]
 * once it arrives (a promotion), or straight away as [piece] when it goes back (Undo of one).
 */
data class PieceSlide(
    val piece: Piece,
    val from: Square,
    val to: Square,
    val becomes: Piece = piece,
)

/**
 * How the board shows one newly occurring change (`M23.8`, `D112`): pieces sliding, pieces fading
 * out or in, then a check pulse and a game-end glow. Presentation only: [target] is the board the
 * game is already in, which every square says to a screen reader from the start (`D110`), and
 * nothing waits for the motion to finish.
 */
data class BoardMotion(
    /** What tells one motion from the next: a new one always starts afresh. */
    val id: Long,
    val target: Board,
    val slides: List<PieceSlide> = emptyList(),
    /** Pieces taken: drawn fading out on their squares as the slides arrive. */
    val fadeOut: Map<Square, Piece> = emptyMap(),
    /** Pieces given back by Undo: drawn fading in on their squares. */
    val fadeIn: Map<Square, Piece> = emptyMap(),
    /** The king in check, whose mark pulses once when the slides end. */
    val checkPulse: Square? = null,
    /** The kings whose squares glow once at a game's end: the winner's, or both for a draw. */
    val glow: List<Square> = emptyList(),
    /** When the change happened, so a board drawn again later, after a rotation, does not replay it. */
    val madeAtNanos: Long = System.nanoTime(),
) {
    /** Whether this motion still belongs to the moment it was made, rather than to a later redraw. */
    fun isFresh(nowNanos: Long = System.nanoTime()): Boolean = nowNanos - madeAtNanos < FRESH_NANOS

    /** Squares whose own piece is not drawn while the slides run, because the motion draws it. */
    val heldSquares: Set<Square>
        get() = slides.map { it.to }.toSet() + fadeIn.keys

    private companion object {
        /** Longer than a slide, a pulse and a glow together: a motion older than this is not shown. */
        const val FRESH_NANOS = 2_000_000_000L
    }
}

/**
 * Works out the motion for a change, from two games: the one shown, and the one now (`D112`).
 * Every board it uses is one `chess-core` recorded, so no rule is run here.
 */
object BoardMotions {
    private var next = 0L

    /**
     * The motion from [before] to [after], or `null` when nothing should move: no change, or one
     * that cannot be told clearly. [redo] says the change restored recorded moves; [glowFor] says
     * which kings glow when [after] has just ended.
     *
     * - New moves after the first place the histories differ: the position before the latest of
     *   them is shown at once and that move animates, unless [redo], when every restored piece
     *   slides straight to its square together.
     * - A shorter history with nothing new is an Undo: every piece that changed square slides
     *   back together, and what was taken fades in. No check pulse.
     * - A game that has just ended glows once the slides finish, or at once if no move ended it.
     */
    fun between(
        before: ChessGame,
        after: ChessGame,
        redo: Boolean = false,
        glowFor: (ChessGame) -> List<Square> = ::glowOf,
        /** Whether the game has just ended, where [after] cannot say: an online game's result is the server's. */
        endedNow: Boolean? = null,
        /** The board the motion lands on, where it is not [after]'s own: an online game's is the server's. */
        target: Board? = null,
    ): BoardMotion? {
        val firstNew =
            before.history.zip(after.history).indexOfFirst { (was, now) -> was != now }.let {
                if (it < 0) minOf(before.history.size, after.history.size) else it
            }
        val added = after.history.drop(firstNew)
        val removed = before.history.drop(firstNew)
        val endsNow = endedNow ?: (after.isOver && !before.isOver)
        val glow = if (endsNow) glowFor(after) else emptyList()
        // The check mark pulses after a new move or Redo, unless that move ended the game.
        val pulse = if (added.isNotEmpty() && !endsNow) BoardRendering.checkedKing(after) else null

        val tracked =
            when {
                added.isNotEmpty() && redo && removed.isEmpty() -> forward(before.state.board, plies(after, firstNew))
                added.isNotEmpty() -> forward(added.last().positionBefore.board, plies(after, after.history.lastIndex))
                removed.isNotEmpty() -> backward(before.state.board, plies(before, firstNew).reversed())
                glow.isNotEmpty() -> Tracked()
                else -> return null
            }
        if (tracked.ambiguous) return null

        return BoardMotion(
            id = ++next,
            target = target ?: after.state.board,
            slides = tracked.slides,
            fadeOut = tracked.fadeOut,
            fadeIn = tracked.fadeIn,
            checkPulse = pulse,
            glow = glow,
        )
    }

    /** The kings that glow at [game]'s end: the winner's, or both for a draw (`D112`). */
    fun glowOf(game: ChessGame): List<Square> {
        val result = game.result ?: return emptyList()
        val board = game.state.board
        val sides = result.winner?.let { listOf(it) } ?: listOf(Side.WHITE, Side.BLACK)
        return sides.mapNotNull { BoardRendering.kingSquare(board, it) }
    }

    /** One ply as two boards and what moved between them. */
    private data class Ply(
        val before: Board,
        val after: Board,
        val from: Square,
        val to: Square,
    )

    /** The plies of [game] from index [first] on, each with the boards either side of it. */
    private fun plies(
        game: ChessGame,
        first: Int,
    ): List<Ply> =
        game.history.drop(first).mapIndexed { offset, record ->
            val index = first + offset
            val after =
                game.history
                    .getOrNull(index + 1)
                    ?.positionBefore
                    ?.board ?: game.state.board
            Ply(record.positionBefore.board, after, record.move.from, record.move.to)
        }

    private class Tracked(
        val slides: List<PieceSlide> = emptyList(),
        val fadeOut: Map<Square, Piece> = emptyMap(),
        val fadeIn: Map<Square, Piece> = emptyMap(),
        val ambiguous: Boolean = false,
    )

    /** A piece followed through several plies: where it started and what it is now. */
    private data class Follow(
        val start: Square,
        val startAs: Piece,
        val piece: Piece,
    )

    private fun forward(
        start: Board,
        plies: List<Ply>,
    ): Tracked {
        val at = mutableMapOf<Square, Follow>()
        val taken = mutableMapOf<Square, Piece>()
        plies.forEach { ply ->
            val mover = ply.before.pieceAt(ply.from) ?: return Tracked(ambiguous = true)
            val landed = ply.after.pieceAt(ply.to) ?: return Tracked(ambiguous = true)
            capturedSquare(ply)?.let { square ->
                // Taken from the board the motion starts on: it fades out where it stood.
                if (at.remove(square) == null) start.pieceAt(square)?.let { taken[square] = it }
            }
            val moving = at.remove(ply.from) ?: Follow(ply.from, mover, mover)
            at[ply.to] = moving.copy(piece = landed)
            rookOf(ply, mover)?.let { (rookFrom, rookTo) ->
                val rook =
                    at.remove(rookFrom)
                        ?: Follow(
                            rookFrom,
                            ply.before.pieceAt(rookFrom) ?: return Tracked(ambiguous = true),
                            ply.before.pieceAt(rookFrom)!!,
                        )
                at[rookTo] = rook
            }
        }
        val slides =
            at
                .filter { (square, follow) -> square != follow.start || follow.piece != follow.startAs }
                .map { (square, follow) -> PieceSlide(follow.startAs, follow.start, square, becomes = follow.piece) }
        return Tracked(slides = slides, fadeOut = taken)
    }

    private fun backward(
        start: Board,
        plies: List<Ply>,
    ): Tracked {
        val at = mutableMapOf<Square, Follow>()
        val restored = mutableMapOf<Square, Piece>()
        plies.forEach { ply ->
            val landed = ply.after.pieceAt(ply.to) ?: return Tracked(ambiguous = true)
            val original = ply.before.pieceAt(ply.from) ?: return Tracked(ambiguous = true)
            // The moved piece goes back; a promoted piece is a pawn again before it slides (`D112`).
            val moving = at.remove(ply.to) ?: Follow(ply.to, landed, landed)
            at[ply.from] = moving.copy(startAs = original, piece = original)
            rookOf(ply, original)?.let { (rookFrom, rookTo) ->
                val rook =
                    at.remove(rookTo)
                        ?: Follow(rookTo, ply.after.pieceAt(rookTo) ?: return Tracked(ambiguous = true), ply.after.pieceAt(rookTo)!!)
                at[rookFrom] = rook
            }
            capturedSquare(ply)?.let { square -> ply.before.pieceAt(square)?.let { restored[square] = it } }
        }
        val slides =
            at
                .filter { (square, follow) ->
                    square != follow.start
                }.map { (square, follow) -> PieceSlide(follow.startAs, follow.start, square) }
        // A restored piece fades in where it was taken, unless a piece slides onto that square.
        val landing = slides.map { it.to }.toSet()
        return Tracked(slides = slides, fadeIn = restored.filterKeys { it !in landing })
    }

    /** Where [ply] took a piece: its destination, or the passed pawn's square en passant. */
    private fun capturedSquare(ply: Ply): Square? {
        if (ply.before.pieceAt(ply.to) != null) return ply.to
        val mover = ply.before.pieceAt(ply.from) ?: return null
        if (mover.type != PieceType.PAWN || ply.from.file == ply.to.file) return null
        val passed = Square.of(ply.to.file, ply.from.rank)
        return passed.takeIf { ply.before.pieceAt(it) != null && ply.after.pieceAt(it) == null }
    }

    /** The rook's squares when [ply] is a castle: the king moving two files. */
    private fun rookOf(
        ply: Ply,
        mover: Piece,
    ): Pair<Square, Square>? {
        if (mover.type != PieceType.KING || abs(ply.to.file - ply.from.file) != 2) return null
        val rank = ply.from.rank
        return if (ply.to.file > ply.from.file) Square.of(7, rank) to Square.of(5, rank) else Square.of(0, rank) to Square.of(3, rank)
    }
}
