package com.raul.lockin.ui.protection

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.components.LockInPrimaryButton
import com.raul.lockin.core.designsystem.components.LockInTextButton
import com.raul.lockin.core.designsystem.theme.LockInTheme
import com.raul.lockin.core.model.protection.AccessibilityState
import com.raul.lockin.core.model.protection.ExitCause
import com.raul.lockin.core.platform.log.reportFailure

@Composable
fun ProtectionBanner(viewModel: ProtectionViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(viewModel) { viewModel.refresh() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }

    ProtectionBannerContent(
        state = state,
        isXiaomi = isXiaomiDevice,
        onRepair = viewModel::repair,
        onOpenAccessibility = { context.openSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
        onOpenAutostart = { context.openAutostart() },
    )
}

@Composable
internal fun ProtectionBannerContent(
    state: ProtectionUiState,
    isXiaomi: Boolean,
    onRepair: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenAutostart: () -> Unit,
) {
    if (!state.broken) return
    val stopped = state.accessibility == AccessibilityState.STOPPED
    Column(
        modifier = Modifier
            .windowInsetsPadding(WindowInsets.statusBars)
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ProtectionBannerText(state = state, stopped = stopped)
        ProtectionBannerAction(
            state = state,
            stopped = stopped,
            onRepair = onRepair,
            onOpenAccessibility = onOpenAccessibility,
        )
        if (stopped && isXiaomi) AutostartHint(onOpenAutostart)
    }
}

@Composable
internal fun AutostartHint(onOpenAutostart: () -> Unit) = Column {
    Text(
        text = stringResource(R.string.protection_xiaomi_tip),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    LockInTextButton(
        text = stringResource(R.string.protection_open_autostart),
        onClick = onOpenAutostart,
    )
}

@Composable
private fun ProtectionBannerText(state: ProtectionUiState, stopped: Boolean) {
    val cause = state.lastExitCause
    val label = state.lastExitLabel
    Text(
        text = stringResource(if (stopped) R.string.protection_stopped_title else R.string.protection_disabled_title),
        modifier = Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
        color = LockInTheme.colors.warning,
    )
    if (stopped && label != null && cause != null) {
        Text(
            text = stringResource(R.string.protection_last_exit, label, stringResource(cause.label())),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        Text(
            text = stringResource(if (stopped) R.string.protection_stopped_body else R.string.protection_disabled_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    val hint = when {
        !stopped -> R.string.protection_restricted_hint
        state.repair == RepairState.FAILED -> R.string.protection_repair_failed
        !state.canRepair -> R.string.protection_manual_fix
        else -> null
    }
    if (hint != null) {
        Text(
            text = stringResource(hint),
            style = MaterialTheme.typography.bodySmall,
            color = if (state.repair == RepairState.FAILED) {
                LockInTheme.colors.warning
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

@Composable
private fun ProtectionBannerAction(
    state: ProtectionUiState,
    stopped: Boolean,
    onRepair: () -> Unit,
    onOpenAccessibility: () -> Unit,
) {
    val canRepairNow = stopped && state.canRepair && state.repair != RepairState.FAILED
    if (canRepairNow) {
        LockInPrimaryButton(
            text = stringResource(
                if (state.repair == RepairState.REPAIRING) R.string.protection_repairing else R.string.protection_repair,
            ),
            onClick = onRepair,
            enabled = state.repair != RepairState.REPAIRING,
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        LockInPrimaryButton(
            text = stringResource(R.string.settings_open_accessibility),
            onClick = onOpenAccessibility,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

internal fun ExitCause.label(): Int = when (this) {
    ExitCause.SYSTEM_CLEANUP -> R.string.protection_exit_cleanup
    ExitCause.LOW_MEMORY -> R.string.protection_exit_low_memory
    ExitCause.CRASH -> R.string.protection_exit_crash
    ExitCause.NOT_RESPONDING -> R.string.protection_exit_anr
    ExitCause.FORCE_STOP -> R.string.protection_exit_force_stop
    ExitCause.APP_UPDATE -> R.string.protection_exit_update
    ExitCause.OTHER -> R.string.protection_exit_other
}

internal val isXiaomiDevice: Boolean get() = Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true)

internal fun Context.openAutostart() {
    val autostart = Intent("miui.intent.action.OP_AUTO_START").addCategory(Intent.CATEGORY_DEFAULT)
    if (!openSettings(autostart)) {
        openSettings(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData("package:$packageName".toUri()))
    }
}

private fun Context.openSettings(intent: Intent): Boolean = try {
    startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (expected: ActivityNotFoundException) {
    reportFailure("ProtectionBanner", expected)
    false
} catch (expected: SecurityException) {
    reportFailure("ProtectionBanner", expected)
    false
}
