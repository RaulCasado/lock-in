package com.raul.lockin.core.data.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.data.db.entity.CheckInEntity
import com.raul.lockin.core.data.db.entity.DailyMetricsEntity
import com.raul.lockin.core.data.db.entity.PauseEventEntity
import com.raul.lockin.core.data.db.entity.PhaseHistoryEntity
import com.raul.lockin.core.data.db.entity.UsageEventEntity
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DaoTest {

    private lateinit var database: LockInDatabase

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            LockInDatabase::class.java,
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `usage events are deduplicated by the unique key`() = runTest {
        val event = usageEvent("com.example", "ACTIVITY_RESUMED", 1_000)
        val ids = database.usageEventDao().insertAll(listOf(event, event))

        assertThat(ids.first()).isGreaterThan(0L)
        assertThat(ids.last()).isEqualTo(-1L)
        assertThat(database.usageEventDao().count()).isEqualTo(1)
    }

    @Test
    fun `usage events are queried in order and deleted before a threshold`() = runTest {
        database.usageEventDao().insertAll(
            listOf(
                usageEvent("com.example", "ACTIVITY_RESUMED", 2_000),
                usageEvent("com.example", "ACTIVITY_RESUMED", 1_000),
                usageEvent("com.example", "ACTIVITY_RESUMED", 3_000),
            ),
        )

        val range = database.usageEventDao().getRange(1_500, 3_000)
        assertThat(range.map { it.timestamp }).containsExactly(2_000L).inOrder()

        assertThat(database.usageEventDao().deleteBefore(2_500)).isEqualTo(2)
        assertThat(database.usageEventDao().count()).isEqualTo(1)
    }

    @Test
    fun `daily metrics upsert and range work`() = runTest {
        val dao = database.dailyMetricsDao()
        dao.upsertAll(
            listOf(
                dailyMetrics("2026-11-14", 7_200),
                dailyMetrics("2026-11-15", 3_600),
            ),
        )
        dao.upsertAll(listOf(dailyMetrics("2026-11-14", 9_000)))

        val range = dao.observeRange("2026-11-14", "2026-11-15").first()
        assertThat(range).hasSize(2)
        assertThat(range.first().screenTimeSec).isEqualTo(9_000)
        assertThat(dao.get("2026-11-14")!!.screenTimeSec).isEqualTo(9_000)
        assertThat(dao.deleteBefore("2026-11-15")).isEqualTo(1)
    }

    @Test
    fun `first observed metrics before today skip empty days and honor the limit`() = runTest {
        val dao = database.dailyMetricsDao()
        dao.upsertAll(
            listOf(
                dailyMetrics("2026-11-10", 1_000),
                unobservedMetrics("2026-11-11"),
                dailyMetrics("2026-11-12", 2_000),
                dailyMetrics("2026-11-13", 3_000),
                dailyMetrics("2026-11-14", 4_000),
                dailyMetrics("2026-11-15", 5_000),
            ),
        )

        val firstTwo = dao.observeFirstObservedBefore("2026-11-15", 2).first()
        val all = dao.observeFirstObservedBefore("2026-11-15", 8).first()

        assertThat(firstTwo.map { it.date }).containsExactly("2026-11-10", "2026-11-12").inOrder()
        assertThat(all.map { it.date }).containsExactly("2026-11-10", "2026-11-12", "2026-11-13", "2026-11-14").inOrder()
        assertThat(dao.observeFirstObservedBefore("2026-11-10", 8).first()).isEmpty()
    }

    @Test
    fun `deleting old metrics keeps the first seven observed days`() = runTest {
        val dao = database.dailyMetricsDao()
        val observed = (1..9).map { day -> dailyMetrics("2026-01-0$day", day * 1_000L) }
        dao.upsertAll(observed + unobservedMetrics("2025-12-31"))

        val deleted = dao.deleteBefore("2026-01-09")

        assertThat(deleted).isEqualTo(2)
        assertThat(dao.getAll().map { it.date })
            .containsExactly("2026-01-01", "2026-01-02", "2026-01-03", "2026-01-04", "2026-01-05", "2026-01-06", "2026-01-07", "2026-01-09")
            .inOrder()
        assertThat(dao.deleteAll()).isEqualTo(8)
        assertThat(dao.getAll()).isEmpty()
    }

    @Test
    fun `check-ins are unique per date and queryable`() = runTest {
        val dao = database.checkInDao()
        dao.upsert(checkIn("2026-11-14", 10))
        dao.upsert(checkIn("2026-11-14", 20))
        dao.upsert(checkIn("2026-11-15", 30))

        val all = dao.getAll()
        assertThat(all).hasSize(2)
        assertThat(all.single { it.date == "2026-11-14" }.screenTimeMin).isEqualTo(20)
    }

    @Test
    fun `phase history replaces the same phase and start date`() = runTest {
        val dao = database.phaseHistoryDao()
        dao.upsertAll(listOf(phaseHistory("ACTIVE", 0)))
        dao.upsertAll(listOf(phaseHistory("REPEATED", 2)))

        val all = dao.getAll()
        assertThat(all).hasSize(1)
        assertThat(all.single().outcome).isEqualTo("REPEATED")
        assertThat(all.single().repeatCount).isEqualTo(2)
        assertThat(dao.observeAll().first()).hasSize(1)
    }

    @Test
    fun `old phase history rows stay after reopening the database`() = runTest {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "phase-history-reopen.db"
        context.deleteDatabase(name)
        try {
            val first = Room.databaseBuilder(context, LockInDatabase::class.java, name).allowMainThreadQueries().build()
            first.phaseHistoryDao().upsertAll(listOf(phaseHistory("REPEATED", 2)))
            first.close()

            val reopened = Room.databaseBuilder(context, LockInDatabase::class.java, name).allowMainThreadQueries().build()
            val rows = reopened.phaseHistoryDao().getAll()
            reopened.close()

            assertThat(rows).hasSize(1)
            assertThat(rows.single().phaseIndex).isEqualTo(1)
            assertThat(rows.single().startedAt).isEqualTo("2026-11-14")
            assertThat(rows.single().endedAt).isEqualTo("2026-11-20")
            assertThat(rows.single().outcome).isEqualTo("REPEATED")
            assertThat(rows.single().repeatCount).isEqualTo(2)
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun `pause events are inserted and queried`() = runTest {
        val dao = database.pauseEventDao()
        dao.insert(pauseEvent(1_000, "com.example"))
        dao.insert(pauseEvent(2_000, "com.other"))

        assertThat(dao.count()).isEqualTo(2)
        assertThat(dao.getAll().map { it.packageName }).containsExactly("com.example", "com.other").inOrder()
        assertThat(dao.deleteAll()).isEqualTo(2)
    }

    private fun pauseEvent(timestamp: Long, packageName: String) = PauseEventEntity(
        timestamp = timestamp,
        packageName = packageName,
        surface = "REELS",
        reason = "SURFACE",
        action = "EXITED",
        durationSec = 10,
    )

    private fun unobservedMetrics(date: String) = DailyMetricsEntity(
        date = date,
        screenTimeSec = 0,
        unlocks = 0,
        leisureSec = 0,
        firstHourSec = 0,
        preSleepLeisureSec = 0,
        screenFreeBlocks = 0,
        coverageStart = null,
        coverageEnd = null,
        appUsageJson = "[]",
    )

    private fun usageEvent(packageName: String, type: String, timestamp: Long) = UsageEventEntity(
        packageName = packageName,
        eventType = type,
        timestamp = timestamp,
        className = "",
    )

    private fun dailyMetrics(date: String, screenTimeSec: Long) = DailyMetricsEntity(
        date = date,
        screenTimeSec = screenTimeSec,
        unlocks = 4,
        leisureSec = 600,
        firstHourSec = 300,
        preSleepLeisureSec = 60,
        screenFreeBlocks = 1,
        coverageStart = 1_000,
        coverageEnd = 2_000,
        appUsageJson = "[]",
    )

    private fun checkIn(date: String, screenTimeMin: Int) = CheckInEntity(
        date = date,
        screenTimeMin = screenTimeMin,
        unlocks = 3,
        leisureMin = 4,
        firstHourClean = true,
        nightClean = false,
        screenFreeBlock = true,
        note = "",
        mood = null,
        updatedAt = Instant.EPOCH.toEpochMilli(),
    )

    private fun phaseHistory(outcome: String, repeats: Int) = PhaseHistoryEntity(
        phaseIndex = 1,
        startedAt = "2026-11-14",
        endedAt = "2026-11-20",
        outcome = outcome,
        repeatCount = repeats,
    )
}
