package com.jmussel.chessgame.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.jmussel.chessgame.ui.theme.ThemePreset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The theme the app is drawn in, and the one saved on this device (`D108`, amended
 * 2026-12-17).
 *
 * The saved theme is read once, at launch, and the splash waits for that read
 * (`LaunchSplash`). Until it arrives the app is in [ThemePreset.DEFAULT]. A read that fails, or one that
 * arrives after the splash has gone, leaves the default on screen until it does; neither ever
 * writes anything, so the saved choice survives a slow or failed read. Only the player's own
 * choice is written, and a choice made before the read arrives is not undone by it.
 */
class Appearance(
    private val store: SettingsStore,
    private val scope: CoroutineScope,
) {
    /** The theme to draw the app in now. */
    var theme: ThemePreset by mutableStateOf(ThemePreset.DEFAULT)
        private set

    /** Whether the saved theme's read has finished, found something or not, or failed. */
    var settled: Boolean by mutableStateOf(false)
        private set

    /** The read in flight, if any. Internal so tests can wait for it. */
    internal var readJob: Job? = null
        private set

    private var chosen = false

    /** Reads the saved theme. Called once, as the app starts. */
    fun load() {
        if (readJob != null) return
        readJob =
            scope.launch {
                try {
                    val saved = store.readTheme()
                    if (!chosen && saved != null) theme = saved
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (unreadable: Exception) {
                    // The default stays on screen, and nothing is written over the saved choice.
                } finally {
                    settled = true
                }
            }
    }

    /** Applies [preset] at once and saves it. A failed save leaves it applied until the app restarts. */
    fun choose(preset: ThemePreset) {
        chosen = true
        theme = preset
        scope.launch {
            try {
                store.writeTheme(preset)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (unwritable: Exception) {
                // Nothing to tell the player: the theme is applied for now, and is still theirs to choose again.
            }
        }
    }
}
