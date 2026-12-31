package com.raul.lockin.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.raul.lockin.core.data.db.dao.CheckInDao
import com.raul.lockin.core.data.db.dao.DailyMetricsDao
import com.raul.lockin.core.data.db.dao.PauseEventDao
import com.raul.lockin.core.data.db.dao.PhaseHistoryDao
import com.raul.lockin.core.data.db.dao.UsageEventDao
import com.raul.lockin.core.data.db.dao.UsageSessionDao
import com.raul.lockin.core.data.db.entity.CheckInEntity
import com.raul.lockin.core.data.db.entity.DailyMetricsEntity
import com.raul.lockin.core.data.db.entity.PauseEventEntity
import com.raul.lockin.core.data.db.entity.PhaseHistoryEntity
import com.raul.lockin.core.data.db.entity.UsageEventEntity
import com.raul.lockin.core.data.db.entity.UsageSessionEntity

@Database(
    entities = [
        UsageEventEntity::class,
        UsageSessionEntity::class,
        DailyMetricsEntity::class,
        CheckInEntity::class,
        PhaseHistoryEntity::class,
        PauseEventEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class LockInDatabase : RoomDatabase() {
    abstract fun usageEventDao(): UsageEventDao
    abstract fun usageSessionDao(): UsageSessionDao
    abstract fun dailyMetricsDao(): DailyMetricsDao
    abstract fun checkInDao(): CheckInDao
    abstract fun phaseHistoryDao(): PhaseHistoryDao
    abstract fun pauseEventDao(): PauseEventDao
}
