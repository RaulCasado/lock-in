package com.raul.lockin.monitor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.raul.lockin.core.platform.log.reportFailure
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {

    @Inject
    lateinit var scheduler: MonitorScheduler

    override fun onReceive(context: Context, intent: Intent) {
        if (!BootAction.shouldStart(intent.action)) return
        scheduler.schedulePeriodic()
        try {
            ContextCompat.startForegroundService(
                context,
                Intent(context, MonitorService::class.java),
            )
        } catch (expected: android.app.ForegroundServiceStartNotAllowedException) {
            reportFailure("BootReceiver", expected)
            // The next app open retries; monitoring is degraded honestly.
        } catch (expected: SecurityException) {
            reportFailure("BootReceiver", expected)
            // The user can still open the app and see the degraded state.
        }
    }
}
