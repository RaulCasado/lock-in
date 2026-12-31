package com.raul.lockin.core.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.raul.lockin.core.data.db.entity.PhaseHistoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PhaseHistoryDao {

    @Query("SELECT * FROM phase_history ORDER BY phaseIndex ASC, startedAt ASC")
    fun observeAll(): Flow<List<PhaseHistoryEntity>>

    @Query("SELECT * FROM phase_history ORDER BY phaseIndex ASC, startedAt ASC")
    suspend fun getAll(): List<PhaseHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(events: List<PhaseHistoryEntity>)
}
