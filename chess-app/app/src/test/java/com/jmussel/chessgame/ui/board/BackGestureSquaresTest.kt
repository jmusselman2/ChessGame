package com.jmussel.chessgame.ui.board

import androidx.compose.ui.unit.dp
import com.jmussel.chessgame.core.chess.ChessGame
import com.jmussel.chessgame.core.chess.Side
import com.jmussel.chessgame.core.chess.Square
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The edge squares kept from Android's Back gesture (`D113`): only those holding a piece the
 * player can move, on the files drawn at the left and right, as many as fit in 200 dp a side,
 * nearest that piece's own player first.
 */
class BackGestureSquaresTest {
    private val board = ChessGame.newGame().state.board

    private fun squares(vararg names: String) = names.map { Square.parse(it) }.toSet()

    private val whitePieces: (Square) -> Boolean = { board.pieceAt(it)?.side == Side.WHITE }

    @Test
    fun onlyEdgeSquaresWithAMovablePieceAreKept() {
        assertEquals(squares("a1", "a2", "h1", "h2"), backGestureSquares(board, Side.WHITE, 40.dp, whitePieces))
    }

    @Test
    fun noneAreKeptWhenNoPieceCanMove() {
        assertEquals(emptySet<Square>(), backGestureSquares(board, Side.WHITE, 40.dp) { false })
    }

    @Test
    fun theLimitKeepsTheSquaresNearestThePlayerFirst() {
        // 150 dp squares: one fits in 200 dp a side, the one on the player's own back rank.
        assertEquals(squares("a1", "h1"), backGestureSquares(board, Side.WHITE, 150.dp, whitePieces))
    }

    @Test
    fun onAFaceToFaceBoardEachSidesPiecesCountFromTheirOwnPlayer() {
        // 100 dp squares: two fit a side. With every piece movable, each back rank comes first.
        assertEquals(squares("a1", "a8", "h1", "h8"), backGestureSquares(board, Side.WHITE, 100.dp) { board.pieceAt(it) != null })
    }

    @Test
    fun theFilesAtTheEdgesFollowTheOrientation() {
        // Black at the bottom: the h-file is drawn at the left and the a-file at the right.
        val blackPieces: (Square) -> Boolean = { board.pieceAt(it)?.side == Side.BLACK }
        assertEquals(squares("a8", "h8"), backGestureSquares(board, Side.BLACK, 150.dp, blackPieces))
    }
}
