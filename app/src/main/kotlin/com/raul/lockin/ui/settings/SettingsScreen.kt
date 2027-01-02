package com.raul.lockin.ui.settings

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.raul.lockin.core.designsystem.motion.Motion
import com.raul.lockin.core.designsystem.theme.LockInTheme
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.HomeApps
import com.raul.lockin.core.model.config.Preset
import com.raul.lockin.core.model.config.ThemeMode
import com.raul.lockin.core.platform.setup.SetupSnapshot
import com.raul.lockin.ui.common.ImportErrorCard
import com.raul.lockin.ui.common.ScreenHeader
import com.raul.lockin.ui.common.ToggleRow
import com.raul.lockin.ui.today.GoalsSettingsScreen
import com.raul.lockin.ui.today.goalCount

@Composable
fun SettingsScreen(modifier: Modifier = Modifier, viewModel: SettingsViewModel = hiltViewModel()) {
    var section by rememberSaveable { mutableStateOf<SettingsSection?>(null) }
    val fullScreenSection = section?.takeIf { it.fullScreen }
    BackHandler(enabled = fullScreenSection != null) { section = null }
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    LaunchedEffect(viewModel, context) {
        viewModel.events.collect { event -> Toast.makeText(context, event.messageRes, Toast.LENGTH_LONG).show() }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = fullScreenSection,
            transitionSpec = { Motion.detailTransform(forward = targetState != null) },
            label = "settingsDetail",
        ) { detail ->
            when (detail) {
                null -> SettingsHomeScreen(onOpen = { section = it })

                SettingsSection.APPS -> AppsSettingsScreen(onBack = { section = null })

                SettingsSection.GOALS -> GoalsSettingsScreen(onBack = { section = null })

                SettingsSection.HOME_APPS -> HomeAppsSettingsScreen(onBack = { section = null })

                SettingsSection.MESSAGES -> MessagesSettingsScreen(onBack = { section = null })

                SettingsSection.DATA -> DataSettingsScreen(onBack = { section = null })

                SettingsSection.PERMISSIONS -> PermissionsSettingsScreen(onBack = { section = null })

                SettingsSection.LEISURE, SettingsSection.SCROLL, SettingsSection.HOURS, SettingsSection.INTENSITY,
                SettingsSection.REMINDERS, SettingsSection.THEME, SettingsSection.LANGUAGE,
                -> Unit
            }
        }
        when (section) {
            SettingsSection.LEISURE -> LeisureBudgetSheet(onDismiss = { section = null })
            SettingsSection.SCROLL -> ScrollSheet(onDismiss = { section = null })
            SettingsSection.HOURS -> HoursSheet(onDismiss = { section = null })
            SettingsSection.INTENSITY -> IntensitySheet(onDismiss = { section = null })
            SettingsSection.REMINDERS -> RemindersSheet(onDismiss = { section = null })
            SettingsSection.THEME -> ThemeSheet(onDismiss = { section = null })
            SettingsSection.LANGUAGE -> LanguageSheet(onDismiss = { section = null })
            else -> Unit
        }
    }
}

@Composable
internal fun MissingPermissionNotice(missing: List<SettingsPermission>, onReview: () -> Unit) {
    val names = missing.map { stringResource(it.titleRes) }.joinToString(", ")
    val text = if (missing.size == 1) {
        stringResource(R.string.settings_permissions_notice_one, names)
    } else {
        stringResource(R.string.settings_permissions_notice_many, names)
    }
    Column(Modifier.fillMaxWidth().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = LockInTheme.colors.warning)
        LockInTextButton(text = stringResource(R.string.settings_permissions_review), onClick = onReview)
    }
}

@Composable
internal fun SettingsHomeScreen(onOpen: (SettingsSection) -> Unit) {
    val viewModel: SettingsViewModel = hiltViewModel()
    val appPickerViewModel: AppPickerViewModel = hiltViewModel()
    val messagesViewModel: MessagesViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val appPickerState by appPickerViewModel.state.collectAsStateWithLifecycle()
    val messagesState by messagesViewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { appPickerViewModel.refresh() }
    SettingsHomeContent(state, appPickerState, messagesState, onOpen, viewModel::dismissCorruption)
}

