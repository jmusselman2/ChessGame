package com.jmussel.chessgame.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jmussel.chessgame.ui.theme.ChessGameTheme

/**
 * This device's own choices (`M23.5`, `D109`).
 *
 * Everything here belongs to the installation, not the account or a game, so the screen
 * needs no server and works while startup is still waiting or has failed. It offers no
 * username editing: that waits for real authentication (`D098`).
 *
 * Its two sections come in a fixed order, [SettingsSections.ALL]. `M23.6` fills Appearance
 * with the themes and `M23.7` fills Feedback with the Sound and Haptics switches; until
 * then each is a heading and nothing more, with no placeholder text and no disabled
 * control (`D109`, amended 2026-12-17).
 */
@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = SettingsSections.TITLE,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
        )

        SettingsSections.ALL.forEach { section ->
            Text(
                text = section,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

/** What Settings is called and the sections it has, in order, decided without a screen. */
object SettingsSections {
    const val TITLE = "Settings"
    const val APPEARANCE = "Appearance"
    const val FEEDBACK = "Feedback"

    /** The sections, top to bottom (`D109`). */
    val ALL: List<String> = listOf(APPEARANCE, FEEDBACK)
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    ChessGameTheme {
        SettingsScreen()
    }
}
