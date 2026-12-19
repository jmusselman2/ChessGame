package com.jmussel.chessgame.ui.settings

import com.jmussel.chessgame.core.chess.ChessGame
import com.jmussel.chessgame.core.chess.ChessRules
import com.jmussel.chessgame.core.chess.Move
import com.jmussel.chessgame.core.chess.Side
import com.jmussel.chessgame.core.chess.Square
import com.jmussel.chessgame.ui.board.BoardRendering
import com.jmussel.chessgame.ui.board.CapturedPieces
import com.jmussel.chessgame.ui.board.CapturedRows

/**
 * The game Settings shows in the chosen theme (`M23.22`, `D116`): `1.e4 e5 2.Nf3 d6 3.d4 Bg4
 * 4.dxe5 Bxf3 5.Qxf3 dxe5 6.Bc4 Bb4+`, with White to move, in check, and the b1 knight selected.
 *
 * Both sides have all six piece types on the board and have captured. Everything it shows comes
 * from `chess-core`, as a game's board does; nothing is typed in.
 */
object ThemePreviewSample {
    private val MOVES =
        listOf("e2e4", "e7e5", "g1f3", "d7d6", "d2d4", "c8g4", "d4e5", "g4f3", "d1f3", "d6e5", "f1c4", "f8b4")

    val game: ChessGame =
        MOVES.fold(ChessGame.newGame()) { game, move ->
            ChessRules.applyMove(game, Move(Square.parse(move.take(2)), Square.parse(move.drop(2))))
        }

    val selected: Square = Square.parse("b1")

    val destinations: Set<Square> = ChessRules.legalMoves(game).filter { it.from == selected }.mapTo(mutableSetOf()) { it.to }

    val lastMove: Set<Square> = BoardRendering.lastMoveSquares(game)

    val checkedKing: Square? = BoardRendering.checkedKing(game)

    /** White at the bottom, labelled by colour alone, as in pass-and-play. */
    val captures: CapturedRows = CapturedPieces.forGame(game, topSide = Side.BLACK)
}
