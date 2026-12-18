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

        val MARBLE_BASALT =
            ChessStyle(
                squares =
                    SquarePaint.Textured(
                        light = R.drawable.theme_marble_carrara,
                        dark = R.drawable.theme_marble_green,
                        lightTone = Color(0xFFEDEBE5),
                        darkTone = Color(0xFF1C4A36),
                    ),
                pieces = PieceArt.Images(MarbleBasaltPieces::image),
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
                backdrop = R.drawable.theme_marble_cream,
                bars = SystemBars(darkIcons = true, backing = MarbleBasaltColors.Green),
            )

        val NEON_HOLOGRAM =
            ChessStyle(
                squares =
                    SquarePaint.Textured(
                        light = R.drawable.theme_neon_light,
                        dark = R.drawable.theme_neon_dark,
                        lightTone = Color(0xFF104654),
                        darkTone = Color(0xFF081E2A),
                    ),
                pieces = PieceArt.Images(NeonHologramPieces::image),
                labelOnLight = Color(0xFF9FF6FF),
                labelOnDark = Color(0xFF5FD8EC),
                // Cyan and magenta are the pieces' own colours, so the last move is a pale cyan
                // wash, a destination is white, selection is amber and check is red.
                marks =
                    BoardMarks(
                        lastMoveFill = Color(0x5540F0FF),
                        lastMoveCorner = Color(0xFF9FF6FF),
                        check = Color(0xF0FF3048),
                        selectedFill = Color(0x55FFB300),
                        selectedOutline = Color(0xFFFFC233),
                        destination = Color(0xE6FFFFFF),
                        destinationEdge = Color(0xFF06202A),
                        endGlow = Color(0xE0B6FF3B),
                    ),
                squareBorder = SquareBorder(color = Color(0xB33EE8FF), widthShare = 0.025f),
                frame = ThemeFrame.NEON_LINES,
                backdrop = R.drawable.theme_neon_backdrop,
                bars = SystemBars(darkIcons = false, backing = NeonHologramColors.Night),
                promotionButton = Color(0xFF14213A),
            )

        val STAINED_GLASS =
            ChessStyle(
                squares =
                    SquarePaint.Textured(
                        light = R.drawable.theme_glass_light,
                        dark = R.drawable.theme_glass_dark,
                        lightTone = Color(0xFFECDEAA),
                        darkTone = Color(0xFF2254B0),
                    ),
                pieces = PieceArt.Images(StainedGlassPieces::image),
                labelOnLight = Color(0xFF1F3F8C),
                labelOnDark = Color(0xFFF4E8B8),
                // The last move is golden yellow with an inset border on both squares, so the
                // glass cannot swallow it (`D108`); selection is green, off the glass's palette.
                marks =
                    BoardMarks(
                        lastMoveFill = Color(0xB3F5C842),
                        lastMoveCorner = Color(0xFFB8860B),
                        lastMoveBorder = Color(0xFF7A5200),
                        check = Color(0xF0E0202A),
                        selectedFill = Color(0x6600C2A8),
                        selectedOutline = Color(0xFF00A38D),
                        destination = Color(0xE6FFFFFF),
                        destinationEdge = Color(0xFF1A1816),
                        endGlow = Color(0xE0C29BFF),
                    ),
                squareBorder = SquareBorder(color = Color(0xFF1E1C1A), widthShare = 0.06f),
                frame = ThemeFrame.LEADED_PANES,
                backdrop = R.drawable.theme_glass_backdrop,
                bars = SystemBars(darkIcons = false, backing = StainedGlassColors.Night),
                promotionButton = StainedGlassColors.Cobalt,
            )

        val ILLUMINATED_MANUSCRIPT =
            ChessStyle(
                squares =
                    SquarePaint.Textured(
                        light = R.drawable.theme_manuscript_light,
                        dark = R.drawable.theme_manuscript_dark,
                        lightTone = Color(0xFFF0E2C0),
                        darkTone = Color(0xFF688EC6),
                    ),
                pieces = PieceArt.Images(IlluminatedManuscriptPieces::image),
                labelOnLight = Color(0xFF1F3F94),
                // Ink, not vellum: the pale lapis squares need a dark label to read.
                labelOnDark = Color(0xFF14204A),
                // Golden yellow with an inset border for the last move (`D108`), ink dots edged
                // in gold for destinations, green for selection.
                marks =
                    BoardMarks(
                        lastMoveFill = Color(0xB3F2C230),
                        lastMoveCorner = Color(0xFF9A6B00),
                        lastMoveBorder = Color(0xFF6E4A00),
                        check = Color(0xF0C0201A),
                        selectedFill = Color(0x662E7D32),
                        selectedOutline = Color(0xFF1B5E20),
                        destination = Color(0xD92B1D12),
                        destinationEdge = Color(0xFFD6AC40),
                        endGlow = Color(0xE09C6BFF),
                    ),
                squareBorder = SquareBorder(color = Color(0x802B1D12), widthShare = 0.015f),
                frame = ThemeFrame.ILLUMINATED_VINES,
                backdrop = R.drawable.theme_manuscript_backdrop,
                bars = SystemBars(darkIcons = true, backing = IlluminatedManuscriptColors.Lapis),
                promotionButton = Color(0xFFE4D5B3),
            )

        val CLOCKWORK_KINGDOM =
            ChessStyle(
                squares =
                    SquarePaint.Textured(
                        light = R.drawable.theme_clockwork_light,
                        dark = R.drawable.theme_clockwork_dark,
                        lightTone = Color(0xFFCEA860),
                        darkTone = Color(0xFF4E3420),
                    ),
                pieces = PieceArt.Images(ClockworkKingdomPieces::image),
                labelOnLight = Color(0xFF3A2614),
                labelOnDark = Color(0xFFE8C77A),
                // Golden yellow with an inset border for the last move (`D108`), silver dots,
                // sky-blue selection: none of them the brass's own colour.
                marks =
                    BoardMarks(
                        lastMoveFill = Color(0xB3FFD54F),
                        lastMoveCorner = Color(0xFFB8860B),
                        lastMoveBorder = Color(0xFF7A5200),
                        check = Color(0xF0E0302A),
                        selectedFill = Color(0x6640C4FF),
                        selectedOutline = Color(0xFF40C4FF),
                        destination = Color(0xE6E8E8F0),
                        destinationEdge = Color(0xFF14100A),
                    ),
                frame = ThemeFrame.CLOCKWORK_GEARS,
                backdrop = R.drawable.theme_clockwork_backdrop,
                bars = SystemBars(darkIcons = false, backing = ClockworkKingdomColors.Night),
                promotionButton = Color(0xFF2A313C),
            )

        /** The board style [preset] draws in. */
        fun of(preset: ThemePreset): ChessStyle =
            when (preset) {
                ThemePreset.CLASSIC -> CLASSIC
                ThemePreset.NEON_HOLOGRAM -> NEON_HOLOGRAM
                ThemePreset.STAINED_GLASS -> STAINED_GLASS
                ThemePreset.ILLUMINATED_MANUSCRIPT -> ILLUMINATED_MANUSCRIPT
                ThemePreset.MARBLE_BASALT -> MARBLE_BASALT
                ThemePreset.CLOCKWORK_KINGDOM -> CLOCKWORK_KINGDOM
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
    /**
     * The glow on a king's square at a game's end (`M23.8`, `D112`): a colour none of the other
     * marks use, so it cannot be mistaken for check, selection or the last move.
     */
    val endGlow: Color = Color(0xE066BB6A),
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
enum class ThemeFrame {
    /** Gold columns in the side margins, with laurel at their feet. */
    MARBLE_COLUMNS,

    /** Glowing cyan circuit lines with magenta nodes. */
    NEON_LINES,

    /** A strip of coloured glass panes set in lead. */
    LEADED_PANES,

    /** A gilded vine with lapis and vermilion leaves. */
    ILLUMINATED_VINES,

    /** Riveted brass rails ending in gears. */
    CLOCKWORK_GEARS,
}

/** Six pictures of each side, one per piece type. */
class PieceSet(
    private val white: List<Int>,
    private val whiteSmall: List<Int>,
    private val black: List<Int>,
    private val blackSmall: List<Int>,
) {
    init {
        listOf(white, whiteSmall, black, blackSmall).forEach { require(it.size == ORDER.size) { "A set has six pieces" } }
    }

    fun image(
        piece: Piece,
        small: Boolean,
    ): Int {
        val pictures =
            when {
                piece.side == Side.WHITE && small -> whiteSmall
                piece.side == Side.WHITE -> white
                small -> blackSmall
                else -> black
            }
        return pictures[ORDER.indexOf(piece.type)]
    }

    private companion object {
        /** The order each list is given in: king, queen, rook, bishop, knight, pawn. */
        val ORDER = listOf(PieceType.KING, PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT, PieceType.PAWN)
    }
}

/** Veined Carrara ivory for White, polished basalt for Black. */
val MarbleBasaltPieces =
    PieceSet(
        white =
            listOf(
                R.drawable.theme_marble_white_king,
                R.drawable.theme_marble_white_queen,
                R.drawable.theme_marble_white_rook,
                R.drawable.theme_marble_white_bishop,
                R.drawable.theme_marble_white_knight,
                R.drawable.theme_marble_white_pawn,
            ),
        whiteSmall =
            listOf(
                R.drawable.theme_marble_white_king_small,
                R.drawable.theme_marble_white_queen_small,
                R.drawable.theme_marble_white_rook_small,
                R.drawable.theme_marble_white_bishop_small,
                R.drawable.theme_marble_white_knight_small,
                R.drawable.theme_marble_white_pawn_small,
            ),
        black =
            listOf(
                R.drawable.theme_marble_black_king,
                R.drawable.theme_marble_black_queen,
                R.drawable.theme_marble_black_rook,
                R.drawable.theme_marble_black_bishop,
                R.drawable.theme_marble_black_knight,
                R.drawable.theme_marble_black_pawn,
            ),
        blackSmall =
            listOf(
                R.drawable.theme_marble_black_king_small,
                R.drawable.theme_marble_black_queen_small,
                R.drawable.theme_marble_black_rook_small,
                R.drawable.theme_marble_black_bishop_small,
                R.drawable.theme_marble_black_knight_small,
                R.drawable.theme_marble_black_pawn_small,
            ),
    )

/** Glowing wireframes: cyan for White, magenta for Black. */
val NeonHologramPieces =
    PieceSet(
        white =
            listOf(
                R.drawable.theme_neon_white_king,
                R.drawable.theme_neon_white_queen,
                R.drawable.theme_neon_white_rook,
                R.drawable.theme_neon_white_bishop,
                R.drawable.theme_neon_white_knight,
                R.drawable.theme_neon_white_pawn,
            ),
        whiteSmall =
            listOf(
                R.drawable.theme_neon_white_king_small,
                R.drawable.theme_neon_white_queen_small,
                R.drawable.theme_neon_white_rook_small,
                R.drawable.theme_neon_white_bishop_small,
                R.drawable.theme_neon_white_knight_small,
                R.drawable.theme_neon_white_pawn_small,
            ),
        black =
            listOf(
                R.drawable.theme_neon_black_king,
                R.drawable.theme_neon_black_queen,
                R.drawable.theme_neon_black_rook,
                R.drawable.theme_neon_black_bishop,
                R.drawable.theme_neon_black_knight,
                R.drawable.theme_neon_black_pawn,
            ),
        blackSmall =
            listOf(
                R.drawable.theme_neon_black_king_small,
                R.drawable.theme_neon_black_queen_small,
                R.drawable.theme_neon_black_rook_small,
                R.drawable.theme_neon_black_bishop_small,
                R.drawable.theme_neon_black_knight_small,
                R.drawable.theme_neon_black_pawn_small,
            ),
    )

/** Leaded glass: pale ice for White, ruby for Black. */
val StainedGlassPieces =
    PieceSet(
        white =
            listOf(
                R.drawable.theme_glass_white_king,
                R.drawable.theme_glass_white_queen,
                R.drawable.theme_glass_white_rook,
                R.drawable.theme_glass_white_bishop,
                R.drawable.theme_glass_white_knight,
                R.drawable.theme_glass_white_pawn,
            ),
        whiteSmall =
            listOf(
                R.drawable.theme_glass_white_king_small,
                R.drawable.theme_glass_white_queen_small,
                R.drawable.theme_glass_white_rook_small,
                R.drawable.theme_glass_white_bishop_small,
                R.drawable.theme_glass_white_knight_small,
                R.drawable.theme_glass_white_pawn_small,
            ),
        black =
            listOf(
                R.drawable.theme_glass_black_king,
                R.drawable.theme_glass_black_queen,
                R.drawable.theme_glass_black_rook,
                R.drawable.theme_glass_black_bishop,
                R.drawable.theme_glass_black_knight,
                R.drawable.theme_glass_black_pawn,
            ),
        blackSmall =
            listOf(
                R.drawable.theme_glass_black_king_small,
                R.drawable.theme_glass_black_queen_small,
                R.drawable.theme_glass_black_rook_small,
                R.drawable.theme_glass_black_bishop_small,
                R.drawable.theme_glass_black_knight_small,
                R.drawable.theme_glass_black_pawn_small,
            ),
    )

/** Painted in a manuscript: lapis for White, vermilion for Black, both gilded. */
val IlluminatedManuscriptPieces =
    PieceSet(
        white =
            listOf(
                R.drawable.theme_manuscript_white_king,
                R.drawable.theme_manuscript_white_queen,
                R.drawable.theme_manuscript_white_rook,
                R.drawable.theme_manuscript_white_bishop,
                R.drawable.theme_manuscript_white_knight,
                R.drawable.theme_manuscript_white_pawn,
            ),
        whiteSmall =
            listOf(
                R.drawable.theme_manuscript_white_king_small,
                R.drawable.theme_manuscript_white_queen_small,
                R.drawable.theme_manuscript_white_rook_small,
                R.drawable.theme_manuscript_white_bishop_small,
                R.drawable.theme_manuscript_white_knight_small,
                R.drawable.theme_manuscript_white_pawn_small,
            ),
        black =
            listOf(
                R.drawable.theme_manuscript_black_king,
                R.drawable.theme_manuscript_black_queen,
                R.drawable.theme_manuscript_black_rook,
                R.drawable.theme_manuscript_black_bishop,
                R.drawable.theme_manuscript_black_knight,
                R.drawable.theme_manuscript_black_pawn,
            ),
        blackSmall =
            listOf(
                R.drawable.theme_manuscript_black_king_small,
                R.drawable.theme_manuscript_black_queen_small,
                R.drawable.theme_manuscript_black_rook_small,
                R.drawable.theme_manuscript_black_bishop_small,
                R.drawable.theme_manuscript_black_knight_small,
                R.drawable.theme_manuscript_black_pawn_small,
            ),
    )

/** Machined metal: brushed brass for White, brass-trimmed gunmetal for Black. */
val ClockworkKingdomPieces =
    PieceSet(
        white =
            listOf(
                R.drawable.theme_clockwork_white_king,
                R.drawable.theme_clockwork_white_queen,
                R.drawable.theme_clockwork_white_rook,
                R.drawable.theme_clockwork_white_bishop,
                R.drawable.theme_clockwork_white_knight,
                R.drawable.theme_clockwork_white_pawn,
            ),
        whiteSmall =
            listOf(
                R.drawable.theme_clockwork_white_king_small,
                R.drawable.theme_clockwork_white_queen_small,
                R.drawable.theme_clockwork_white_rook_small,
                R.drawable.theme_clockwork_white_bishop_small,
                R.drawable.theme_clockwork_white_knight_small,
                R.drawable.theme_clockwork_white_pawn_small,
            ),
        black =
            listOf(
                R.drawable.theme_clockwork_black_king,
                R.drawable.theme_clockwork_black_queen,
                R.drawable.theme_clockwork_black_rook,
                R.drawable.theme_clockwork_black_bishop,
                R.drawable.theme_clockwork_black_knight,
                R.drawable.theme_clockwork_black_pawn,
            ),
        blackSmall =
            listOf(
                R.drawable.theme_clockwork_black_king_small,
                R.drawable.theme_clockwork_black_queen_small,
                R.drawable.theme_clockwork_black_rook_small,
                R.drawable.theme_clockwork_black_bishop_small,
                R.drawable.theme_clockwork_black_knight_small,
                R.drawable.theme_clockwork_black_pawn_small,
            ),
    )

/** The board style of the theme the app is drawn in. */
val LocalChessStyle = staticCompositionLocalOf { ChessStyle.CLASSIC }
