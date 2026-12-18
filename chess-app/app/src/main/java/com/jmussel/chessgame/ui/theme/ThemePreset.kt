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
    NEON_HOLOGRAM("neon_hologram", "Neon Hologram"),
    STAINED_GLASS("stained_glass", "Stained Glass"),
    ILLUMINATED_MANUSCRIPT("illuminated_manuscript", "Illuminated Manuscript"),
    MARBLE_BASALT("marble_basalt", "Marble & Basalt"),
    CLOCKWORK_KINGDOM("clockwork_kingdom", "Clockwork Kingdom"),
    ;

    companion object {
        /** What new and existing installations use until the player chooses another. */
        val DEFAULT: ThemePreset = CLASSIC

        /**
         * The presets Settings offers, in `D108`'s order. Until `M23.6`'s stage (b) only the
         * finished ones are listed: Classic and the Marble & Basalt pilot.
         */
        val AVAILABLE: List<ThemePreset> = listOf(CLASSIC, MARBLE_BASALT)

        /**
         * The offered preset stored as [id], or `null` for nothing stored, a value this build
         * does not know, or a preset it does not offer.
         */
        fun fromId(id: String?): ThemePreset? = entries.firstOrNull { it.id == id }?.takeIf { it in AVAILABLE }
    }
}
