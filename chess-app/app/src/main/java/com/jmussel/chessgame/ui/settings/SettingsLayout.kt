package com.jmussel.chessgame.ui.settings

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import com.jmussel.chessgame.core.chess.Square
import com.jmussel.chessgame.ui.board.CapturedPieces
import com.jmussel.chessgame.ui.theme.ThemePreset
import kotlin.math.floor

/** How Settings arranges the theme preview and everything else (`M23.22`, `D116`). */
enum class SettingsArrangement {
    /** Portrait: the headings and preview stay, and the options and Feedback scroll beneath them. */
    PINNED,

    /** Everything scrolls as one page, the preview first. */
    PAGE,

    /** Landscape: the preview on the left, and everything else scrolling in a pane on the right. */
    TWO_PANES,
}

/**
 * Settings' layout for a window (`M23.22`, `D116`), decided without a screen.
 *
 * The [boardSide] and the choice of panes never depend on the font scale (`D110`, rule 6). The font
 * scale decides only whether a portrait preview can stay pinned, and how many [columns] the theme
 * options have, each with a picture of [thumbnailSquare] squares.
 */
data class SettingsLayout(
    val arrangement: SettingsArrangement,
    val boardSide: Dp,
    val columns: Int,
    val thumbnailSquare: Dp,
) {
    companion object {
        /** The Back row above Settings, which the window includes. */
        val BACK_ROW: Dp = 48.dp

        /** The margin around Settings, and between its two panes. */
        val PADDING: Dp = 16.dp

        /** Between the headings, the preview and the options. */
        val SPACING: Dp = 12.dp

        /** Between theme options, across and down. */
        val OPTION_GAP: Dp = 8.dp

        /** The least height of a theme option, the touch-target standard. */
        val OPTION_MIN_HEIGHT: Dp = 48.dp

        /** An option's padding above and below its picture and name. */
        val OPTION_VERTICAL_PADDING: Dp = 8.dp

        /** The smallest preview board that keeps two panes; also the least a short window's page shows. */
        val MIN_TWO_PANE_BOARD: Dp = 160.dp

        /** Above this font scale the options are one column, so their names stay readable. */
        const val ONE_COLUMN_ABOVE_FONT_SCALE: Float = 1.3f

        /** A column narrower than this shows the smaller pictures. */
        val SMALL_PICTURES_BELOW: Dp = 240.dp

        private val SMALL_SQUARE = 10.dp
        private val LARGE_SQUARE = 16.dp

        /** The two captured-piece rows and their gaps. */
        private val ROWS = CapturedPieces.ROWS_HEIGHT

        /** The line heights, at font scale 1.0, of the title, the section heading and an option's name. */
        private val TITLE_LINE = 20.dp
        private val HEADING_LINE = 24.dp
        private val NAME_LINE = 20.dp

        private val DIVIDER = 1.dp

        /**
         * How Settings is laid out in a window of [width] by [height], after insets and including the
         * Back row, at [fontScale].
         */
        fun forWindow(
            width: Dp,
            height: Dp,
            fontScale: Float,
        ): SettingsLayout {
            val below = max(height - BACK_ROW, 0.dp)
            val content = max(width - PADDING * 2, 0.dp)
            val columns = if (fontScale > ONE_COLUMN_ABOVE_FONT_SCALE) 1 else 2

            if (width > height) {
                val board = wholeSquares(below - PADDING * 2 - ROWS)
                if (board >= MIN_TWO_PANE_BOARD) {
                    val pane = max(content - board - PADDING, 0.dp)
                    return SettingsLayout(SettingsArrangement.TWO_PANES, board, columns, squareFor(pane, columns))
                }
            }

            var board = wholeSquares(min(below / 2 - ROWS, content))
            // A window too short for two panes scrolls anyway, so half its height need not shrink the
            // board to a speck.
            if (width > height) board = max(board, min(MIN_TWO_PANE_BOARD, wholeSquares(content)))
            val square = squareFor(content, columns)
            val pinned =
                width <= height && pinnedHeight(board, fontScale) + optionsHeight(columns, square, fontScale) <= below
            val arrangement = if (pinned) SettingsArrangement.PINNED else SettingsArrangement.PAGE

            return SettingsLayout(arrangement, board, columns, square)
        }

        /** The largest board no larger than [space] with a whole number of dp a square. */
        private fun wholeSquares(space: Dp): Dp = (floor(max(space, 0.dp).value / Square.FILES) * Square.FILES).dp

        private fun squareFor(
            paneWidth: Dp,
            columns: Int,
        ): Dp {
            val column = (paneWidth - OPTION_GAP * (columns - 1)) / columns
            return if (column < SMALL_PICTURES_BELOW) SMALL_SQUARE else LARGE_SQUARE
        }

        /** From the top of Settings to the line closing the pinned part. */
        private fun pinnedHeight(
            board: Dp,
            fontScale: Float,
        ): Dp = PADDING + (TITLE_LINE + HEADING_LINE) * fontScale + SPACING * 3 + board + ROWS + DIVIDER

        /** The whole grid of theme options, and the space above it. */
        private fun optionsHeight(
            columns: Int,
            square: Dp,
            fontScale: Float,
        ): Dp {
            val rows = (ThemePreset.AVAILABLE.size + columns - 1) / columns
            val row = max(OPTION_MIN_HEIGHT, max(square * 2, NAME_LINE * fontScale) + OPTION_VERTICAL_PADDING * 2)
            return SPACING + row * rows + OPTION_GAP * (rows - 1)
        }
    }
}
