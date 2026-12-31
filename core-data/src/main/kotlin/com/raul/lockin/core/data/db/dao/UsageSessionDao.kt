package com.raul.lockin.core.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.raul.lockin.core.data.db.entity.UsageSessionEntity

@Dao
interface UsageSessionDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(sessions: List<UsageSessionEntity>): List<Long>

    @Query("SELECT * FROM usage_sessions ORDER BY startTs ASC")
    suspend fun getAll(): List<UsageSessionEntity>

    @Query("DELETE FROM usage_sessions WHERE startTs < :to AND endTs > :from")
    suspend fun deleteOverlapping(from: Long, to: Long): Int

    @Query("DELETE FROM usage_sessions WHERE endTs < :threshold")
    suspend fun deleteBefore(threshold: Long): Int

    @Query("DELETE FROM usage_sessions")
    suspend fun deleteAll(): Int
}
