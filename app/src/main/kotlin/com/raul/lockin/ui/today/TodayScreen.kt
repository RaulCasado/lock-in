package com.raul.lockin.ui.today

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.components.LockInPrimaryButton
import com.raul.lockin.core.designsystem.components.LockInTextButton
import com.raul.lockin.core.designsystem.motion.Motion
import com.raul.lockin.ui.common.ScreenHeader
import com.raul.lockin.ui.common.durationLabel
import com.raul.lockin.ui.common.openUsageAccessSettings
import com.raul.lockin.ui.settings.LeisureBudgetSheet
import com.raul.lockin.ui.settings.SettingsDetailScreen
import com.raul.lockin.ui.settings.SettingsNoteText
import com.raul.lockin.ui.settings.SettingsRow
import com.raul.lockin.ui.sound.SoundScreen

@Composable
fun TodayScreen(modifier: Modifier = Modifier, viewModel: TodayViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showCheckIn by rememberSaveable { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<MetricKind?>(null) }
    var modeSheet by rememberSaveable { mutableStateOf<ModeSheet?>(null) }
    var modeOpen by rememberSaveable { mutableStateOf(false) }
    var soundOpen by rememberSaveable { mutableStateOf(false) }
    val checkInSaved = stringResource(R.string.checkin_saved)
    val checkInInvalid = stringResource(R.string.checkin_error_invalid)

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onAppLifecycle(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onAppLifecycle(true) }
    LaunchedEffect(state.mode) { if (state.mode == null) modeOpen = false else soundOpen = false }
    LaunchedEffect(viewModel) { viewModel.refreshAtMidnight() }
    LaunchedEffect(viewModel, checkInSaved, checkInInvalid) {
        viewModel.events.collect { event ->
            val message = when (event) {
                TodayEvent.CheckInSaved -> checkInSaved
                TodayEvent.CheckInInvalid -> checkInInvalid
            }
            snackbarHostState.showSnackbar(message)
        }
    }

    val onMode: (ModeAction) -> Unit = { action ->
        when (action) {
            ModeAction.OPEN -> modeOpen = true

            ModeAction.BEDTIME -> modeSheet = ModeSheet.BEDTIME

            ModeAction.FOCUS -> modeSheet = ModeSheet.FOCUS

            ModeAction.SOUND -> soundOpen = true

            ModeAction.CLOSE -> if (state.exitRemaining != null) viewModel.onMode(ModeAction.STAY) else modeOpen = false

            ModeAction.SLEEP_NOW, ModeAction.WAKE, ModeAction.EXIT, ModeAction.STAY, ModeAction.FINISH,
            ModeAction.YES, ModeAction.NO,
            -> viewModel.onMode(action)
        }
    }
    Box(modifier = modifier.fillMaxSize()) {
        if (modeOpen && state.mode != null) {
            ModeScreen(state, onMode)
        } else if (soundOpen) {
            SoundScreen(state, viewModel, onBack = { soundOpen = false })
        } else {
            TodayContent(
                state, showCheckIn, { showCheckIn = true }, { showCheckIn = false }, {
                    viewModel.saveCheckIn(it)
                    showCheckIn = false
                },
                viewModel::refresh, { openUsageAccessSettings(context) }, onModeAction = onMode, onMetricClick = { sheet = it },
            )
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(20.dp),
        )
    }
    modeSheet?.let { kind ->
        ModeSheetContent(kind, state, { modeSheet = null }) { first, second ->
            if (kind == ModeSheet.BEDTIME) viewModel.startNight(first, second) else viewModel.startFocus(first)
            modeSheet = null
            modeOpen = true
        }
    }
    sheet?.let { k ->
        if (k == MetricKind.LEISURE) {
            LeisureBudgetSheet(onDismiss = { sheet = null })
        } else {
            GoalSheet(k, state, { viewModel.setGoal(k, it) }, { viewModel.setCounted(k, it) }) { sheet = null }
        }
    }
}

@Composable
internal fun GoalsSettingsScreen(onBack: () -> Unit, viewModel: TodayViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val goals = state.goals
    var sheet by remember { mutableStateOf<MetricKind?>(null) }
    SettingsDetailScreen(stringResource(R.string.settings_goals), onBack) {
        SettingsNoteText(stringResource(R.string.settings_goals_note), Modifier.padding(top = 8.dp, bottom = 8.dp))
        GoalKinds.forEach { k -> SettingsRow(stringResource(k.labelRes), goalOptionLabel(k, k.goalOf(goals)), onClick = { sheet = k }) }
    }
    sheet?.let { k -> GoalSheet(k, state, { viewModel.setGoal(k, it) }, { viewModel.setCounted(k, it) }) { sheet = null } }
}

