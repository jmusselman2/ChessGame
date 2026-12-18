package com.jmussel.chessgame.settings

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
 * The Sound and Haptics switches (`M23.7`, `D109`): both on by default, independent, kept in the
 * settings store, and never overwritten by a failed or late read.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FeedbackSettingsTest {
    @Test
    fun bothAreOnByDefault() =
        runTest {
            val settings = FeedbackSettings(InMemorySettingsStore(), this)
            settings.load()
            runCurrent()

            assertTrue(settings.sound)
            assertTrue(settings.haptics)
        }

    @Test
    fun theSavedSwitchesAreRestored() =
        runTest {
            val settings = FeedbackSettings(InMemorySettingsStore(switches = FeedbackSwitches(sound = false, haptics = true)), this)
            settings.load()
            runCurrent()

            assertFalse(settings.sound)
            assertTrue(settings.haptics)
        }

    @Test
    fun eachSwitchIsIndependentAndSaved() =
        runTest {
            val store = InMemorySettingsStore()
            val settings = FeedbackSettings(store, this)
            settings.load()
            runCurrent()

            settings.turnHaptics(false)
            runCurrent()
            assertTrue(settings.sound)
            assertFalse(settings.haptics)
            assertEquals(FeedbackSwitches(sound = true, haptics = false), store.readSwitches())

            settings.turnSound(false)
            settings.turnHaptics(true)
            runCurrent()
            assertEquals(FeedbackSwitches(sound = false, haptics = true), store.readSwitches())
        }

    @Test
    fun aFailedReadLeavesBothOnAndWritesNothing() =
        runTest {
            var writes = 0
            val store =
                object : SettingsStore by InMemorySettingsStore() {
                    override suspend fun readSwitches(): FeedbackSwitches = throw IOException("unreadable")

                    override suspend fun writeSound(on: Boolean) {
                        writes++
                    }

                    override suspend fun writeHaptics(on: Boolean) {
                        writes++
                    }
                }
            val settings = FeedbackSettings(store, this)
            settings.load()
            runCurrent()

            assertTrue(settings.sound)
            assertTrue(settings.haptics)
            assertEquals(0, writes)
        }

    @Test
    fun aSwitchTurnedBeforeASlowReadArrivesIsNotUndoneByIt() =
        runTest {
            val answer = CompletableDeferred<FeedbackSwitches>()
            val store =
                object : SettingsStore by InMemorySettingsStore() {
                    override suspend fun readSwitches(): FeedbackSwitches = answer.await()
                }
            val settings = FeedbackSettings(store, this)
            settings.load()
            runCurrent()

            settings.turnSound(false)
            answer.complete(FeedbackSwitches(sound = true, haptics = false))
            runCurrent()

            assertFalse("the player's choice stands", settings.sound)
            assertFalse("the other switch takes the saved value", settings.haptics)
        }
}
