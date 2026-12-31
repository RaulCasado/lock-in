package com.raul.lockin.core.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.datastore.ConfigDataStore
import com.raul.lockin.core.data.datastore.StoreHealth
import com.raul.lockin.core.data.db.LockInDatabase
import com.raul.lockin.core.data.db.entity.CheckInEntity
import com.raul.lockin.core.data.db.entity.DailyMetricsEntity
import com.raul.lockin.core.data.importer.ImportStatusStore
import com.raul.lockin.core.data.importer.UsageEventImporter
import com.raul.lockin.core.data.testing.FakeAppInfoProvider
import com.raul.lockin.core.data.testing.TestClock
import com.raul.lockin.core.data.testing.TestConfigRepository
import com.raul.lockin.core.data.testing.TestImportStateStore
import com.raul.lockin.core.data.testing.TestModeStateStore
import com.raul.lockin.core.data.testing.dateAt
import com.raul.lockin.core.domain.checkin.CheckInValidation
import com.raul.lockin.core.domain.checkin.CheckInValidator
import com.raul.lockin.core.domain.metrics.BASELINE_DAYS
import com.raul.lockin.core.domain.metrics.MetricsCalculator
import com.raul.lockin.core.domain.metrics.ProgressBaseline
import com.raul.lockin.core.domain.metrics.progressBaseline
import com.raul.lockin.core.domain.usage.UsageSessionizer
import com.raul.lockin.core.model.checkin.CheckIn
import com.raul.lockin.core.model.review.WeeklyReview
import com.raul.lockin.core.model.usage.UsageEvent
import com.raul.lockin.core.model.usage.UsageEventType
import com.raul.lockin.core.platform.usage.UsageEventReader
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RepositoryTest {

    private lateinit var database: LockInDatabase
    private lateinit var clock: TestClock

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            LockInDatabase::class.java,
        ).allowMainThreadQueries().build()
        clock = TestClock(
            instant = LocalDateTime.of(2026, 11, 20, 9, 0)
                .atZone(java.time.ZoneId.of("Europe/Madrid")).toInstant(),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `metrics repository maps the stored aggregates`() = runTest {
        database.dailyMetricsDao().upsertAll(
            listOf(
                dailyMetrics("2026-11-14", 7_200),
                dailyMetrics("2026-11-15", 3_600),
            ),
        )
        val repository = RoomMetricsRepository(database.dailyMetricsDao())

        assertThat(repository.observeDay(LocalDate.of(2026, 11, 14)).first()!!.screenTimeSec).isEqualTo(7_200)
        assertThat(repository.observeRange(LocalDate.of(2026, 11, 14), LocalDate.of(2026, 11, 15)).first())
            .hasSize(2)
        assertThat(repository.observeRange(LocalDate.of(2026, 11, 16), LocalDate.of(2026, 11, 15)).first())
            .isEmpty()
        assertThat(repository.getDay(LocalDate.of(2026, 11, 14))!!.unlocks).isEqualTo(2)
        assertThat(repository.observeFirstObservedBefore(LocalDate.of(2026, 11, 16), 1).first().single().date)
            .isEqualTo(LocalDate.of(2026, 11, 14))
    }

    @Test
    fun `the start baseline does not change after deleting old metrics`() = runTest {
        val dao = database.dailyMetricsDao()
        val firstSeven = (1..7).map { day ->
            dailyMetrics(
                date = "2024-01-0$day",
                screenTimeSec = (90 + day * 10) * 60L,
            ).copy(leisureSec = (day * 10 + 5) * 60L)
        }
        dao.upsertAll(
            firstSeven +
                dailyMetrics("2024-01-08", 500 * 60L) +
                dailyMetrics("2026-11-20", 999 * 60L),
        )
        val repository = RoomMetricsRepository(dao)
        val today = LocalDate.of(2026, 12, 20)
        val before = progressBaseline(repository.observeFirstObservedBefore(today, BASELINE_DAYS + 1).first(), today)

        dao.deleteBefore("2026-01-01")
        val after = progressBaseline(repository.observeFirstObservedBefore(today, BASELINE_DAYS + 1).first(), today)

        assertThat(before).isEqualTo(ProgressBaseline(screenMinutes = 130, leisureMinutes = 45))
        assertThat(after).isEqualTo(before)
    }

    @Test
    fun `check-in repository validates before saving`() = runTest {
        val repository = RoomCheckInRepository(database.checkInDao(), CheckInValidator(), clock)

        val valid = repository.upsert(checkIn(LocalDate.of(2026, 11, 20), 30))
        assertThat(valid).isEqualTo(CheckInValidation.Valid)
        assertThat(repository.observe(LocalDate.of(2026, 11, 20)).first()).isNotNull()
        assertThat(database.checkInDao().getAll().single().screenTimeMin).isEqualTo(30)

        val invalid = repository.upsert(checkIn(LocalDate.of(2026, 11, 21), -1))
        assertThat(invalid).isInstanceOf(CheckInValidation.Invalid::class.java)
        assertThat(database.checkInDao().getAll()).hasSize(1)
    }

    @Test
    fun `a reset cursor failure leaves Room untouched`() = runTest {
        database.dailyMetricsDao().upsertAll(listOf(dailyMetrics("2026-11-20", 1_000)))
        val failingStore = object : ImportStateStore {
            override val lastImport: Flow<Instant?> = kotlinx.coroutines.flow.flowOf(null)
            override val discardBefore: Flow<Instant?> = kotlinx.coroutines.flow.flowOf(null)
            override val metricsFingerprint: Flow<String?> = kotlinx.coroutines.flow.flowOf(null)
            override suspend fun setLastImport(instant: Instant) = Unit
            override suspend fun setMetricsFingerprint(value: String) = Unit
            override suspend fun markReset(instant: Instant): Unit = throw IOException("datastore unavailable")
        }
        val repository = RoomDataMaintenanceRepository(
            database = database,
            usageEventDao = database.usageEventDao(),
            usageSessionDao = database.usageSessionDao(),
            dailyMetricsDao = database.dailyMetricsDao(),
            checkInDao = database.checkInDao(),
            pauseEventDao = database.pauseEventDao(),
            importStateStore = failingStore,
            resetCoordinator = DataResetCoordinator(),
            clock = clock,
        )

        var failed = false
        try {
            repository.deleteMeasurements()
        } catch (expected: IOException) {
            failed = true
        }

        assertThat(failed).isTrue()
        assertThat(database.dailyMetricsDao().getAll()).hasSize(1)
    }

    @Test
    fun `delete waits for an in-flight import and leaves the database empty`() = runBlocking {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val reader = object : UsageEventReader {
            override fun isPermissionGranted(): Boolean = true
            override fun isUserUnlocked(): Boolean = true
            override fun isScreenInteractive(): Boolean = true
            override fun readEvents(begin: Instant, end: Instant): List<UsageEvent> {
                started.countDown()
                release.await(5, TimeUnit.SECONDS)
                return listOf(
                    UsageEvent("android", UsageEventType.SCREEN_INTERACTIVE, dateAt(clock.today(), 8)),
                    UsageEvent("android", UsageEventType.SCREEN_NON_INTERACTIVE, dateAt(clock.today(), 8, 30)),
                )
            }
        }
        val coordinator = DataResetCoordinator()
        val importState = TestImportStateStore()
        val importer = UsageEventImporter(
            reader = reader,
            appInfoProvider = FakeAppInfoProvider(),
            database = database,
            usageEventDao = database.usageEventDao(),
            usageSessionDao = database.usageSessionDao(),
            dailyMetricsDao = database.dailyMetricsDao(),
            pauseEventDao = database.pauseEventDao(),
            configRepository = TestConfigRepository(),
            importStateStore = importState,
            sessionizer = UsageSessionizer(),
            metricsCalculator = MetricsCalculator(),
            resetCoordinator = coordinator,
            importStatusStore = ImportStatusStore(),
            clock = clock,
            modeStateStore = TestModeStateStore(),
            ioDispatcher = Dispatchers.IO,
        )
        val maintenance = RoomDataMaintenanceRepository(
            database = database,
            usageEventDao = database.usageEventDao(),
            usageSessionDao = database.usageSessionDao(),
            dailyMetricsDao = database.dailyMetricsDao(),
            checkInDao = database.checkInDao(),
            pauseEventDao = database.pauseEventDao(),
            importStateStore = importState,
            resetCoordinator = coordinator,
            clock = clock,
        )

        val importJob = async(Dispatchers.IO) { importer.import() }
        assertThat(started.await(5, TimeUnit.SECONDS)).isTrue()
        val deleteJob = async(Dispatchers.IO) { maintenance.deleteMeasurements() }
        delay(200)
        release.countDown()
        importJob.await()
        deleteJob.await()

        assertThat(database.usageEventDao().count()).isEqualTo(0)
        assertThat(database.dailyMetricsDao().getAll()).isEmpty()
        assertThat(importState.value).isEqualTo(clock.now())
        assertThat(importState.discardValue).isEqualTo(clock.now())
    }

    @Test
    fun `data maintenance clears measurements and advances the cursor`() = runTest {
        database.dailyMetricsDao().upsertAll(listOf(dailyMetrics("2026-11-20", 1_000)))
        database.checkInDao().upsert(
            CheckInEntity(
                date = "2026-11-20",
                screenTimeMin = 10,
                unlocks = 1,
                leisureMin = 2,
                firstHourClean = true,
                nightClean = true,
                screenFreeBlock = false,
                note = "",
                mood = null,
                updatedAt = 0,
            ),
        )
        val importState = TestImportStateStore()
        val repository = RoomDataMaintenanceRepository(
            database = database,
            usageEventDao = database.usageEventDao(),
            usageSessionDao = database.usageSessionDao(),
            dailyMetricsDao = database.dailyMetricsDao(),
            checkInDao = database.checkInDao(),
            pauseEventDao = database.pauseEventDao(),
            importStateStore = importState,
            resetCoordinator = DataResetCoordinator(),
            clock = clock,
        )

        repository.deleteMeasurements()

        assertThat(database.dailyMetricsDao().getAll()).isEmpty()
        assertThat(database.checkInDao().getAll()).isEmpty()
        assertThat(importState.value).isEqualTo(clock.now())
        assertThat(importState.discardValue).isEqualTo(clock.now())
    }

    @Test
    fun `data maintenance clears weekly reviews too and keeps the rest of the config`() = runTest {
        val directory = Files.createTempDirectory("lockin-repo").toFile()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val dataStore = PreferenceDataStoreFactory.create(
                scope = scope,
                produceFile = { File(directory, "config.preferences_pb") },
            )
            val store = ConfigDataStore(dataStore, StoreHealth(), clock)
            store.completeOnboarding(com.raul.lockin.core.model.config.Preset.STRICT)
            store.saveWeeklyReview(
                WeeklyReview(
                    isoWeek = "2026-W47",
                    weekStart = LocalDate.of(2026, 11, 16),
                    achievement = "Caminé",
                    pattern = "Noche",
                    experiment = "Cargar fuera",
                    savedAt = clock.now(),
                ),
            )
            store.updateSettings { it.copy(homePackages = listOf("com.inicio")) }
            store.setPreset(com.raul.lockin.core.model.config.Preset.SOFT)
            database.dailyMetricsDao().upsertAll(listOf(dailyMetrics("2026-11-20", 1_000)))
            val repository = RoomDataMaintenanceRepository(
                database = database,
                usageEventDao = database.usageEventDao(),
                usageSessionDao = database.usageSessionDao(),
                dailyMetricsDao = database.dailyMetricsDao(),
                checkInDao = database.checkInDao(),
                pauseEventDao = database.pauseEventDao(),
                importStateStore = store,
                resetCoordinator = DataResetCoordinator(),
                clock = clock,
            )

            repository.deleteMeasurements()

            val config = store.config.first()
            assertThat(database.dailyMetricsDao().getAll()).isEmpty()
            assertThat(config.weeklyReviews).isEmpty()
            assertThat(config.settings.preset).isEqualTo(com.raul.lockin.core.model.config.Preset.STRICT)
            assertThat(config.settings.homePackages).containsExactly("com.inicio")
            clock.advanceSeconds(24 * 60 * 60)
            assertThat(store.config.first().settings.preset)
                .isEqualTo(com.raul.lockin.core.model.config.Preset.SOFT)
            assertThat(store.config.first().weeklyReviews).isEmpty()
        } finally {
            scope.cancel()
            directory.deleteRecursively()
        }
    }

    private fun dailyMetrics(date: String, screenTimeSec: Long) = DailyMetricsEntity(
        date = date,
        screenTimeSec = screenTimeSec,
        unlocks = 2,
        leisureSec = 600,
        firstHourSec = 300,
        preSleepLeisureSec = 60,
        screenFreeBlocks = 1,
        coverageStart = 1_000,
        coverageEnd = 2_000,
        appUsageJson = "[]",
    )

    private fun checkIn(date: LocalDate, screenTimeMin: Int) = CheckIn(
        date = date,
        screenTimeMin = screenTimeMin,
        unlocks = 1,
        leisureMin = 2,
        firstHourClean = true,
        nightClean = true,
        screenFreeBlock = false,
        updatedAt = clock.now(),
    )
}
