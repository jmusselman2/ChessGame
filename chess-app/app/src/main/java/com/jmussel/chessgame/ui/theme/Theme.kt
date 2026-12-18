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
    preset: ThemePreset = ThemePreset.DEFAULT,
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme =
        when {
            preset == ThemePreset.MARBLE_BASALT -> MarbleBasaltColorScheme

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
