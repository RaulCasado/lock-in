package com.raul.lockin.core.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "daily_metrics")
data class DailyMetricsEntity(
    @PrimaryKey val date: String,
    val screenTimeSec: Long,
    val unlocks: Int,
    val leisureSec: Long,
    val firstHourSec: Long,
    val preSleepLeisureSec: Long,
    val screenFreeBlocks: Int,
    val coverageStart: Long?,
    val coverageEnd: Long?,
    val appUsageJson: String,
)
