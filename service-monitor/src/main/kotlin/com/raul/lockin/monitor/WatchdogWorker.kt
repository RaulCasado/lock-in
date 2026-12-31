package com.raul.lockin.monitor

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.raul.lockin.core.data.importer.UsageImporter
import com.raul.lockin.core.platform.grayscale.GrayscaleController
import com.raul.lockin.core.platform.protection.ProtectionStateStore
import com.raul.lockin.core.platform.protection.ProtectionStatus
import com.raul.lockin.core.platform.protection.ProtectionStatusProvider
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Work executed by the periodic watchdog. Exposed as a plain class so the
 * accessibility-off degradation can be tested without WorkManager.
 */
@Singleton
class WatchdogRunner @Inject constructor(
    private val importer: UsageImporter,
    private val grayscaleController: GrayscaleController,
    private val statusProvider: ProtectionStatusProvider,
    private val statusStore: ProtectionStateStore,
    private val guardian: AccessibilityGuardian,
) {
    suspend fun run(): ProtectionStatus {
        importer.import()
        grayscaleController.restore()
        guardian.check()
        val status = statusProvider.current()
        statusStore.publish(status)
        return status
    }
}

@HiltWorker
class WatchdogWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val runner: WatchdogRunner,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        runner.run()
        return Result.success()
    }
}

object BootAction {
    private val actions = setOf(
        android.content.Intent.ACTION_BOOT_COMPLETED,
        android.content.Intent.ACTION_MY_PACKAGE_REPLACED,
        android.content.Intent.ACTION_USER_UNLOCKED,
    )

    fun shouldStart(action: String?): Boolean = action in actions
}

@Singleton
class MonitorScheduler @Inject constructor(@param:ApplicationContext context: Context) {
    private val workManager: WorkManager by lazy { WorkManager.getInstance(context) }

    fun schedulePeriodic() {
        val request = PeriodicWorkRequestBuilder<WatchdogWorker>(6, TimeUnit.HOURS).build()
        workManager.enqueueUniquePeriodicWork(WATCHDOG_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    private companion object {
        const val WATCHDOG_NAME = "lockin-watchdog-periodic"
    }
}
