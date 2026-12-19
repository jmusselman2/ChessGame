package com.jmussel.chessgame.ui.settings

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jmussel.chessgame.ui.settings.SettingsArrangement.PAGE
import com.jmussel.chessgame.ui.settings.SettingsArrangement.PINNED
import com.jmussel.chessgame.ui.settings.SettingsArrangement.TWO_PANES
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Settings' layout rule (`M23.22`, `D116`) over the windows it was designed for.
 *
 * Sizes are the window after insets, in dp, with the Back row in it. The portrait windows and the
 * ones marked measured are the devices' own.
 */
class SettingsLayoutTest {
    private data class Case(
        val name: String,
        val width: Dp,
        val height: Dp,
        val fontScale: Float,
        val expected: SettingsLayout,
    )

    private fun layout(
        arrangement: SettingsArrangement,
        board: Int,
        columns: Int,
        square: Int,
    ) = SettingsLayout(arrangement, board.dp, columns, square.dp)

    // Portrait windows: the screen less a 24 dp status bar and a 48 dp navigation bar.
    private val cases =
        listOf(
            Case("stock Pixel 7 portrait", 411.dp, 842.dp, 1.0f, layout(PINNED, 304, 2, 10)),
            Case("stock Pixel 7 portrait", 411.dp, 842.dp, 1.3f, layout(PINNED, 304, 2, 10)),
            Case("stock Pixel 7 portrait", 411.dp, 842.dp, 2.0f, layout(PAGE, 304, 1, 16)),
            Case("Pixel 7 at owner's size, portrait", 485.dp, 970.dp, 1.0f, layout(PINNED, 368, 2, 10)),
            Case("Pixel 7 at owner's size, portrait", 485.dp, 970.dp, 1.3f, layout(PINNED, 368, 2, 10)),
            Case("Pixel 7 at owner's size, portrait", 485.dp, 970.dp, 2.0f, layout(PAGE, 368, 1, 16)),
            Case("Fire HD 8 portrait", 601.dp, 890.dp, 1.0f, layout(PINNED, 328, 2, 16)),
            Case("Fire HD 8 portrait", 601.dp, 890.dp, 1.3f, layout(PINNED, 328, 2, 16)),
            Case("Fire HD 8 portrait", 601.dp, 890.dp, 2.0f, layout(PAGE, 328, 1, 16)),
            Case("Pixel 7 at owner's size, landscape", 969.dp, 457.dp, 1.0f, layout(TWO_PANES, 288, 2, 16)),
            Case("Pixel 7 at owner's size, landscape", 969.dp, 457.dp, 1.3f, layout(TWO_PANES, 288, 2, 16)),
            Case("Pixel 7 at owner's size, landscape", 969.dp, 457.dp, 2.0f, layout(TWO_PANES, 288, 1, 16)),
            Case("stock Pixel 7 landscape, 3-button", 866.dp, 383.dp, 1.0f, layout(TWO_PANES, 208, 2, 16)),
            Case("stock Pixel 7 landscape, 3-button", 866.dp, 383.dp, 2.0f, layout(TWO_PANES, 208, 1, 16)),
            Case("Fire HD 8 landscape", 962.dp, 553.dp, 1.0f, layout(TWO_PANES, 384, 2, 16)),
            Case("Fire HD 8 landscape", 962.dp, 553.dp, 1.3f, layout(TWO_PANES, 384, 2, 16)),
            Case("Fire HD 8 landscape", 962.dp, 553.dp, 2.0f, layout(TWO_PANES, 384, 1, 16)),
            // The landscape windows as measured on the devices for `M23.22`, a little shorter
            // than the two the design assumed, above.
            Case("Pixel 7 at owner's size, landscape, measured", 969.dp, 451.dp, 1.0f, layout(TWO_PANES, 280, 2, 16)),
            Case("Fire HD 8 landscape, measured", 962.dp, 529.dp, 1.0f, layout(TWO_PANES, 360, 2, 16)),
        )

    @Test
    fun eachWindowGetsItsLayout() {
        cases.forEach { case ->
            assertEquals(
                "${case.name} at ${case.fontScale}",
                case.expected,
                SettingsLayout.forWindow(case.width, case.height, case.fontScale),
            )
        }
    }

    @Test
    fun theFontScaleNeverChangesTheBoardOrThePanes() {
        cases.forEach { case ->
            val one = SettingsLayout.forWindow(case.width, case.height, 1f)
            listOf(0.85f, 1.3f, 2.0f, 3.0f).forEach { scale ->
                val other = SettingsLayout.forWindow(case.width, case.height, scale)
                assertEquals(case.name, one.boardSide, other.boardSide)
                assertEquals(case.name, one.arrangement == TWO_PANES, other.arrangement == TWO_PANES)
            }
        }
    }

    @Test
    fun theColumnsChangeAboveOnePointThreeOnly() {
        assertEquals(2, SettingsLayout.forWindow(411.dp, 842.dp, 1.3f).columns)
        assertEquals(1, SettingsLayout.forWindow(411.dp, 842.dp, 1.31f).columns)
    }

    @Test
    fun twoPanesLastDownToA160DpBoard() {
        // 160 dp of board needs 160 + 88 of rows + 32 of margin below the 48 dp Back row.
        assertEquals(layout(TWO_PANES, 160, 2, 10), SettingsLayout.forWindow(500.dp, 328.dp, 1f))
        // One dp less and the whole screen scrolls, its board no smaller than 160 dp.
        assertEquals(layout(PAGE, 160, 2, 16), SettingsLayout.forWindow(616.dp, 327.dp, 1f))
    }

    @Test
    fun aPortraitWindowTooShortForTheOptionsScrollsAsOnePageWithTheSameBoard() {
        // A small phone, 360 wide: all three rows of options fit under the preview 600 tall,
        // and not 568 tall or with large text.
        assertEquals(layout(PINNED, 184, 2, 10), SettingsLayout.forWindow(360.dp, 600.dp, 1f))
        assertEquals(layout(PAGE, 168, 2, 10), SettingsLayout.forWindow(360.dp, 568.dp, 1f))
        assertEquals(layout(PAGE, 184, 1, 16), SettingsLayout.forWindow(360.dp, 600.dp, 2f))
    }
}