@Composable
internal fun SettingsHomeContent(
    state: SettingsUiState,
    appPickerState: AppPickerState,
    messagesState: MessagesUiState,
    onOpen: (SettingsSection) -> Unit,
    onDismissCorruption: () -> Unit,
) {
    val appsCount = appPickerState.activeCount
    val homeAppsCount = appPickerState.homeSelected.size
    val missing = state.setup.missingPermissions()
    val rows = listOf(
        SettingsSection.APPS to pluralStringResource(R.plurals.settings_apps_active_count, appsCount, appsCount),
        SettingsSection.HOME_APPS to pluralStringResource(R.plurals.settings_home_apps_count, homeAppsCount, homeAppsCount),
        SettingsSection.LEISURE to pendingLabel(leisureBudgetLabel(state.leisureBudgetMinutes), state.pending, state.leisurePending),
        SettingsSection.SCROLL to pendingLabel(scrollLabel(state.scroll), state.pending, state.scrollPending),
        SettingsSection.GOALS to goalsLabel(goalCount(state.goals)),
        SettingsSection.HOURS to hoursLabel(state.settings),
        SettingsSection.MESSAGES to messageToneLabel(messagesState.tone),
        SettingsSection.INTENSITY to pendingLabel(presetLabel(state.preset), state.pending, state.presetPending),
        SettingsSection.REMINDERS to reminderLabel(state.settings),
        SettingsSection.THEME to themeLabel(state.themeMode),
        SettingsSection.LANGUAGE to stringResource(localeManager().appLanguage().labelRes),
        SettingsSection.DATA to (
            state.lastImportLabel?.let { stringResource(R.string.settings_data_last, it) }
                ?: stringResource(R.string.settings_data_never)
            ),
        SettingsSection.PERMISSIONS to permissionsLabel(state.setup, missing.size),
    )
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("settings_list"),
        contentPadding = PaddingValues(start = ScreenMargin, end = ScreenMargin, top = 24.dp, bottom = 32.dp),
    ) {
        item(key = "header") { ScreenHeader(title = stringResource(R.string.settings_title)) }
        if (state.setup != null && missing.isNotEmpty()) {
            item(key = "permission_notice") {
                Box(movingItem()) {
                    MissingPermissionNotice(missing = missing, onReview = { onOpen(SettingsSection.PERMISSIONS) })
                }
            }
        }
        if (state.corruption) {
            item(key = "corruption") {
                Box(movingItem()) {
                    Column(Modifier.fillMaxWidth().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            stringResource(R.string.settings_corruption_title),
                            Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleMedium,
                            color = LockInTheme.colors.warning,
                        )
                        SettingsNoteText(stringResource(R.string.settings_corruption_body))
                        LockInTextButton(stringResource(R.string.settings_corruption_dismiss), onDismissCorruption)
                    }
                }
            }
        }
        if (state.importError) {
            item(key = "import_error") {
                Box(movingItem()) {
                    ImportErrorCard(lastSyncLabel = state.lastImportLabel, modifier = Modifier.padding(top = 16.dp))
                }
            }
        }
        item(key = "top_space") { Spacer(Modifier.height(8.dp)) }
        itemsIndexed(rows, key = { _, row -> row.first.name }) { index, (section, value) ->
            Column(movingItem()) {
                SettingsRow(stringResource(section.titleRes), value, onClick = { onOpen(section) })
                if (index != rows.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

@Composable
internal fun leisureBudgetLabel(minutes: Int?): String = when {
    minutes == null -> stringResource(R.string.settings_leisure_budget_off)
    minutes % MINUTES_PER_HOUR == 0 -> stringResource(R.string.settings_leisure_budget_hours, minutes / MINUTES_PER_HOUR)
    else -> stringResource(R.string.settings_minutes, minutes)
}

@Composable
internal fun hoursLabel(s: AppSettings) =
    stringResource(R.string.settings_hours_value, hourText(s.preSleepWindowStart.hour), hourText(s.preSleepWindowEnd.hour))

@Composable
internal fun reminderLabel(s: AppSettings): String = when {
    s.dailyReminderEnabled && s.weeklyReminderEnabled -> stringResource(R.string.settings_reminders_on)
    s.dailyReminderEnabled -> stringResource(R.string.today_checkin_action)
    s.weeklyReminderEnabled -> stringResource(R.string.reminders_weekly_title)
    else -> stringResource(R.string.settings_reminders_off)
}

internal fun hourText(hour: Int): String = "$hour:00"

@Composable
private fun goalsLabel(count: Int): String = if (count == 0) {
    stringResource(R.string.settings_goals_none)
} else {
    pluralStringResource(R.plurals.settings_goals_count, count, count)
}

@Composable
private fun permissionsLabel(setup: SetupSnapshot?, missingCount: Int): String = when {
    setup == null -> stringResource(R.string.settings_status_checking)
    missingCount == 0 -> stringResource(R.string.settings_permissions_ok)
    else -> pluralStringResource(R.plurals.settings_permissions_missing_count, missingCount, missingCount)
}

@Composable
internal fun presetLabel(preset: Preset): String = when (preset) {
    Preset.SOFT -> stringResource(R.string.preset_soft)
    Preset.BALANCED -> stringResource(R.string.preset_balanced)
    Preset.STRICT -> stringResource(R.string.preset_strict)
}

@Composable
internal fun themeLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.SYSTEM -> stringResource(R.string.settings_theme_system)
    ThemeMode.LIGHT -> stringResource(R.string.settings_theme_light)
    ThemeMode.DARK -> stringResource(R.string.settings_theme_dark)
}

private fun LazyItemScope.movingItem(): Modifier =
    Modifier.animateItem(fadeInSpec = Motion.fade(), placementSpec = Motion.change(), fadeOutSpec = Motion.fade())

@Composable
internal fun HomeAppsSettingsScreen(onBack: () -> Unit, viewModel: AppPickerViewModel = hiltViewModel()) {
    DisposableEffect(viewModel) { onDispose { viewModel.setAppPickerQuery("") } }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var side by rememberSaveable { mutableStateOf<HomeSwipe?>(null) }
    side?.let {
        SwipeSettingsScreen(it, state, viewModel, onBack = { side = null })
        return
    }
    val canAdd = state.homeSelected.size < HomeApps.MAX_APPS
    Column(Modifier.fillMaxSize()) {
        SettingsDetailHeader(stringResource(R.string.settings_home_apps_title), onBack, Modifier.padding(horizontal = 16.dp))
        Column(Modifier.padding(horizontal = ScreenMargin)) {
            HomeSwipe.entries.forEach { swipe ->
                SettingsRow(stringResource(swipe.titleRes), swipeLabel(state, swipe), { side = swipe }, Modifier.testTag("swipe_$swipe"))
            }
        }
        AppSearchField(viewModel::setAppPickerQuery, Modifier.padding(horizontal = ScreenMargin).testTag("home_apps_search"))
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f).testTag("home_apps_list"),
            contentPadding = PaddingValues(start = ScreenMargin, end = ScreenMargin, top = 8.dp, bottom = 32.dp),
        ) {
            if (state.homeApps.isEmpty()) {
                item(key = "empty") {
                    SettingsNoteText(stringResource(R.string.settings_apps_no_results), Modifier.padding(vertical = 24.dp))
                }
            }
            items(state.homeApps, key = { it.packageName }) { app ->
                val checked = app.packageName in state.homeSelected
                ToggleRow(app.label, checked, { viewModel.setHomeApp(app.packageName, it) }, enabled = checked || canAdd)
            }
        }
    }
}

