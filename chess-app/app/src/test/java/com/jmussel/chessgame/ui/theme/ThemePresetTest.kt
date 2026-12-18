package com.jmussel.chessgame.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What each preset draws (`D108`). */
class ThemePresetTest {
    @Test
    fun classicsBoardIsTheBoardFromBeforeThemes() {
        val classic = ChessStyle.of(ThemePreset.CLASSIC)
        val squares = classic.squares as SquarePaint.Plain
        assertEquals(0xFFF0D9B5.toInt(), squares.light.toArgbInt())
        assertEquals(0xFFB58863.toInt(), squares.dark.toArgbInt())
        assertEquals(PieceArt.Glyphs, classic.pieces)
        assertNull(classic.frame)
        assertEquals(0x66FFD54F, classic.marks.lastMoveFill.toArgbInt())
        assertEquals(0xCC8D6E00.toInt(), classic.marks.lastMoveCorner.toArgbInt())
        assertEquals(0xE6D32F2F.toInt(), classic.marks.check.toArgbInt())
        assertEquals(0x8046A5FF.toInt(), classic.marks.selectedFill.toArgbInt())
        assertEquals(0xFF1565C0.toInt(), classic.marks.selectedOutline.toArgbInt())
        assertEquals(0x9925691E.toInt(), classic.marks.destination.toArgbInt())
        assertNull(classic.marks.destinationEdge)
    }

    private fun Color.toArgbInt(): Int = toArgb()
}
