package com.jmussel.chessgame.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

internal val DarkColorScheme =
    darkColorScheme(
        primary = Purple80,
        secondary = PurpleGrey80,
        tertiary = Pink80,
    )

internal val LightColorScheme =
    lightColorScheme(
        primary = Purple40,
        secondary = PurpleGrey40,
        tertiary = Pink40,
    /* Other default colors to override
    background = Color(0xFFFFFBFE),
    surface = Color(0xFFFFFBFE),
    onPrimary = Color.White,
    onSecondary = Color.White,
    onTertiary = Color.White,
    onBackground = Color(0xFF1C1B1F),
    onSurface = Color(0xFF1C1B1F),
     */
    )

/**
 * Marble & Basalt's one look (`D108`): cream marble surfaces, deep-green stone for what is
 * pressed, and gold for edges. It ignores the system's dark mode and dynamic colour.
 */
internal val MarbleBasaltColorScheme: ColorScheme =
    lightColorScheme(
        primary = MarbleBasaltColors.Green,
        onPrimary = MarbleBasaltColors.Cream,
        primaryContainer = Color(0xFFCFE3D6),
        onPrimaryContainer = Color(0xFF0E2A1E),
        secondary = MarbleBasaltColors.Gold,
        onSecondary = Color(0xFF231A05),
        secondaryContainer = Color(0xFFEBDDB2),
        onSecondaryContainer = Color(0xFF2E2306),
        tertiary = Color(0xFF6B5B3E),
        onTertiary = MarbleBasaltColors.Cream,
        background = MarbleBasaltColors.Cream,
        onBackground = MarbleBasaltColors.Ink,
        surface = MarbleBasaltColors.Cream,
        onSurface = MarbleBasaltColors.Ink,
        surfaceVariant = Color(0xFFE6DCC6),
        onSurfaceVariant = Color(0xFF4A4436),
        surfaceContainerLowest = Color(0xFFFBF8F1),
        surfaceContainerLow = Color(0xFFF5EFE2),
        surfaceContainer = Color(0xFFEFE7D6),
        surfaceContainerHigh = Color(0xFFE9E0CC),
        surfaceContainerHighest = Color(0xFFE3D9C2),
        outline = MarbleBasaltColors.Gold,
        outlineVariant = Color(0xFFD3C29A),
        error = Color(0xFFA4231B),
        onError = Color.White,
    )

/** Neon Hologram's one look: night-blue glass, cyan light, magenta accents. */
internal val NeonHologramColorScheme: ColorScheme =
    darkColorScheme(
        primary = NeonHologramColors.Cyan,
        onPrimary = Color(0xFF00262E),
        primaryContainer = Color(0xFF0E3A48),
        onPrimaryContainer = Color(0xFFBFF8FF),
        secondary = NeonHologramColors.Magenta,
        onSecondary = Color(0xFF3A0030),
        secondaryContainer = Color(0xFF4A1040),
        onSecondaryContainer = Color(0xFFFFD6F5),
        tertiary = Color(0xFFFFC233),
        onTertiary = Color(0xFF2A1E00),
        background = NeonHologramColors.Night,
        onBackground = NeonHologramColors.Glow,
        surface = NeonHologramColors.Night,
        onSurface = NeonHologramColors.Glow,
        surfaceVariant = Color(0xFF14213A),
        onSurfaceVariant = Color(0xFFA9C7D6),
        surfaceContainerLowest = Color(0xFF050A14),
        surfaceContainerLow = Color(0xFF0A1220),
        surfaceContainer = Color(0xFF0E1828),
        surfaceContainerHigh = Color(0xFF131F33),
        surfaceContainerHighest = Color(0xFF18263D),
        outline = NeonHologramColors.Cyan,
        outlineVariant = Color(0xFF2A5866),
        error = Color(0xFFFF6B7A),
        onError = Color(0xFF3A0008),
    )

