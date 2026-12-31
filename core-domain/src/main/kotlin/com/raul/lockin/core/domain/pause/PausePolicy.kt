package com.raul.lockin.core.domain.pause

import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.Strictness
import com.raul.lockin.core.model.pause.PauseReason
import com.raul.lockin.core.model.rules.SurfaceType
import java.time.Duration
import java.time.Instant

data class PauseRequest(
    val packageName: String,
    val surface: SurfaceType?,
    val reason: PauseReason,
    val now: Instant,
    val screenInteractive: Boolean,
    val budget: BudgetState,
    val strictness: Strictness = Strictness.BALANCED,
    val config: AppConfig,
)

sealed interface PauseDecision {
    data class Show(
        val durationSec: Int,
        val allowContinue: Boolean,
        val holdToContinue: Boolean,
        val reason: PauseReason,
        val surface: SurfaceType?,
    ) : PauseDecision

    data class Suppress(val reason: String) : PauseDecision
}

class PausePolicy(private val cooldown: Duration = Duration.ofSeconds(9)) {

    fun decide(request: PauseRequest, lastClosedAt: Instant?): PauseDecision {
        if (!request.screenInteractive) return PauseDecision.Suppress("screen_off")
        if (!request.config.enabled || !request.config.pauseEnabled) return PauseDecision.Suppress("disabled")
        if (request.budget == BudgetState.BLOCKED || request.budget == BudgetState.EXHAUSTED) {
            return PauseDecision.Show(
                durationSec = request.config.pauseSeconds,
                allowContinue = false,
                holdToContinue = false,
                reason = PauseReason.BUDGET,
                surface = request.surface,
            )
        }
        if (lastClosedAt != null && Duration.between(lastClosedAt, request.now) < cooldown) {
            return PauseDecision.Suppress("cooldown")
        }
        return PauseDecision.Show(
            durationSec = request.config.pauseSeconds,
            allowContinue = true,
            holdToContinue = request.strictness == Strictness.STRICT,
            reason = request.reason,
            surface = request.surface,
        )
    }
}
