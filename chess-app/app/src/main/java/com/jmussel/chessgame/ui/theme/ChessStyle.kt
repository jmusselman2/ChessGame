package com.jmussel.chessgame.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.jmussel.chessgame.core.chess.Piece

/**
 * What a preset changes about a chess board, its pieces and the app around them (`D108`):
 * the squares, the pieces, the coordinates' colours, the colours of the board's marks, the
 * frame, the backdrop and the system bars.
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
    /** A line round every square, as lead round a pane or a grid's glow, or `null` for none. */
    val squareBorder: SquareBorder? = null,
    /** The decorative frame behind the app, or `null` for none (Classic). */
    val frame: ThemeFrame? = null,
    /** A tileable picture behind the whole app, or `null` to keep the theme's background colour. */
    @param:DrawableRes val backdrop: Int? = null,
    /** How the system bars are drawn, or `null` to follow the system as Classic does. */
    val bars: SystemBars? = null,
    /**
     * The fill of a promotion choice, where the theme's own button colour would hide its pieces
     * (cyan on cyan, brass on brass), or `null` for the theme's button colour.
     */
    val promotionButton: Color? = null,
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

        /** The board style [preset] draws in. */
        fun of(preset: ThemePreset): ChessStyle =
            when (preset) {
                ThemePreset.CLASSIC -> CLASSIC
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
     * texture does not repeat. [lightTone] and [darkTone] are the textures' average colours, for
     * whatever needs one colour for a square.
     */
    data class Textured(
        @param:DrawableRes val light: Int,
        @param:DrawableRes val dark: Int,
        val lightTone: Color,
        val darkTone: Color,
    ) : SquarePaint
}

/** A line drawn just inside every square's edge, [widthShare] of the square wide. */
@Immutable
data class SquareBorder(
    val color: Color,
    val widthShare: Float,
)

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
    /** An inset border on both last-move squares, where decoration could otherwise swallow them (`D108`). */
    val lastMoveBorder: Color? = null,
)

/** How a fixed preset draws the system bars. */
@Immutable
data class SystemBars(
    /** Whether the bars need dark icons, over a light theme. */
    val darkIcons: Boolean,
    /** What goes behind a bar whose icons the device cannot darken: dark, so light icons read. */
    val backing: Color,
)

/** A preset's decorative frame, drawn behind everything and never in the way (`D108`). */
enum class ThemeFrame

/** The board style of the theme the app is drawn in. */
val LocalChessStyle = staticCompositionLocalOf { ChessStyle.CLASSIC }
