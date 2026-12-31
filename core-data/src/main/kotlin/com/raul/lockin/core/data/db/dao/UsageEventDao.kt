package com.raul.lockin.core.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.raul.lockin.core.data.db.entity.UsageEventEntity

@Dao
interface UsageEventDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(events: List<UsageEventEntity>): List<Long>

    @Query("SELECT * FROM usage_events WHERE timestamp >= :from AND timestamp < :to ORDER BY timestamp ASC, id ASC")
    suspend fun getRange(from: Long, to: Long): List<UsageEventEntity>

    @Query("SELECT COUNT(*) FROM usage_events")
    suspend fun count(): Int

    @Query("DELETE FROM usage_events WHERE timestamp < :threshold")
    suspend fun deleteBefore(threshold: Long): Int

    @Query("DELETE FROM usage_events")
    suspend fun deleteAll(): Int
}
