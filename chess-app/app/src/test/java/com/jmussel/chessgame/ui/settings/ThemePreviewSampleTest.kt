package com.jmussel.chessgame.ui.settings

import com.jmussel.chessgame.core.chess.ChessRules
import com.jmussel.chessgame.core.chess.PieceType
import com.jmussel.chessgame.core.chess.Side
import com.jmussel.chessgame.core.chess.Square
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The sample game Settings shows in the chosen theme (`M23.22`, `D116`). */
class ThemePreviewSampleTest {
    private val game = ThemePreviewSample.game

    @Test
    fun itIsTheTwelveMovesEndingInTheCheck() {
        assertEquals(12, game.history.size)
        assertEquals(Side.WHITE, game.sideToMove)
        assertTrue("White is in check", ChessRules.isInCheck(game.state))
        assertEquals(Square.parse("e1"), ThemePreviewSample.checkedKing)
        assertEquals(setOf(Square.parse("f8"), Square.parse("b4")), ThemePreviewSample.lastMove)
    }

    @Test
    fun bothSidesHaveAllSixPieceTypesAndHaveCaptured() {
        Side.entries.forEach { side ->
            PieceType.entries.forEach { type ->
                assertTrue(
                    "$side has no $type",
                    game.state.board
                        .squaresOf(side, type)
                        .isNotEmpty(),
                )
            }
        }
        val rows = ThemePreviewSample.captures
        assertEquals(listOf(PieceType.BISHOP, PieceType.PAWN), rows.bottom.captured.map { it.type })
        assertEquals(listOf(PieceType.KNIGHT, PieceType.PAWN), rows.top.captured.map { it.type })
    }

    @Test
    fun whiteIsAQuarterPointAheadAndTheRowsAreNamedByColour() {
        val rows = ThemePreviewSample.captures

        assertEquals("Black", rows.top.label)
        assertEquals("White", rows.bottom.label)
        assertEquals("+0.25", rows.bottom.advantageText)
        assertEquals(null, rows.top.advantageText)
    }

    @Test
    fun theSelectedKnightCanOnlyBlockTheCheck() {
        assertEquals(
            PieceType.KNIGHT,
            game.state.board
                .pieceAt(ThemePreviewSample.selected)
                ?.type,
        )
        assertEquals(setOf(Square.parse("c3"), Square.parse("d2")), ThemePreviewSample.destinations)
    }
}
