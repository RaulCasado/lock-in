package com.raul.lockin.monitor

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import com.raul.lockin.core.model.protection.AccessibilityState
import com.raul.lockin.core.platform.protection.ProtectionLevel
import com.raul.lockin.core.platform.protection.ProtectionStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MonitorNotificationFactory @Inject constructor(@param:ApplicationContext private val context: Context) {
    fun ensureChannel() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.monitor_channel),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.monitor_channel_description)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    fun build(status: ProtectionStatus?, count: Int = 0): Notification {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val pending = launch?.let {
            PendingIntent.getActivity(
                context,
                0,
                it,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }
        val active = status?.level == ProtectionLevel.ACTIVE
        val title = context.getString(if (active) R.string.monitor_title_active else R.string.monitor_title_degraded)
        val reason = when {
            status == null -> context.getString(R.string.monitor_reason_checking)
            status.accessibility == AccessibilityState.STOPPED -> context.getString(R.string.monitor_reason_stopped)
            status.accessibility == AccessibilityState.DISABLED -> context.getString(R.string.monitor_reason_accessibility)
            !status.usageAccessGranted -> context.getString(R.string.monitor_reason_usage)
            status.overlayError != null -> context.getString(R.string.monitor_reason_overlay)
            else -> context.getString(R.string.monitor_body_active)
        }
        val body = if (active) reason else reason + " · " + context.getString(R.string.monitor_body_degraded)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setShowWhen(false)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .apply { if (pending != null) setContentIntent(pending) }
        if (!active && status != null && status.accessibility != AccessibilityState.RUNNING) {
            builder.setSubText(context.getString(R.string.monitor_open_settings))
        }
        if (count > 0) builder.setNumber(count)
        return builder.build()
    }

    companion object {
        const val CHANNEL_ID = "lockin_monitor"
        const val NOTIFICATION_ID = 1001
    }
}
