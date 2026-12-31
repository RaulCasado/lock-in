package com.raul.lockin.core.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "usage_events",
    indices = [
        Index(
            value = ["packageName", "eventType", "timestamp", "className"],
            unique = true,
            name = "index_usage_events_unique",
        ),
        Index(value = ["timestamp"], name = "index_usage_events_timestamp"),
    ],
)
data class UsageEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val eventType: String,
    val timestamp: Long,
    val className: String,
)