@Composable
internal fun TodayContent(
    state: TodayUiState,
    showCheckIn: Boolean,
    onShowCheckIn: () -> Unit,
    onDismissCheckIn: () -> Unit,
    onSaveCheckIn: (CheckInDraft) -> Unit,
    onRetryImport: () -> Unit,
    onOpenUsageSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onMetricClick: (MetricKind) -> Unit = {},
    onModeAction: (ModeAction) -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("today_list")
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(40.dp),
    ) {
        ScreenHeader(title = stringResource(R.string.today_title), subtitle = state.todayLabel)
        if (state.importError || state.metrics is TodayUiState.MetricsUi.PermissionMissing) {
            Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                if (state.importError) {
                    val text = if (state.lastSyncLabel != null) {
                        stringResource(R.string.today_import_error_synced, state.lastSyncLabel)
                    } else {
                        stringResource(R.string.today_import_error)
                    }
                    TodayNotice(text, stringResource(R.string.today_retry), onRetryImport)
                }
                if (state.metrics is TodayUiState.MetricsUi.PermissionMissing) {
                    TodayNotice(
                        stringResource(R.string.today_permission_title),
                        stringResource(R.string.today_permission_action),
                        onOpenUsageSettings,
                    )
                }
            }
        }
        TodayModes(state, onModeAction)
        Column(verticalArrangement = Arrangement.spacedBy(32.dp)) {
            when (val metrics = state.metrics) {
                TodayUiState.MetricsUi.Loading -> TodayText(
                    stringResource(R.string.today_loading),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                TodayUiState.MetricsUi.PermissionMissing -> Unit

                TodayUiState.MetricsUi.NoData -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TodayText(stringResource(R.string.today_no_data_title), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TodayMetrics(
                        null,
                        state.goals,
                        state.leisureBudgetMinutes,
                        showLeisure = state.hasLeisure,
                        onMetricClick = onMetricClick,
                    )
                }

                is TodayUiState.MetricsUi.Data -> {
                    TodayMetrics(
                        metrics,
                        state.goals,
                        state.leisureBudgetMinutes,
                        showLeisure = state.hasLeisure,
                        onMetricClick = onMetricClick,
                    )
                    if (state.topApps.isNotEmpty()) TopApps(state.topApps)
                }
            }
            CheckInAction(hasCheckIn = state.checkIn != null, onShowCheckIn = onShowCheckIn)
        }
    }
    if (showCheckIn) {
        CheckInDialog(state.checkIn, state.checkInPrefill, state.settings.screenFreeBlockMinutes, onDismissCheckIn, onSaveCheckIn)
    }
}

@Composable
private fun TopApps(apps: List<AppUsageUi>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TodayText(stringResource(R.string.today_top_apps_title), style = MaterialTheme.typography.titleMedium)
        apps.forEach { app ->
            val time = durationLabel(app.minutes)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics(mergeDescendants = true) { contentDescription = "${app.label}, $time" },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TodayText(app.label, Modifier.weight(1f))
                TodayText(time, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun TodayNotice(text: String, action: String, onAction: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TodayText(text)
        LockInTextButton(text = action, onClick = onAction)
    }
}

@Composable
private fun CheckInAction(hasCheckIn: Boolean, onShowCheckIn: () -> Unit) {
    AnimatedContent(
        targetState = hasCheckIn,
        modifier = Modifier.fillMaxWidth(),
        transitionSpec = { Motion.fadeTransform() },
        label = "checkInAction",
    ) { saved ->
        if (saved) {
            LockInTextButton(text = stringResource(R.string.today_checkin_edit), onClick = onShowCheckIn)
        } else {
            LockInPrimaryButton(
                text = stringResource(R.string.today_checkin_action),
                onClick = onShowCheckIn,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
internal fun TodayText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    color: Color = MaterialTheme.colorScheme.onSurface,
    textAlign: TextAlign? = null,
) {
    Text(text = text, modifier = modifier, style = style, color = color, textAlign = textAlign)
}