/** Stained Glass's one look: a dark nave, cobalt and ruby glass, gold leading. */
internal val StainedGlassColorScheme: ColorScheme =
    darkColorScheme(
        primary = Color(0xFF7FA6F0),
        onPrimary = Color(0xFF0A1C48),
        primaryContainer = Color(0xFF1F4FA8),
        onPrimaryContainer = Color(0xFFE2EBFF),
        secondary = Color(0xFFF07A84),
        onSecondary = Color(0xFF4A0810),
        secondaryContainer = Color(0xFF8C1626),
        onSecondaryContainer = Color(0xFFFFDDE0),
        tertiary = StainedGlassColors.Gold,
        onTertiary = Color(0xFF2E2200),
        background = StainedGlassColors.Night,
        onBackground = StainedGlassColors.Ivory,
        surface = StainedGlassColors.Night,
        onSurface = StainedGlassColors.Ivory,
        surfaceVariant = Color(0xFF1E2A52),
        onSurfaceVariant = Color(0xFFCFD3E6),
        surfaceContainerLowest = Color(0xFF0A1128),
        surfaceContainerLow = Color(0xFF121B3A),
        surfaceContainer = Color(0xFF162042),
        surfaceContainerHigh = Color(0xFF1B264C),
        surfaceContainerHighest = Color(0xFF212D56),
        outline = StainedGlassColors.Gold,
        outlineVariant = Color(0xFF4A5478),
        error = Color(0xFFFF8A80),
        onError = Color(0xFF3A0004),
    )

/** Illuminated Manuscript's one look: parchment, lapis and vermilion pigment, gold leaf, brown ink. */
internal val IlluminatedManuscriptColorScheme: ColorScheme =
    lightColorScheme(
        primary = IlluminatedManuscriptColors.Lapis,
        onPrimary = IlluminatedManuscriptColors.Vellum,
        primaryContainer = Color(0xFFD5DEF2),
        onPrimaryContainer = Color(0xFF0E2258),
        secondary = Color(0xFFA8322A),
        onSecondary = IlluminatedManuscriptColors.Vellum,
        secondaryContainer = Color(0xFFF3D2C8),
        onSecondaryContainer = Color(0xFF4A0E08),
        tertiary = Color(0xFF8A6214),
        onTertiary = IlluminatedManuscriptColors.Vellum,
        background = IlluminatedManuscriptColors.Vellum,
        onBackground = IlluminatedManuscriptColors.Ink,
        surface = IlluminatedManuscriptColors.Vellum,
        onSurface = IlluminatedManuscriptColors.Ink,
        surfaceVariant = Color(0xFFE8D9B4),
        onSurfaceVariant = Color(0xFF4E3E26),
        surfaceContainerLowest = Color(0xFFFBF5E6),
        surfaceContainerLow = Color(0xFFF6EDD8),
        surfaceContainer = Color(0xFFF0E5CB),
        surfaceContainerHigh = Color(0xFFEADDBF),
        surfaceContainerHighest = Color(0xFFE4D5B3),
        outline = Color(0xFFB8893A),
        outlineVariant = Color(0xFFD9C08A),
        error = Color(0xFFA4231B),
        onError = Color.White,
    )

