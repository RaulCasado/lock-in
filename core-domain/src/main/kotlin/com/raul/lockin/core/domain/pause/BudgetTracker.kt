package com.raul.lockin.core.domain.pause

import com.raul.lockin.core.model.config.AppConfig
import java.time.LocalDate

enum class BudgetState {
    UNLIMITED,
    AVAILABLE,
    EXHAUSTED,
    BLOCKED,
}

class BudgetTracker {

    fun evaluate(
        config: AppConfig,
        usedSeconds: Long,
        date: LocalDate,
        today: LocalDate,
    ): BudgetState {
        if (date != today) return BudgetState.AVAILABLE
        val budget = config.dailyBudgetMinutes ?: return BudgetState.UNLIMITED
        if (budget == 0) return BudgetState.BLOCKED
        val limit = budget * 60L
        return if (usedSeconds >= limit) BudgetState.EXHAUSTED else BudgetState.AVAILABLE
    }
}
