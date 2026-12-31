package com.raul.lockin.core.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Additive migrations only. There is deliberately no `fallbackToDestructiveMigration()`
 * because losing the 30-day measurement history is never acceptable.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE daily_metrics ADD COLUMN appUsageJson TEXT NOT NULL DEFAULT '[]'")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `pause_events` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`timestamp` INTEGER NOT NULL, " +
                "`packageName` TEXT NOT NULL, " +
                "`surface` TEXT, " +
                "`reason` TEXT NOT NULL, " +
                "`action` TEXT NOT NULL, " +
                "`durationSec` INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_pause_events_timestamp` ON `pause_events` (`timestamp`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_pause_events_package` " +
                "ON `pause_events` (`packageName`, `timestamp`)",
        )
    }
}

val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3)
