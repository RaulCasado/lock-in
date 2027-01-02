package com.raul.lockin

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.raul.lockin.core.platform.locale.AppLocaleStore
import com.raul.lockin.core.platform.log.reportFailure
import com.raul.lockin.monitor.MonitorScheduler
import com.raul.lockin.monitor.MonitorService
import com.raul.lockin.quiet.AndroidQuietSync
import com.raul.lockin.work.ImportTriggers
import com.raul.lockin.work.ReminderScheduler
import com.raul.lockin.work.UsageImportScheduler
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class LockInApplication :
    Application(),
    Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var importScheduler: UsageImportScheduler

    @Inject
    lateinit var monitorScheduler: MonitorScheduler

    @Inject
    lateinit var reminderScheduler: ReminderScheduler

    @Inject
    lateinit var quietSync: AndroidQuietSync

    private var importTriggerReceiver: BroadcastReceiver? = null

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        AppLocaleStore.restore(this)
        importScheduler.schedulePeriodic()
        importScheduler.enqueueNow()
        monitorScheduler.schedulePeriodic()
        reminderScheduler.schedulePeriodic()
        startMonitorService()
        registerImportTriggerReceiver()
        quietSync.start()
    }

    private fun startMonitorService() {
        try {
            androidx.core.content.ContextCompat.startForegroundService(
                this,
                android.content.Intent(this, MonitorService::class.java),
            )
        } catch (expected: android.app.ForegroundServiceStartNotAllowedException) {
            reportFailure("LockInApplication", expected)
            // The user can still use the app; the boot receiver will retry.
        } catch (expected: SecurityException) {
            reportFailure("LockInApplication", expected)
            // Notification/service restriction; monitoring is degraded honestly.
        }
    }

    private fun registerImportTriggerReceiver() {
        if (importTriggerReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (ImportTriggers.shouldEnqueue(intent.action)) {
                    AppLocaleStore.rememberCurrent(context)
                    quietSync.sync()
                    importScheduler.enqueueNow()
                }
            }
        }
        importTriggerReceiver = receiver
        ContextCompat.registerReceiver(
            this,
            receiver,
            ImportTriggers.intentFilter(),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }
}
