package com.jmussel.chessgame.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.jmussel.chessgame.ui.theme.ThemePreset
import kotlinx.coroutines.flow.first

/**
 * This installation's own choices (`D108`, `D109`): the theme now, and `M23.7`'s Sound and
 * Haptics switches later. They belong to the device, never the account or a game, so they
 * are never sent to the server, and they are kept out of backup and device transfer.
 */
interface SettingsStore {
    /** The saved theme, or `null` when none is saved. Throws if the store cannot be read. */
    suspend fun readTheme(): ThemePreset?

    suspend fun writeTheme(theme: ThemePreset)
}

/** A store that forgets everything when the process does. Used by tests. */
class InMemorySettingsStore(
    private var theme: ThemePreset? = null,
) : SettingsStore {
    override suspend fun readTheme(): ThemePreset? = theme

    override suspend fun writeTheme(theme: ThemePreset) {
        this.theme = theme
    }
}

/** The settings DataStore's name, separate from the `anonymous_session` store (`D108`). */
const val SETTINGS_STORE_NAME = "settings"

/**
 * Where DataStore keeps a preferences store called [name], relative to the app's files
 * directory: the path the backup rules exclude.
 */
fun preferencesStoreFile(name: String): String = "datastore/$name.preferences_pb"

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = SETTINGS_STORE_NAME)

/** The real store: app-private DataStore. */
class DataStoreSettingsStore(
    private val context: Context,
) : SettingsStore {
    override suspend fun readTheme(): ThemePreset? = ThemePreset.fromId(context.settingsDataStore.data.first()[THEME])

    override suspend fun writeTheme(theme: ThemePreset) {
        context.settingsDataStore.edit { it[THEME] = theme.id }
    }

    private companion object {
        val THEME = stringPreferencesKey("theme")
    }
}
