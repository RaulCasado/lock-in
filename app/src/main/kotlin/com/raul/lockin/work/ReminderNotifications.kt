package com.raul.lockin.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.raul.lockin.MainActivity
import com.raul.lockin.R
import com.raul.lockin.core.platform.log.reportFailure

object ReminderNotifications {

    const val CHECKIN = "checkin"
    const val WEEKLY = "weekly"

    private const val CHANNEL_ID = "lockin_reminders"
    private const val CHECKIN_ID = 2001
    private const val WEEKLY_ID = 2002

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.reminders_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.reminders_channel_description)
            setShowBadge(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun post(context: Context, type: String): Boolean {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        ensureChannel(context)
        val content = when (type) {
            WEEKLY -> Content(
                id = WEEKLY_ID,
                title = context.getString(R.string.reminders_weekly_title),
                text = context.getString(R.string.reminders_weekly_body),
            )

            else -> Content(
                id = CHECKIN_ID,
                title = context.getString(R.string.reminders_checkin_title),
                text = context.getString(R.string.reminders_checkin_body),
            )
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            content.id,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(content.title)
            .setContentText(content.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content.text))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(content.id, notification)
            true
        } catch (expected: SecurityException) {
            reportFailure("ReminderNotifications", expected)
            false
        }
    }

    private data class Content(
        val id: Int,
        val title: String,
        val text: String,
    )
}
