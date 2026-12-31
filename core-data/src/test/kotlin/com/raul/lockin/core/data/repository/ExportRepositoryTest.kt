package com.raul.lockin.core.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.db.LockInDatabase
import com.raul.lockin.core.data.db.entity.CheckInEntity
import com.raul.lockin.core.data.db.entity.DailyMetricsEntity
import com.raul.lockin.core.data.db.entity.PauseEventEntity
import com.raul.lockin.core.data.testing.TestClock
import com.raul.lockin.core.data.testing.TestConfigRepository
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExportRepositoryTest {

    private lateinit var database: LockInDatabase
    private lateinit var repository: ExportRepositoryImpl

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            LockInDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = ExportRepositoryImpl(
            dailyMetricsDao = database.dailyMetricsDao(),
            checkInDao = database.checkInDao(),
            pauseEventDao = database.pauseEventDao(),
            configRepository = TestConfigRepository(),
            clock = TestClock(),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `csv contains the six metrics and check-in fields`() = runTest {
        database.dailyMetricsDao().upsertAll(listOf(metrics()))
        database.checkInDao().upsert(checkIn())

        val csv = repository.buildCsv()

        assertThat(csv).contains("date,screen_time_min,unlocks,leisure_min,first_hour_min")
        assertThat(csv).contains("2026-11-14,120.0,12,30.0,10.0,5.0,2")
        assertThat(csv).contains("\"nota, con coma\"")
    }

    @Test
    fun `csv neutralizes spreadsheet formulas in notes`() = runTest {
        database.dailyMetricsDao().upsertAll(listOf(metrics()))
        database.checkInDao().upsert(checkIn().copy(note = "=SUM(A1:A3)"))

        val csv = repository.buildCsv()

        assertThat(csv).contains("'=SUM(A1:A3)")
        assertThat(csv).doesNotContain(",,=SUM")
    }

    @Test
    fun `json contains metrics and check-ins but no plan`() = runTest {
        database.dailyMetricsDao().upsertAll(listOf(metrics()))
        database.checkInDao().upsert(checkIn())

        val json = repository.buildJson()

        assertThat(json).contains("\"screenTimeSec\":7200")
        assertThat(json).contains("\"date\":\"2026-11-14\"")
        assertThat(json).contains("\"checkIns\"")
        assertThat(json).contains("\"generatedAt\"")
        assertThat(json).doesNotContain("\"plan\"")
    }

    @Test
    fun `csv and json include pause events`() = runTest {
        database.dailyMetricsDao().upsertAll(listOf(metrics()))
        database.pauseEventDao().insert(
            PauseEventEntity(
                timestamp = 1_000,
                packageName = "com.instagram.android",
                surface = "REELS",
                reason = "SURFACE",
                action = "EXITED",
                durationSec = 10,
            ),
        )

        val csv = repository.buildCsv()
        val json = repository.buildJson()

        assertThat(csv).contains("pause_timestamp,package,surface,reason,action,duration_sec")
        assertThat(csv).contains("com.instagram.android,REELS,SURFACE,EXITED,10")
        assertThat(json).contains("\"pauseEvents\"")
        assertThat(json).contains("\"action\":\"EXITED\"")
    }

    private fun metrics() = DailyMetricsEntity(
        date = "2026-11-14",
        screenTimeSec = 7_200,
        unlocks = 12,
        leisureSec = 1_800,
        firstHourSec = 600,
        preSleepLeisureSec = 300,
        screenFreeBlocks = 2,
        coverageStart = 1_000,
        coverageEnd = 2_000,
        appUsageJson = "[{\"packageName\":\"com.instagram.android\",\"seconds\":1800}]",
    )

    private fun checkIn() = CheckInEntity(
        date = "2026-11-14",
        screenTimeMin = 120,
        unlocks = 12,
        leisureMin = 30,
        firstHourClean = true,
        nightClean = false,
        screenFreeBlock = true,
        note = "nota, con coma",
        mood = null,
        updatedAt = 1_000,
    )
}
