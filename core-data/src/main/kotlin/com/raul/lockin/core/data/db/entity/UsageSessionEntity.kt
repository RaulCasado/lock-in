package com.raul.lockin.core.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "usage_sessions",
    indices = [
        Index(value = ["packageName", "startTs"], name = "index_usage_sessions_package_start"),
        Index(value = ["startTs"], name = "index_usage_sessions_start"),
        Index(value = ["endTs"], name = "index_usage_sessions_end"),
    ],
)
data class UsageSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val startTs: Long,
    val endTs: Long,
    val source: String,
    val isLive: Boolean,
)
