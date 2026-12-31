package com.raul.lockin.core.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "phase_history",
    indices = [
        Index(value = ["phaseIndex"], name = "index_phase_history_phase"),
        Index(value = ["phaseIndex", "startedAt"], unique = true, name = "index_phase_history_unique"),
    ],
)
data class PhaseHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val phaseIndex: Int,
    val startedAt: String,
    val endedAt: String?,
    val outcome: String,
    val repeatCount: Int,
)
