package com.raul.lockin.ui.today

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.theme.LockInTheme
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.plan.DailyGoals
import java.time.LocalDate
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TodayContentTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun enableAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()
    }

    @Test
    fun permissionMissingShowsAnHonestCtaWithoutCrashing() {
        var opened = false
        setContent(state(metrics = TodayUiState.MetricsUi.PermissionMissing)) {
            onOpenUsageSettings = { opened = true }
        }

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.today_permission_title))
            .assertIsDisplayed()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.today_permission_action))
            .performClick()

        composeRule.runOnIdle { assertThat(opened).isTrue() }
    }

    @Test
    fun dataShowsTheSixMetricsAndTheirGoals() {
        setContent(state()) {}

        val change = composeRule.activity.getString(R.string.today_metric_change)
        val label = composeRule.activity.getString(R.string.goal_screen)
        val target = composeRule.activity.getString(R.string.today_metric_target, "4 h 30 min")
        composeRule.onNodeWithContentDescription("$label. 2 h. $target. $change")
            .assertIsDisplayed()

        val unlocks = composeRule.activity.getString(R.string.goal_unlocks)
        val unlocksTarget = composeRule.activity.getString(R.string.today_metric_target, "50")
        composeRule.onNodeWithContentDescription("$unlocks. 20. $unlocksTarget. $change")
            .assertIsDisplayed()
    }

    @Test
    fun dataShowsTheLeisureLimitWithoutLimit() {
        val label = composeRule.activity.getString(R.string.goal_leisure)
        val unlimited = composeRule.activity.getString(R.string.settings_leisure_budget_off)
        setContent(state().copy(leisureBudgetMinutes = null)) {}

        val change = composeRule.activity.getString(R.string.today_metric_change)
        composeRule.onNodeWithContentDescription("$label. 1 h. $unlimited. $change").assertIsDisplayed()
    }

    @Test
    fun dataShowsTheLeisureLimitFromSettings() {
        val label = composeRule.activity.getString(R.string.goal_leisure)
        val target = composeRule.activity.getString(R.string.today_metric_target, "4 h")
        setContent(state().copy(leisureBudgetMinutes = 240)) {}

        val change = composeRule.activity.getString(R.string.today_metric_change)
        composeRule.onNodeWithContentDescription("$label. 1 h. $target. $change").assertIsDisplayed()
    }

    @Test
    fun importFailureShowsTheHonestBanner() {
        var retried = false
        setContent(state().copy(importError = true)) {
            onRetryImport = { retried = true }
        }

        composeRule.onNodeWithText(
            composeRule.activity.getString(R.string.today_import_error_synced, "21:00"),
        ).assertIsDisplayed()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.today_retry))
            .performClick()
        composeRule.runOnIdle { assertThat(retried).isTrue() }
    }

    @Test
    fun noDataStateIsExplicit() {
        setContent(state(metrics = TodayUiState.MetricsUi.NoData)) {}

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.today_no_data_title))
            .assertIsDisplayed()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.goal_screen))
            .assertIsDisplayed()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.today_metric_target, "4 h 30 min"))
            .assertIsDisplayed()
        composeRule.onNodeWithText("0 min").assertDoesNotExist()
    }

    @Test
    fun checkInDialogPrefillsTheThreeNumbersAndSaves() {
        var saved: CheckInDraft? = null
        setContent(state(), showCheckIn = true) { onSave = { saved = it } }

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.checkin_title))
            .assertIsDisplayed()
        composeRule.onNodeWithText("120").assertIsDisplayed()

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.checkin_save)).performClick()

        composeRule.runOnIdle {
            assertThat(saved).isNotNull()
            assertThat(saved!!.screenTimeMin).isEqualTo(120)
            assertThat(saved!!.note).isEqualTo("")
        }
    }

    @Test
    fun checkInDialogRejectsAnEmptyNumber() {
        var saved: CheckInDraft? = null
        setContent(state(), showCheckIn = true) { onSave = { saved = it } }

        composeRule.onNodeWithText("120").performTextClearance()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.checkin_save)).performClick()

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.checkin_error_invalid))
            .assertExists()
        composeRule.runOnIdle { assertThat(saved).isNull() }
    }

    @Test
    fun notTodayDismissesWithoutSaving() {
        var dismissed = false
        var saved: CheckInDraft? = null
        setContent(state(), showCheckIn = true) {
            onDismiss = { dismissed = true }
            onSave = { saved = it }
        }

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.checkin_not_today)).performClick()

        composeRule.runOnIdle {
            assertThat(dismissed).isTrue()
            assertThat(saved).isNull()
        }
    }

    @Test
    fun metricsRemainReadableAtTwoHundredPercentFontScale() {
        val base = state()
        composeRule.setContent {
            val current = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = current.density, fontScale = 2f),
            ) {
                LockInTheme(darkTheme = false) {
                    TodayContent(
                        state = base,
                        showCheckIn = false,
                        onShowCheckIn = {},
                        onDismissCheckIn = {},
                        onSaveCheckIn = {},
                        onRetryImport = {},
                        onOpenUsageSettings = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.goal_screen))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun topAppsShowsTitleAndAppsBelowMetrics() {
        setContent(
            state().copy(
                topApps = listOf(
                    AppUsageUi("Instagram", 30),
                    AppUsageUi("Buscador", 11),
                ),
            ),
        ) {}

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.today_top_apps_title))
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Instagram").assertIsDisplayed()
        composeRule.onNodeWithText("30 min").assertIsDisplayed()
        composeRule.onNodeWithText("Buscador").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("11 min").assertIsDisplayed()
    }

    @Test
    fun savedCheckInShowsEditAsSecondaryAction() {
        val state = state().copy(
            checkIn = CheckInDraft(
                date = LocalDate.of(2026, 11, 14),
                screenTimeMin = 90,
                unlocks = 12,
                leisureMin = 30,
                firstHourClean = true,
                nightClean = false,
                screenFreeBlock = true,
                note = "Dormí mejor",
            ),
        )
        setContent(state) {}

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.today_checkin_edit))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun pausedClockShowsRealMetricsAndCheckInIsClickableOnFirstFrame() {
        composeRule.mainClock.autoAdvance = false
        var opened = false
        setContent(state()) { onShowCheckIn = { opened = true } }

        composeRule.onNodeWithText("2 h").assertExists()
        composeRule.onNodeWithText("20").assertExists()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.today_checkin_action))
            .performScrollTo()
            .performClick()
        composeRule.runOnIdle { assertThat(opened).isTrue() }
    }

    @Test
    fun metricChangeAnimatesFromThePreviousValueToTheNewOne() {
        composeRule.mainClock.autoAdvance = false
        val current = mutableStateOf(state())
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                TodayContent(
                    state = current.value,
                    showCheckIn = false,
                    onShowCheckIn = {},
                    onDismissCheckIn = {},
                    onSaveCheckIn = {},
                    onRetryImport = {},
                    onOpenUsageSettings = {},
                )
            }
        }

        composeRule.onNodeWithText("2 h").assertExists()
        val metrics = current.value.metrics as TodayUiState.MetricsUi.Data
        composeRule.runOnUiThread {
            current.value = current.value.copy(metrics = metrics.copy(screenTimeSec = 10_800))
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithText("3 h").assertDoesNotExist()
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.onNodeWithText("3 h").assertExists()
    }

    @Test
    fun tappingAGoalRowOpensItsSheetAndRowsAreButtons() {
        var clicked: MetricKind? = null
        setContent(state()) { onMetricClick = { clicked = it } }

        val label = composeRule.activity.getString(R.string.goal_unlocks)
        val target = composeRule.activity.getString(R.string.today_metric_target, "50")
        val change = composeRule.activity.getString(R.string.today_metric_change)
        val row = composeRule.onNodeWithContentDescription("$label. 20. $target. $change")
        row.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        val bounds = row.getUnclippedBoundsInRoot()
        assertThat(bounds.bottom.value - bounds.top.value).isAtLeast(48f)
        row.performClick()

        composeRule.runOnIdle { assertThat(clicked).isEqualTo(MetricKind.UNLOCKS) }
    }

    @Test
    fun leisureRowOpensItsOwnSheet() {
        var clicked: MetricKind? = null
        setContent(state().copy(leisureBudgetMinutes = 240)) { onMetricClick = { clicked = it } }

        val label = composeRule.activity.getString(R.string.goal_leisure)
        val target = composeRule.activity.getString(R.string.today_metric_target, "4 h")
        val change = composeRule.activity.getString(R.string.today_metric_change)
        composeRule.onNodeWithContentDescription("$label. 1 h. $target. $change").performClick()

        composeRule.runOnIdle { assertThat(clicked).isEqualTo(MetricKind.LEISURE) }
    }

    @Test
    fun withoutGoalsRowsSaySinMetaAndNoOverText() {
        setContent(state().copy(goals = DailyGoals())) {}

        composeRule.onAllNodesWithText(composeRule.activity.getString(R.string.goal_none))
            .assertCountEquals(5)
        composeRule.onNodeWithText("de más", substring = true).assertDoesNotExist()
    }

    @Test
    fun checkInBlockUsesTheChosenBlockDuration() {
        setContent(state().copy(settings = AppSettings(screenFreeBlockMinutes = 30)), showCheckIn = true) {}

        val text = composeRule.activity.getString(R.string.checkin_block, "30 min")
        composeRule.onNodeWithText(text).assertIsDisplayed()
    }

    private class Handlers {
        var onOpenUsageSettings: () -> Unit = {}
        var onShowCheckIn: () -> Unit = {}
        var onDismiss: () -> Unit = {}
        var onSave: (CheckInDraft) -> Unit = {}
        var onRetryImport: () -> Unit = {}
        var onMetricClick: (MetricKind) -> Unit = {}
    }

    private fun setContent(state: TodayUiState, showCheckIn: Boolean = false, configure: Handlers.() -> Unit) {
        val handlers = Handlers().apply(configure)
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                TodayContent(
                    state = state,
                    showCheckIn = showCheckIn,
                    onShowCheckIn = handlers.onShowCheckIn,
                    onDismissCheckIn = handlers.onDismiss,
                    onSaveCheckIn = handlers.onSave,
                    onRetryImport = handlers.onRetryImport,
                    onOpenUsageSettings = handlers.onOpenUsageSettings,
                    onMetricClick = handlers.onMetricClick,
                )
            }
        }
    }

    private fun state(
        metrics: TodayUiState.MetricsUi = TodayUiState.MetricsUi.Data(
            screenTimeSec = 7_200,
            unlocks = 20,
            leisureSec = 3_600,
            firstHourSec = 600,
            preSleepLeisureSec = 300,
            screenFreeBlocks = 1,
        ),
    ): TodayUiState = TodayUiState(
        goals = DailyGoals(
            screenMinutesMax = 270,
            unlocksMax = 50,
            firstHourMinutesMax = 5,
            preSleepMinutesMax = 0,
            blocksMin = 1,
        ),
        metrics = metrics,
        checkIn = null,
        checkInPrefill = CheckInDraft(
            date = LocalDate.of(2026, 11, 14),
            screenTimeMin = 120,
            unlocks = 20,
            leisureMin = 60,
            firstHourClean = true,
            nightClean = true,
            screenFreeBlock = true,
        ),
        lastSyncLabel = "21:00",
        todayLabel = "Sábado 14 nov",
    )
}
