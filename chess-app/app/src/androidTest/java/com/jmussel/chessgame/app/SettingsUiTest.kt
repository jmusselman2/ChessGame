package com.jmussel.chessgame.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.jmussel.chessgame.navigation.AppNavigation
import com.jmussel.chessgame.navigation.Destination
import com.jmussel.chessgame.ui.board.keepScreenOn
import com.jmussel.chessgame.ui.settings.SettingsSections
import com.jmussel.chessgame.ui.theme.ChessGameTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Settings' foundation (`M23.5`, checkpoint 1): its two entry points, the one place that
 * must not offer it, and its sections in order. Where Back leads is the view model's, and
 * is tested on the JVM in `ChessAppTest`. Not run by CI: see `docs/DEVELOPMENT.md`.
 */
class SettingsUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun keepTheScreenOn() = keepScreenOn(composeRule.activity)

    private val dashboard = AppNavigation(listOf(Destination.Dashboard))

    @Test
    fun tappingTheUsernameOnTheDashboardOpensSettings() {
        val opened = mutableListOf<Destination>()
        show { ChessApp(navigation = dashboard, username = "Jordan", onOpen = { opened += it }) }

        composeRule.onNodeWithText("Jordan").assertIsDisplayed().performClick()

        composeRule.runOnIdle { assertEquals(listOf<Destination>(Destination.Settings), opened) }
    }

    @Test
    fun theStartupScreenOffersSettingsWhileStartingWakingAndAfterAFailure() {
        val states =
            listOf(
                StartupState.Loading,
                StartupState.Waking(failures = 1, elapsedMillis = 1_000),
                StartupState.Failed(message = "Cannot reach the server.", canRetry = true),
                StartupState.Failed(message = "This build has no Supabase key.", canRetry = false),
            )
        var state by mutableStateOf(states.first())
        val opened = mutableListOf<Destination>()
        show { ChessApp(navigation = AppNavigation(), startup = state, onOpen = { opened += it }) }

        states.forEach { startup ->
            composeRule.runOnIdle { state = startup }
            composeRule.onNodeWithText(SettingsSections.TITLE).assertIsDisplayed().performClick()
        }

        composeRule.runOnIdle { assertEquals(List(states.size) { Destination.Settings }, opened) }
    }

    @Test
    fun usernameOnboardingOffersNoSettings() {
        show { ChessApp(navigation = AppNavigation(listOf(Destination.UsernameOnboarding)), username = null) }

        composeRule.onNodeWithText(SettingsSections.TITLE).assertDoesNotExist()
    }

    @Test
    fun settingsHasAppearanceThenFeedbackAndNothingUnfinished() {
        show { ChessApp(navigation = dashboard.open(Destination.Settings), username = "Jordan") }

        composeRule.onNodeWithText(SettingsSections.TITLE).assertIsDisplayed()
        val appearance = composeRule.onNodeWithText(SettingsSections.APPEARANCE).assertIsDisplayed()
        // Below the preview and the options, so it may need scrolling to (`M23.22`).
        val feedback = composeRule.onNodeWithText(SettingsSections.FEEDBACK).performScrollTo().assertIsDisplayed()
        assertTrue(
            "Appearance comes before Feedback",
            appearance.fetchSemanticsNode().boundsInRoot.top < feedback.fetchSemanticsNode().boundsInRoot.top,
        )
        listOf(SettingsSections.TITLE, SettingsSections.APPEARANCE, SettingsSections.FEEDBACK).forEach { heading ->
            composeRule
                .onNodeWithText(heading)
                .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        }

        // Back, and nothing else to tap: no placeholder and no disabled control.
        composeRule.onNodeWithText("Back").assertIsDisplayed()
        composeRule.onNodeWithText("coming soon", substring = true, ignoreCase = true).assertDoesNotExist()
        composeRule.onAllNodes(isNotEnabled()).assertCountEquals(0)
        // The username belongs to the dashboard's row, not this one.
        composeRule.onNodeWithText("Jordan").assertDoesNotExist()
    }

    @Test
    fun aLongUsernameStaysOnOneLineAndLeavesTheNavigationInPlace() {
        val name = "Bartholomew_the_Unreasonably_Long_Named_Chess_Enthusiast"
        show {
            ChessApp(
                navigation = dashboard,
                username = name,
                modifier = Modifier.width(360.dp),
            )
        }

        listOf("Friends", "History", "Local game", "Play the computer").forEach { entry ->
            composeRule.onNodeWithText(entry).assertIsDisplayed()
        }
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule
            .onNodeWithText(name, useUnmergedTree = true)
            .fetchSemanticsNode()
            .config
            .getOrNull(SemanticsActions.GetTextLayoutResult)
            ?.action
            ?.invoke(layouts)
        assertEquals("the name is one line", 1, layouts.single().lineCount)
    }

    private fun show(content: @Composable () -> Unit) {
        composeRule.setContent { ChessGameTheme { content() } }
    }
}
