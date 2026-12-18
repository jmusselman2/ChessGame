package com.jmussel.chessgame.ui.board

import com.jmussel.chessgame.core.chess.ChessGame
import com.jmussel.chessgame.core.chess.ChessRules
import com.jmussel.chessgame.core.chess.Move
import com.jmussel.chessgame.core.chess.Piece
import com.jmussel.chessgame.core.chess.PieceType
import com.jmussel.chessgame.core.chess.Side
import com.jmussel.chessgame.core.chess.Square
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What moves on the board for each change (`M23.8`, `D112`): a move, a capture, castling, en
 * passant, promotion both ways, two plies changing together, Undo and Redo, a takeback and a
 * different move in one read, several moves in one update, check, and a game's end with and
 * without a final move. Every motion lands on the game's own board.
 */
class BoardMotionTest {
    private fun sq(name: String) = Square.parse(name)

    private fun played(vararg moves: String): ChessGame =
        moves.fold(ChessGame.newGame()) { game, move ->
            val promotion = if (move.length == 5) PieceType.entries.first { it.letter == move[4].uppercaseChar() } else null
            ChessRules.applyMove(game, Move(sq(move.substring(0, 2)), sq(move.substring(2, 4)), promotion))
        }

    private val white = { type: PieceType -> Piece(Side.WHITE, type) }
    private val black = { type: PieceType -> Piece(Side.BLACK, type) }

    @Test
    fun aMoveSlidesItsPiece() {
        val motion = BoardMotions.between(ChessGame.newGame(), played("e2e4"))!!

        assertEquals(listOf(PieceSlide(white(PieceType.PAWN), sq("e2"), sq("e4"))), motion.slides)
        assertTrue(motion.fadeOut.isEmpty())
        assertEquals(played("e2e4").state.board, motion.target)
    }

    @Test
    fun aCapturedPieceFadesWhereItStood() {
        val motion = BoardMotions.between(played("e2e4", "d7d5"), played("e2e4", "d7d5", "e4d5"))!!

        assertEquals(listOf(PieceSlide(white(PieceType.PAWN), sq("e4"), sq("d5"))), motion.slides)
        assertEquals(mapOf(sq("d5") to black(PieceType.PAWN)), motion.fadeOut)
    }

    @Test
    fun castlingSlidesTheKingAndTheRook() {
        val before = played("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6")
        val motion = BoardMotions.between(before, ChessRules.applyMove(before, Move.of("e1", "g1")))!!

        assertEquals(
            setOf(PieceSlide(white(PieceType.KING), sq("e1"), sq("g1")), PieceSlide(white(PieceType.ROOK), sq("h1"), sq("f1"))),
            motion.slides.toSet(),
        )
    }

    @Test
    fun enPassantFadesThePassedPawnOnItsOwnSquare() {
        val before = played("e2e4", "a7a6", "e4e5", "d7d5")
        val motion = BoardMotions.between(before, ChessRules.applyMove(before, Move.of("e5", "d6")))!!

        assertEquals(listOf(PieceSlide(white(PieceType.PAWN), sq("e5"), sq("d6"))), motion.slides)
        assertEquals(mapOf(sq("d5") to black(PieceType.PAWN)), motion.fadeOut)
    }

    private val promoting = arrayOf("h2h4", "g7g5", "h4g5", "h7h6", "g5h6", "g8f6", "h6h7", "h8g8")

    @Test
    fun aPromotingPawnSlidesThenBecomesItsPiece() {
        val before = played(*promoting)
        val motion = BoardMotions.between(before, played(*promoting, "h7g8q"))!!

        assertEquals(listOf(PieceSlide(white(PieceType.PAWN), sq("h7"), sq("g8"), becomes = white(PieceType.QUEEN))), motion.slides)
        assertEquals(mapOf(sq("g8") to black(PieceType.ROOK)), motion.fadeOut)
    }

    @Test
    fun undoingAPromotionSlidesAPawnBackAndRestoresWhatItTook() {
        val promoted = played(*promoting, "h7g8q")
        val motion = BoardMotions.between(promoted, ChessRules.undo(promoted, Side.WHITE))!!

        assertEquals(listOf(PieceSlide(white(PieceType.PAWN), sq("g8"), sq("h7"))), motion.slides)
        assertEquals(mapOf(sq("g8") to black(PieceType.ROOK)), motion.fadeIn)
        assertNull("Undo never pulses", motion.checkPulse)
    }

