package com.jmussel.chessgame.ui.board

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jmussel.chessgame.core.chess.Piece
import com.jmussel.chessgame.core.chess.PieceType
import com.jmussel.chessgame.core.chess.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * How a game screen makes room for large text (`M23.3`, `D110`) without changing the board's
 * size (`D073`) or a captured-piece row's height (`D104`).
 */
class LargeTextLayoutTest {
    private val windows =
        listOf(
            834.dp to 383.dp,
            858.dp to 359.dp,
            969.dp to 457.dp,
            962.dp to 553.dp,
            640.dp to 360.dp,
            1280.dp to 800.dp,
            411.dp to 914.dp,
            485.dp to 1078.dp,
            601.dp to 914.dp,
            360.dp to 640.dp,
            673.dp to 841.dp,
            485.dp to 400.dp,
            616.dp to 332.dp,
        )

    @Test
    fun theFontScaleNeverChangesTheBoardOrThePanes() {
        windows.forEach { (width, height) ->
            listOf(false, true).forEach { rows ->
                val atOne = GameLayoutSpec.forWindow(width, height, captureRows = rows)
                listOf(1.3f, 2.0f).forEach { scale ->
                    val atScale = GameLayoutSpec.forWindow(width, height, captureRows = rows, fontScale = scale)
                    val where = "$width×$height, rows $rows, at $scale"
                    assertEquals(where, atOne.boardSide, atScale.boardSide)
                    assertEquals(where, atOne.twoPane, atScale.twoPane)
                    assertEquals(where, atOne.narrow, atScale.narrow)
                    assertTrue("$where: a screen that scrolled still scrolls", !atOne.scrolls || atScale.scrolls)
                }
            }
        }
    }

    @Test
    fun atFontScaleOneNothingChanges() {
        windows.forEach { (width, height) ->
            assertEquals(GameLayoutSpec.forWindow(width, height, captureRows = true), GameLayoutSpec.forWindow(width, height, true, 1f))
        }
    }

    @Test
    fun aOneColumnScreenScrollsAsAWholeOnlyWhenItsControlsWouldBeShortOfRoom() {
        windows.forEach { (width, height) ->
            listOf(1.3f, 2.0f).forEach { scale ->
                val atOne = GameLayoutSpec.forWindow(width, height, captureRows = true)
                val atScale = GameLayoutSpec.forWindow(width, height, captureRows = true, fontScale = scale)
                if (!atOne.twoPane && !atOne.scrolls) {
                    val belowBoard = height - CapturedPieces.ROWS_HEIGHT - atOne.boardSide
                    assertEquals("$width×$height at $scale", belowBoard < GameLayoutSpec.MIN_CONTROLS_HEIGHT * scale, atScale.scrolls)
                }
            }
        }
    }

    @Test
    fun theTestedWindowsThatScrollAtLargeTextAreTheOnesD110Names() {
        assertTrue(GameLayoutSpec.forWindow(360.dp, 640.dp, captureRows = true, fontScale = 2f).scrolls)
        assertFalse(GameLayoutSpec.forWindow(411.dp, 914.dp, captureRows = true, fontScale = 2f).scrolls)
        assertFalse(GameLayoutSpec.forWindow(485.dp, 1078.dp, captureRows = true, fontScale = 2f).scrolls)
        // A foldable's inner screen from 1.3, the Fire HD 8 in portrait only at 2.0 (`D110`).
        assertTrue(GameLayoutSpec.forWindow(673.dp, 841.dp, captureRows = true, fontScale = 1.3f).scrolls)
        assertFalse(GameLayoutSpec.forWindow(601.dp, 914.dp, captureRows = true, fontScale = 1.3f).scrolls)
        assertTrue(GameLayoutSpec.forWindow(601.dp, 914.dp, captureRows = true, fontScale = 2f).scrolls)
    }

    @Test
    fun aRowWithNothingCapturedGivesItsLabelAllButPlusN() {
        val empty = CapturedRow(Side.BLACK, "Computer (Easy)", captured = emptyList(), advantageQuarterPoints = null)

        assertEquals(384.dp - 8.dp, room(empty, rowWidth = 400.dp, inner = 384.dp))
    }

    @Test
    fun theLabelLeavesThePiecesTheirMostCompactUnshrunkWidth() {
        val pawns =
            CapturedRow(Side.WHITE, "Alexandria", captured = List(8) { Piece(Side.BLACK, PieceType.PAWN) }, advantageQuarterPoints = 32)
        val compact = minOf(CapturedPieces.individualWidth(8), CapturedPieces.countedWidth(pawns.groups))

        assertEquals(384.dp - 16.dp - compact - 30.dp, room(pawns, rowWidth = 400.dp, inner = 384.dp, advantage = 30.dp))
    }

    @Test
    fun theLabelAlwaysKeepsItsShare() {
        val many =
            CapturedRow(
                Side.WHITE,
                "Alexandria",
                captured = PieceType.entries.filter { it != PieceType.KING }.flatMap { type -> List(2) { Piece(Side.BLACK, type) } },
                advantageQuarterPoints = null,
            )

        assertEquals(100.dp * CapturedPieces.LABEL_SHARE, room(many, rowWidth = 100.dp, inner = 84.dp))
    }

    @Test
    fun aLabelThatFitsKeepsItsFullSize() {
        assertEquals(24.dp, CapturedPieces.labelSize(room = 120.dp, fullSize = 24.dp, floorSize = 12.dp) { it * (100f / 24f) })
    }

    @Test
    fun aLabelThatDoesNotFitShrinksUntilItDoes() {
        // Its letter spacing keeps a fixed 20 dp whatever the size, so one proportional step is not enough.
        val widthAt: (Dp) -> Dp = { size -> size * 6f + 20.dp }
        val size = CapturedPieces.labelSize(room = 120.dp, fullSize = 24.dp, floorSize = 12.dp, widthAt = widthAt)

        assertTrue("fits at $size: ${widthAt(size)}", widthAt(size) <= 120.dp)
        // Exactly fitting would be 16.67 dp; it lands within a few percent of that, never far below.
        assertTrue("not much smaller than it needs, $size", size >= 16.dp)
    }

    @Test
    fun aLabelTooLongEvenAtFontScaleOneStopsAtThatSize() {
        assertEquals(12.dp, CapturedPieces.labelSize(room = 120.dp, fullSize = 24.dp, floorSize = 12.dp) { it * 30f })
    }

    private fun room(
        row: CapturedRow,
        rowWidth: Dp,
        inner: Dp,
        advantage: Dp = 0.dp,
    ): Dp = CapturedPieces.labelRoom(row, rowWidth = rowWidth, innerWidth = inner, advantageWidth = advantage, gap = 8.dp)
}
