package com.raul.lockin.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.theme.LockInTheme
import com.raul.lockin.core.model.config.Preset
import com.raul.lockin.core.model.config.ThemeMode
import com.raul.lockin.core.model.messages.MessageTone
import com.raul.lockin.core.model.plan.DailyGoals
import com.raul.lockin.core.platform.apps.InstalledApp
import com.raul.lockin.core.platform.setup.UsageAccessStatus
import com.raul.lockin.ui.assertPressedAreasClearTheirText
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsHomeContentTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun enableAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()
    }

    @Test
    fun pressedRowsReachTheScreenEdgesAndClearTheirText() {
        var opened: SettingsSection? = null
        setContent(settingsState()) { onOpen = { opened = it } }

        val screen = composeRule.onRoot().getUnclippedBoundsInRoot()
        val row = composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_permissions_title))
        val bounds = row.getUnclippedBoundsInRoot()
        assertThat(bounds.left).isEqualTo(screen.left)
        assertThat(bounds.right).isEqualTo(screen.right)
        composeRule.assertPressedAreasClearTheirText()
        row.performTouchInput { click(centerRight - Offset(1f, 0f)) }
        composeRule.runOnIdle { assertThat(opened).isEqualTo(SettingsSection.PERMISSIONS) }
    }

    @Test
    fun usagePermissionNoticeLeadsToPermissions() {
        var opened: SettingsSection? = null
        setContent(settingsState(setup = grantedSetup().copy(usageAccess = UsageAccessStatus.DENIED))) {
            onOpen = { opened = it }
        }

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_permissions_review))
            .performClick()
        composeRule.runOnIdle { assertThat(opened).isEqualTo(SettingsSection.PERMISSIONS) }
    }

    @Test
    fun corruptionIsVisibleAndDismissible() {
        var dismissed = false
        setContent(settingsState().copy(corruption = true)) { onDismissCorruption = { dismissed = true } }

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_corruption_title))
            .assertIsDisplayed()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_corruption_dismiss))
            .performClick()
        composeRule.runOnIdle { assertThat(dismissed).isTrue() }
    }

    @Test
    fun mainListShowsCurrentValues() {
        setContent(
            state = settingsState(
                themeMode = ThemeMode.DARK,
                leisureBudgetMinutes = 180,
                preset = Preset.STRICT,
            ),
            appPickerState = AppPickerState(
                active = listOf(
                    InstalledApp("com.a", "A"),
                    InstalledApp("com.b", "B"),
                    InstalledApp("com.c", "C"),
                    InstalledApp("com.d", "D"),
                    InstalledApp("com.e", "E"),
                ),
                activeCount = 5,
            ),
            messagesState = MessagesUiState(tone = MessageTone.DIRECT),
        )

        val activity = composeRule.activity
        composeRule.onNodeWithText(activity.resources.getQuantityString(R.plurals.settings_apps_active_count, 5, 5))
            .assertIsDisplayed()
        composeRule.onNodeWithText(activity.getString(R.string.settings_leisure_budget_hours, 3))
            .assertIsDisplayed()
        composeRule.onNodeWithText(activity.getString(R.string.tone_direct)).assertIsDisplayed()
        composeRule.onNodeWithText(activity.getString(R.string.preset_strict)).assertIsDisplayed()
        composeRule.onNodeWithText(activity.getString(R.string.settings_theme_dark))
            .assertIsDisplayed()
        composeRule.onNodeWithText(activity.getString(R.string.settings_permissions_ok))
            .assertIsDisplayed()
    }

    @Test
    fun settingsRemainReadableAtTwoHundredPercentFontScale() {
        val base = settingsState()
        composeRule.setContent {
            val current = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(current.density, fontScale = 2f)) {
                LockInTheme(darkTheme = false) {
                    SettingsHomeContent(
                        state = base,
                        appPickerState = AppPickerState(),
                        messagesState = MessagesUiState(),
                        onOpen = {},
                        onDismissCorruption = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_title))
            .assertIsDisplayed()
    }

    @Test
    fun securePermissionMissingAlwaysWarns() {
        val setup = grantedSetup(writeSecureSettingsGranted = false)
        setContent(settingsState(setup = setup))

        val warning = composeRule.activity.getString(
            R.string.settings_permissions_notice_one,
            composeRule.activity.getString(R.string.settings_permission_secure),
        )
        composeRule.onNodeWithText(warning).assertIsDisplayed()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_permissions_ok)).assertDoesNotExist()
    }

    @Test
    fun permissionNoticeAppearsOnTheFirstFrameAndIsClickableOnceItSettles() {
        composeRule.mainClock.autoAdvance = false
        val setup = grantedSetup(writeSecureSettingsGranted = false)
        var reviewed = false
        setContent(settingsState(setup = setup)) { onOpen = { reviewed = true } }
        val warning = composeRule.activity.getString(
            R.string.settings_permissions_notice_one,
            composeRule.activity.getString(R.string.settings_permission_secure),
        )

        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithText(warning).assertExists()
        composeRule.mainClock.advanceTimeBy(300)
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_permissions_review))
            .performClick()
        composeRule.runOnIdle { assertThat(reviewed).isTrue() }
    }

    @Test
    fun goalsRowShowsCountAfterLeisureAndOpensGoals() {
        var opened: SettingsSection? = null
        setContent(
            settingsState(goals = DailyGoals(unlocksMax = 60, blocksMin = 2)),
        ) { onOpen = { opened = it } }

        val goals = composeRule.activity.getString(R.string.settings_goals)
        val goalsNode = composeRule.onNodeWithText(goals)
        goalsNode.assertIsDisplayed()
        val leisure = composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_leisure_budget))
        assertThat(goalsNode.getUnclippedBoundsInRoot().top).isGreaterThan(leisure.getUnclippedBoundsInRoot().top)
        composeRule.onNodeWithText(
            composeRule.activity.resources.getQuantityString(R.plurals.settings_goals_count, 2, 2),
        ).assertIsDisplayed()
        goalsNode.performClick()
        composeRule.runOnIdle { assertThat(opened).isEqualTo(SettingsSection.GOALS) }
    }

    @Test
    fun goalsRowSaysNingunaWithoutGoals() {
        setContent(settingsState(goals = DailyGoals()))

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_goals_none))
            .assertIsDisplayed()
    }

    @Test
    fun goalsRowSays1PuestaWithOneGoal() {
        setContent(settingsState(goals = DailyGoals(unlocksMax = 60)))

        composeRule.onNodeWithText(
            composeRule.activity.resources.getQuantityString(R.plurals.settings_goals_count, 1, 1),
        ).assertIsDisplayed()
    }

    @Test
    fun openingHUsesSection() {
        var opened: SettingsSection? = null
        setContent(settingsState()) { onOpen = { opened = it } }

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_theme_title)).performClick()
        composeRule.runOnIdle { assertThat(opened).isEqualTo(SettingsSection.THEME) }
    }

    private class Handlers {
        var onOpen: (SettingsSection) -> Unit = {}
        var onDismissCorruption: () -> Unit = {}
    }

    private fun setContent(
        state: SettingsUiState,
        appPickerState: AppPickerState = AppPickerState(),
        messagesState: MessagesUiState = MessagesUiState(),
        configure: Handlers.() -> Unit = {},
    ) {
        val handlers = Handlers().apply(configure)
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                SettingsHomeContent(
                    state = state,
                    appPickerState = appPickerState,
                    messagesState = messagesState,
                    onOpen = handlers.onOpen,
                    onDismissCorruption = handlers.onDismissCorruption,
                )
            }
        }
    }
}