/** Clockwork Kingdom's one look: blued steel at night, brass and copper fittings. */
internal val ClockworkKingdomColorScheme: ColorScheme =
    darkColorScheme(
        primary = ClockworkKingdomColors.Brass,
        onPrimary = Color(0xFF241806),
        primaryContainer = Color(0xFF5A4116),
        onPrimaryContainer = Color(0xFFFBE3B0),
        secondary = Color(0xFFD9825E),
        onSecondary = Color(0xFF3A1406),
        secondaryContainer = Color(0xFF6E2E18),
        onSecondaryContainer = Color(0xFFFFDBCC),
        tertiary = Color(0xFF9FB6C9),
        onTertiary = Color(0xFF14222E),
        background = ClockworkKingdomColors.Night,
        onBackground = ClockworkKingdomColors.Paper,
        surface = ClockworkKingdomColors.Night,
        onSurface = ClockworkKingdomColors.Paper,
        surfaceVariant = Color(0xFF2A303A),
        onSurfaceVariant = Color(0xFFCFC3A6),
        surfaceContainerLowest = Color(0xFF0E1218),
        surfaceContainerLow = Color(0xFF181D25),
        surfaceContainer = Color(0xFF1D232C),
        surfaceContainerHigh = Color(0xFF232A34),
        surfaceContainerHighest = Color(0xFF2A313C),
        outline = ClockworkKingdomColors.Brass,
        outlineVariant = Color(0xFF5A4E36),
        error = Color(0xFFFF8A80),
        onError = Color(0xFF3A0004),
    )

/** The colours Neon Hologram is built from. */
object NeonHologramColors {
    val Night = Color(0xFF070D18)
    val Glow = Color(0xFFDDF7FF)
    val Cyan = Color(0xFF3EE8FF)
    val Magenta = Color(0xFFFF4FD8)
}

/** The colours Stained Glass is built from. */
object StainedGlassColors {
    val Night = Color(0xFF0E1630)
    val Ivory = Color(0xFFF2ECD8)
    val Gold = Color(0xFFE2B33C)
    val Ruby = Color(0xFFB3182C)
    val Cobalt = Color(0xFF2256B0)
    val Emerald = Color(0xFF1E8C5A)
    val Lead = Color(0xFF1E1C1A)
}

/** The colours Illuminated Manuscript is built from. */
object IlluminatedManuscriptColors {
    val Vellum = Color(0xFFF4E8CE)
    val Ink = Color(0xFF2B1D12)
    val Lapis = Color(0xFF1F3F94)
    val Vermilion = Color(0xFFB8322A)
    val Gold = Color(0xFFD6AC40)
}

/** The colours Clockwork Kingdom is built from. */
object ClockworkKingdomColors {
    val Night = Color(0xFF151A22)
    val Paper = Color(0xFFEFE3C8)
    val Brass = Color(0xFFD4A64E)
    val BrassLight = Color(0xFFF3D58C)
    val BrassDark = Color(0xFF7A5A22)
}

/** The colours Marble & Basalt is built from. */
object MarbleBasaltColors {
    val Cream = Color(0xFFF2ECDE)
    val Ink = Color(0xFF2A2822)
    val Green = Color(0xFF1C4A36)
    val Gold = Color(0xFFA8843A)
    val GoldLight = Color(0xFFE9D08A)
    val GoldDark = Color(0xFF6E5420)
}

/**
 * The app's theme: [preset]'s colours, and its board and pieces through [LocalChessStyle].
 *
 * Classic is the app as it was before themes (`D108`, amended 2026-12-17): dynamic colour
 * where the device offers it, otherwise the system's light or dark scheme. Every other preset
 * has one fixed look and ignores [darkTheme] and [dynamicColor].
 */
@Composable
fun ChessGameTheme(
    preset: ThemePreset = ThemePreset.CLASSIC,
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme =
        when {
            preset == ThemePreset.MARBLE_BASALT -> MarbleBasaltColorScheme
            preset == ThemePreset.NEON_HOLOGRAM -> NeonHologramColorScheme
            preset == ThemePreset.STAINED_GLASS -> StainedGlassColorScheme
            preset == ThemePreset.ILLUMINATED_MANUSCRIPT -> IlluminatedManuscriptColorScheme
            preset == ThemePreset.CLOCKWORK_KINGDOM -> ClockworkKingdomColorScheme

            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                val context = LocalContext.current
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }

            darkTheme -> DarkColorScheme
            else -> LightColorScheme
        }

    CompositionLocalProvider(LocalChessStyle provides ChessStyle.of(preset)) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content,
        )
    }
}
