package com.raul.lockin.ui.settings

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.components.LockInTextButton
import com.raul.lockin.core.model.protection.AccessibilityState
import com.raul.lockin.core.platform.setup.SetupSnapshot
import com.raul.lockin.core.platform.setup.UsageAccessStatus
import com.raul.lockin.ui.common.openUsageAccessSettings

internal enum class SettingsPermission(
    @param:StringRes val titleRes: Int,
    @param:StringRes val bodyRes: Int,
    @param:StringRes val actionRes: Int,
) {
    USAGE(R.string.settings_permission_usage, R.string.settings_permission_usage_body, R.string.today_permission_action),
    NOTIFICATIONS(
        R.string.settings_permission_notifications,
        R.string.settings_permission_notifications_body,
        R.string.settings_open_notifications,
    ),
    ACCESSIBILITY(
        R.string.settings_permission_accessibility,
        R.string.settings_permission_accessibility_body,
        R.string.settings_open_accessibility,
    ),
    BATTERY(R.string.settings_permission_battery, R.string.settings_permission_battery_body, R.string.settings_open_battery),
    SECURE(R.string.settings_permission_secure, R.string.settings_permission_secure_body, R.string.settings_open_app),
}

internal data class PermissionState(
    val permission: SettingsPermission,
    val granted: Boolean?,
    @param:StringRes val statusRes: Int,
)

internal fun SetupSnapshot?.permissionStates(): List<PermissionState> = SettingsPermission.entries.map { permissionState(it) }

internal fun SetupSnapshot?.missingPermissions(): List<SettingsPermission> {
    if (this == null) return emptyList()
    return SettingsPermission.entries.filter { permissionState(it).granted == false }
}

private fun SetupSnapshot?.permissionState(permission: SettingsPermission): PermissionState {
    val snapshot = this
    val granted = when (permission) {
        SettingsPermission.USAGE -> snapshot?.usageAccess?.let { it == UsageAccessStatus.GRANTED }
        SettingsPermission.NOTIFICATIONS -> snapshot?.notificationsGranted
        SettingsPermission.ACCESSIBILITY -> snapshot?.accessibility?.let { it == AccessibilityState.RUNNING }
        SettingsPermission.BATTERY -> snapshot?.batteryUnrestricted
        SettingsPermission.SECURE -> snapshot?.writeSecureSettingsGranted
    }
    val statusRes = when (permission) {
        SettingsPermission.USAGE -> status(granted, R.string.settings_status_granted, R.string.settings_status_denied)

        SettingsPermission.NOTIFICATIONS -> status(granted, R.string.settings_status_granted)

        SettingsPermission.ACCESSIBILITY -> when (snapshot?.accessibility) {
            AccessibilityState.RUNNING -> R.string.settings_status_running
            AccessibilityState.STOPPED -> R.string.settings_status_stopped
            AccessibilityState.DISABLED -> R.string.settings_status_disabled
            null -> R.string.settings_status_checking
        }

        SettingsPermission.BATTERY -> status(granted, R.string.settings_status_unrestricted, R.string.settings_status_optimized)

        SettingsPermission.SECURE -> status(granted, R.string.settings_status_granted)
    }
    return PermissionState(permission, granted, statusRes)
}

private fun status(granted: Boolean?, grantedRes: Int, deniedRes: Int = R.string.settings_status_denied): Int = when (granted) {
    true -> grantedRes
    false -> deniedRes
    null -> R.string.settings_status_checking
}

internal fun Context.openSettingsFor(permission: SettingsPermission) {
    when (permission) {
        SettingsPermission.USAGE -> openUsageAccessSettings(this)

        SettingsPermission.NOTIFICATIONS -> startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
        )

        SettingsPermission.ACCESSIBILITY -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

        SettingsPermission.BATTERY -> startActivity(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).setData("package:$packageName".toUri()),
        )

        SettingsPermission.SECURE -> startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData("package:$packageName".toUri()),
        )
    }
}

@Composable
internal fun PermissionsSettingsScreen(onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    PermissionsSettingsContent(state.setup, onBack) { permission -> context.openSettingsFor(permission) }
}

@Composable
internal fun PermissionsSettingsContent(setup: SetupSnapshot?, onBack: () -> Unit, onAction: (SettingsPermission) -> Unit) {
    SettingsDetailScreen(title = stringResource(R.string.settings_permissions_title), onBack = onBack) {
        PermissionRows(setup.permissionStates(), onAction)
    }
}

@Composable
internal fun PermissionRows(rows: List<PermissionState>, onAction: (SettingsPermission) -> Unit) = Column {
    rows.forEachIndexed { index, row ->
        val denied = row.granted == false
        PermissionRow(
            stringResource(row.permission.titleRes),
            row.granted,
            stringResource(row.statusRes),
            if (denied) stringResource(row.permission.bodyRes) else null,
            if (denied) stringResource(row.permission.actionRes) else null,
        ) { onAction(row.permission) }
        if (index != rows.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean?,
    statusLabel: String,
    description: String?,
    actionLabel: String?,
    onAction: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
                contentDescription = if (description != null) "$title, $statusLabel. $description" else "$title, $statusLabel"
            },
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingsBodyText(title, Modifier.weight(1f))
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (granted == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            description?.let { SettingsNoteText(it, small = true) }
        }
        if (actionLabel != null && granted == false) {
            LockInTextButton(actionLabel, onAction)
        }
    }
}
