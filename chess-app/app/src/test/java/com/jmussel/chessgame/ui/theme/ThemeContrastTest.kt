package com.jmussel.chessgame.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Light and dark contrast (`D108`, amended 2026-12-17): both of Classic's modes, and the light and
 * dark elements of each fixed preset, meet WCAG AA for text (4.5:1) wherever text or an icon
 * sits on a colour of the scheme. Each fixed preset's coordinates read on both of its squares at
 * 3:1, the large-text level, as Classic's own never did and still do not (`D108` keeps Classic).
 */
class ThemeContrastTest {
    private val schemes: Map<String, ColorScheme> =
        mapOf(
            "Classic light" to LightColorScheme,
            "Classic dark" to DarkColorScheme,
            "Neon Hologram" to NeonHologramColorScheme,
            "Stained Glass" to StainedGlassColorScheme,
            "Illuminated Manuscript" to IlluminatedManuscriptColorScheme,
            "Marble & Basalt" to MarbleBasaltColorScheme,
            "Clockwork Kingdom" to ClockworkKingdomColorScheme,
        )

    @Test
    fun textOnEveryColourOfEverySchemeMeetsAA() {
        schemes.forEach { (name, scheme) ->
            listOf(
                "onBackground on background" to (scheme.onBackground to scheme.background),
                "onSurface on surface" to (scheme.onSurface to scheme.surface),
                "onSurfaceVariant on surfaceVariant" to (scheme.onSurfaceVariant to scheme.surfaceVariant),
                "onPrimary on primary" to (scheme.onPrimary to scheme.primary),
                "onPrimaryContainer on primaryContainer" to (scheme.onPrimaryContainer to scheme.primaryContainer),
                "onSecondary on secondary" to (scheme.onSecondary to scheme.secondary),
                "onSecondaryContainer on secondaryContainer" to (scheme.onSecondaryContainer to scheme.secondaryContainer),
                "primary on surface" to (scheme.primary to scheme.surface),
                "onSurface on surfaceContainerHighest" to (scheme.onSurface to scheme.surfaceContainerHighest),
                "onError on error" to (scheme.onError to scheme.error),
            ).forEach { (what, pair) ->
                val ratio = contrast(pair.first, pair.second)
                assertTrue("$name: $what is ${"%.2f".format(ratio)}:1", ratio >= AA_TEXT)
            }
        }
    }

    @Test
    fun everyFixedPresetsCoordinatesReadOnBothSquares() {
        (ThemePreset.entries - ThemePreset.CLASSIC).forEach { preset ->
            val style = ChessStyle.of(preset)
            val squares = style.squares as SquarePaint.Textured
            listOf(
                "on light" to contrast(style.labelOnLight, squares.lightTone),
                "on dark" to contrast(style.labelOnDark, squares.darkTone),
            ).forEach { (where, ratio) ->
                assertTrue("$preset coordinates $where are ${"%.2f".format(ratio)}:1", ratio >= AA_LARGE)
            }
        }
    }

    private fun contrast(
        foreground: Color,
        background: Color,
    ): Double {
        val front = luminance(foreground.compositeOver(background))
        val back = luminance(background)
        return (max(front, back) + 0.05) / (min(front, back) + 0.05)
    }

    private fun luminance(color: Color): Double {
        val argb = color.toArgb()

        fun channel(shift: Int): Double {
            val c = ((argb shr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    private companion object {
        const val AA_TEXT = 4.5
        const val AA_LARGE = 3.0
    }
}
