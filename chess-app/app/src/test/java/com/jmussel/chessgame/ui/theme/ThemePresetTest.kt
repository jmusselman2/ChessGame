package com.jmussel.chessgame.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The six presets, their order and their stored ids (`D108`), and what this build offers. */
class ThemePresetTest {
    @Test
    fun theSixPresetsComeInTheDecidedOrder() {
        assertEquals(
            listOf("Classic", "Neon Hologram", "Stained Glass", "Illuminated Manuscript", "Marble & Basalt", "Clockwork Kingdom"),
            ThemePreset.entries.map { it.title },
        )
    }

    @Test
    fun classicIsTheDefault() {
        assertEquals(ThemePreset.CLASSIC, ThemePreset.DEFAULT)
    }

    @Test
    fun untilStageBOnlyTheFinishedPresetsAreOfferedInOrder() {
        assertEquals(listOf(ThemePreset.CLASSIC, ThemePreset.MARBLE_BASALT), ThemePreset.AVAILABLE)
    }

    @Test
    fun storedIdsAreStableAndReadBack() {
        assertEquals(
            listOf("classic", "neon_hologram", "stained_glass", "illuminated_manuscript", "marble_basalt", "clockwork_kingdom"),
            ThemePreset.entries.map { it.id },
        )
        ThemePreset.AVAILABLE.forEach { assertEquals(it, ThemePreset.fromId(it.id)) }
    }

    @Test
    fun nothingStoredAnUnknownValueOrAPresetNotOfferedReadsAsNothing() {
        assertNull(ThemePreset.fromId(null))
        assertNull(ThemePreset.fromId("velvet"))
        assertNull(ThemePreset.fromId(ThemePreset.NEON_HOLOGRAM.id))
    }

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

    @Test
    fun marbleAndBasaltHasItsOwnSquaresPiecesAndFrame() {
        val marble = ChessStyle.of(ThemePreset.MARBLE_BASALT)
        assertTrue(marble.squares is SquarePaint.Textured)
        assertTrue(marble.pieces is PieceArt.Images)
        assertEquals(ThemeFrame.MARBLE_COLUMNS, marble.frame)
    }

    private fun Color.toArgbInt(): Int = toArgb()
}
