package com.raul.lockin.ui.today

import android.content.res.Resources
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.components.LockInTextButton
import com.raul.lockin.core.designsystem.motion.Motion
import com.raul.lockin.core.model.metrics.DailyMetrics
import com.raul.lockin.core.model.plan.DailyGoals
import com.raul.lockin.ui.common.ChoiceChips
import com.raul.lockin.ui.common.durationLabel
import com.raul.lockin.ui.common.durationText
import com.raul.lockin.ui.settings.SettingsSheet
import kotlin.math.roundToInt

private typealias Days = List<DailyMetrics>

enum class MetricKind(
    val labelRes: Int,
    val options: List<Int?> = emptyList(),
    val avg: (Days) -> Double = { 0.0 },
) {
    SCREEN(R.string.goal_screen, listOf(null, 120, 180, 240, 300, 360), { d -> d.sumOf { it.screenTimeSec } / 60.0 }),
    UNLOCKS(R.string.goal_unlocks, listOf(null, 20, 40, 60, 80, 100), { d -> d.sumOf { it.unlocks }.toDouble() }),
    FIRST_HOUR(R.string.goal_first_hour, listOf(null, 0, 5, 10, 15, 30), { d -> d.sumOf { it.firstHourSec } / 60.0 }),
    PRE_SLEEP(R.string.goal_pre_sleep, listOf(null, 0, 5, 10, 15, 30), { d -> d.sumOf { it.preSleepLeisureSec } / 60.0 }),
    BLOCKS(R.string.goal_blocks, listOf(null, 1, 2, 3, 4), { d -> d.sumOf { it.screenFreeBlocks }.toDouble() }),
    LEISURE(R.string.goal_leisure),
}

internal data class MetricCalc(
    val value: Double,
    val goal: Double,
    val excess: Double,
    val progress: Float,
)

internal fun metricCalc(value: Double, goal: Double, minimumGoal: Boolean = false): MetricCalc {
    val excess = if (minimumGoal) goal - value else value - goal
    val progress = when {
        goal <= 0.0 -> if (!minimumGoal && value > 0.0) 1f else 0f
        else -> (value / goal).toFloat().coerceIn(0f, 1f)
    }
    return MetricCalc(value, goal, excess.coerceAtLeast(0.0), progress)
}

internal data class MetricRowUi(
    val kind: MetricKind,
    val calc: MetricCalc,
    val value: String?,
    val target: String,
    val status: String? = null,
    val hasGoal: Boolean = true,
)

@Composable
internal fun TodayMetrics(
    data: TodayUiState.MetricsUi.Data?,
    goals: DailyGoals,
    leisureBudget: Int?,
    modifier: Modifier = Modifier,
    showLeisure: Boolean = true,
    onMetricClick: (MetricKind) -> Unit = {},
) {
    val rows = LocalResources.current.metricRows(data, goals, leisureBudget, showLeisure)
    Column(modifier = modifier.fillMaxWidth()) {
        rows.forEach { row -> MetricRow(row, onClick = { onMetricClick(row.kind) }) }
    }
}

internal fun Resources.metricRows(
    data: TodayUiState.MetricsUi.Data?,
    goals: DailyGoals,
    leisureBudget: Int?,
    showLeisure: Boolean = true,
): List<MetricRowUi> = listOfNotNull(
    durationRow(MetricKind.SCREEN, data?.screenTimeSec, goals.screenMinutesMax),
    durationRow(MetricKind.LEISURE, data?.leisureSec, leisureBudget).takeIf { showLeisure },
    unlocksRow(data?.unlocks, goals.unlocksMax),
    durationRow(MetricKind.FIRST_HOUR, data?.firstHourSec, goals.firstHourMinutesMax),
    durationRow(MetricKind.PRE_SLEEP, data?.preSleepLeisureSec, goals.preSleepMinutesMax),
    blocksRow(data?.screenFreeBlocks, goals.blocksMin),
)

private fun missingRow(kind: MetricKind, goal: Double, target: String): MetricRowUi =
    MetricRowUi(kind = kind, calc = MetricCalc(0.0, goal, 0.0, 0f), value = null, target = target)

