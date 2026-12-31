package com.raul.lockin.ui.progress

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.components.LockInTextButton
import com.raul.lockin.core.designsystem.components.ScreenMargin
import com.raul.lockin.core.platform.setup.UsageAccessStatus
import com.raul.lockin.ui.common.ImportErrorCard
import com.raul.lockin.ui.common.ScreenHeader
import com.raul.lockin.ui.common.UsageAccessNotice
import com.raul.lockin.ui.common.durationLabel
import com.raul.lockin.ui.common.openUsageAccessSettings

@Composable
fun ProgressScreen(modifier: Modifier = Modifier, viewModel: ProgressViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showReviewDialog by rememberSaveable { mutableStateOf(false) }
    val reviewSaved = stringResource(R.string.progress_review_saved)
    val reviewInvalid = stringResource(R.string.progress_review_invalid)

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    LaunchedEffect(viewModel, reviewSaved, reviewInvalid) {
        viewModel.refresh()
        viewModel.events.collect { event ->
            val message = when (event) {
                ProgressEvent.ReviewSaved -> reviewSaved
                ProgressEvent.ReviewInvalid -> reviewInvalid
            }
            snackbarHostState.showSnackbar(message)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        ProgressContent(
            state = state,
            showReviewDialog = showReviewDialog,
            onShowReview = { showReviewDialog = true },
            onDismissReview = { showReviewDialog = false },
            onSaveReview = { achievement, pattern, experiment ->
                viewModel.saveReview(achievement, pattern, experiment)
                showReviewDialog = false
            },
            onOpenUsageSettings = { openUsageAccessSettings(context) },
        )
        SnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter).padding(20.dp))
    }
}

@Composable
internal fun ProgressContent(
    state: ProgressUiState,
    showReviewDialog: Boolean,
    onShowReview: () -> Unit,
    onDismissReview: () -> Unit,
    onSaveReview: (String, String, String) -> Unit,
    onOpenUsageSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("progress_list"),
        contentPadding = PaddingValues(start = ScreenMargin, end = ScreenMargin, top = 24.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(40.dp),
    ) {
        item { ScreenHeader(title = stringResource(R.string.progress_title)) }
        if (state.importError) item { ImportErrorCard(lastSyncLabel = null) }
        if (state.access == UsageAccessStatus.DENIED) item { UsageAccessNotice(onOpenSettings = onOpenUsageSettings) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                AverageSummary(state, stringResource(R.string.progress_screen_title), leisure = false)
                val hasChart = state.days.any { it.hasData }
                if (hasChart) ProgressChart(state)
                if (hasChart && state.missingDays > 0) {
                    Text(
                        pluralStringResource(R.plurals.progress_missing_days, state.missingDays, state.missingDays),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (state.hasLeisure) {
            item { AverageSummary(state, stringResource(R.string.progress_leisure_title), leisure = true) }
        }
        item { PauseOutcomesBlock(state.pauseOutcomes) }
        item { WeeklyReviewBlock(state.latestReview, onShowReview) }
    }
    if (showReviewDialog) {
        WeeklyReviewDialog(state.latestReview, state.reviewWeekLabel, onDismissReview, onSaveReview)
    }
}

@Composable
private fun AverageSummary(state: ProgressUiState, title: String, leisure: Boolean) {
    val averageMin = if (leisure) state.averageLeisureMin else state.averageScreenMin
    val baselineMin = if (leisure) state.baselineLeisureMin else state.baselineScreenMin
    val hasData = state.daysWithData > 0
    val difference = progressDifference(averageMin, baselineMin, hasData)
    val comparisonColor = if (difference?.kind == DifferenceKind.MORE) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val content = MaterialTheme.colorScheme.onSurface
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = content)
        if (hasData) Text(durationLabel(averageMin), style = MaterialTheme.typography.displayLarge, color = content)
        difference?.let { Text(comparisonText(it), style = MaterialTheme.typography.bodyLarge, color = comparisonColor) }
    }
}

@Composable
private fun comparisonText(difference: ProgressDifference): String = when (difference.kind) {
    DifferenceKind.NO_DATA -> stringResource(R.string.progress_no_data)

    DifferenceKind.EQUAL -> stringResource(R.string.progress_vs_baseline_equal)

    DifferenceKind.MORE -> stringResource(
        R.string.progress_vs_baseline_more,
        durationLabel(difference.minutes),
    )

    DifferenceKind.LESS -> stringResource(
        R.string.progress_vs_baseline_less,
        durationLabel(difference.minutes),
    )
}

@Composable
private fun WeeklyReviewBlock(review: WeeklyReviewUi?, onEdit: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BlockTitle(R.string.progress_review_dialog_title)
        if (review == null) {
            EmptyBlockText(R.string.progress_review_empty)
        } else {
            ReviewLine(R.string.progress_review_achievement, review.achievement)
            ReviewLine(R.string.progress_review_pattern, review.pattern)
            ReviewLine(R.string.progress_review_experiment, review.experiment)
        }
        LockInTextButton(
            text = stringResource(if (review == null) R.string.progress_review_action else R.string.progress_review_edit),
            onClick = onEdit,
        )
    }
}

@Composable
private fun ReviewLine(@StringRes labelRes: Int, value: String) = Column(Modifier.semantics(mergeDescendants = true) {}) {
    Text(
        stringResource(labelRes),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
}

@Composable
internal fun BlockTitle(@StringRes textRes: Int) = Text(
    stringResource(textRes),
    modifier = Modifier.semantics { heading() },
    style = MaterialTheme.typography.titleLarge,
    color = MaterialTheme.colorScheme.onSurface,
)

@Composable
internal fun EmptyBlockText(@StringRes textRes: Int) = Text(
    stringResource(textRes),
    style = MaterialTheme.typography.bodyLarge,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)
