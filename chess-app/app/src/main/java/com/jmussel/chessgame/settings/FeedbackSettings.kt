package com.jmussel.chessgame.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The Sound and Haptics switches (`M23.7`, `D109`): both on until the player turns one off, kept
 * on this device in the settings store, and read once at launch.
 *
 * A read that fails leaves both on and writes nothing. A switch the player sets before the read
 * arrives is not undone by it.
 */
class FeedbackSettings(
    private val store: SettingsStore,
    private val scope: CoroutineScope,
) {
    var sound: Boolean by mutableStateOf(true)
        private set

    var haptics: Boolean by mutableStateOf(true)
        private set

    /** The read in flight, if any. Internal so tests can wait for it. */
    internal var readJob: Job? = null
        private set

    private var soundSet = false
    private var hapticsSet = false

    fun load() {
        if (readJob != null) return
        readJob =
            scope.launch {
                try {
                    val saved = store.readSwitches()
                    if (!soundSet) sound = saved.sound
                    if (!hapticsSet) haptics = saved.haptics
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (unreadable: Exception) {
                    // Both stay on, and nothing is written over the saved choice.
                }
            }
    }

    fun turnSound(on: Boolean) {
        soundSet = true
        sound = on
        save { store.writeSound(on) }
    }

    fun turnHaptics(on: Boolean) {
        hapticsSet = true
        haptics = on
        save { store.writeHaptics(on) }
    }

    private fun save(write: suspend () -> Unit) {
        scope.launch {
            try {
                write()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (unwritable: Exception) {
                // Applied for now; the player can set it again.
            }
        }
    }
}
