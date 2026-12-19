package com.jmussel.chessgame.settings

import com.jmussel.chessgame.ui.theme.ThemePreset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/**
 * The theme the app is drawn in, and its saved value (`D108`, amended 2026-12-17): Marble & Basalt by
 * default, the saved theme once read, the default on a failed or stalled read without touching the
 * saved choice, and the player's own choice applied at once and saved.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AppearanceTest {
    /** A store whose read waits for [answer], and which records every write. */
    private class ScriptedStore : SettingsStore by InMemorySettingsStore() {
        val answer = CompletableDeferred<ThemePreset?>()
        val writes = mutableListOf<ThemePreset>()

        override suspend fun readTheme(): ThemePreset? = answer.await()

        override suspend fun writeTheme(theme: ThemePreset) {
            writes += theme
        }
    }

    @Test
    fun aNewInstallationIsMarbleAndBasalt() =
        runTest {
            val appearance = Appearance(InMemorySettingsStore(), this)
            appearance.load()
            runCurrent()

            assertEquals(ThemePreset.MARBLE_BASALT, appearance.theme)
            assertTrue(appearance.settled)
        }

    @Test
    fun aSavedClassicChoiceIsKept() =
        runTest {
            val appearance = Appearance(InMemorySettingsStore(ThemePreset.CLASSIC), this)
            appearance.load()
            runCurrent()

            assertEquals(ThemePreset.CLASSIC, appearance.theme)
            assertTrue(appearance.settled)
        }

    @Test
    fun theSavedThemeIsAppliedOnceRead() =
        runTest {
            val appearance = Appearance(InMemorySettingsStore(ThemePreset.NEON_HOLOGRAM), this)
            appearance.load()
            assertFalse("not read before it runs", appearance.settled)
            runCurrent()

            assertEquals(ThemePreset.NEON_HOLOGRAM, appearance.theme)
            assertTrue(appearance.settled)
        }

    @Test
    fun aFailedReadShowsTheDefaultAndWritesNothing() =
        runTest {
            val store =
                object : SettingsStore by InMemorySettingsStore() {
                    var writes = 0

                    override suspend fun readTheme(): ThemePreset? = throw IOException("unreadable")

                    override suspend fun writeTheme(theme: ThemePreset) {
                        writes++
                    }
                }
            val appearance = Appearance(store, this)
            appearance.load()
            runCurrent()

            assertEquals(ThemePreset.DEFAULT, appearance.theme)
            assertTrue("a failed read ends the splash's wait", appearance.settled)
            assertEquals("the saved choice is never overwritten", 0, store.writes)
        }

    @Test
    fun aStalledReadShowsTheDefaultAndAppliesTheThemeWhenItArrives() =
        runTest {
            val store = ScriptedStore()
            val appearance = Appearance(store, this)
            appearance.load()
            runCurrent()

            assertEquals(ThemePreset.DEFAULT, appearance.theme)
            assertFalse("the splash keeps waiting, up to its limit", appearance.settled)
            assertTrue("nothing is written while waiting", store.writes.isEmpty())

            store.answer.complete(ThemePreset.NEON_HOLOGRAM)
            runCurrent()

            assertEquals(ThemePreset.NEON_HOLOGRAM, appearance.theme)
            assertTrue(appearance.settled)
            assertTrue(store.writes.isEmpty())
        }

    @Test
    fun choosingAppliesAtOnceAndSaves() =
        runTest {
            val store = InMemorySettingsStore()
            val appearance = Appearance(store, this)
            appearance.load()
            runCurrent()

            appearance.choose(ThemePreset.NEON_HOLOGRAM)
            assertEquals(ThemePreset.NEON_HOLOGRAM, appearance.theme)
            runCurrent()

            assertEquals(ThemePreset.NEON_HOLOGRAM, store.readTheme())
        }

    @Test
    fun aChoiceMadeBeforeASlowReadArrivesIsNotUndoneByIt() =
        runTest {
            val store = ScriptedStore()
            val appearance = Appearance(store, this)
            appearance.load()
            runCurrent()

            appearance.choose(ThemePreset.CLASSIC)
            store.answer.complete(ThemePreset.NEON_HOLOGRAM)
            runCurrent()

            assertEquals(ThemePreset.CLASSIC, appearance.theme)
            assertEquals(listOf(ThemePreset.CLASSIC), store.writes)
        }

    @Test
    fun theThemeIsReadOnce() =
        runTest {
            var reads = 0
            val store =
                object : SettingsStore by InMemorySettingsStore() {
                    override suspend fun readTheme(): ThemePreset? {
                        reads++
                        return null
                    }

                    override suspend fun writeTheme(theme: ThemePreset) = Unit
                }
            val appearance = Appearance(store, this)
            appearance.load()
            appearance.load()
            runCurrent()

            assertEquals(1, reads)
        }
}
