package com.raul.lockin.work

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.raul.lockin.core.data.repository.ConfigRepository
import com.raul.lockin.core.domain.reminder.ReminderTimes
import com.raul.lockin.core.domain.time.Clock
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.platform.coroutines.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

interface ReminderScheduler {
    fun schedulePeriodic()
    fun reschedule(settings: AppSettings, weekly: Boolean)
}

@Singleton
class WorkManagerReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val clock: Clock,
    private val configRepository: ConfigRepository,
    @ApplicationScope private val scope: CoroutineScope,
) : ReminderScheduler {
    private val workManager: WorkManager by lazy { WorkManager.getInstance(context) }

    override fun schedulePeriodic() {
        scope.launch { schedule(configRepository.settings.first(), ExistingPeriodicWorkPolicy.KEEP) }
    }

    override fun reschedule(settings: AppSettings, weekly: Boolean) = schedule(settings, ExistingPeriodicWorkPolicy.UPDATE, weekly)

    private fun schedule(settings: AppSettings, policy: ExistingPeriodicWorkPolicy, weekly: Boolean? = null) {
        val now = clock.now().atZone(clock.zoneId())
        fun apply(name: String, enabled: Boolean, target: ZonedDateTime) {
            if (enabled) enqueue(name, target, policy) else workManager.cancelUniqueWork(name)
        }
        if (weekly != true) apply(CHECKIN_NAME, settings.dailyReminderEnabled, ReminderTimes.nextDaily(now, settings.dailyReminderTime))
        if (weekly != false) {
            val next = ReminderTimes.nextWeekly(now, settings.weeklyReminderDay, settings.weeklyReminderTime)
            apply(WEEKLY_NAME, settings.weeklyReminderEnabled, next)
        }
    }

    private fun enqueue(name: String, target: ZonedDateTime, policy: ExistingPeriodicWorkPolicy) {
        val type = if (name == CHECKIN_NAME) ReminderNotifications.CHECKIN else ReminderNotifications.WEEKLY
        val days = if (name == CHECKIN_NAME) 1L else 7L
        ReminderNotifications.ensureChannel(context)
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(days, TimeUnit.DAYS)
            .setInitialDelay(ReminderTimes.delayMillis(clock.now().atZone(clock.zoneId()), target), TimeUnit.MILLISECONDS)
            .setNextScheduleTimeOverride(target.toInstant().toEpochMilli())
            .setInputData(workDataOf(ReminderWorker.KEY_TYPE to type)).build()
        workManager.enqueueUniquePeriodicWork(name, policy, request)
    }

    private companion object {
        const val CHECKIN_NAME = "reminder-checkin-periodic"
        const val WEEKLY_NAME = "reminder-weekly-periodic"
    }
}