private fun Resources.noGoalTarget(kind: MetricKind): String =
    getString(if (kind == MetricKind.LEISURE) R.string.settings_leisure_budget_off else R.string.goal_none)

private fun Resources.noGoalRow(kind: MetricKind, value: String?, numeric: Double) =
    MetricRowUi(kind, MetricCalc(numeric, 0.0, 0.0, 0f), value, noGoalTarget(kind), hasGoal = false)

private fun Resources.durationRow(kind: MetricKind, seconds: Long?, goal: Int?): MetricRowUi {
    if (goal == null) {
        val minutes = (seconds ?: 0) / 60
        return noGoalRow(kind, seconds?.let { durationText(minutes.toInt()) }, minutes.toDouble())
    }
    val target = maxTarget(goal, durationText(goal))
    if (seconds == null) return missingRow(kind, goal.toDouble(), target)
    val minutes = (seconds / 60).toInt()
    val calc = metricCalc(minutes.toDouble(), goal.toDouble())
    return MetricRowUi(
        kind = kind,
        calc = calc,
        value = durationText(minutes),
        target = target,
        status = if (minutes > goal) getString(R.string.today_metric_over, durationText(minutes - goal)) else null,
    )
}

private fun Resources.unlocksRow(unlocks: Int?, goal: Int?): MetricRowUi {
    if (goal == null) return noGoalRow(MetricKind.UNLOCKS, unlocks?.toString(), (unlocks ?: 0).toDouble())
    val target = maxTarget(goal, "$goal")
    if (unlocks == null) return missingRow(MetricKind.UNLOCKS, goal.toDouble(), target)
    val calc = metricCalc(unlocks.toDouble(), goal.toDouble())
    return MetricRowUi(
        kind = MetricKind.UNLOCKS,
        calc = calc,
        value = "$unlocks",
        target = target,
        status = if (calc.excess > 0.0) getString(R.string.today_metric_over, "${calc.excess.toInt()}") else null,
    )
}

private fun Resources.maxTarget(goal: Int, text: String): String =
    if (goal == 0) getString(R.string.today_metric_target_none) else getString(R.string.today_metric_target, text)

private fun Resources.blocksRow(blocks: Int?, goal: Int?): MetricRowUi {
    val target = when {
        goal == null -> noGoalTarget(MetricKind.BLOCKS)
        goal == 0 -> getString(R.string.today_metric_target_none)
        else -> getString(R.string.today_metric_blocks_day, goal)
    }
    if (blocks == null) return missingRow(MetricKind.BLOCKS, (goal ?: 0).toDouble(), target).copy(hasGoal = goal != null)
    val calc = metricCalc(blocks.toDouble(), (goal ?: 0).toDouble(), minimumGoal = true)
    return MetricRowUi(
        kind = MetricKind.BLOCKS,
        calc = calc,
        value = getQuantityString(R.plurals.today_blocks_count, blocks, blocks),
        target = target,
        hasGoal = goal != null,
    )
}