@Composable
private fun SwipeSettingsScreen(
    side: HomeSwipe,
    state: AppPickerState,
    viewModel: AppPickerViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val selected = state.swipe(side)
    val options = listOf(
        null to stringResource(R.string.settings_swipe_nothing),
        HomeApps.CAMERA to stringResource(R.string.settings_swipe_camera),
    ) + state.gestureApps.map { it.packageName to it.label }
    Column(Modifier.fillMaxSize()) {
        SettingsDetailHeader(stringResource(side.titleRes), onBack, Modifier.padding(horizontal = 16.dp))
        AppSearchField(viewModel::setAppPickerQuery, Modifier.padding(horizontal = ScreenMargin).testTag("gesture_search"))
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f).testTag("gesture_list"),
            contentPadding = PaddingValues(start = ScreenMargin, end = ScreenMargin, top = 8.dp, bottom = 32.dp),
        ) {
            items(options, key = { it.first.orEmpty() }) { (value, label) ->
                SettingsRadioRow(label, selected == value, onClick = {
                    viewModel.setSwipe(side, value)
                    onBack()
                })
            }
        }
    }
}

@Composable
private fun swipeLabel(state: AppPickerState, side: HomeSwipe): String = when (val value = state.swipe(side)) {
    HomeApps.CAMERA -> stringResource(R.string.settings_swipe_camera)
    else -> state.swipeApps.firstOrNull { it.packageName == value }?.label ?: stringResource(R.string.settings_swipe_nothing)
}
