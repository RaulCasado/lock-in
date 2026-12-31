package com.raul.lockin.ui.sound

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.components.LockInTextButton
import com.raul.lockin.core.model.config.SoundWho
import com.raul.lockin.core.platform.apps.InstalledApp
import com.raul.lockin.quiet.LockInNotificationListener
import com.raul.lockin.ui.common.ChoiceChips
import com.raul.lockin.ui.common.ToggleRow
import com.raul.lockin.ui.settings.AppPickerViewModel
import com.raul.lockin.ui.settings.AppSearchField
import com.raul.lockin.ui.settings.SettingsBodyText
import com.raul.lockin.ui.settings.SettingsDetailScreen
import com.raul.lockin.ui.settings.SettingsNoteText
import com.raul.lockin.ui.today.TodayUiState
import com.raul.lockin.ui.today.TodayViewModel

data class SoundActions(
    val back: () -> Unit = {},
    val grant: () -> Unit = {},
    val listener: () -> Unit = {},
    val alerts: () -> Unit = {},
    val calls: (SoundWho) -> Unit = {},
    val messages: (SoundWho) -> Unit = {},
    val repeat: (Boolean) -> Unit = {},
    val apps: (Boolean) -> Unit = {},
    val query: (String) -> Unit = {},
    val app: (String, Boolean) -> Unit = { _, _ -> },
)

@Composable
internal fun SoundScreen(
    state: TodayUiState,
    viewModel: TodayViewModel,
    onBack: () -> Unit,
    picker: AppPickerViewModel = hiltViewModel(),
) {
    val pickerState by picker.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
        picker.refresh()
    }
    BackHandler(onBack = onBack)
    SoundContent(
        state,
        pickerState.homeApps,
        SoundActions(
            back = onBack,
            grant = context::openDndSettings,
            listener = context::openListenerSettings,
            alerts = context::openAlertSettings,
            calls = { who -> viewModel.updateSound { it.copy(callsWho = who) } },
            messages = { who -> viewModel.updateSound { it.copy(messagesWho = who) } },
            repeat = { on -> viewModel.updateSound { it.copy(repeatCallers = on) } },
            apps = { on -> viewModel.updateSound { it.copy(appAlertsEnabled = on) } },
            query = picker::setAppPickerQuery,
            app = { pkg, on ->
                viewModel.updateSound { s ->
                    val packages = if (on) s.appAlertsPackages + pkg else s.appAlertsPackages - pkg
                    s.copy(appAlertsPackages = packages.distinct())
                }
            },
        ),
    )
}

@Composable
internal fun SoundContent(state: TodayUiState, apps: List<InstalledApp>, actions: SoundActions) {
    val settings = state.settings
    val dnd = state.setup?.dndAccessGranted == true
    val listener = state.setup?.notificationListenerGranted == true
    val appsOn = settings.appAlertsEnabled && listener
    SettingsDetailScreen(stringResource(R.string.sound_title), actions.back) {
        if (state.setup != null && !dnd) {
            SettingsBodyText(stringResource(R.string.sound_no_dnd))
            LockInTextButton(stringResource(R.string.sound_grant), actions.grant)
        }
        SettingsNoteText(stringResource(R.string.sound_intro), Modifier.padding(top = 8.dp))
        SettingsBodyText(stringResource(R.string.sound_calls), Modifier.padding(top = 24.dp))
        ChoiceChips(
            SoundWho.entries,
            { it == settings.callsWho },
            { soundWhoLabel(it) },
            actions.calls,
            Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        ToggleRow(stringResource(R.string.sound_repeat), settings.repeatCallers, actions.repeat, Modifier.padding(top = 8.dp))
        SettingsBodyText(stringResource(R.string.settings_messages_title), Modifier.padding(top = 24.dp))
        ChoiceChips(
            SoundWho.entries,
            { it == settings.messagesWho },
            { soundWhoLabel(it) },
            actions.messages,
            Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        SettingsNoteText(stringResource(R.string.sound_messages_note), Modifier.padding(top = 8.dp))
        SettingsBodyText(stringResource(R.string.sound_apps), Modifier.padding(top = 24.dp))
        ToggleRow(
            title = stringResource(R.string.sound_apps_choose),
            supporting = stringResource(R.string.sound_apps_read),
            checked = appsOn,
            onCheckedChange = { on ->
                actions.apps(on)
                if (on && !listener) actions.listener()
            },
            modifier = Modifier.padding(top = 8.dp),
        )
        SettingsNoteText(stringResource(R.string.sound_apps_privacy), Modifier.padding(top = 8.dp))
        if (appsOn) {
            if (state.setup?.notificationsGranted == false) {
                SettingsBodyText(stringResource(R.string.sound_no_alerts), Modifier.padding(top = 16.dp))
                LockInTextButton(stringResource(R.string.sound_grant), actions.alerts)
            }
            AppSearchField(actions.query)
            if (apps.isEmpty()) SettingsNoteText(stringResource(R.string.settings_apps_no_results), Modifier.padding(vertical = 12.dp))
            apps.forEach { app ->
                ToggleRow(
                    app.label,
                    app.packageName in settings.appAlertsPackages,
                    { actions.app(app.packageName, it) },
                )
            }
        }
        SettingsNoteText(stringResource(R.string.sound_favorites_note), Modifier.padding(top = 24.dp))
    }
}

@Composable
internal fun soundWhoLabel(who: SoundWho): String = stringResource(
    when (who) {
        SoundWho.NOBODY -> R.string.sound_nobody
        SoundWho.FAVORITES -> R.string.sound_favorites
        SoundWho.CONTACTS -> R.string.sound_contacts
        SoundWho.ALL -> R.string.sound_all
    },
)

internal fun Context.openDndSettings() {
    startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
}

private fun Context.openAlertSettings() {
    startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
}

internal fun Context.openListenerSettings() {
    val detail = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
        .putExtra(
            Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
            ComponentName(this, LockInNotificationListener::class.java).flattenToString(),
        )
    if (detail.resolveActivity(packageManager) != null) {
        startActivity(detail)
    } else {
        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }
}
