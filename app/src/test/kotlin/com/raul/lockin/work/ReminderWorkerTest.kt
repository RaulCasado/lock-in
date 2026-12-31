package com.raul.lockin.work

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.model.LockInConfig
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.testing.FakeConfigRepository
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReminderWorkerTest {

    private val context: Application = ApplicationProvider.getApplicationContext()
    private val notificationManager: NotificationManager by lazy {
        context.getSystemService(NotificationManager::class.java)
    }

    @Before
    fun setUp() {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notificationManager.cancelAll()
    }

    @Test
    fun `el aviso diario encendido sale y reprograma su siguiente vez`() = runBlocking {
        val repository = repository(AppSettings(dailyReminderEnabled = true, weeklyReminderEnabled = false))
        val scheduler = RecordingScheduler()

        val result = work(ReminderNotifications.CHECKIN, repository, scheduler)

        assertThat(result).isEqualTo(ListenableWorker.Result.success())
        assertThat(notifications()).isEqualTo(1)
        assertThat(scheduler.daily).isEqualTo(1)
        assertThat(scheduler.weekly).isEqualTo(0)
    }

    @Test
    fun `el aviso diario apagado no sale aunque el trabajo este en marcha`() = runBlocking {
        val repository = repository(AppSettings(dailyReminderEnabled = false, weeklyReminderEnabled = true))
        val scheduler = RecordingScheduler()

        val result = work(ReminderNotifications.CHECKIN, repository, scheduler)

        assertThat(result).isEqualTo(ListenableWorker.Result.success())
        assertThat(notifications()).isEqualTo(0)
        assertThat(scheduler.daily).isEqualTo(0)
    }

    @Test
    fun `la revision semanal apagada no sale aunque el diario este encendido`() = runBlocking {
        val repository = repository(AppSettings(dailyReminderEnabled = true, weeklyReminderEnabled = false))
        val scheduler = RecordingScheduler()

        val result = work(ReminderNotifications.WEEKLY, repository, scheduler)

        assertThat(result).isEqualTo(ListenableWorker.Result.success())
        assertThat(notifications()).isEqualTo(0)
        assertThat(scheduler.weekly).isEqualTo(0)
    }

    @Test
    fun `la revision semanal encendida sale`() = runBlocking {
        val repository = repository(AppSettings(dailyReminderEnabled = false, weeklyReminderEnabled = true))
        val scheduler = RecordingScheduler()

        val result = work(ReminderNotifications.WEEKLY, repository, scheduler)

        assertThat(result).isEqualTo(ListenableWorker.Result.success())
        assertThat(notifications()).isEqualTo(1)
        assertThat(scheduler.weekly).isEqualTo(1)
    }

    private fun repository(settings: AppSettings) = FakeConfigRepository(
        LockInConfig(settings = settings),
    )

    private fun notifications(): Int = shadowOf(notificationManager).allNotifications.size

    private suspend fun work(type: String, repository: FakeConfigRepository, scheduler: ReminderScheduler): ListenableWorker.Result {
        val worker = TestListenableWorkerBuilder<ReminderWorker>(context)
            .setInputData(workDataOf(ReminderWorker.KEY_TYPE to type))
            .setWorkerFactory(
                object : WorkerFactory() {
                    override fun createWorker(
                        appContext: Context,
                        workerClassName: String,
                        workerParameters: WorkerParameters,
                    ): ListenableWorker = ReminderWorker(appContext, workerParameters, repository, scheduler)
                },
            )
            .build()
        return worker.doWork()
    }

    private class RecordingScheduler : ReminderScheduler {
        var daily = 0
        var weekly = 0

        override fun schedulePeriodic() = Unit

        override fun reschedule(settings: AppSettings, weekly: Boolean) {
            if (weekly) this.weekly++ else daily++
        }
    }
}
