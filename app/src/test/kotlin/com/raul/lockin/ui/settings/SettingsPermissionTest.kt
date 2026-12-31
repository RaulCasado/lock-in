package com.raul.lockin.ui.settings

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.R
import com.raul.lockin.core.model.protection.AccessibilityState
import com.raul.lockin.core.platform.setup.SetupSnapshot
import com.raul.lockin.core.platform.setup.UsageAccessStatus
import org.junit.Test

class SettingsPermissionTest {

    private fun setup(writeSecureSettingsGranted: Boolean) = SetupSnapshot(
        usageAccess = UsageAccessStatus.GRANTED,
        hasRecentUsageData = true,
        notificationsGranted = true,
        accessibility = AccessibilityState.RUNNING,
        batteryUnrestricted = true,
        writeSecureSettingsGranted = writeSecureSettingsGranted,
    )

    @Test
    fun `sin ajustes seguros siempre falta`() {
        val snapshot = setup(writeSecureSettingsGranted = false)
        val missing = snapshot.missingPermissions()

        assertThat(missing).containsExactly(SettingsPermission.SECURE)
        val secure = snapshot.permissionStates().single { it.permission == SettingsPermission.SECURE }
        assertThat(secure.granted).isFalse()
        assertThat(secure.statusRes).isEqualTo(R.string.settings_status_denied)
    }

    @Test
    fun `con todos los permisos concedidos no falta ninguno`() {
        val snapshot = setup(writeSecureSettingsGranted = true)

        assertThat(snapshot.missingPermissions()).isEmpty()
    }

    @Test
    fun `la pantalla de permisos mantiene las cinco filas en el mismo orden`() {
        val permissions = setup(writeSecureSettingsGranted = false).permissionStates().map { it.permission }

        assertThat(permissions).containsExactly(
            SettingsPermission.USAGE,
            SettingsPermission.NOTIFICATIONS,
            SettingsPermission.ACCESSIBILITY,
            SettingsPermission.BATTERY,
            SettingsPermission.SECURE,
        ).inOrder()
    }
}
