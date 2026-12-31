package com.raul.lockin.ui.settings

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.components.ScreenMargin
import com.raul.lockin.core.designsystem.components.SheetDragHandle
import com.raul.lockin.core.designsystem.components.bleed
import com.raul.lockin.core.designsystem.motion.Motion
import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.BlockMode
import com.raul.lockin.core.model.rules.SurfaceType
import com.raul.lockin.ui.common.ChoiceChips
import com.raul.lockin.ui.common.ToggleRow

private const val OTHER_BUDGET = -1
private const val MAX_BUDGET_DIGITS = 4
private val StandardBudgets: List<Int?> = listOf(null, 15, 30, 45, 60)

internal data class AppPickerCallbacks(
    val onQueryChange: (String) -> Unit = {},
    val onEnabledChange: (String, Boolean) -> Unit = { _, _ -> },
    val onPauseChange: (String, Boolean) -> Unit = { _, _ -> },
    val onLeisureChange: (String, Boolean) -> Unit = { _, _ -> },
    val onBudgetChange: (String, Int?) -> Unit = { _, _ -> },
    val onFallbackChange: (String, Boolean) -> Unit = { _, _ -> },
    val onToggleSurface: (String, SurfaceType) -> Unit = { _, _ -> },
)

internal data class BudgetDraft(val text: String = "", val edited: Boolean = false) {
    fun edit(value: String) = BudgetDraft(value.filter(Char::isDigit).take(MAX_BUDGET_DIGITS), edited = true)
    fun confirm(): Int? = if (edited) text.toIntOrNull() else null
}

@StringRes
internal fun AppConfig.fallbackTitleRes(): Int? = if (blockMode == BlockMode.SURFACE) R.string.settings_app_fallback else null

@Composable
internal fun AppsSettingsScreen(onBack: () -> Unit, viewModel: AppPickerViewModel = hiltViewModel()) {
    DisposableEffect(viewModel) { onDispose { viewModel.setAppPickerQuery("") } }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    val callbacks = AppPickerCallbacks(
        onQueryChange = viewModel::setAppPickerQuery,
        onEnabledChange = viewModel::setAppEnabled,
        onPauseChange = viewModel::setAppPause,
        onLeisureChange = viewModel::setAppLeisure,
        onBudgetChange = viewModel::setAppBudget,
        onFallbackChange = viewModel::setAppFallback,
        onToggleSurface = viewModel::toggleSurface,
    )
    AppsSettingsContent(state, callbacks, onBack)
}

@Composable
internal fun AppsSettingsContent(state: AppPickerState, callbacks: AppPickerCallbacks, onBack: () -> Unit) {
    var selectedPackage by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        SettingsDetailHeader(stringResource(R.string.settings_apps_title), onBack, Modifier.padding(horizontal = 16.dp))
        state.pending?.let { next ->
            val id = if (next.moment == PendingWhen.AUTOMATIC) R.string.settings_apps_pending_auto else R.string.settings_apps_pending_from
            SettingsNoteText(stringResource(id, pendingWhen(next)), Modifier.padding(horizontal = ScreenMargin, vertical = 4.dp))
        }
        AppSearchField(callbacks.onQueryChange, Modifier.padding(horizontal = ScreenMargin).testTag("apps_search"))
        val rows = state.active.map { it to true } + state.available.map { it to false }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f).testTag("apps_list"),
            contentPadding = PaddingValues(start = ScreenMargin, end = ScreenMargin, top = 8.dp, bottom = 32.dp),
        ) {
            if (rows.isEmpty()) {
                item(key = "empty") {
                    SettingsNoteText(stringResource(R.string.settings_apps_no_results), Modifier.padding(vertical = 24.dp))
                }
            }
            items(rows, key = { it.first.packageName }) { (app, enabled) ->
                val onOpen: (() -> Unit)? = if (enabled) {
                    { selectedPackage = app.packageName }
                } else {
                    null
                }
                AppPickerRow(
                    label = app.label,
                    enabled = enabled,
                    testTag = "app_row_${app.packageName}",
                    onEnabledChange = { callbacks.onEnabledChange(app.packageName, it) },
                    onOpen = onOpen,
                    modifier = Modifier.animateItem(
                        fadeInSpec = Motion.change(),
                        placementSpec = Motion.change(),
                        fadeOutSpec = Motion.change(),
                    ),
                )
            }
        }
    }
    val selected = selectedPackage?.let { state.details[it] }
    if (selected != null) {
        AppDetailSheet(
            app = selected,
            leisure = selected.packageName in state.leisure,
            surfaces = state.surfaces[selected.packageName].orEmpty(),
            callbacks = callbacks,
            onDismiss = { selectedPackage = null },
        )
    }
}

