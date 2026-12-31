package com.raul.lockin.core.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.raul.lockin.core.data.db.entity.PauseEventEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PauseEventDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: PauseEventEntity): Long

    @Query("SELECT * FROM pause_events ORDER BY timestamp ASC")
    suspend fun getAll(): List<PauseEventEntity>

    @Query("SELECT * FROM pause_events WHERE timestamp >= :fromEpochMilli ORDER BY timestamp ASC")
    fun observeSince(fromEpochMilli: Long): Flow<List<PauseEventEntity>>

    @Query("SELECT COUNT(*) FROM pause_events")
    suspend fun count(): Int

    @Query("DELETE FROM pause_events")
    suspend fun deleteAll(): Int

    @Query("DELETE FROM pause_events WHERE timestamp < :epochMilli")
    suspend fun deleteBefore(epochMilli: Long): Int
}
