package com.raul.lockin.monitor

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.raul.lockin.core.domain.protection.AccessibilityRecovery
import com.raul.lockin.core.domain.protection.RecoveryAction
import com.raul.lockin.core.domain.time.Clock
import com.raul.lockin.core.model.protection.AccessibilityState
import com.raul.lockin.core.platform.log.reportFailure
import com.raul.lockin.core.platform.protection.AccessibilityProbe
import com.raul.lockin.core.platform.protection.AccessibilityRestarter
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Where the guardian tells the user that Lock In could not bring the pauses back alone. */
interface ProtectionAlerts {
    fun show(state: AccessibilityState)
    fun clear()
}

/**
 * Keeps the pause engine alive. The monitor service calls [check] every minute and the watchdog
 * every few hours. A service Android stopped is restarted ([AccessibilityRecovery] says when and
 * how often); when that is not possible or does not help, the user gets one alert per incident,
 * and the alert goes away as soon as the service runs again.
 */
@Singleton
class AccessibilityGuardian @Inject constructor(
    private val probe: AccessibilityProbe,
    private val restarter: AccessibilityRestarter,
    private val alerts: ProtectionAlerts,
    private val clock: Clock,
) {
    private val recovery = AccessibilityRecovery()
    private val mutex = Mutex()
    private var alerted: AccessibilityState? = null

    suspend fun check(): AccessibilityState = mutex.withLock {
        restarter.finishPendingRepair()
        val state = probe.state()
        when (recovery.next(state, clock.now(), restarter.canRestart())) {
            RecoveryAction.NONE -> clearAlert()
            RecoveryAction.WAIT -> Unit
            RecoveryAction.RESTART -> restarter.restart()
            RecoveryAction.ASK_USER -> alert(state)
        }
        state
    }

    /** "Reactivar ahora" in the app: the user asked, so no grace period and no limit. */
    suspend fun repairNow(): Boolean = mutex.withLock {
        if (restarter.finishPendingRepair()) return@withLock true
        probe.state() == AccessibilityState.STOPPED && restarter.restart()
    }

    private fun alert(state: AccessibilityState) {
        if (alerted == state) return
        alerted = state
        alerts.show(state)
    }

    private fun clearAlert() {
        // Always, even if nothing was shown here: the alert outlives a process that Android killed.
        alerted = null
        alerts.clear()
    }
}

@Singleton
class NotificationProtectionAlerts @Inject constructor(@param:ApplicationContext private val context: Context) : ProtectionAlerts {

    override fun show(state: AccessibilityState) {
        ensureChannel()
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val pending = launch?.let {
            PendingIntent.getActivity(context, 1, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        val (title, body) = when (state) {
            AccessibilityState.DISABLED -> R.string.alert_disabled_title to R.string.alert_disabled_body
            else -> R.string.alert_stopped_title to R.string.alert_stopped_body
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle(context.getString(title))
            .setContentText(context.getString(body))
            .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(body)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .apply { if (pending != null) setContentIntent(pending) }
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (expected: SecurityException) {
            reportFailure("AccessibilityGuardian", expected)
            // Notifications denied: the banner in the app still explains it.
        }
    }

    override fun clear() {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    private fun ensureChannel() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.alert_channel),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply { description = context.getString(R.string.alert_channel_description) }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "lockin_alerts"
        const val NOTIFICATION_ID = 1002
    }
}
