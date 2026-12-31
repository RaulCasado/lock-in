package com.raul.lockin.core.data.importer

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.db.LockInDatabase
import com.raul.lockin.core.data.db.entity.DailyMetricsEntity
import com.raul.lockin.core.data.mapper.toEntity
import com.raul.lockin.core.data.model.LockInConfig
import com.raul.lockin.core.data.repository.ModeStateStore
import com.raul.lockin.core.data.testing.FakeAppInfoProvider
import com.raul.lockin.core.data.testing.TestClock
import com.raul.lockin.core.data.testing.TestConfigRepository
import com.raul.lockin.core.data.testing.TestImportStateStore
import com.raul.lockin.core.data.testing.dateAt
import com.raul.lockin.core.domain.metrics.MetricsCalculator
import com.raul.lockin.core.domain.mode.ModeState
import com.raul.lockin.core.domain.mode.NightRecord
import com.raul.lockin.core.domain.usage.UsageSessionizer
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.usage.UsageEvent
import com.raul.lockin.core.model.usage.UsageEventType
import com.raul.lockin.core.platform.usage.UsageEventReader
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
class ModeNightFingerprintTest {

    private lateinit var database: LockInDatabase
    private lateinit var clock: TestClock
    private lateinit var config: TestConfigRepository
    private lateinit var importState: TestImportStateStore
    private lateinit var modes: FakeModes
    private lateinit var importer: UsageEventImporter
    private val today = LocalDate.of(2026, 11, 14)

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), LockInDatabase::class.java)
            .allowMainThreadQueries().build()
        clock = TestClock(instant = dateAt(today, 22, 0))
        config = TestConfigRepository(LockInConfig(settings = AppSettings(leisurePackages = listOf("com.leisure"))))
        importState = TestImportStateStore()
        modes = FakeModes()
        importer = UsageEventImporter(
            reader = object : UsageEventReader {
                override fun isPermissionGranted() = true
                override fun isUserUnlocked() = true
                override fun isScreenInteractive() = true
                override fun readEvents(begin: Instant, end: Instant) = emptyList<UsageEvent>()
            },
            appInfoProvider = FakeAppInfoProvider(),
            database = database,
            usageEventDao = database.usageEventDao(),
            usageSessionDao = database.usageSessionDao(),
            dailyMetricsDao = database.dailyMetricsDao(),
            pauseEventDao = database.pauseEventDao(),
            configRepository = config,
            importStateStore = importState,
            sessionizer = UsageSessionizer(),
            metricsCalculator = MetricsCalculator(),
            resetCoordinator = com.raul.lockin.core.data.repository.DataResetCoordinator(),
            importStatusStore = ImportStatusStore(),
            clock = clock,
            ioDispatcher = UnconfinedTestDispatcher(),
            modeStateStore = modes,
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `cambiar una noche recalcula ese dia y no otros`() = runTest {
        val oldDay = today.minusDays(5)
        val otherDay = today.minusDays(4)
        storeDay(oldDay)
        storeDay(otherDay)
        importState.setMetricsFingerprint("old-rules")
        importState.setLastImport(clock.now().minusSeconds(3_600))
        importer.import()
        assertThat(database.dailyMetricsDao().get(oldDay.toString())!!.preSleepLeisureSec).isEqualTo(0)

        val previous = oldDay.minusDays(1)
        modes.value = ModeState(
            nights = listOf(NightRecord(oldDay, asleepAt = dateAt(previous, 22), wokeAt = dateAt(oldDay, 7))),
        )
        database.dailyMetricsDao().upsertAll(listOf(existing(otherDay, 777)))
        clock.advanceSeconds(120)
        importer.import()

        assertThat(database.dailyMetricsDao().get(oldDay.toString())!!.preSleepLeisureSec).isEqualTo(1_800)
        assertThat(database.dailyMetricsDao().get(otherDay.toString())!!.screenTimeSec).isEqualTo(777)
    }

    @Test
    fun `una noche que caduca no obliga a recalcular nada`() {
        val old = NightRecord(today.minusDays(60), Instant.EPOCH, Instant.EPOCH)
        val new = NightRecord(today, Instant.EPOCH, Instant.EPOCH)
        fun print(vararg nights: NightRecord) = metricsFingerprint(emptyList(), emptySet(), AppSettings(), nights.toList())

        assertThat(nightDatesChanged(print(old), print())).isEmpty()
        assertThat(nightDatesChanged(print(old), print(new))).containsExactly(today)
    }

    @Test
    fun `la huella cambia con las noches`() {
        val base = metricsFingerprint(listOf("com.leisure"), emptySet())
        val night = NightRecord(today, Instant.EPOCH, Instant.EPOCH)
        assertThat(metricsFingerprint(listOf("com.leisure"), emptySet(), AppSettings(), listOf(night)))
            .isNotEqualTo(base)
        assertThat(metricsFingerprint(listOf("com.leisure"), emptySet(), AppSettings(), listOf(night)).split("|"))
            .hasSize(4)
    }

    private suspend fun storeDay(day: LocalDate) {
        val previous = day.minusDays(1)
        database.usageEventDao().insertAll(
            listOf(
                event("android", UsageEventType.SCREEN_INTERACTIVE, 20, previous),
                event("com.leisure", UsageEventType.ACTIVITY_RESUMED, 21, previous, 30),
                event("com.leisure", UsageEventType.ACTIVITY_PAUSED, 22, previous),
                event("android", UsageEventType.SCREEN_NON_INTERACTIVE, 23, previous, 30),
                event("android", UsageEventType.SCREEN_INTERACTIVE, 7, day),
                event("android", UsageEventType.SCREEN_NON_INTERACTIVE, 8, day),
            ).map { it.toEntity() },
        )
    }

    private fun event(
        pkg: String,
        type: UsageEventType,
        hour: Int,
        day: LocalDate = today,
        minute: Int = 0,
    ) = UsageEvent(pkg, type, dateAt(day, hour, minute))

    private fun existing(date: LocalDate, screen: Long) = DailyMetricsEntity(
        date = date.toString(), screenTimeSec = screen, unlocks = 0, leisureSec = 0, firstHourSec = 0,
        preSleepLeisureSec = 0, screenFreeBlocks = 0, coverageStart = null, coverageEnd = null, appUsageJson = "[]",
    )

    private class FakeModes : ModeStateStore {
        private val flow = MutableStateFlow(ModeState())
        var value: ModeState
            get() = flow.value
            set(value) {
                flow.value = value
            }
        override val mode: Flow<ModeState> = flow
        override suspend fun readMode(): ModeState = flow.value
        override suspend fun updateMode(transform: (ModeState) -> ModeState) {
            flow.value = transform(flow.value)
        }
    }
}
