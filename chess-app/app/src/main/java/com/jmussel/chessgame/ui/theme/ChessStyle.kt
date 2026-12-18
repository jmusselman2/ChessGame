package com.jmussel.chessgame.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.jmussel.chessgame.R
import com.jmussel.chessgame.core.chess.Piece
import com.jmussel.chessgame.core.chess.PieceType
import com.jmussel.chessgame.core.chess.Side

/**
 * What a preset changes about a chess board and its pieces (`D108`): the squares, the pieces,
 * the coordinates' colours and the colours of the board's marks.
 *
 * Only colours, textures and artwork live here. Which marks a square shows, in what order and
 * in what shape is `BoardRendering.feedbackFor`'s and `ChessBoard`'s, the same in every preset.
 * [CLASSIC] holds the values the board had before themes, so Classic is today's board.
 */
@Immutable
data class ChessStyle(
    val squares: SquarePaint,
    val pieces: PieceArt,
    /** The coordinates drawn on a light square, and on a dark one. */
    val labelOnLight: Color,
    val labelOnDark: Color,
    val marks: BoardMarks,
    /** The decorative frame behind the app, or `null` for none (Classic). */
    val frame: ThemeFrame? = null,
) {
    companion object {
        val CLASSIC =
            ChessStyle(
                squares = SquarePaint.Plain(light = Color(0xFFF0D9B5), dark = Color(0xFFB58863)),
                pieces = PieceArt.Glyphs,
                labelOnLight = Color(0xFFB58863),
                labelOnDark = Color(0xFFF0D9B5),
                marks =
                    BoardMarks(
                        lastMoveFill = Color(0x66FFD54F),
                        lastMoveCorner = Color(0xCC8D6E00),
                        check = Color(0xE6D32F2F),
                        selectedFill = Color(0x8046A5FF),
                        selectedOutline = Color(0xFF1565C0),
                        destination = Color(0x9925691E),
                    ),
            )

        val MARBLE_BASALT =
            ChessStyle(
                squares =
                    SquarePaint.Textured(
                        light = R.drawable.theme_marble_carrara,
                        dark = R.drawable.theme_marble_green,
                        lightTone = Color(0xFFEDEBE5),
                        darkTone = Color(0xFF1C4A36),
                    ),
                pieces = PieceArt.Images(MarbleBasalt::pieceImage),
                labelOnLight = Color(0xFF1C4A36),
                labelOnDark = Color(0xFFF1EADA),
                // The board's own colours are white and green, so its marks are gold, red and
                // blue, each edged so it shows on both stones.
                marks =
                    BoardMarks(
                        lastMoveFill = Color(0x8CF2C94C),
                        lastMoveCorner = Color(0xFFA77B12),
                        check = Color(0xF0D0261E),
                        selectedFill = Color(0x7046A5FF),
                        selectedOutline = Color(0xFF0D47A1),
                        destination = Color(0xE6D4AF37),
                        destinationEdge = Color(0xFF3A2C0A),
                    ),
                frame = ThemeFrame.MARBLE_COLUMNS,
            )

        /** The board style [preset] draws in. Presets not built yet draw as Classic. */
        fun of(preset: ThemePreset): ChessStyle =
            when (preset) {
                ThemePreset.MARBLE_BASALT -> MARBLE_BASALT
                else -> CLASSIC
            }
    }
}

/** How the board's squares are filled. */
@Immutable
sealed interface SquarePaint {
    /** One flat colour for each kind of square. */
    data class Plain(
        val light: Color,
        val dark: Color,
    ) : SquarePaint

    /**
     * A texture for each kind of square, each square showing a different part of it so the
     * stone does not repeat. [lightTone] and [darkTone] are the textures' average colours, for
     * whatever needs one colour for a square.
     */
    data class Textured(
        @param:DrawableRes val light: Int,
        @param:DrawableRes val dark: Int,
        val lightTone: Color,
        val darkTone: Color,
    ) : SquarePaint
}

/** How pieces are drawn, on the board and everywhere a piece is shown beside it. */
@Immutable
sealed interface PieceArt {
    /** The font's chess glyphs, filled by side: Classic's pieces. */
    data object Glyphs : PieceArt

    /** A picture of each piece. [small] asks for the version drawn for small sizes. */
    data class Images(
        val image: (piece: Piece, small: Boolean) -> Int,
    ) : PieceArt
}

/** The colours of the board's marks (`M21.17`): their shapes do not change between presets. */
@Immutable
data class BoardMarks(
    val lastMoveFill: Color,
    val lastMoveCorner: Color,
    val check: Color,
    val selectedFill: Color,
    val selectedOutline: Color,
    val destination: Color,
    /** A thin edge round each destination dot and ring, where the board needs one to show them. */
    val destinationEdge: Color? = null,
)

/** A preset's decorative frame, drawn behind everything and never in the way (`D108`). */
enum class ThemeFrame {
    /** Gold columns in the side margins on cream marble, with laurel at their feet. */
    MARBLE_COLUMNS,
}

/** The Marble & Basalt pieces: veined Carrara ivory for White, polished basalt for Black. */
object MarbleBasalt {
    fun pieceImage(
        piece: Piece,
        small: Boolean,
    ): Int =
        if (piece.side == Side.WHITE) {
            when (piece.type) {
                PieceType.KING -> if (small) R.drawable.theme_marble_white_king_small else R.drawable.theme_marble_white_king
                PieceType.QUEEN -> if (small) R.drawable.theme_marble_white_queen_small else R.drawable.theme_marble_white_queen
                PieceType.ROOK -> if (small) R.drawable.theme_marble_white_rook_small else R.drawable.theme_marble_white_rook
                PieceType.BISHOP -> if (small) R.drawable.theme_marble_white_bishop_small else R.drawable.theme_marble_white_bishop
                PieceType.KNIGHT -> if (small) R.drawable.theme_marble_white_knight_small else R.drawable.theme_marble_white_knight
                PieceType.PAWN -> if (small) R.drawable.theme_marble_white_pawn_small else R.drawable.theme_marble_white_pawn
            }
        } else {
            when (piece.type) {
                PieceType.KING -> if (small) R.drawable.theme_marble_black_king_small else R.drawable.theme_marble_black_king
                PieceType.QUEEN -> if (small) R.drawable.theme_marble_black_queen_small else R.drawable.theme_marble_black_queen
                PieceType.ROOK -> if (small) R.drawable.theme_marble_black_rook_small else R.drawable.theme_marble_black_rook
                PieceType.BISHOP -> if (small) R.drawable.theme_marble_black_bishop_small else R.drawable.theme_marble_black_bishop
                PieceType.KNIGHT -> if (small) R.drawable.theme_marble_black_knight_small else R.drawable.theme_marble_black_knight
                PieceType.PAWN -> if (small) R.drawable.theme_marble_black_pawn_small else R.drawable.theme_marble_black_pawn
            }
        }
}

/** The board style of the theme the app is drawn in. */
val LocalChessStyle = staticCompositionLocalOf { ChessStyle.CLASSIC }
