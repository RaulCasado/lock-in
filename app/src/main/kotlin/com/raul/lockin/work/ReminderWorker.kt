package com.raul.lockin.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.raul.lockin.core.data.repository.ConfigRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

@HiltWorker
class ReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val configRepository: ConfigRepository,
    private val reminderScheduler: ReminderScheduler,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val settings = configRepository.settings.first()
        val type = inputData.getString(KEY_TYPE) ?: ReminderNotifications.CHECKIN
        val weekly = type == ReminderNotifications.WEEKLY
        if (!(if (weekly) settings.weeklyReminderEnabled else settings.dailyReminderEnabled)) return Result.success()
        ReminderNotifications.post(applicationContext, type)
        reminderScheduler.reschedule(settings, weekly)
        return Result.success()
    }

    companion object {
        const val KEY_TYPE = "reminder_type"
    }
}
