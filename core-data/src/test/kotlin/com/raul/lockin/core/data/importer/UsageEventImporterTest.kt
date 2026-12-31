package com.raul.lockin.core.data.importer

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.db.LockInDatabase
import com.raul.lockin.core.data.db.entity.DailyMetricsEntity
import com.raul.lockin.core.data.db.entity.PauseEventEntity
import com.raul.lockin.core.data.mapper.toEntity
import com.raul.lockin.core.data.mapper.toModel
import com.raul.lockin.core.data.testing.FakeAppInfoProvider
import com.raul.lockin.core.data.testing.TestClock
import com.raul.lockin.core.data.testing.TestConfigRepository
import com.raul.lockin.core.data.testing.TestImportStateStore
import com.raul.lockin.core.data.testing.TestModeStateStore
import com.raul.lockin.core.data.testing.dateAt
import com.raul.lockin.core.domain.metrics.MetricsCalculator
import com.raul.lockin.core.domain.usage.UsageSessionizer
import com.raul.lockin.core.model.usage.UsageEvent
import com.raul.lockin.core.model.usage.UsageEventType
import com.raul.lockin.core.platform.usage.UsageEventReader
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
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
@Suppress("TooManyFunctions")
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UsageEventImporterTest {

    private lateinit var database: LockInDatabase
    private lateinit var reader: FakeReader
    private lateinit var appInfo: FakeAppInfoProvider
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
        appInfo = FakeAppInfoProvider()
        clock = TestClock(instant = dateAt(today, 22, 0))
        configRepository = TestConfigRepository()
        importState = TestImportStateStore()
        importer = UsageEventImporter(
            reader = reader,
            appInfoProvider = appInfo,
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
    fun `first import inserts events and calculates today`() = runTest {
        reader.events = listOf(
            event("android", UsageEventType.SCREEN_INTERACTIVE, 10),
            event("com.instagram.android", UsageEventType.ACTIVITY_RESUMED, 10, 30),
            event("com.instagram.android", UsageEventType.ACTIVITY_PAUSED, 11, 30),
            event("android", UsageEventType.SCREEN_NON_INTERACTIVE, 12),
        )

        val result = importer.import() as ImportResult.Success

        assertThat(result.importedEvents).isEqualTo(4)
        assertThat(database.usageEventDao().count()).isEqualTo(4)
        assertThat(database.usageSessionDao().getAll()).hasSize(1)
        val metrics = database.dailyMetricsDao().get(today.toString())
        assertThat(metrics).isNotNull()
        assertThat(metrics!!.screenTimeSec).isEqualTo(3_600)
        assertThat(metrics.leisureSec).isEqualTo(3_600)
        assertThat(importState.value).isNotNull()
    }

    @Test
    fun `first import reads fourteen days and stops sixty seconds before now`() = runTest {
        importer.import()

        val expectedEnd = clock.now().minusSeconds(60)
        assertThat(reader.lastEnd).isEqualTo(expectedEnd)
        assertThat(reader.lastBegin).isEqualTo(clock.now().minusSeconds(14 * 86_400L))
    }

    @Test
    fun `second import starts ten minutes before the last cursor`() = runTest {
        importer.import()
        val firstCursor = importState.value
        clock.advanceSeconds(600)

        importer.import()

        assertThat(reader.lastBegin).isEqualTo(firstCursor!!.minusSeconds(600))
    }

    @Test
    fun `a screen left on without any app creates a daily metric with zero screen time`() = runTest {
        reader.events = listOf(event("android", UsageEventType.SCREEN_INTERACTIVE, 10))

        val result = importer.import() as ImportResult.Success

        val metrics = database.dailyMetricsDao().get(today.toString())
        assertThat(result.days).isEqualTo(1)
        assertThat(metrics).isNotNull()
        assertThat(metrics!!.screenTimeSec).isEqualTo(0)
    }

    @Test
    fun `discardBefore prevents reimporting deleted time`() = runTest {
        importState.markReset(clock.now())

        assertThat(importer.import()).isEqualTo(ImportResult.UpToDate)
        assertThat(database.usageEventDao().count()).isEqualTo(0)
    }

    @Test
    fun `second import is idempotent and keeps the same events`() = runTest {
        reader.events = listOf(
            event("android", UsageEventType.SCREEN_INTERACTIVE, 10),
            event("android", UsageEventType.SCREEN_NON_INTERACTIVE, 12),
        )
        importer.import()
        val afterFirst = database.usageEventDao().count()

        clock.advanceSeconds(600)
        val result = importer.import() as ImportResult.Success

        assertThat(result.importedEvents).isEqualTo(0)
        assertThat(database.usageEventDao().count()).isEqualTo(afterFirst)
    }

    @Test
    fun `duplicate events inside the same batch are ignored`() = runTest {
        val resumed = event("com.example", UsageEventType.ACTIVITY_RESUMED, 10)
        reader.events = listOf(resumed, resumed)

        val result = importer.import() as ImportResult.Success

        assertThat(result.importedEvents).isEqualTo(1)
        assertThat(database.usageEventDao().count()).isEqualTo(1)
    }

    @Test
    fun `missing permission returns no permission and does not advance`() = runTest {
        reader.permission = false

        assertThat(importer.import()).isEqualTo(ImportResult.NoPermission)
        assertThat(importState.value).isNull()
        assertThat(database.usageEventDao().count()).isEqualTo(0)
    }

    @Test
    fun `locked user defers the import`() = runTest {
        reader.unlocked = false

        assertThat(importer.import()).isEqualTo(ImportResult.UserLocked)
        assertThat(importState.value).isNull()
    }

    @Test
    fun `a cursor in the future is up to date`() = runTest {
        importState.setLastImport(clock.now().plusSeconds(3_600))

        assertThat(importer.import()).isEqualTo(ImportResult.UpToDate)
    }

    @Test
    fun `an empty window still advances the cursor`() = runTest {
        val result = importer.import() as ImportResult.Success

        assertThat(result.importedEvents).isEqualTo(0)
        assertThat(importState.value).isNotNull()
    }

    @Test
    fun `open sessions are marked live`() = runTest {
        reader.events = listOf(
            event("android", UsageEventType.SCREEN_INTERACTIVE, 9),
            event("com.example", UsageEventType.ACTIVITY_RESUMED, 20),
        )

        importer.import()

        val session = database.usageSessionDao().getAll().single()
        assertThat(session.isLive).isTrue()
    }

    @Test
    fun `old pause events are pruned with the measurement retention`() = runTest {
        val now = clock.now()
        database.pauseEventDao().insert(
            PauseEventEntity(
                timestamp = now.minusSeconds(20L * 86_400).toEpochMilli(),
                packageName = "com.example",
                surface = null,
                reason = "APP_OPEN",
                action = "SHOWN",
                durationSec = 0,
            ),
        )
        database.pauseEventDao().insert(
            PauseEventEntity(
                timestamp = now.toEpochMilli(),
                packageName = "com.example",
                surface = null,
                reason = "APP_OPEN",
                action = "SHOWN",
                durationSec = 0,
            ),
        )

        importer.import()

        assertThat(database.pauseEventDao().count()).isEqualTo(1)
    }

    @Test
    fun `a new fingerprint recalculates an old complete day`() = runTest {
        val oldDay = today.minusDays(5)
        database.dailyMetricsDao().upsertAll(listOf(existingMetric(oldDay, screenTimeSec = 123)))
        storeEvents(
            event("android", UsageEventType.SCREEN_INTERACTIVE, 10, date = oldDay),
            event("com.example", UsageEventType.ACTIVITY_RESUMED, 10, date = oldDay),
            event("android", UsageEventType.SCREEN_NON_INTERACTIVE, 12, date = oldDay),
        )
        importState.setLastImport(clock.now().minusSeconds(3_600))
        importState.setMetricsFingerprint("old-rules")

        val result = importer.import() as ImportResult.Success

        val metrics = database.dailyMetricsDao().get(oldDay.toString())
        assertThat(metrics!!.screenTimeSec).isEqualTo(7_200)
        assertThat(result.days).isEqualTo(1)
        assertThat(importState.fingerprintValue).isNotNull()
        assertThat(importState.fingerprintValue).isNotEqualTo("old-rules")
    }

    @Test
    fun `the same fingerprint leaves old days untouched`() = runTest {
        importer.import()
        val savedFingerprint = importState.fingerprintValue
        val oldDay = today.minusDays(5)
        database.dailyMetricsDao().upsertAll(listOf(existingMetric(oldDay, screenTimeSec = 123)))
        storeEvents(
            event("android", UsageEventType.SCREEN_INTERACTIVE, 10, date = oldDay),
            event("com.example", UsageEventType.ACTIVITY_RESUMED, 10, date = oldDay),
            event("android", UsageEventType.SCREEN_NON_INTERACTIVE, 12, date = oldDay),
        )

        importer.import()

        val metrics = database.dailyMetricsDao().get(oldDay.toString())
        assertThat(metrics!!.screenTimeSec).isEqualTo(123)
        assertThat(importState.fingerprintValue).isEqualTo(savedFingerprint)
    }

    @Test
    fun `changing leisure packages recalculates stored days`() = runTest {
        importer.import()
        val oldDay = today.minusDays(4)
        database.dailyMetricsDao().upsertAll(listOf(existingMetric(oldDay, screenTimeSec = 123)))
        storeEvents(
            event("android", UsageEventType.SCREEN_INTERACTIVE, 10, date = oldDay),
            event("com.custom.leisure", UsageEventType.ACTIVITY_RESUMED, 10, date = oldDay),
            event("com.custom.leisure", UsageEventType.ACTIVITY_PAUSED, 11, date = oldDay),
            event("android", UsageEventType.SCREEN_NON_INTERACTIVE, 12, date = oldDay),
        )
        configRepository.updateSettings { it.copy(leisurePackages = it.leisurePackages + "com.custom.leisure") }

        importer.import()

        val metrics = database.dailyMetricsDao().get(oldDay.toString())
        assertThat(metrics!!.screenTimeSec).isEqualTo(3_600)
        assertThat(metrics.leisureSec).isEqualTo(3_600)
    }

    @Test
    fun `marking an app as leisure counts today and never earlier days`() = runTest {
        val yesterday = today.minusDays(1)
        fun hourOfUse(date: LocalDate) = arrayOf(
            event("android", UsageEventType.SCREEN_INTERACTIVE, 10, date = date),
            event("com.custom.leisure", UsageEventType.ACTIVITY_RESUMED, 10, date = date),
            event("com.custom.leisure", UsageEventType.ACTIVITY_PAUSED, 11, date = date),
            event("android", UsageEventType.SCREEN_NON_INTERACTIVE, 11, date = date),
        )
        storeEvents(*hourOfUse(yesterday), *hourOfUse(today))
        configRepository.updateSettings { it.withLeisure("com.custom.leisure", counts = true, today = today) }
        // A full recalculation is the worst case: it goes over yesterday again.
        importState.setMetricsFingerprint("old-rules")

        importer.import()

        val before = database.dailyMetricsDao().get(yesterday.toString())!!
        assertThat(before.screenTimeSec).isEqualTo(3_600)
        assertThat(before.leisureSec).isEqualTo(0)
        assertThat(database.dailyMetricsDao().get(today.toString())!!.leisureSec).isEqualTo(3_600)

        val fingerprint = importState.fingerprintValue
        configRepository.updateSettings { it.withLeisure("com.custom.leisure", counts = false, today = today) }
        importer.import()

        assertThat(importState.fingerprintValue).isEqualTo(fingerprint)
        assertThat(database.dailyMetricsDao().get(today.toString())!!.leisureSec).isEqualTo(0)
    }

    @Test
    fun `the first leisure apps chosen in settings also count on earlier days`() = runTest {
        val yesterday = today.minusDays(1)
        configRepository.updateSettings { it.copy(leisurePackages = emptyList()) }
        reader.events = listOf(yesterday, today).flatMap { date ->
            listOf(
                event("android", UsageEventType.SCREEN_INTERACTIVE, 10, date = date),
                event("com.custom.leisure", UsageEventType.ACTIVITY_RESUMED, 10, date = date),
                event("com.custom.leisure", UsageEventType.ACTIVITY_PAUSED, 11, date = date),
                event("android", UsageEventType.SCREEN_NON_INTERACTIVE, 11, date = date),
            )
        }
        importer.import()
        assertThat(database.dailyMetricsDao().get(yesterday.toString())!!.leisureSec).isEqualTo(0)

        configRepository.updateSettings { it.withLeisure("com.custom.leisure", counts = true, today = today) }
        importer.import()

        assertThat(database.dailyMetricsDao().get(yesterday.toString())!!.leisureSec).isEqualTo(3_600)
        assertThat(database.dailyMetricsDao().get(today.toString())!!.leisureSec).isEqualTo(3_600)
    }

    @Test
    fun `partial days and days without stored events keep their metrics`() = runTest {
        val retentionDate = clock.now().minusSeconds(14L * 86_400L).atZone(clock.zone).toLocalDate()
        val partialDay = retentionDate
        val secondDay = retentionDate.plusDays(1)
        val emptyDay = retentionDate.plusDays(3)
        database.dailyMetricsDao().upsertAll(
            listOf(
                existingMetric(partialDay, screenTimeSec = 111),
                existingMetric(secondDay, screenTimeSec = 222),
                existingMetric(emptyDay, screenTimeSec = 333),
            ),
        )
        storeEvents(
            event("android", UsageEventType.SCREEN_INTERACTIVE, 23, date = partialDay),
            event("com.example", UsageEventType.ACTIVITY_RESUMED, 23, date = partialDay),
            event("android", UsageEventType.SCREEN_NON_INTERACTIVE, 23, minute = 30, date = partialDay),
            event("android", UsageEventType.SCREEN_INTERACTIVE, 10, date = secondDay),
            event("com.example", UsageEventType.ACTIVITY_RESUMED, 10, date = secondDay),
            event("android", UsageEventType.SCREEN_NON_INTERACTIVE, 12, date = secondDay),
            event("com.example", UsageEventType.ACTIVITY_RESUMED, 10, date = emptyDay.minusDays(1)),
        )
        importState.setLastImport(clock.now().minusSeconds(120))
        importState.setMetricsFingerprint("old-rules")

        importer.import()

        assertThat(database.dailyMetricsDao().get(partialDay.toString())!!.screenTimeSec).isEqualTo(111)
        assertThat(database.dailyMetricsDao().get(secondDay.toString())!!.screenTimeSec).isEqualTo(222)
        assertThat(database.dailyMetricsDao().get(emptyDay.toString())!!.screenTimeSec).isEqualTo(333)
    }

    @Test
    fun `a new installation saves a metric for events thirteen days ago`() = runTest {
        val eventDay = today.minusDays(13)
        reader.events = listOf(
            event("android", UsageEventType.SCREEN_INTERACTIVE, 10, date = eventDay),
            event("com.example", UsageEventType.ACTIVITY_RESUMED, 10, date = eventDay),
            event("android", UsageEventType.SCREEN_NON_INTERACTIVE, 12, date = eventDay),
        )

        assertThat(importer.import()).isInstanceOf(ImportResult.Success::class.java)

        val metrics = database.dailyMetricsDao().get(eventDay.toString())
        assertThat(metrics).isNotNull()
        assertThat(metrics!!.screenTimeSec).isEqualTo(7_200)
    }

    @Test
    fun `a delayed import calculates days before the complete-history boundary`() = runTest {
        val eventDay = today.minusDays(13)
        importState.setLastImport(dateAt(eventDay, 5))
        reader.events = listOf(
            event("android", UsageEventType.SCREEN_INTERACTIVE, 10, date = eventDay),
            event("com.example", UsageEventType.ACTIVITY_RESUMED, 10, date = eventDay),
            event("android", UsageEventType.SCREEN_NON_INTERACTIVE, 12, date = eventDay),
        )

        assertThat(importer.import()).isInstanceOf(ImportResult.Success::class.java)

        val metrics = database.dailyMetricsDao().get(eventDay.toString())
        assertThat(metrics).isNotNull()
        assertThat(metrics!!.screenTimeSec).isEqualTo(7_200)
    }

    @Test
    fun `a failed import does not save the fingerprint`() = runTest {
        reader.failure = IOException("usage stats unavailable")

        val result = importer.import()

        assertThat(result).isInstanceOf(ImportResult.Failed::class.java)
        assertThat(importState.fingerprintValue).isNull()
        assertThat(importState.value).isNull()
    }

    @Test
    fun `an open session closes at the cursor without an extra sixty seconds`() = runTest {
        val start = dateAt(today, 21, 0)
        reader.events = listOf(
            UsageEvent("android", UsageEventType.SCREEN_INTERACTIVE, start),
            UsageEvent("com.instagram.android", UsageEventType.ACTIVITY_RESUMED, start.plusSeconds(600)),
        )

        val result = importer.import() as ImportResult.Success

        val cursor = clock.now().minusSeconds(60)
        assertThat(result.windowEnd).isEqualTo(cursor)
        val session = database.usageSessionDao().getAll().single()
        assertThat(session.endTs).isEqualTo(cursor.toEpochMilli())
        val metrics = database.dailyMetricsDao().get(today.toString())!!
        assertThat(metrics.screenTimeSec).isEqualTo(2_940)
        assertThat(metrics.leisureSec).isEqualTo(2_940)
    }

    @Test
    fun `an overnight open session saves today from the begin date`() = runTest {
        val yesterday = today.minusDays(1)
        clock.set(LocalDateTime.of(today, LocalTime.of(0, 30)))
        importState.setLastImport(dateAt(today, 0, 20))
        importState.setMetricsFingerprint("old-rules")
        storeEvents(
            event("android", UsageEventType.SCREEN_INTERACTIVE, 23, date = yesterday),
            event("com.instagram.android", UsageEventType.ACTIVITY_RESUMED, 23, date = yesterday),
        )

        importer.import()

        val metrics = database.dailyMetricsDao().get(today.toString())
        assertThat(metrics).isNotNull()
        assertThat(metrics!!.screenTimeSec).isEqualTo(1_740)
        assertThat(metrics.leisureSec).isEqualTo(1_740)
    }

    @Test
    fun `un dia normal con varias sesiones cortas guarda total ocio y desbloqueos exactos`() = runTest {
        reader.events = listOf(
            event("android", UsageEventType.SCREEN_INTERACTIVE, 8),
            event("android", UsageEventType.KEYGUARD_SHOWN, 8),
            event("android", UsageEventType.KEYGUARD_HIDDEN, 8, second = 5),
            event("com.instagram.android", UsageEventType.ACTIVITY_RESUMED, 8, second = 5),
            event("com.instagram.android", UsageEventType.ACTIVITY_PAUSED, 8, minute = 5, second = 5),
            event("android", UsageEventType.SCREEN_NON_INTERACTIVE, 8, minute = 5, second = 5),
            event("android", UsageEventType.SCREEN_INTERACTIVE, 12),
            event("android", UsageEventType.KEYGUARD_SHOWN, 12),
            event("android", UsageEventType.KEYGUARD_HIDDEN, 12, second = 5),
            event("com.other", UsageEventType.ACTIVITY_RESUMED, 12, second = 5),
            event("com.other", UsageEventType.ACTIVITY_PAUSED, 12, minute = 3, second = 5),
            event("android", UsageEventType.SCREEN_NON_INTERACTIVE, 12, minute = 3, second = 5),
            event("android", UsageEventType.SCREEN_INTERACTIVE, 21),
            event("android", UsageEventType.KEYGUARD_SHOWN, 21),
            event("android", UsageEventType.KEYGUARD_HIDDEN, 21, second = 5),
            event("com.instagram.android", UsageEventType.ACTIVITY_RESUMED, 21, second = 5),
            event("com.instagram.android", UsageEventType.ACTIVITY_PAUSED, 21, minute = 10, second = 5),
            event("com.other", UsageEventType.ACTIVITY_RESUMED, 21, minute = 10, second = 5),
            event("com.other", UsageEventType.ACTIVITY_PAUSED, 21, minute = 20, second = 5),
            event("android", UsageEventType.SCREEN_NON_INTERACTIVE, 21, minute = 20, second = 5),
        )

        val result = importer.import() as ImportResult.Success

        val metrics = database.dailyMetricsDao().get(today.toString())!!.toModel()
        assertThat(result.days).isEqualTo(1)
        assertThat(metrics.screenTimeSec).isEqualTo(1_680)
        assertThat(metrics.leisureSec).isEqualTo(900)
        assertThat(metrics.unlocks).isEqualTo(3)
        assertThat(metrics.appSeconds("com.instagram.android")).isEqualTo(900)
        assertThat(metrics.appSeconds("com.other")).isEqualTo(780)
    }

    @Test
    fun `varios dias sin abrir Lock In reciben cada uno su propio uso`() = runTest {
        val firstDay = LocalDate.of(2026, 11, 11)
        val secondDay = LocalDate.of(2026, 11, 12)
        val thirdDay = LocalDate.of(2026, 11, 13)
        importDaysWithoutOpening(LocalTime.of(12, 0))

        assertThat(database.dailyMetricsDao().get(firstDay.toString())!!.screenTimeSec).isEqualTo(600)
        assertThat(database.dailyMetricsDao().get(secondDay.toString())!!.screenTimeSec).isEqualTo(1_500)
        assertThat(database.dailyMetricsDao().get(thirdDay.toString())!!.screenTimeSec).isEqualTo(420)
    }

    @Test
    fun `un dia sin eventos no recibe bloques de dias anteriores`() = runTest {
        val result = importDaysWithoutOpening(LocalTime.of(12, 0))

        assertThat(database.dailyMetricsDao().get(today.toString())).isNull()
        assertThat(result.days).isEqualTo(3)
    }

    @Test
    fun `importar dos veces una sesion que cruza medianoche no duplica nada`() = runTest {
        val yesterday = today.minusDays(1)
        clock.set(LocalDateTime.of(today, LocalTime.of(0, 30)))
        reader.events = listOf(
            event("android", UsageEventType.SCREEN_INTERACTIVE, 23, minute = 50, date = yesterday),
            event("com.instagram.android", UsageEventType.ACTIVITY_RESUMED, 23, minute = 50, date = yesterday),
            event("com.instagram.android", UsageEventType.ACTIVITY_PAUSED, 0, minute = 20),
            event("android", UsageEventType.SCREEN_NON_INTERACTIVE, 0, minute = 20),
        )
        importer.import()
        val eventsAfterFirst = database.usageEventDao().count()

        clock.advanceSeconds(60)
        val second = importer.import() as ImportResult.Success

        assertThat(second.importedEvents).isEqualTo(0)
        assertThat(database.usageEventDao().count()).isEqualTo(eventsAfterFirst)
        val sessions = database.usageSessionDao().getAll()
        assertThat(sessions).hasSize(1)
        assertThat(sessions.single().endTs - sessions.single().startTs).isEqualTo(1_800_000)
        val yesterdayMetrics = database.dailyMetricsDao().get(yesterday.toString())!!.toModel()
        val todayMetrics = database.dailyMetricsDao().get(today.toString())!!.toModel()
        assertThat(yesterdayMetrics.screenTimeSec).isEqualTo(600)
        assertThat(yesterdayMetrics.leisureSec).isEqualTo(600)
        assertThat(todayMetrics.screenTimeSec).isEqualTo(1_200)
        assertThat(todayMetrics.leisureSec).isEqualTo(1_200)
    }

    @Test
    fun `an import just after midnight calculates yesterday without creating today`() = runTest {
        clock.set(LocalDateTime.of(today, LocalTime.of(0, 0, 30)))
        val yesterday = today.minusDays(1)
        reader.events = listOf(
            event("android", UsageEventType.SCREEN_INTERACTIVE, 10, date = yesterday),
            event("com.instagram.android", UsageEventType.ACTIVITY_RESUMED, 10, minute = 30, date = yesterday),
            event("com.instagram.android", UsageEventType.ACTIVITY_PAUSED, 11, minute = 30, date = yesterday),
            event("android", UsageEventType.SCREEN_NON_INTERACTIVE, 12, date = yesterday),
        )

        val result = importer.import() as ImportResult.Success

        val metrics = database.dailyMetricsDao().get(yesterday.toString())
        assertThat(metrics).isNotNull()
        assertThat(metrics!!.screenTimeSec).isEqualTo(3_600)
        assertThat(metrics.leisureSec).isEqualTo(3_600)
        assertThat(database.dailyMetricsDao().get(today.toString())).isNull()
        assertThat(result.days).isEqualTo(1)
        assertThat(result.windowEnd).isEqualTo(clock.now().minusSeconds(60))
    }

    @Test
    fun `the fingerprint saved by a fresh import keeps the launcher exclusion readable`() = runTest {
        appInfo.home = setOf("org.unknown.launcher")
        importer.import()

        assertThat(ignoredPackagesOf(importState.fingerprintValue)).contains("org.unknown.launcher")
    }

    /** Regression: the launcher on screen added time that Digital Wellbeing leaves out. */
    @Test
    fun `a launcher no list knows is detected on the phone and never counts`() = runTest {
        appInfo.home = setOf("org.unknown.launcher")
        reader.events = launcherDay(today)

        importer.import()

        val metrics = database.dailyMetricsDao().get(today.toString())!!.toModel()
        assertThat(metrics.screenTimeSec).isEqualTo(1_800)
        assertThat(metrics.appUsage.map { it.packageName }).containsExactly("com.example")
    }

    @Test
    fun `Settings counts and Lock In stops counting once it is a home app`() = runTest {
        appInfo.home = setOf("com.raul.lockin")
        reader.events = listOf(
            event("android", UsageEventType.SCREEN_INTERACTIVE, 10),
            event("com.android.settings", UsageEventType.ACTIVITY_RESUMED, 10),
            event("com.raul.lockin", UsageEventType.ACTIVITY_RESUMED, 10, 20),
            event("android", UsageEventType.SCREEN_NON_INTERACTIVE, 10, 50),
        )

        importer.import()

        val metrics = database.dailyMetricsDao().get(today.toString())!!.toModel()
        assertThat(metrics.screenTimeSec).isEqualTo(1_200)
        assertThat(metrics.appSeconds("com.android.settings")).isEqualTo(1_200)
        assertThat(metrics.appSeconds("com.raul.lockin")).isEqualTo(0)
        assertThat(ignoredPackagesOf(importState.fingerprintValue)).contains("com.raul.lockin")
    }

    @Test
    fun `an uninstalled launcher does not come back as screen time`() = runTest {
        appInfo.home = setOf("org.unknown.launcher")
        reader.events = launcherDay(today)
        importer.import()

        appInfo.home = setOf("org.new.launcher")
        clock.advanceSeconds(600)
        importer.import()

        assertThat(database.dailyMetricsDao().get(today.toString())!!.screenTimeSec).isEqualTo(1_800)
        assertThat(ignoredPackagesOf(importState.fingerprintValue)).containsAtLeast("org.unknown.launcher", "org.new.launcher")
    }

    @Test
    fun `days saved with the first rules are recalculated and drop the launcher`() = runTest {
        val oldDay = today.minusDays(5)
        appInfo.home = setOf("org.unknown.launcher", "com.raul.lockin")
        database.dailyMetricsDao().upsertAll(listOf(existingMetric(oldDay, screenTimeSec = 7_200)))
        storeEvents(*launcherDay(oldDay).toTypedArray())
        importState.setLastImport(clock.now().minusSeconds(3_600))
        importState.setMetricsFingerprint("1|com.instagram.android|android,com.android.settings,com.raul.lockin")

        importer.import()

        assertThat(database.dailyMetricsDao().get(oldDay.toString())!!.screenTimeSec).isEqualTo(1_800)
        val ignored = ignoredPackagesOf(importState.fingerprintValue)
        assertThat(ignored).doesNotContain("com.android.settings")
        assertThat(ignored).contains("com.raul.lockin")
    }

    /** Two hours with the screen on: thirty minutes in an app and the rest on the launcher. */
    private fun launcherDay(date: LocalDate): List<UsageEvent> = listOf(
        event("android", UsageEventType.SCREEN_INTERACTIVE, 10, date = date),
        event("org.unknown.launcher", UsageEventType.ACTIVITY_RESUMED, 10, date = date),
        event("org.unknown.launcher", UsageEventType.ACTIVITY_PAUSED, 11, date = date),
        event("com.example", UsageEventType.ACTIVITY_RESUMED, 11, date = date),
        event("com.example", UsageEventType.ACTIVITY_PAUSED, 11, minute = 30, date = date),
        event("org.unknown.launcher", UsageEventType.ACTIVITY_RESUMED, 11, minute = 30, date = date),
        event("android", UsageEventType.SCREEN_NON_INTERACTIVE, 12, date = date),
    )

    private suspend fun importDaysWithoutOpening(now: LocalTime): ImportResult.Success {
        val firstDay = LocalDate.of(2026, 11, 11)
        val secondDay = LocalDate.of(2026, 11, 12)
        val thirdDay = LocalDate.of(2026, 11, 13)
        clock.set(LocalDateTime.of(LocalDate.of(2026, 11, 10), LocalTime.of(22, 0)))
        importer.import()
        reader.events = listOf(
            event("android", UsageEventType.SCREEN_INTERACTIVE, 9, date = firstDay),
            event("com.other", UsageEventType.ACTIVITY_RESUMED, 9, date = firstDay),
            event("com.other", UsageEventType.ACTIVITY_PAUSED, 9, minute = 10, date = firstDay),
            event("android", UsageEventType.SCREEN_NON_INTERACTIVE, 9, minute = 10, date = firstDay),
            event("android", UsageEventType.SCREEN_INTERACTIVE, 10, date = secondDay),
            event("com.other", UsageEventType.ACTIVITY_RESUMED, 10, date = secondDay),
            event("com.other", UsageEventType.ACTIVITY_PAUSED, 10, minute = 25, date = secondDay),
            event("android", UsageEventType.SCREEN_NON_INTERACTIVE, 10, minute = 25, date = secondDay),
            event("android", UsageEventType.SCREEN_INTERACTIVE, 18, date = thirdDay),
            event("com.other", UsageEventType.ACTIVITY_RESUMED, 18, date = thirdDay),
            event("com.other", UsageEventType.ACTIVITY_PAUSED, 18, minute = 7, date = thirdDay),
            event("android", UsageEventType.SCREEN_NON_INTERACTIVE, 18, minute = 7, date = thirdDay),
        )
        clock.set(LocalDateTime.of(today, now))
        return importer.import() as ImportResult.Success
    }

    private suspend fun storeEvents(vararg events: UsageEvent) {
        database.usageEventDao().insertAll(events.map { it.toEntity() })
    }

    private fun existingMetric(date: LocalDate, screenTimeSec: Long, leisureSec: Long = 0): DailyMetricsEntity = DailyMetricsEntity(
        date = date.toString(),
        screenTimeSec = screenTimeSec,
        unlocks = 0,
        leisureSec = leisureSec,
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
        second: Int = 0,
    ): UsageEvent = UsageEvent(packageName, type, dateAt(date, hour, minute).plusSeconds(second.toLong()))

    private class FakeReader : UsageEventReader {
        var permission: Boolean = true
        var unlocked: Boolean = true
        var events: List<UsageEvent> = emptyList()
        var failure: Exception? = null
        var lastBegin: Instant? = null
        var lastEnd: Instant? = null

        override fun isPermissionGranted(): Boolean = permission
        override fun isUserUnlocked(): Boolean = unlocked

        override fun isScreenInteractive(): Boolean = true

        override fun readEvents(begin: Instant, end: Instant): List<UsageEvent> {
            lastBegin = begin
            lastEnd = end
            failure?.let { throw it }
            return events.filter { !it.timestamp.isBefore(begin) && it.timestamp.isBefore(end) }
        }
    }
}
