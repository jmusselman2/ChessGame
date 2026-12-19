package com.jmussel.chessgame.ui.board

import androidx.compose.ui.geometry.Offset
import com.jmussel.chessgame.core.chess.Side
import com.jmussel.chessgame.core.chess.Square
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Where a held piece is drawn and where a drop lands (`D115`): the square under the piece's drawn
 * centre, not under the finger. Squares are 100 px here, White at the bottom.
 */
class DropLandingTest {
    private val cell = 100f

    /** The point at the centre of [square] on a White-oriented board of [cell]-wide squares. */
    private fun centreOf(square: String): Offset {
        val at = Square.parse(square)
        return Offset((at.file + 0.5f) * cell, ((Square.RANKS - 1 - at.rank) + 0.5f) * cell)
    }

    private fun landing(
        finger: Offset,
        origin: String,
        isUpsideDown: Boolean = false,
    ): Square? = landingSquare(finger, Square.parse(origin), cell, Side.WHITE, isUpsideDown)

    @Test
    fun aPieceDrawnUprightIsLiftedTowardsItsFarSide() {
        // Three-quarters of a 100 px square above the finger.
        assertEquals(Offset(450f, 375f), heldPieceCentre(Offset(450f, 450f), cell, isUpsideDown = false))
    }

    @Test
    fun anUpsideDownPieceIsLiftedDownwards() {
        assertEquals(Offset(450f, 525f), heldPieceCentre(Offset(450f, 450f), cell, isUpsideDown = true))
    }

    @Test
    fun aDropLandsOnTheSquareUnderThePieceNotTheFinger() {
        // A White pawn on e2 with its finger over e3: the pawn is drawn on e4, and that is where it lands.
        assertEquals(Square.parse("e4"), landing(centreOf("e3"), origin = "e2"))
    }

    @Test
    fun anUpsideDownPieceLandsOnTheSquareBelowTheFinger() {
        // A Black pawn on e7 with its finger over e6: its centre is lifted down, onto e5.
        assertEquals(Square.parse("e5"), landing(centreOf("e6"), origin = "e7", isUpsideDown = true))
    }

    @Test
    fun aCentreOffTheBoardHasNoLanding() {
        // The finger over e8 lifts the pawn's centre above the top edge.
        assertNull(landing(centreOf("e8"), origin = "e2"))
    }

    @Test
    fun lettingGoOverTheSquareItCameFromIsNoDropEvenWhenItsCentreIsElsewhere() {
        // The finger is on e2, so the pawn's centre is over e3, but nothing moves (`D113`).
        assertNull(landing(centreOf("e2"), origin = "e2"))
    }
}
