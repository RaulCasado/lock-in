package com.raul.lockin.core.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.raul.lockin.core.data.db.entity.DailyMetricsEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DailyMetricsDao {

    @Query("SELECT * FROM daily_metrics WHERE date = :date")
    fun observe(date: String): Flow<DailyMetricsEntity?>

    @Query("SELECT * FROM daily_metrics WHERE date >= :from AND date <= :to ORDER BY date ASC")
    fun observeRange(from: String, to: String): Flow<List<DailyMetricsEntity>>

    @Query("SELECT * FROM daily_metrics WHERE date = :date")
    suspend fun get(date: String): DailyMetricsEntity?

    @Query(
        "SELECT * FROM daily_metrics WHERE date < :today AND $OBSERVED_DATA ORDER BY date ASC LIMIT :limit",
    )
    fun observeFirstObservedBefore(today: String, limit: Int): Flow<List<DailyMetricsEntity>>

    @Query("SELECT * FROM daily_metrics ORDER BY date ASC")
    suspend fun getAll(): List<DailyMetricsEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(metrics: List<DailyMetricsEntity>)

    @Query(
        "DELETE FROM daily_metrics WHERE date < :threshold AND " +
            "((SELECT COUNT(*) FROM daily_metrics WHERE $OBSERVED_DATA) <= 7 " +
            "OR date NOT IN (SELECT date FROM daily_metrics WHERE $OBSERVED_DATA ORDER BY date ASC LIMIT 7))",
    )
    suspend fun deleteBefore(threshold: String): Int

    @Query("DELETE FROM daily_metrics")
    suspend fun deleteAll(): Int
}

private const val OBSERVED_DATA =
    "(coverageStart IS NOT NULL AND coverageEnd IS NOT NULL AND coverageEnd > coverageStart OR screenTimeSec > 0 " +
        "OR unlocks > 0 OR leisureSec > 0 OR firstHourSec > 0 OR preSleepLeisureSec > 0 OR screenFreeBlocks > 0 " +
        "OR (appUsageJson != '' AND appUsageJson != '[]'))"