@Composable
internal fun AppSearchField(onQueryChange: (String) -> Unit, modifier: Modifier = Modifier) {
    // The text lives here: waiting for the filtered list to come back drops letters when typing fast.
    var text by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(text) { onQueryChange(text) }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        label = { Text(stringResource(R.string.settings_apps_search)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        modifier = modifier.fillMaxWidth().padding(top = 8.dp),
    )
}

@Composable
private fun AppPickerRow(
    label: String,
    enabled: Boolean,
    testTag: String,
    onEnabledChange: (Boolean) -> Unit,
    onOpen: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val base = Modifier.weight(1f).bleed(start = ScreenMargin)
        val labelModifier = if (onOpen != null) base.clickable(role = Role.Button, onClick = onOpen) else base
        SettingsBodyText(label, labelModifier.padding(start = ScreenMargin, top = 12.dp, end = 12.dp, bottom = 12.dp))
        Switch(enabled, onEnabledChange, Modifier.semantics { contentDescription = label })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppDetailSheet(
    app: AppConfig,
    leisure: Boolean,
    surfaces: List<SurfaceType>,
    callbacks: AppPickerCallbacks,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var custom by rememberSaveable(app.packageName) {
        mutableStateOf(app.dailyBudgetMinutes != null && app.dailyBudgetMinutes !in StandardBudgets)
    }
    var customText by rememberSaveable(app.packageName) {
        mutableStateOf(app.dailyBudgetMinutes?.toString().orEmpty())
    }
    var budgetEdited by rememberSaveable(app.packageName) { mutableStateOf(false) }
    val draft = BudgetDraft(customText, budgetEdited)
    fun commitBudget() {
        val minutes = draft.confirm() ?: return
        callbacks.onBudgetChange(app.packageName, minutes)
        budgetEdited = false
    }
    ModalBottomSheet(
        onDismissRequest = {
            commitBudget()
            onDismiss()
        },
        sheetState = sheetState,
        dragHandle = { SheetDragHandle() },
        modifier = Modifier.testTag("app_detail_sheet"),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())
                .padding(horizontal = ScreenMargin).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SettingsSheetTitle(app.label)
            ToggleRow(
                title = stringResource(R.string.settings_app_pause),
                checked = app.pauseEnabled,
                onCheckedChange = { callbacks.onPauseChange(app.packageName, it) },
            )
            ToggleRow(
                title = stringResource(R.string.settings_app_leisure),
                supporting = stringResource(R.string.settings_app_leisure_note),
                checked = leisure,
                onCheckedChange = { callbacks.onLeisureChange(app.packageName, it) },
            )
            SettingsBodyText(stringResource(R.string.settings_app_budget))
            ChoiceChips(
                options = StandardBudgets + OTHER_BUDGET,
                selected = { option ->
                    if (option == OTHER_BUDGET) custom else !custom && app.dailyBudgetMinutes == option
                },
                label = { option ->
                    when (option) {
                        OTHER_BUDGET -> stringResource(R.string.settings_app_budget_other)
                        null -> stringResource(R.string.settings_leisure_budget_off)
                        else -> stringResource(R.string.settings_minutes, option)
                    }
                },
                onSelected = { option ->
                    if (option == OTHER_BUDGET) {
                        custom = true
                    } else {
                        custom = false
                        budgetEdited = false
                        customText = option?.toString().orEmpty()
                        callbacks.onBudgetChange(app.packageName, option)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            AnimatedVisibility(
                visible = custom,
                enter = Motion.enterFade(),
                exit = Motion.exitFade(),
            ) {
                OutlinedTextField(
                    value = customText,
                    onValueChange = { value ->
                        val next = draft.edit(value)
                        customText = next.text
                        budgetEdited = next.edited
                    },
                    label = { Text(stringResource(R.string.settings_app_budget)) },
                    suffix = { Text(stringResource(R.string.settings_app_budget_unit)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { commitBudget() }),
                    modifier = Modifier.fillMaxWidth().testTag("app_budget_custom"),
                )
            }
            if (surfaces.isNotEmpty()) {
                SettingsBodyText(stringResource(R.string.settings_app_surfaces), Modifier.padding(top = 8.dp))
                ChoiceChips(
                    options = surfaces,
                    selected = { it !in app.disabledSurfaces },
                    label = { stringResource(it.labelRes()) },
                    onSelected = { callbacks.onToggleSurface(app.packageName, it) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            app.fallbackTitleRes()?.let { titleRes ->
                ToggleRow(
                    title = stringResource(titleRes),
                    checked = app.fallbackBlockWholeApp,
                    onCheckedChange = { callbacks.onFallbackChange(app.packageName, it) },
                )
            }
        }
    }
}

private fun SurfaceType.labelRes(): Int = when (this) {
    SurfaceType.REELS -> R.string.surface_reels
    SurfaceType.STORIES -> R.string.surface_stories
    SurfaceType.SHORTS -> R.string.surface_shorts
}
