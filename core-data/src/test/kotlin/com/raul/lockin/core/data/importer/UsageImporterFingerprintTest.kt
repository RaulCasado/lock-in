package com.raul.lockin.core.data.importer

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.db.LockInDatabase
import com.raul.lockin.core.data.db.entity.DailyMetricsEntity
import com.raul.lockin.core.data.mapper.toEntity
import com.raul.lockin.core.data.testing.FakeAppInfoProvider
import com.raul.lockin.core.data.testing.TestClock
import com.raul.lockin.core.data.testing.TestConfigRepository
import com.raul.lockin.core.data.testing.TestImportStateStore
import com.raul.lockin.core.data.testing.TestModeStateStore
import com.raul.lockin.core.data.testing.dateAt
import com.raul.lockin.core.domain.metrics.MetricsCalculator
import com.raul.lockin.core.domain.usage.UsageSessionizer
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.plan.DailyGoals
import com.raul.lockin.core.model.usage.UsageEvent
import com.raul.lockin.core.model.usage.UsageEventType
import com.raul.lockin.core.platform.usage.UsageEventReader
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UsageImporterFingerprintTest {

    private lateinit var database: LockInDatabase
    private lateinit var reader: FakeReader
    private lateinit var clock: TestClock
    private lateinit var configRepository: TestConfigRepository
    private lateinit var importState: TestImportStateStore
    private lateinit var importer: UsageEventImporter

    private val today = LocalDate.of(2026, 11, 14)

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            LockInDatabase::class.java,
        ).allowMainThreadQueries().build()
        reader = FakeReader()
        clock = TestClock(instant = dateAt(today, 22, 0))
        configRepository = TestConfigRepository()
        importState = TestImportStateStore()
        importer = UsageEventImporter(
            reader = reader,
            appInfoProvider = FakeAppInfoProvider(),
            database = database,
            usageEventDao = database.usageEventDao(),
            usageSessionDao = database.usageSessionDao(),
            dailyMetricsDao = database.dailyMetricsDao(),
            pauseEventDao = database.pauseEventDao(),
            configRepository = configRepository,
            importStateStore = importState,
            sessionizer = UsageSessionizer(),
            metricsCalculator = MetricsCalculator(),
            resetCoordinator = com.raul.lockin.core.data.repository.DataResetCoordinator(),
            importStatusStore = ImportStatusStore(),
            clock = clock,
            modeStateStore = TestModeStateStore(),
            ioDispatcher = UnconfinedTestDispatcher(),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `la huella antigua de tres partes conserva los lanzadores ignorados`() {
        assertThat(ignoredPackagesOf("2|com.instagram.android|org.old.launcher,com.raul.lockin"))
            .containsExactly("org.old.launcher", "com.raul.lockin")
    }

    @Test
    fun `la huella nueva de cuatro partes conserva los lanzadores ignorados`() {
        val fingerprint = metricsFingerprint(
            listOf("com.instagram.android"),
            setOf("org.old.launcher"),
            AppSettings(firstHourMinutes = 30, preSleepBufferMinutes = 120, screenFreeBlockMinutes = 30),
        )

        assertThat(fingerprint.split("|")).hasSize(4)
        assertThat(ignoredPackagesOf(fingerprint)).containsExactly("org.old.launcher")
    }

    @Test
    fun `cambiar cada duracion cambia la huella`() {
        val base = metricsFingerprint(listOf("com.instagram.android"), setOf("org.launcher"))
        assertThat(metricsFingerprint(listOf("com.instagram.android"), setOf("org.launcher"), AppSettings(firstHourMinutes = 30)))
            .isNotEqualTo(base)
        assertThat(metricsFingerprint(listOf("com.instagram.android"), setOf("org.launcher"), AppSettings(preSleepBufferMinutes = 60)))
            .isNotEqualTo(base)
        assertThat(metricsFingerprint(listOf("com.instagram.android"), setOf("org.launcher"), AppSettings(screenFreeBlockMinutes = 30)))
            .isNotEqualTo(base)
    }

    @Test
    fun `cambiar la duracion de un bloque recalcula los dias guardados`() = runTest {
        val oldDay = today.minusDays(5)
        storeEvents(
            event("android", UsageEventType.SCREEN_INTERACTIVE, 9, minute = 45, date = oldDay),
            event("com.example", UsageEventType.ACTIVITY_RESUMED, 10, date = oldDay),
            event("com.example", UsageEventType.ACTIVITY_PAUSED, 11, date = oldDay),
            event("android", UsageEventType.SCREEN_NON_INTERACTIVE, 11, minute = 15, date = oldDay),
        )
        importState.setMetricsFingerprint("old-rules")
        importState.setLastImport(clock.now().minusSeconds(3_600))
        importer.import()
        assertThat(database.dailyMetricsDao().get(oldDay.toString())!!.screenFreeBlocks).isEqualTo(1)

        configRepository.updateSettings { it.copy(screenFreeBlockMinutes = 30) }
        clock.advanceSeconds(120)
        importer.import()

        assertThat(database.dailyMetricsDao().get(oldDay.toString())!!.screenFreeBlocks).isEqualTo(2)
    }

    @Test
    fun `cambiar solo una meta no recalcula nada`() = runTest {
        importer.import()
        val savedFingerprint = importState.fingerprintValue
        val oldDay = today.minusDays(5)
        database.dailyMetricsDao().upsertAll(listOf(existingMetric(oldDay, screenTimeSec = 123)))
        configRepository.updateSettings { it.copy(goals = com.raul.lockin.core.model.plan.DailyGoals(unlocksMax = 60)) }
        clock.advanceSeconds(120)

        importer.import()

        assertThat(importState.fingerprintValue).isEqualTo(savedFingerprint)
        assertThat(database.dailyMetricsDao().get(oldDay.toString())!!.screenTimeSec).isEqualTo(123)
    }

    private suspend fun storeEvents(vararg events: UsageEvent) {
        database.usageEventDao().insertAll(events.map { it.toEntity() })
    }

    private fun existingMetric(date: LocalDate, screenTimeSec: Long): DailyMetricsEntity = DailyMetricsEntity(
        date = date.toString(),
        screenTimeSec = screenTimeSec,
        unlocks = 0,
        leisureSec = 0,
        firstHourSec = 0,
        preSleepLeisureSec = 0,
        screenFreeBlocks = 0,
        coverageStart = null,
        coverageEnd = null,
        appUsageJson = "[]",
    )

    private fun event(
        packageName: String,
        type: UsageEventType,
        hour: Int,
        minute: Int = 0,
        date: LocalDate = today,
    ): UsageEvent = UsageEvent(packageName, type, dateAt(date, hour, minute))

    private class FakeReader : UsageEventReader {
        override fun isPermissionGranted(): Boolean = true
        override fun isUserUnlocked(): Boolean = true
        override fun isScreenInteractive(): Boolean = true
        override fun readEvents(begin: Instant, end: Instant): List<UsageEvent> = emptyList()
    }
}
