package com.raul.lockin.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.raul.lockin.core.data.importer.ImportResult
import com.raul.lockin.core.data.importer.UsageImporter
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@HiltWorker
class UsageImportWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val importer: UsageImporter,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = when (importer.import()) {
        is ImportResult.Success,
        ImportResult.NoPermission,
        ImportResult.UpToDate,
        -> Result.success()

        ImportResult.UserLocked,
        is ImportResult.Failed,
        -> if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.failure()
    }

    private companion object {
        const val MAX_RETRIES = 3
    }
}

@Singleton
class UsageImportScheduler @Inject constructor(@ApplicationContext context: Context) {
    private val workManager: WorkManager by lazy { WorkManager.getInstance(context) }

    fun schedulePeriodic() {
        val request = PeriodicWorkRequestBuilder<UsageImportWorker>(PERIOD_HOURS, TimeUnit.HOURS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniquePeriodicWork(
            PERIODIC_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    fun enqueueNow() {
        val request = OneTimeWorkRequestBuilder<UsageImportWorker>()
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(NOW_NAME, ExistingWorkPolicy.KEEP, request)
    }

    private companion object {
        const val PERIOD_HOURS = 6L
        const val BACKOFF_SECONDS = 30L
        const val PERIODIC_NAME = "usage-import-periodic"
        const val NOW_NAME = "usage-import-now"
    }
}
