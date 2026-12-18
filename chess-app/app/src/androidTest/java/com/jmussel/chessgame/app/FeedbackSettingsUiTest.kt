package com.jmussel.chessgame.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.jmussel.chessgame.navigation.AppNavigation
import com.jmussel.chessgame.navigation.Destination
import com.jmussel.chessgame.ui.board.keepScreenOn
import com.jmussel.chessgame.ui.settings.FeedbackChoices
import com.jmussel.chessgame.ui.settings.SettingsSections
import com.jmussel.chessgame.ui.theme.ChessGameTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Settings' Feedback section (`M23.7`): Sound and Haptics are separate switches, both on by
 * default, each turned on its own, and Haptics is disabled with an explanation on a device that
 * cannot vibrate. Settings needs no server, so it is drawn from the startup screen too. Not run
 * by CI: see `docs/DEVELOPMENT.md`.
 */
class FeedbackSettingsUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun keepTheScreenOn() = keepScreenOn(composeRule.activity)

    private fun switch(label: String) = composeRule.onNodeWithTag(SettingsSections.switchTag(label)).performScrollTo()

    @Test
    fun bothSwitchesAreOnByDefaultAndTurnIndependently() {
        var choices by mutableStateOf(FeedbackChoices())
        composeRule.setContent {
            ChessGameTheme {
                ChessApp(
                    navigation = AppNavigation().open(Destination.Settings),
                    feedback = choices,
                    onTurnSound = { choices = choices.copy(sound = it) },
                    onTurnHaptics = { choices = choices.copy(haptics = it) },
                )
            }
        }

        switch(SettingsSections.SOUND).assertIsOn()
        switch(SettingsSections.HAPTICS).assertIsOn()

        switch(SettingsSections.SOUND).performClick()
        switch(SettingsSections.SOUND).assertIsOff()
        switch(SettingsSections.HAPTICS).assertIsOn()

        switch(SettingsSections.HAPTICS).performClick()
        switch(SettingsSections.SOUND).performClick()
        switch(SettingsSections.SOUND).assertIsOn()
        switch(SettingsSections.HAPTICS).assertIsOff()
    }

    @Test
    fun withoutAVibratorHapticsIsDisabledAndSaysWhy() {
        composeRule.setContent {
            ChessGameTheme {
                ChessApp(navigation = AppNavigation().open(Destination.Settings), feedback = FeedbackChoices(canVibrate = false))
            }
        }

        switch(SettingsSections.HAPTICS).assertIsNotEnabled().assertIsOff()
        composeRule.onNodeWithText(SettingsSections.NO_VIBRATOR).assertExists()
        switch(SettingsSections.SOUND).assertIsEnabled().assertIsOn()
    }
}
