package com.raul.lockin.core.model.plan

data class DailyGoals(
    val screenMinutesMax: Int? = null,
    val unlocksMax: Int? = null,
    val firstHourMinutesMax: Int? = null,
    val preSleepMinutesMax: Int? = null,
    val blocksMin: Int? = null,
)
