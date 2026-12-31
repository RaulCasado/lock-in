package com.raul.lockin.core.domain.protection

import com.raul.lockin.core.model.protection.AccessibilityState
import java.time.Duration
import java.time.Instant

enum class RecoveryAction {
    NONE,
    WAIT,
    RESTART,
    ASK_USER,
}

data class AccessibilityIncident(
    val state: AccessibilityState,
    val since: Instant,
    val restarts: Int = 0,
    val lastRestartAt: Instant? = null,
)

class AccessibilityRecovery(
    private val grace: Duration = GRACE,
    private val retryAfter: Duration = RETRY_AFTER,
    private val maxRestarts: Int = MAX_RESTARTS,
) {
    var incident: AccessibilityIncident? = null
        private set

    fun next(state: AccessibilityState, now: Instant, canRestart: Boolean): RecoveryAction {
        if (state == AccessibilityState.RUNNING) {
            incident = null
            return RecoveryAction.NONE
        }
        val current = incident?.takeIf { it.state == state } ?: AccessibilityIncident(state, since = now)
        incident = current
        val action = when {
            Duration.between(current.since, now) < grace -> RecoveryAction.WAIT
            state == AccessibilityState.DISABLED || !canRestart -> RecoveryAction.ASK_USER
            current.restarts >= maxRestarts -> RecoveryAction.ASK_USER
            current.lastRestartAt != null && Duration.between(current.lastRestartAt, now) < retryAfter -> RecoveryAction.WAIT
            else -> RecoveryAction.RESTART
        }
        if (action == RecoveryAction.RESTART) {
            incident = current.copy(restarts = current.restarts + 1, lastRestartAt = now)
        }
        return action
    }

    companion object {
        val GRACE: Duration = Duration.ofSeconds(20)
        val RETRY_AFTER: Duration = Duration.ofMinutes(2)
        const val MAX_RESTARTS = 3
    }
}
