package com.jmussel.chessgame.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.jmussel.chessgame.core.chess.Piece
import com.jmussel.chessgame.core.chess.PieceType
import com.jmussel.chessgame.core.chess.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
    fun marbleAndBasaltIsTheDefault() {
        assertEquals(ThemePreset.MARBLE_BASALT, ThemePreset.DEFAULT)
    }

    @Test
    fun allSixPresetsAreOfferedInOrder() {
        assertEquals(ThemePreset.entries, ThemePreset.AVAILABLE)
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
    fun nothingStoredOrAnUnknownValueReadsAsNothing() {
        assertNull(ThemePreset.fromId(null))
        assertNull(ThemePreset.fromId("velvet"))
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
    fun everyFixedPresetHasItsOwnSquaresPiecesFrameBackdropAndBars() {
        val fixed = ThemePreset.entries - ThemePreset.CLASSIC
        fixed.forEach { preset ->
            val style = ChessStyle.of(preset)
            assertTrue("$preset squares", style.squares is SquarePaint.Textured)
            assertNotNull("$preset frame", style.frame)
            assertNotNull("$preset backdrop", style.backdrop)
            assertNotNull("$preset bars", style.bars)
            // Twelve pictures for the board and twelve for small sizes, all different.
            val art = style.pieces as PieceArt.Images
            val pictures =
                listOf(true, false).flatMap { small ->
                    Side.entries.flatMap { side -> PieceType.entries.map { type -> art.image(Piece(side, type), small) } }
                }
            assertEquals("$preset pictures", 24, pictures.toSet().size)
        }
        assertEquals("every frame is used once", ThemeFrame.entries.toSet(), fixed.map { ChessStyle.of(it).frame }.toSet())
        assertEquals(
            "no two presets share a piece picture",
            fixed.size * 24,
            fixed
                .flatMap { preset ->
                    val art = ChessStyle.of(preset).pieces as PieceArt.Images
                    listOf(true, false).flatMap { small ->
                        Side.entries.flatMap { side -> PieceType.entries.map { art.image(Piece(side, it), small) } }
                    }
                }.toSet()
                .size,
        )
    }

    @Test
    fun promotionChoicesUseAFillTheirPiecesStandOutOn() {
        // The theme's own button colour would hide Neon's cyan, Clockwork's brass and the
        // Manuscript's lapis; Marble & Basalt's green already shows its pieces (approved in stage (a)).
        listOf(ThemePreset.NEON_HOLOGRAM, ThemePreset.STAINED_GLASS, ThemePreset.ILLUMINATED_MANUSCRIPT, ThemePreset.CLOCKWORK_KINGDOM)
            .forEach { assertNotNull(it.title, ChessStyle.of(it).promotionButton) }
        assertNull(ChessStyle.of(ThemePreset.MARBLE_BASALT).promotionButton)
        assertNull(ChessStyle.of(ThemePreset.CLASSIC).promotionButton)
    }

    @Test
    fun theDecoratedBoardsGiveTheLastMoveAGoldenFillAndAnInsetBorder() {
        // `D108`: Stained Glass, Illuminated Manuscript and Clockwork Kingdom.
        listOf(ThemePreset.STAINED_GLASS, ThemePreset.ILLUMINATED_MANUSCRIPT, ThemePreset.CLOCKWORK_KINGDOM).forEach { preset ->
            val marks = ChessStyle.of(preset).marks
            assertNotNull("$preset border", marks.lastMoveBorder)
            val fill = marks.lastMoveFill
            assertTrue("$preset fill is golden yellow", fill.red > 0.9f && fill.green > 0.7f && fill.blue < 0.35f && fill.alpha >= 0.6f)
        }
    }

    private fun Color.toArgbInt(): Int = toArgb()
}
