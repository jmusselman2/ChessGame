package com.jmussel.chessgame.ui.theme

/**
 * One complete look for the whole app (`D108`): its pieces, board, palette, surfaces and
 * controls together. The player chooses a preset, never a piece set, board or colour alone.
 *
 * [id] is what the settings store keeps, so it never changes once shipped. [title] is what
 * Settings shows.
 */
enum class ThemePreset(
    val id: String,
    val title: String,
) {
    /** Today's app, unchanged: dynamic colour, the system's light or dark mode, the font's pieces. */
    CLASSIC("classic", "Classic"),
    MARBLE_BASALT("marble_basalt", "Marble & Basalt"),
    ;

    companion object {
        /** What new and existing installations use until the player chooses another. */
        val DEFAULT: ThemePreset = CLASSIC
    }
}
