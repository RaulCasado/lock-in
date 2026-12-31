package com.raul.lockin.core.data.importer

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.db.LockInDatabase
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
import com.raul.lockin.core.model.usage.UsageEvent
import com.raul.lockin.core.model.usage.UsageEventType
import com.raul.lockin.core.platform.usage.UsageEventReader
import java.time.Instant
import java.time.LocalDate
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
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReminderHoursFingerprintTest {

    private lateinit var database: LockInDatabase
    private lateinit var clock: TestClock
    private lateinit var configRepository: TestConfigRepository
    private lateinit var importState: TestImportStateStore
    private lateinit var importer: UsageEventImporter

    private val today = LocalDate.of(2026, 11, 14)
    private val leisure = listOf("com.leisure")
    private val ignored = setOf("org.launcher")

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            LockInDatabase::class.java,
        ).allowMainThreadQueries().build()
        clock = TestClock(instant = dateAt(today, 22, 0))
        configRepository = TestConfigRepository(
            com.raul.lockin.core.data.model.LockInConfig(settings = AppSettings(leisurePackages = leisure)),
        )
        importState = TestImportStateStore()
        importer = UsageEventImporter(
            reader = object : UsageEventReader {
                override fun isPermissionGranted(): Boolean = true
                override fun isUserUnlocked(): Boolean = true
                override fun isScreenInteractive(): Boolean = true
                override fun readEvents(begin: Instant, end: Instant): List<UsageEvent> = emptyList()
            },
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
    fun `cambiar cada hora de la noche o del dia cambia la huella`() {
        val base = metricsFingerprint(leisure, ignored)
        val variants = listOf(
            AppSettings(preSleepWindowStart = LocalTime.of(21, 0)),
            AppSettings(preSleepWindowEnd = LocalTime.of(7, 0)),
            AppSettings(screenFreeStartHour = 10),
            AppSettings(screenFreeEndHour = 22),
        )

        variants.forEach { settings ->
            assertThat(metricsFingerprint(leisure, ignored, settings)).isNotEqualTo(base)
        }
    }

    @Test
    fun `la huella vieja de tres partes y la de cuatro sin horas siguen leyendo los ignorados`() {
        assertThat(ignoredPackagesOf("2|com.instagram.android|org.old.launcher,com.raul.lockin"))
            .containsExactly("org.old.launcher", "com.raul.lockin")
        assertThat(ignoredPackagesOf("2|com.instagram.android|org.old.launcher,com.raul.lockin|60,30,60"))
            .containsExactly("org.old.launcher", "com.raul.lockin")
    }

    @Test
    fun `la huella nueva con horas sigue leyendo los ignorados`() {
        val fingerprint = metricsFingerprint(
            leisure,
            ignored,
            AppSettings(
                preSleepWindowStart = LocalTime.of(8, 0),
                preSleepWindowEnd = LocalTime.of(16, 0),
                screenFreeStartHour = 10,
                screenFreeEndHour = 22,
            ),
        )

        assertThat(fingerprint.split("|")).hasSize(4)
        assertThat(ignoredPackagesOf(fingerprint)).containsExactly("org.launcher")
    }

    @Test
    fun `cambiar la noche recalcula los dias guardados`() = runTest {
        val oldDay = today.minusDays(5)
        val previous = oldDay.minusDays(1)
        storeEvents(
            event("android", UsageEventType.SCREEN_INTERACTIVE, 20, date = previous),
            event("com.leisure", UsageEventType.ACTIVITY_RESUMED, 21, 30, date = previous),
            event("com.leisure", UsageEventType.ACTIVITY_PAUSED, 22, date = previous),
            event("android", UsageEventType.SCREEN_NON_INTERACTIVE, 22, date = previous),
            event("android", UsageEventType.SCREEN_INTERACTIVE, 7, date = oldDay),
            event("android", UsageEventType.SCREEN_NON_INTERACTIVE, 8, date = oldDay),
        )
        importState.setMetricsFingerprint("old-rules")
        importState.setLastImport(clock.now().minusSeconds(3_600))
        importer.import()
        assertThat(database.dailyMetricsDao().get(oldDay.toString())!!.preSleepLeisureSec).isEqualTo(1_800)

        configRepository.updateSettings {
            it.copy(preSleepWindowStart = LocalTime.of(8, 0), preSleepWindowEnd = LocalTime.of(16, 0))
        }
        clock.advanceSeconds(120)
        importer.import()

        assertThat(database.dailyMetricsDao().get(oldDay.toString())!!.preSleepLeisureSec).isEqualTo(0)
    }

    private suspend fun storeEvents(vararg events: UsageEvent) {
        database.usageEventDao().insertAll(events.map { it.toEntity() })
    }

    private fun event(
        packageName: String,
        type: UsageEventType,
        hour: Int,
        minute: Int = 0,
        date: LocalDate = today,
    ): UsageEvent = UsageEvent(packageName, type, dateAt(date, hour, minute))
}
