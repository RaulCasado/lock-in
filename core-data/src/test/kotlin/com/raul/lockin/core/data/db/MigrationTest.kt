package com.raul.lockin.core.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        LockInDatabase::class.java,
    )

    @Test
    fun `migration 1 to 2 adds app usage with a safe default`() {
        helper.createDatabase(TEST_DB, 1).apply {
            execSQL(
                "INSERT INTO daily_metrics " +
                    "(date, screenTimeSec, unlocks, leisureSec, firstHourSec, preSleepLeisureSec, " +
                    "screenFreeBlocks, coverageStart, coverageEnd) VALUES " +
                    "('2026-11-14', 3600, 3, 600, 300, 60, 1, 1000, 2000)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 2, true, MIGRATION_1_2)
        db.query("SELECT date, screenTimeSec, appUsageJson FROM daily_metrics").use { cursor ->
            assertThat(cursor.moveToFirst()).isTrue()
            assertThat(cursor.getString(0)).isEqualTo("2026-11-14")
            assertThat(cursor.getLong(1)).isEqualTo(3_600)
            assertThat(cursor.getString(2)).isEqualTo("[]")
        }
        helper.closeWhenFinished(db)
    }

    @Test
    fun `migration 2 to 3 creates pause events`() {
        helper.createDatabase(TEST_DB_V2, 2).close()

        val db = helper.runMigrationsAndValidate(TEST_DB_V2, 3, true, MIGRATION_2_3)
        db.query("SELECT COUNT(*) FROM pause_events").use { cursor ->
            assertThat(cursor.moveToFirst()).isTrue()
            assertThat(cursor.getInt(0)).isEqualTo(0)
        }
        helper.closeWhenFinished(db)
    }

    private companion object {
        const val TEST_DB = "migration-test.db"
        const val TEST_DB_V2 = "migration-test-v2.db"
    }
}