@Composable
private fun MetricRow(row: MetricRowUi, onClick: () -> Unit) {
    val label = stringResource(row.kind.labelRes)
    val description = listOfNotNull(
        label,
        row.value,
        row.target,
        row.status,
        stringResource(R.string.today_metric_change),
    ).joinToString(". ")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TodayText(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (row.value == null) {
                TodayText(NO_VALUE, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.End)
            } else {
                AnimatedMetricValue(row)
            }
        }
        TodayText(row.target, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        row.status?.let { status ->
            TodayText(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        if (row.hasGoal) MetricBar(progress = row.calc.progress)
    }
}

@Composable
private fun AnimatedMetricValue(row: MetricRowUi) {
    val target = row.calc.value.toFloat()
    val current = remember { Animatable(target) }
    LaunchedEffect(target) {
        if (current.value != target) current.animateTo(target, Motion.change())
    }
    val resources = LocalResources.current
    val text = when (row.kind) {
        MetricKind.SCREEN, MetricKind.LEISURE, MetricKind.FIRST_HOUR, MetricKind.PRE_SLEEP ->
            resources.durationText(current.value.toInt())

        MetricKind.UNLOCKS -> current.value.roundToInt().toString()

        MetricKind.BLOCKS -> {
            val count = current.value.roundToInt()
            resources.getQuantityString(R.plurals.today_blocks_count, count, count)
        }
    }
    TodayText(text, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.End)
}

@Composable
private fun MetricBar(progress: Float) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(2.dp)
            .clip(RoundedCornerShape(1.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        if (progress > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(1.dp))
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

private const val NO_VALUE = "–"

internal val GoalKinds = listOf(MetricKind.SCREEN, MetricKind.UNLOCKS, MetricKind.FIRST_HOUR, MetricKind.PRE_SLEEP, MetricKind.BLOCKS)

internal fun MetricKind.goalOf(goals: DailyGoals): Int? = when (this) {
    MetricKind.SCREEN -> goals.screenMinutesMax
    MetricKind.UNLOCKS -> goals.unlocksMax
    MetricKind.FIRST_HOUR -> goals.firstHourMinutesMax
    MetricKind.PRE_SLEEP -> goals.preSleepMinutesMax
    MetricKind.BLOCKS -> goals.blocksMin
    MetricKind.LEISURE -> null
}

internal fun MetricKind.withGoal(goals: DailyGoals, value: Int?): DailyGoals = when (this) {
    MetricKind.SCREEN -> goals.copy(screenMinutesMax = value)
    MetricKind.UNLOCKS -> goals.copy(unlocksMax = value)
    MetricKind.FIRST_HOUR -> goals.copy(firstHourMinutesMax = value)
    MetricKind.PRE_SLEEP -> goals.copy(preSleepMinutesMax = value)
    MetricKind.BLOCKS -> goals.copy(blocksMin = value)
    MetricKind.LEISURE -> goals
}

internal fun goalCount(goals: DailyGoals): Int = GoalKinds.count { it.goalOf(goals) != null }

@Composable
internal fun goalOptionLabel(kind: MetricKind, value: Int?): String = when {
    value == null -> stringResource(R.string.goal_none)
    kind == MetricKind.SCREEN -> LocalResources.current.durationText(value)
    kind == MetricKind.UNLOCKS -> "$value"
    kind == MetricKind.BLOCKS -> stringResource(R.string.goal_blocks_option, value)
    value == 0 -> stringResource(R.string.goal_nothing)
    else -> LocalResources.current.durationText(value)
}

@Composable
internal fun GoalSheet(
    kind: MetricKind,
    state: TodayUiState,
    onGoal: (Int?) -> Unit,
    onCounted: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    SettingsSheet(stringResource(kind.labelRes), onDismiss) { close ->
        Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val days = state.weekMetrics.filter { it.hasObservedData }
            val average = if (days.isEmpty()) null else kind.avg(days) / days.size
            if (average != null && kind != MetricKind.LEISURE) {
                val resources = LocalResources.current
                val value = when (kind) {
                    MetricKind.UNLOCKS -> average.roundToInt().toString()
                    MetricKind.BLOCKS -> average.roundToInt().let { resources.getQuantityString(R.plurals.today_blocks_count, it, it) }
                    else -> resources.durationText(average.roundToInt())
                }
                TodayText(stringResource(R.string.goal_average, value), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TodayText(stringResource(if (kind == MetricKind.BLOCKS) R.string.goal_min_label else R.string.goal_max_label))
            ChoiceChips(kind.options, { it == kind.goalOf(state.goals) }, { goalOptionLabel(kind, it) }, onGoal, Modifier.fillMaxWidth())
            when (kind) {
                MetricKind.FIRST_HOUR -> CountedSection(R.string.goal_counted_first_hour, state.settings.firstHourMinutes, onCounted)
                MetricKind.PRE_SLEEP -> CountedSection(R.string.goal_counted_pre_sleep, state.settings.preSleepBufferMinutes, onCounted)
                MetricKind.BLOCKS -> CountedSection(R.string.goal_counted_block, state.settings.screenFreeBlockMinutes, onCounted)
                else -> Unit
            }
            LockInTextButton(stringResource(R.string.goal_done), close, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun CountedSection(title: Int, picked: Int, onSelect: (Int) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    TodayText(stringResource(title))
    ChoiceChips(listOf(30, 60, 120), { it == picked }, { durationLabel(it) }, onSelect, Modifier.fillMaxWidth())
}
