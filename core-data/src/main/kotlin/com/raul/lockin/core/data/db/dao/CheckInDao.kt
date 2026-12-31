package com.raul.lockin.core.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.raul.lockin.core.data.db.entity.CheckInEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CheckInDao {

    @Query("SELECT * FROM check_ins WHERE date = :date")
    fun observe(date: String): Flow<CheckInEntity?>

    @Query("SELECT * FROM check_ins ORDER BY date ASC")
    suspend fun getAll(): List<CheckInEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(checkIn: CheckInEntity)

    @Query("DELETE FROM check_ins")
    suspend fun deleteAll(): Int
}
