package com.raul.lockin.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.components.LockInPrimaryButton
import com.raul.lockin.core.designsystem.components.LockInTextButton
import com.raul.lockin.core.model.config.Preset
import com.raul.lockin.core.model.config.ScrollClosure
import com.raul.lockin.core.model.protection.AccessibilityState
import com.raul.lockin.core.platform.apps.InstalledApp
import com.raul.lockin.core.platform.setup.SetupSnapshot
import com.raul.lockin.ui.common.ScreenHeader
import com.raul.lockin.ui.common.ToggleRow
import com.raul.lockin.ui.protection.AutostartHint
import com.raul.lockin.ui.protection.isXiaomiDevice
import com.raul.lockin.ui.protection.openAutostart
import com.raul.lockin.ui.settings.PermissionRows
import com.raul.lockin.ui.settings.PresetOptions
import com.raul.lockin.ui.settings.SettingsPermission
import com.raul.lockin.ui.settings.SettingsViewModel
import com.raul.lockin.ui.settings.openSettingsFor
import com.raul.lockin.ui.settings.permissionStates
import com.raul.lockin.ui.settings.scrollSummary

internal enum class OnboardingStep(@param:StringRes val titleRes: Int) {
    WELCOME(R.string.onboarding_title),
    APPS(R.string.onboarding_apps_title),
    GOAL(R.string.onboarding_goal_title),
    PERMISSIONS(R.string.settings_permissions_title),
}

internal object OnboardingTestTags {
    const val PRIMARY = "onboarding_primary"
    const val BACK = "onboarding_back"
    const val SCROLL_TOGGLE = "onboarding_scroll"

    fun step(step: OnboardingStep): String = "onboarding_step_${step.name}"

    fun preset(preset: Preset): String = "onboarding_preset_${preset.name}"

    fun app(packageName: String): String = "onboarding_app_$packageName"
}

private val onboardingPermissions = listOf(SettingsPermission.USAGE, SettingsPermission.ACCESSIBILITY, SettingsPermission.BATTERY)

@Composable
fun OnboardingScreen(
    onDone: (Preset, List<InstalledApp>, Boolean) -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
    appsViewModel: OnboardingViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val apps by appsViewModel.apps.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
        appsViewModel.refresh()
    }
    OnboardingContent(
        setup = state.setup,
        isXiaomi = isXiaomiDevice,
        onDone = onDone,
        onOpenPermission = { context.openSettingsFor(it) },
        onOpenAutostart = { context.openAutostart() },
        apps = apps,
        scroll = state.scroll,
    )
}

@Composable
internal fun OnboardingContent(
    setup: SetupSnapshot?,
    isXiaomi: Boolean,
    onDone: (Preset, List<InstalledApp>, Boolean) -> Unit,
    onOpenPermission: (SettingsPermission) -> Unit,
    onOpenAutostart: () -> Unit,
    apps: List<InstalledApp> = emptyList(),
    scroll: ScrollClosure = ScrollClosure(),
) {
    var step by rememberSaveable { mutableStateOf(OnboardingStep.WELCOME) }
    var preset by rememberSaveable { mutableStateOf(Preset.BALANCED) }
    var selected by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var scrollEnabled by rememberSaveable { mutableStateOf(false) }
    val isLast = step == OnboardingStep.entries.last()
    val primaryText = when {
        isLast -> stringResource(R.string.onboarding_finish)
        step == OnboardingStep.APPS && selected.isNotEmpty() -> stringResource(R.string.onboarding_apps_continue_selected, selected.size)
        step == OnboardingStep.APPS -> stringResource(R.string.onboarding_apps_continue_none)
        else -> stringResource(R.string.onboarding_continue)
    }
    fun goBack() {
        step = OnboardingStep.entries[step.ordinal - 1]
    }
    BackHandler(enabled = step != OnboardingStep.WELCOME) { goBack() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            LockInPrimaryButton(
                text = primaryText,
                onClick = {
                    if (isLast) {
                        onDone(preset, apps.filter { it.packageName in selected }, scrollEnabled)
                    } else {
                        step = OnboardingStep.entries[step.ordinal + 1]
                    }
                },
                modifier = Modifier.navigationBarsPadding().padding(24.dp, 12.dp).fillMaxWidth().testTag(OnboardingTestTags.PRIMARY),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.padding(innerPadding).fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "top") { OnboardingTopBar(step = step, onBack = ::goBack) }
            item(key = "step") { ScreenHeader(stringResource(step.titleRes), modifier = Modifier.testTag(OnboardingTestTags.step(step))) }
            when (step) {
                OnboardingStep.WELCOME -> item(key = "welcome") { OnboardingBody(R.string.onboarding_welcome_body) }

                OnboardingStep.APPS -> {
                    item(key = "apps_body") { OnboardingBody(R.string.onboarding_apps_body) }
                    items(apps, key = { it.packageName }) { app ->
                        ToggleRow(
                            title = app.label,
                            checked = app.packageName in selected,
                            onCheckedChange = { checked ->
                                selected = if (checked) selected + app.packageName else selected - app.packageName
                            },
                            modifier = Modifier.testTag(OnboardingTestTags.app(app.packageName)),
                        )
                    }
                }

                OnboardingStep.GOAL -> {
                    item(key = "goal_body") { OnboardingBody(R.string.onboarding_goal_body) }
                    item(key = "presets") {
                        PresetOptions(preset, { preset = it }) { Modifier.testTag(OnboardingTestTags.preset(it)) }
                    }
                    item(key = "scroll") {
                        ToggleRow(
                            title = stringResource(R.string.settings_scroll_enable),
                            supporting = scrollSummary(scroll),
                            checked = scrollEnabled,
                            onCheckedChange = { scrollEnabled = it },
                            modifier = Modifier.testTag(OnboardingTestTags.SCROLL_TOGGLE),
                        )
                    }
                }

                OnboardingStep.PERMISSIONS -> {
                    item(key = "permissions_body") { OnboardingBody(R.string.onboarding_permissions_body) }
                    item(key = "permission_rows") {
                        PermissionRows(setup.permissionStates().filter { it.permission in onboardingPermissions }, onOpenPermission)
                    }
                    if (setup?.accessibility == AccessibilityState.DISABLED) {
                        item(key = "restricted_setting") { OnboardingBody(R.string.protection_restricted_hint) }
                    }
                    if (isXiaomi) item(key = "autostart") { AutostartHint(onOpenAutostart) }
                }
            }
        }
    }
}

@Composable
private fun OnboardingTopBar(step: OnboardingStep, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(
                R.string.onboarding_step_counter,
                step.ordinal + 1,
                OnboardingStep.entries.size,
            ),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (step.ordinal > 0) {
            LockInTextButton(
                text = stringResource(R.string.onboarding_back),
                onClick = onBack,
                modifier = Modifier.testTag(OnboardingTestTags.BACK),
            )
        }
    }
}

@Composable
private fun OnboardingBody(@StringRes textRes: Int) =
    Text(stringResource(textRes), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
