package com.raul.lockin.ui.progress

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.theme.LockInTheme
import com.raul.lockin.core.platform.setup.UsageAccessStatus
import com.raul.lockin.ui.assertPressedAreasClearTheirText
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProgressContentTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun enableAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()
    }

    @Test
    fun chartHasTextSummaryAndBaseline() {
        setContent(state()) {}

        composeRule.onNodeWithContentDescription(
            composeRule.activity.getString(R.string.progress_chart_summary, ""),
            substring = true,
        ).assertExists()
        composeRule.onAllNodesWithText(
            composeRule.activity.getString(R.string.progress_baseline_label, "5 h"),
            substring = true,
        ).onFirst().assertExists()
        composeRule.onAllNodesWithContentDescription("L, 4 h").onFirst().assertExists()
    }

    @Test
    fun withoutBaselineThereIsNoLineLabelOrComparisonAndBarsStillShow() {
        setContent(state().copy(baselineScreenMin = null, baselineLeisureMin = null)) {}

        composeRule.onAllNodesWithText("Al empezar", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("que al empezar", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("L, 4 h").onFirst().assertExists()
    }

    @Test
    fun tappingABarShowsItsValue() {
        setContent(state()) {}

        composeRule.onNodeWithContentDescription("L, 4 h").performClick()
        composeRule.onNodeWithText("L 14 nov: 4 h").assertExists()
    }

    @Test
    fun pausedClockStillLetsYouTapABarAndShowsItsValue() {
        composeRule.mainClock.autoAdvance = false
        setContent(state()) {}

        composeRule.onNodeWithContentDescription("L, 4 h").performClick()
        composeRule.mainClock.advanceTimeBy(100)
        composeRule.onNodeWithText("L 14 nov: 4 h").assertExists()
    }

    @Test
    fun barsDoNotRestartTheirGrowthOnRecomposition() {
        composeRule.mainClock.autoAdvance = false
        val state = mutableStateOf(state())
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                ProgressContent(
                    state = state.value,
                    showReviewDialog = false,
                    onShowReview = {},
                    onDismissReview = {},
                    onSaveReview = { _, _, _ -> },
                    onOpenUsageSettings = {},
                )
            }
        }

        composeRule.mainClock.advanceTimeBy(600)
        val grown = composeRule.onNodeWithTag("bar_L", useUnmergedTree = true).getUnclippedBoundsInRoot()
        composeRule.runOnUiThread { state.value = state.value.copy(averageScreenMin = 241) }
        composeRule.mainClock.advanceTimeByFrame()
        val after = composeRule.onNodeWithTag("bar_L", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertThat(after).isEqualTo(grown)
    }

    @Test
    fun missingDaysShowsALine() {
        setContent(state(daysWithData = 5)) {}

        val missing = composeRule.activity.resources.getQuantityString(R.plurals.progress_missing_days, 2, 2)
        composeRule.onNodeWithTag("progress_list").performScrollToNode(hasText(missing))
        composeRule.onNodeWithText(missing).assertIsDisplayed()
    }

    @Test
    fun baselineLabelDoesNotCoverBarsWhenBaselineIsAboveThem() {
        assertBaselineLabelClearOfBars(state(), baselineDuration = "5 h")
    }

    @Test
    fun baselineLabelDoesNotCoverBarsWhenBaselineIsBelowThem() {
        assertBaselineLabelClearOfBars(state().copy(baselineScreenMin = 60), baselineDuration = "1 h")
    }

    private fun assertBaselineLabelClearOfBars(state: ProgressUiState, baselineDuration: String) {
        setContent(state) {}
        val label = composeRule.onNodeWithText(
            composeRule.activity.getString(R.string.progress_baseline_label, baselineDuration),
        ).getUnclippedBoundsInRoot()
        assertThat(label.top.value).isAtLeast(0f)
        listOf("L", "M", "X", "J", "V", "S", "D").forEach { weekday ->
            val bar = composeRule.onNodeWithContentDescription("$weekday, 4 h").getUnclippedBoundsInRoot()
            assertThat(label.top.value).isAtLeast(bar.bottom.value)
        }
    }

    @Test
    fun deniedAccessShowsThePermissionCard() {
        var opened = false
        setContent(state().copy(access = UsageAccessStatus.DENIED)) {
            onOpenUsageSettings = { opened = true }
        }

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.today_permission_title))
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.today_permission_action))
            .performClick()
        composeRule.runOnIdle { assertThat(opened).isTrue() }
    }

    @Test
    fun reviewDialogRejectsBlankFields() {
        setContent(state().copy(latestReview = null), showReview = true) {}

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.progress_review_save))
            .performClick()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.progress_review_invalid))
            .assertExists()
    }

    @Test
    fun reviewDialogSavesExistingValues() {
        var saved: Triple<String, String, String>? = null
        setContent(state(), showReview = true) {
            onSaveReview = { a, b, c -> saved = Triple(a, b, c) }
        }

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.progress_review_save))
            .performClick()

        composeRule.runOnIdle {
            assertThat(saved).isNotNull()
            assertThat(saved!!.first).isEqualTo("Dormí mejor")
        }
    }

    @Test
    fun progressRemainsReadableAtTwoHundredPercentFontScale() {
        val base = state()
        composeRule.setContent {
            val current = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(current.density, fontScale = 2f)) {
                LockInTheme(darkTheme = false) {
                    ProgressContent(
                        state = base,
                        showReviewDialog = false,
                        onShowReview = {},
                        onDismissReview = {},
                        onSaveReview = { _, _, _ -> },
                        onOpenUsageSettings = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.progress_title))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun savedReviewIsOnTheScreenWithoutTapping() {
        setContent(state()) {}

        listOf(
            "Dormí mejor",
            "Scroll a las 22:00",
            "Móvil fuera de la cama",
        ).forEach(::assertVisibleInTheList)
    }

    @Test
    fun missingReviewSaysSoInsteadOfLeavingAGap() {
        var opened = false
        setContent(state().copy(latestReview = null)) {
            onShowReview = { opened = true }
        }

        assertVisibleInTheList(composeRule.activity.getString(R.string.progress_review_empty))
        val action = composeRule.activity.getString(R.string.progress_review_action)
        assertVisibleInTheList(action)
        composeRule.assertPressedAreasClearTheirText()
        composeRule.onNodeWithText(action).performClick()
        composeRule.runOnIdle { assertThat(opened).isTrue() }
    }

    private fun assertVisibleInTheList(text: String) {
        composeRule.onNodeWithTag("progress_list").performScrollToNode(hasText(text))
        composeRule.onNodeWithText(text).assertIsDisplayed()
    }

    private class Handlers {
        var onShowReview: () -> Unit = {}
        var onOpenUsageSettings: () -> Unit = {}
        var onSaveReview: (String, String, String) -> Unit = { _, _, _ -> }
    }

    private fun setContent(state: ProgressUiState, showReview: Boolean = false, configure: Handlers.() -> Unit) {
        val handlers = Handlers().apply(configure)
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                ProgressContent(
                    state = state,
                    showReviewDialog = showReview,
                    onShowReview = handlers.onShowReview,
                    onDismissReview = {},
                    onSaveReview = handlers.onSaveReview,
                    onOpenUsageSettings = handlers.onOpenUsageSettings,
                )
            }
        }
    }

    private fun state(daysWithData: Int = 7): ProgressUiState {
        val weekdays = listOf("L", "M", "X", "J", "V", "S", "D")
        val days = (0..6).map { index ->
            ProgressDayUi(
                dateLabel = "14 nov",
                weekdayLabel = weekdays[index],
                screenTimeSec = if (index < daysWithData) 14_400 else 0,
                hasData = index < daysWithData,
                isToday = index == 6,
            )
        }
        return ProgressUiState(
            days = days,
            averageScreenMin = 240,
            baselineScreenMin = 300,
            averageLeisureMin = 90,
            baselineLeisureMin = 180,
            daysWithData = daysWithData,
            access = UsageAccessStatus.GRANTED,
            latestReview = WeeklyReviewUi(
                achievement = "Dormí mejor",
                pattern = "Scroll a las 22:00",
                experiment = "Móvil fuera de la cama",
            ),
            reviewWeekLabel = "9 nov – 14 nov",
            pauseOutcomes = PauseOutcomesUi(
                pauses = 2,
                closed = 1,
                left = 1,
                reopenedSoon = 1,
                apps = listOf(PauseAppOutcomeUi("YouTube", 2, 1)),
            ),
        )
    }
}
