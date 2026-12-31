package com.raul.lockin.work

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.repository.ConfigRepository
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.testing.FakeClock
import com.raul.lockin.testing.FakeConfigRepository
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WorkManagerReminderSchedulerTest {

    private val zone = ZoneId.of("Europe/Madrid")
    private val checkin = "reminder-checkin-periodic"
    private val weekly = "reminder-weekly-periodic"
    private lateinit var context: Application

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
    }

    @After
    fun tearDown() {
        WorkManagerTestInitHelper.closeWorkDatabase()
    }

    @Test
    fun `abrir la app programa los dos avisos en su hora`() {
        val clock = clockAt(2026, 11, 14, 21, 0)
        val scheduler = scheduler(clock)

        scheduler.schedulePeriodic()

        assertThat(next(checkin)).isEqualTo(millis(2026, 11, 14, 22, 0))
        assertThat(next(weekly)).isEqualTo(millis(2026, 11, 15, 17, 0))
    }

    @Test
    fun `abrir a las 22 y 01 con KEEP no salta el aviso retrasado`() {
        val clock = clockAt(2026, 11, 14, 21, 0)
        val scheduler = scheduler(clock)
        scheduler.schedulePeriodic()
        val before = next(checkin)

        clock.set(LocalDateTime.of(2026, 11, 14, 22, 1))
        scheduler.schedulePeriodic()

        assertThat(before).isEqualTo(millis(2026, 11, 14, 22, 0))
        assertThat(next(checkin)).isEqualTo(before)
    }

    @Test
    fun `cambiar la hora reprograma solo ese aviso`() {
        val clock = clockAt(2026, 11, 14, 21, 0)
        val scheduler = scheduler(clock)
        scheduler.schedulePeriodic()

        scheduler.reschedule(weekly = false, settings = AppSettings(dailyReminderTime = LocalTime.of(6, 30)))

        assertThat(next(checkin)).isEqualTo(millis(2026, 11, 15, 6, 30))
        assertThat(next(weekly)).isEqualTo(millis(2026, 11, 15, 17, 0))
    }

    @Test
    fun `cambiar el dia y la hora semanal reprograma ese aviso`() {
        val clock = clockAt(2026, 11, 14, 21, 0)
        val scheduler = scheduler(clock)
        scheduler.schedulePeriodic()

        scheduler.reschedule(
            weekly = true,
            settings =
                AppSettings(weeklyReminderDay = java.time.DayOfWeek.WEDNESDAY, weeklyReminderTime = LocalTime.of(9, 0)),
        )

        assertThat(next(weekly)).isEqualTo(millis(2026, 11, 18, 9, 0))
        assertThat(next(checkin)).isEqualTo(millis(2026, 11, 14, 22, 0))
    }

    @Test
    fun `apagar un aviso lo quita y deja el otro`() {
        val clock = clockAt(2026, 11, 14, 21, 0)
        val scheduler = scheduler(clock)
        scheduler.schedulePeriodic()

        val onlyWeekly = AppSettings(dailyReminderEnabled = false)
        scheduler.reschedule(weekly = false, settings = onlyWeekly)
        assertThat(nextOrNull(checkin)).isNull()
        assertThat(next(weekly)).isEqualTo(millis(2026, 11, 15, 17, 0))

        scheduler.reschedule(weekly = true, settings = onlyWeekly.copy(weeklyReminderEnabled = false))
        assertThat(nextOrNull(weekly)).isNull()
    }

    @Test
    fun `el aviso diario conserva la hora local en los dos cambios de hora`() {
        val spring = clockAt(2027, 3, 27, 21, 0)
        val springScheduler = scheduler(spring)
        springScheduler.schedulePeriodic()
        spring.set(LocalDateTime.of(2027, 3, 27, 22, 0))
        springScheduler.reschedule(weekly = false, settings = AppSettings(dailyReminderTime = LocalTime.of(22, 0)))
        assertThat(next(checkin)).isEqualTo(millis(2027, 3, 28, 22, 0))

        val autumn = clockAt(2026, 10, 24, 22, 0)
        val autumnScheduler = scheduler(autumn)
        autumnScheduler.reschedule(weekly = false, settings = AppSettings(dailyReminderTime = LocalTime.of(22, 0)))
        assertThat(next(checkin)).isEqualTo(millis(2026, 10, 25, 22, 0))
    }

    @Test
    fun `abrir la app no espera a que se lean los ajustes`() {
        val settings = MutableSharedFlow<AppSettings>(replay = 1)
        val repository = object : ConfigRepository by FakeConfigRepository() {
            override val settings = settings
        }
        val scheduler = scheduler(clockAt(2026, 11, 14, 21, 0), repository)

        val opening = thread(isDaemon = true) { scheduler.schedulePeriodic() }
        opening.join(5_000)

        assertThat(opening.isAlive).isFalse()
        assertThat(nextOrNull(checkin)).isNull()
        settings.tryEmit(AppSettings(dailyReminderTime = LocalTime.of(23, 0)))
        assertThat(next(checkin)).isEqualTo(millis(2026, 11, 14, 23, 0))
    }

    private fun scheduler(clock: FakeClock, repository: ConfigRepository = FakeConfigRepository()) =
        WorkManagerReminderScheduler(context, clock, repository, CoroutineScope(Dispatchers.Unconfined))

    private fun clockAt(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
    ) = FakeClock(zone = zone).also { it.set(LocalDateTime.of(year, month, day, hour, minute)) }

    private fun millis(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
    ): Long = LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun next(name: String): Long = nextOrNull(name) ?: error("sin trabajo activo para $name")

    private fun nextOrNull(name: String): Long? = WorkManager.getInstance(context)
        .getWorkInfosForUniqueWork(name).get()
        .filter { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING }
        .maxOfOrNull { it.nextScheduleTimeMillis }
}
