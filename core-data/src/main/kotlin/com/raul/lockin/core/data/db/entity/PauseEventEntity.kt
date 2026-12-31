package com.raul.lockin.core.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "pause_events",
    indices = [
        Index(value = ["timestamp"], name = "index_pause_events_timestamp"),
        Index(value = ["packageName", "timestamp"], name = "index_pause_events_package"),
    ],
)
data class PauseEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val packageName: String,
    val surface: String?,
    val reason: String,
    val action: String,
    val durationSec: Int,
)
