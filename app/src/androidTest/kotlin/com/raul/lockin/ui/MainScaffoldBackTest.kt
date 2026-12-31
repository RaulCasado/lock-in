package com.raul.lockin.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.theme.LockInTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainScaffoldBackTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun enableAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()
    }

    @Test
    fun backFromProgressReturnsToToday() {
        composeRule.setContent {
            var selected by remember { mutableStateOf(MainTab.PROGRESS) }
            LockInTheme {
                MainScaffoldContent(
                    selectedTab = selected,
                    onTabSelected = { selected = it },
                    content = { tab, modifier -> Text(text = tab.name, modifier = modifier) },
                )
            }
        }

        composeRule.onNodeWithText(MainTab.PROGRESS.name).assertIsDisplayed()

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText(MainTab.TODAY.name).assertIsDisplayed()
    }

    @Test
    fun backFromSettingsReturnsToToday() {
        composeRule.setContent {
            var selected by remember { mutableStateOf(MainTab.SETTINGS) }
            LockInTheme {
                MainScaffoldContent(
                    selectedTab = selected,
                    onTabSelected = { selected = it },
                    content = { tab, modifier -> Text(text = tab.name, modifier = modifier) },
                )
            }
        }

        composeRule.onNodeWithText(MainTab.SETTINGS.name).assertIsDisplayed()

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText(MainTab.TODAY.name).assertIsDisplayed()
    }

    @Test
    fun tabContentIsClickableOnTheFirstFrameWithClockPaused() {
        composeRule.mainClock.autoAdvance = false
        var clicked: MainTab? = null
        composeRule.setContent {
            var selected by remember { mutableStateOf(MainTab.TODAY) }
            LockInTheme {
                MainScaffoldContent(
                    selectedTab = selected,
                    onTabSelected = { selected = it },
                    content = { tab, modifier ->
                        Text(
                            text = tab.name,
                            modifier = modifier.clickable { clicked = tab },
                        )
                    },
                )
            }
        }

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.tab_progress)).performClick()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithText(MainTab.PROGRESS.name).performClick()
        composeRule.runOnIdle { assertThat(clicked).isEqualTo(MainTab.PROGRESS) }
    }

    @Test
    fun selectingATabChangesTheContent() {
        composeRule.setContent {
            var selected by remember { mutableStateOf(MainTab.TODAY) }
            LockInTheme {
                MainScaffoldContent(
                    selectedTab = selected,
                    onTabSelected = { selected = it },
                    content = { tab, modifier -> Text(text = tab.name, modifier = modifier) },
                )
            }
        }

        composeRule.onNodeWithText(
            composeRule.activity.getString(R.string.tab_progress),
        ).performClick()

        composeRule.onNodeWithText(MainTab.PROGRESS.name).assertIsDisplayed()
    }
}
