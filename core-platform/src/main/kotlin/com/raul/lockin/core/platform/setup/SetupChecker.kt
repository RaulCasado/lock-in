package com.raul.lockin.core.platform.setup

import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import com.raul.lockin.core.domain.time.Clock
import com.raul.lockin.core.model.protection.AccessibilityState
import com.raul.lockin.core.platform.log.reportFailure
import com.raul.lockin.core.platform.permissions.hasNotificationListenerAccess
import com.raul.lockin.core.platform.permissions.hasNotificationPolicyAccess
import com.raul.lockin.core.platform.permissions.hasUsageAccess
import com.raul.lockin.core.platform.permissions.hasWriteSecureSettingsPermission
import com.raul.lockin.core.platform.protection.AccessibilityProbe
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

enum class UsageAccessStatus {
    GRANTED,
    DENIED,
}

data class SetupSnapshot(
    val usageAccess: UsageAccessStatus,
    val hasRecentUsageData: Boolean,
    val notificationsGranted: Boolean,
    val accessibility: AccessibilityState,
    val batteryUnrestricted: Boolean,
    val writeSecureSettingsGranted: Boolean = false,
    val dndAccessGranted: Boolean = false,
    val notificationListenerGranted: Boolean = false,
)

interface SetupChecker {
    fun check(): SetupSnapshot
}

@Singleton
class AndroidSetupChecker @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val accessibilityProbe: AccessibilityProbe,
    private val clock: Clock,
) : SetupChecker {

    override fun check(): SetupSnapshot {
        val access = usageAccess()
        return SetupSnapshot(
            usageAccess = access,
            hasRecentUsageData = access == UsageAccessStatus.GRANTED && hasRecentUsageData(),
            notificationsGranted = NotificationManagerCompat.from(context).areNotificationsEnabled(),
            accessibility = accessibilityProbe.state(),
            batteryUnrestricted = batteryUnrestricted(),
            writeSecureSettingsGranted = writeSecureSettingsGranted(),
            dndAccessGranted = context.hasNotificationPolicyAccess(),
            notificationListenerGranted = context.hasNotificationListenerAccess(),
        )
    }

    private fun usageAccess(): UsageAccessStatus = if (context.hasUsageAccess()) UsageAccessStatus.GRANTED else UsageAccessStatus.DENIED

    private fun hasRecentUsageData(): Boolean {
        val manager = context.getSystemService(UsageStatsManager::class.java) ?: return false
        val end = clock.now().minusSeconds(60)
        val begin = end.minusSeconds(24 * 60 * 60)
        return try {
            val events = manager.queryEvents(begin.toEpochMilli(), end.toEpochMilli()) ?: return false
            events.hasNextEvent()
        } catch (expected: SecurityException) {
            reportFailure("SetupChecker", expected)
            false
        }
    }

    private fun batteryUnrestricted(): Boolean {
        val power = context.getSystemService(PowerManager::class.java) ?: return false
        return power.isIgnoringBatteryOptimizations(context.packageName)
    }

    private fun writeSecureSettingsGranted(): Boolean = context.hasWriteSecureSettingsPermission()
}
