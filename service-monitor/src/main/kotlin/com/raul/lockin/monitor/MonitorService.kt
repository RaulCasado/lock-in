package com.raul.lockin.monitor

import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.raul.lockin.core.data.importer.UsageImporter
import com.raul.lockin.core.platform.coroutines.ApplicationScope
import com.raul.lockin.core.platform.grayscale.GrayscaleController
import com.raul.lockin.core.platform.log.reportFailure
import com.raul.lockin.core.platform.protection.ProtectionStateStore
import com.raul.lockin.core.platform.protection.ProtectionStatusProvider
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MonitorService : Service() {

    @Inject
    lateinit var importer: UsageImporter

    @Inject
    lateinit var grayscaleController: GrayscaleController

    @Inject
    lateinit var statusProvider: ProtectionStatusProvider

    @Inject
    lateinit var statusStore: ProtectionStateStore

    @Inject
    lateinit var notifications: MonitorNotificationFactory

    @Inject
    lateinit var guardian: AccessibilityGuardian

    @Inject
    @ApplicationScope
    lateinit var scope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        notifications.ensureChannel()
    }

    private var loops: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundNow()
        // Every app open starts the service again: run one set of loops, not one per start.
        if (loops?.isActive == true) return START_STICKY
        val newLoops = SupervisorJob(scope.coroutineContext[Job])
        loops = newLoops
        scope.launch(newLoops) {
            importer.import()
            while (isActive) {
                grayscaleController.restore()
                // Brings back an accessibility service Android stopped before the
                // status is published, so the notification shows what is true now.
                guardian.check()
                statusStore.publish(statusProvider.current())
                delay(STATUS_INTERVAL_MS)
            }
        }
        scope.launch(newLoops) {
            statusStore.status.filterNotNull().collect { status ->
                try {
                    NotificationManagerCompat.from(this@MonitorService)
                        .notify(MonitorNotificationFactory.NOTIFICATION_ID, notifications.build(status))
                } catch (expected: SecurityException) {
                    reportFailure("MonitorService", expected)
                    // POST_NOTIFICATIONS revoked: the FGS remains, the status is not updated.
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        loops?.cancel()
        loops = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startForegroundNow() {
        val notification = notifications.build(statusProvider.current())
        try {
            ServiceCompat.startForeground(
                this,
                MonitorNotificationFactory.NOTIFICATION_ID,
                notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } catch (expected: android.app.ForegroundServiceStartNotAllowedException) {
            reportFailure("MonitorService", expected)
            stopSelf()
        } catch (expected: SecurityException) {
            reportFailure("MonitorService", expected)
            stopSelf()
        }
    }

    private companion object {
        const val STATUS_INTERVAL_MS = 60_000L
    }
}