    @Test
    fun twoPliesTakenBackSlideTogether() {
        val before = played("e2e4", "d7d5", "e4d5")
        val after = played("e2e4")
        val motion = BoardMotions.between(before, after)!!

        assertEquals(
            setOf(PieceSlide(white(PieceType.PAWN), sq("d5"), sq("e4")), PieceSlide(black(PieceType.PAWN), sq("d5"), sq("d7"))).size,
            motion.slides.size,
        )
        assertTrue(PieceSlide(white(PieceType.PAWN), sq("d5"), sq("e4")) in motion.slides)
        assertEquals(after.state.board, motion.target)
    }

    @Test
    fun redoSlidesEveryRestoredPieceTogetherAndPulsesCheck() {
        val before = played("e2e4", "e7e5")
        val after = played("e2e4", "e7e5", "d1h5", "b8c6", "h5f7")
        val motion = BoardMotions.between(before, after, redo = true)!!

        assertTrue(PieceSlide(white(PieceType.QUEEN), sq("d1"), sq("f7")) in motion.slides)
        assertTrue(PieceSlide(black(PieceType.KNIGHT), sq("b8"), sq("c6")) in motion.slides)
        assertEquals(mapOf(sq("f7") to black(PieceType.PAWN)), motion.fadeOut)
        assertEquals(sq("e8"), motion.checkPulse)
    }

    @Test
    fun severalNewMovesAnimateOnlyTheLatest() {
        val motion = BoardMotions.between(ChessGame.newGame(), played("e2e4", "e7e5", "g1f3"))!!

        assertEquals(listOf(PieceSlide(white(PieceType.KNIGHT), sq("g1"), sq("f3"))), motion.slides)
    }

    @Test
    fun aTakebackAndADifferentMoveInOneReadAnimateTheNewMove() {
        // One ply: e4 taken back and d4 played.
        assertEquals(
            listOf(PieceSlide(white(PieceType.PAWN), sq("d2"), sq("d4"))),
            BoardMotions.between(played("e2e4"), played("d2d4"))!!.slides,
        )
        // Two plies: e4 e5 taken back and d4 d5 played; the latest, d5, animates.
        assertEquals(
            listOf(PieceSlide(black(PieceType.PAWN), sq("d7"), sq("d5"))),
            BoardMotions.between(played("e2e4", "e7e5"), played("d2d4", "d7d5"))!!.slides,
        )
    }

    @Test
    fun checkPulsesOnceTheMoveArrives() {
        val before = played("e2e4", "d7d5")
        assertEquals(sq("e8"), BoardMotions.between(before, played("e2e4", "d7d5", "f1b5"))!!.checkPulse)
    }

    @Test
    fun aMoveThatEndsTheGameFinishesFirstGlowsTheWinnerAndSkipsThePulse() {
        val motion = BoardMotions.between(played("f2f3", "e7e5", "g2g4"), played("f2f3", "e7e5", "g2g4", "d8h4"))!!

        assertEquals(listOf(PieceSlide(black(PieceType.QUEEN), sq("d8"), sq("h4"))), motion.slides)
        assertNull(motion.checkPulse)
        assertEquals(listOf(sq("e8")), motion.glow)
    }

    @Test
    fun anEndingWithNoMoveGlowsAtOnceAndADrawGlowsBothKings() {
        val game = played("e2e4", "e7e5")
        val resigned = ChessRules.resign(game, Side.BLACK)
        val motion = BoardMotions.between(game, resigned)!!
        assertTrue(motion.slides.isEmpty())
        assertEquals(listOf(sq("e1")), motion.glow)

        val agreed = ChessRules.agreeDraw(game)
        assertEquals(setOf(sq("e1"), sq("e8")), BoardMotions.between(game, agreed)!!.glow.toSet())
    }

    @Test
    fun noChangeMovesNothing() {
        assertNull(BoardMotions.between(played("e2e4"), played("e2e4")))
    }

    @Test
    fun everyMotionIsANewOne() {
        val first = BoardMotions.between(ChessGame.newGame(), played("e2e4"))!!
        val second = BoardMotions.between(ChessGame.newGame(), played("e2e4"))!!
        assertTrue(first.id != second.id)
    }
}
