package com.jmussel.chessgame.ui.board

import com.jmussel.chessgame.core.chess.Piece
import com.jmussel.chessgame.core.chess.PieceType
import com.jmussel.chessgame.core.chess.Side
import com.jmussel.chessgame.core.chess.Square
import com.jmussel.chessgame.core.chess.StandardPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What a board square says to a screen reader (`M23.3`): its coordinate and occupant in words,
 * then what it shows as its state, the same whichever way the board is drawn.
 */
class SquareDescriptionTest {
    private fun square(
        name: String,
        piece: Piece? = null,
    ): BoardSquare {
        val at = Square.parse(name)
        return BoardSquare(square = at, piece = piece, isLight = BoardRendering.isLight(at))
    }

    @Test
    fun anEmptySquareIsItsCoordinateAlone() {
        assertEquals("d5", BoardRendering.descriptionOf(square("d5")))
        assertEquals("a1", BoardRendering.descriptionOf(square("a1")))
    }

    @Test
    fun anOccupiedSquareNamesTheSideAndThePieceInWords() {
        assertEquals("e4, White pawn", BoardRendering.descriptionOf(square("e4", Piece(Side.WHITE, PieceType.PAWN))))
        assertEquals("g8, Black knight", BoardRendering.descriptionOf(square("g8", Piece(Side.BLACK, PieceType.KNIGHT))))
    }

    @Test
    fun everySideAndPieceHasItsOwnWordsAndNoGlyph() {
        val words = mapOf(Side.WHITE to "White", Side.BLACK to "Black")
        val names =
            mapOf(
                PieceType.KING to "king",
                PieceType.QUEEN to "queen",
                PieceType.ROOK to "rook",
                PieceType.BISHOP to "bishop",
                PieceType.KNIGHT to "knight",
                PieceType.PAWN to "pawn",
            )
        val glyphs = PieceType.entries.map { BoardRendering.glyphFor(it) }

        Side.entries.forEach { side ->
            PieceType.entries.forEach { type ->
                val said = BoardRendering.descriptionOf(square("c3", Piece(side, type)))
                assertEquals("c3, ${words.getValue(side)} ${names.getValue(type)}", said)
                assertTrue("$said reads no glyph", said.none { it in glyphs })
            }
        }
    }

    @Test
    fun aWhiteRookIsNotReadAsABlackOne() {
        // The glyph is the solid, "black" chess rook for both sides; the words are not.
        assertEquals("a1, White rook", BoardRendering.descriptionOf(square("a1", Piece(Side.WHITE, PieceType.ROOK))))
    }

    @Test
    fun theDescriptionIsTheSameWhicheverSideIsAtTheBottom() {
        val asWhite = BoardRendering.squares(StandardPosition.BOARD, Side.WHITE).associate { it.square to BoardRendering.descriptionOf(it) }
        val asBlack = BoardRendering.squares(StandardPosition.BOARD, Side.BLACK).associate { it.square to BoardRendering.descriptionOf(it) }

        assertEquals(asWhite, asBlack)
        assertEquals("e1, White king", asWhite[Square.parse("e1")])
        assertEquals("d8, Black queen", asWhite[Square.parse("d8")])
        assertEquals("e4", asWhite[Square.parse("e4")])
    }

    @Test
    fun aFaceToFaceBoardsUpsideDownPiecesSayTheSame() {
        // Pass-and-play turns Black's pieces over for the player opposite (`D087`); what is said
        // does not change with them.
        val blackKnight = square("g8", Piece(Side.BLACK, PieceType.KNIGHT))

        assertTrue(BoardRendering.isUpsideDown(blackKnight.piece!!, Side.WHITE, faceToFace = true))
        assertEquals("g8, Black knight", BoardRendering.descriptionOf(blackKnight))
    }

    @Test
    fun everyStateCombinationIsSaidInDrawingOrderWithSelectedOnce() {
        val highlightSets =
            (0 until (1 shl SquareHighlight.entries.size)).map { bits ->
                SquareHighlight.entries.filterIndexed { index, _ -> bits and (1 shl index) != 0 }
            }
        val destinations = listOf(null) + DestinationMark.entries

        highlightSets.forEach { highlights ->
            destinations.forEach { destination ->
                val feedback = SquareFeedback(highlights = highlights, destination = destination)
                val words = highlights.map { it.description } + listOfNotNull(destination?.description)
                val said = feedback.description

                if (words.isEmpty()) {
                    assertNull(said)
                } else {
                    assertEquals(words.joinToString(", "), said)
                }
                val selectedCount = said?.split(", ")?.count { it == "selected" } ?: 0
                assertEquals("$highlights, $destination", if (SquareHighlight.SELECTED in highlights) 1 else 0, selectedCount)
            }
        }
    }

    @Test
    fun theWordsAreTheExistingOnes() {
        assertEquals(
            listOf("last move", "king in check", "selected"),
            SquareHighlight.entries.map { it.description },
        )
        assertEquals(listOf("legal move", "legal capture"), DestinationMark.entries.map { it.description })
        assertFalse(
            "a square's state never repeats its coordinate",
            SquareFeedback(SquareHighlight.entries, DestinationMark.CAPTURE).description!!.contains("e4"),
        )
    }

    @Test
    fun squaresAreVisitedInDrawingOrder() {
        // Rank by rank from the far side, each rank left to right as drawn.
        val ranks = "87654321"
        val files = "abcdefgh"
        val asWhite = ranks.flatMap { rank -> files.map { file -> "$file$rank" } }
        val asBlack = ranks.reversed().flatMap { rank -> files.reversed().map { file -> "$file$rank" } }

        assertEquals(asWhite, BoardRendering.squares(StandardPosition.BOARD, Side.WHITE).map { it.square.toString() })
        assertEquals(asBlack, BoardRendering.squares(StandardPosition.BOARD, Side.BLACK).map { it.square.toString() })
        assertEquals("a8", asWhite.first())
        assertEquals("h1", asWhite.last())
        assertEquals("h1", asBlack.first())
        assertEquals("a8", asBlack.last())
    }
}
