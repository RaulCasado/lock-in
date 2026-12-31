package com.raul.lockin.ui.today

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.theme.LockInTheme
import com.raul.lockin.core.model.metrics.DailyMetrics
import com.raul.lockin.core.model.plan.DailyGoals
import java.time.LocalDate
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GoalSheetContentTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun enableAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()
    }

    @Test
    fun choosingAGoalSavesWithoutClosingAndListoCloses() {
        var called = false
        var chosen: Int? = -1
        var dismissed = false
        setContent(
            MetricKind.UNLOCKS,
            state(goals = DailyGoals(unlocksMax = 40)),
            onGoal = {
                called = true
                chosen = it
            },
            onDismiss = { dismissed = true },
        )

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.goal_unlocks)).assertIsDisplayed()
        composeRule.onNodeWithText("20").performClick()

        composeRule.runOnIdle {
            assertThat(called).isTrue()
            assertThat(chosen).isEqualTo(20)
            assertThat(dismissed).isFalse()
        }

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.goal_done)).performClick()
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertThat(dismissed).isTrue() }
    }

    @Test
    fun sheetShowsAverageOnlyWhenThereAreCompleteDays() {
        setContent(MetricKind.SCREEN, state(week = listOf(DailyMetrics(date = LocalDate.of(2026, 11, 13), screenTimeSec = 9_000))))

        val average = composeRule.activity.getString(R.string.goal_average, "2 h 30 min")
        composeRule.onNodeWithText(average).assertIsDisplayed()
    }

    @Test
    fun sheetHidesAverageWhenThereAreNoCompleteDays() {
        setContent(MetricKind.SCREEN, state(week = listOf(DailyMetrics(date = LocalDate.of(2026, 11, 13)))))

        composeRule.onNodeWithText("Tu media", substring = true).assertDoesNotExist()
    }

    @Test
    fun firstHourAndPreSleepShowTheirCountingSection() {
        var counted: Int? = null
        setContent(
            MetricKind.FIRST_HOUR,
            state(goals = DailyGoals(firstHourMinutesMax = 15)),
            onCounted = { counted = it },
        )

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.goal_counted_first_hour))
            .assertIsDisplayed()
        composeRule.onNodeWithText("1 h").performClick()
        composeRule.runOnIdle { assertThat(counted).isEqualTo(60) }
    }

    @Test
    fun blocksUseAtLeastAndShowTheirCountingSection() {
        var counted: Int? = null
        setContent(
            MetricKind.BLOCKS,
            state(goals = DailyGoals(blocksMin = 2)),
            onCounted = { counted = it },
        )

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.goal_min_label))
            .assertIsDisplayed()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.goal_counted_block))
            .assertIsDisplayed()
        composeRule.onNodeWithText("30 min").performClick()
        composeRule.runOnIdle { assertThat(counted).isEqualTo(30) }
    }

    @Test
    fun preSleepShowsItsOwnCountingText() {
        setContent(MetricKind.PRE_SLEEP, state(goals = DailyGoals(preSleepMinutesMax = 0)))

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.goal_counted_pre_sleep))
            .assertIsDisplayed()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.goal_nothing))
            .assertIsDisplayed()
    }

    private fun setContent(
        kind: MetricKind,
        state: TodayUiState,
        onGoal: (Int?) -> Unit = {},
        onCounted: (Int) -> Unit = {},
        onDismiss: () -> Unit = {},
    ) {
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                GoalSheet(kind, state, onGoal, onCounted, onDismiss)
            }
        }
    }

    private fun state(goals: DailyGoals = DailyGoals(), week: List<DailyMetrics> = emptyList()) = TodayUiState(
        goals = goals,
        weekMetrics = week,
        metrics = TodayUiState.MetricsUi.NoData,
        checkIn = null,
        checkInPrefill = CheckInDraft(
            date = LocalDate.of(2026, 11, 14),
            screenTimeMin = 0,
            unlocks = 0,
            leisureMin = 0,
            firstHourClean = false,
            nightClean = false,
            screenFreeBlock = false,
        ),
        lastSyncLabel = null,
        todayLabel = "Sábado 14 nov",
    )
}
