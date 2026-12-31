package com.raul.lockin.core.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "check_ins")
data class CheckInEntity(
    @PrimaryKey val date: String,
    val screenTimeMin: Int,
    val unlocks: Int,
    val leisureMin: Int,
    val firstHourClean: Boolean,
    val nightClean: Boolean,
    val screenFreeBlock: Boolean,
    val note: String,
    val mood: String?,
    val updatedAt: Long,
)
