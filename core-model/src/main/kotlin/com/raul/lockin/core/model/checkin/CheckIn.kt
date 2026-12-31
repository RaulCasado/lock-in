package com.raul.lockin.core.model.checkin

import java.time.Instant
import java.time.LocalDate

enum class Mood(val score: Int) {
    VERY_LOW(1),
    LOW(2),
    NEUTRAL(3),
    GOOD(4),
    VERY_GOOD(5),
}

data class CheckIn(
    val date: LocalDate,
    val screenTimeMin: Int,
    val unlocks: Int,
    val leisureMin: Int,
    val firstHourClean: Boolean,
    val nightClean: Boolean,
    val screenFreeBlock: Boolean,
    val note: String = "",
    val mood: Mood? = null,
    val updatedAt: Instant = Instant.EPOCH,
)
