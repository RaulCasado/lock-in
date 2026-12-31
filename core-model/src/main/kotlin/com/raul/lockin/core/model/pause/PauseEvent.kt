package com.raul.lockin.core.model.pause

import com.raul.lockin.core.model.rules.SurfaceType
import java.time.Instant

enum class PauseAction {
    SHOWN,
    CONTINUED,
    EXITED,
    BLOCKED,
    CANCELLED,

    SESSION_STARTED,

    SESSION_CONFIRMED,
}

enum class PauseReason {
    APP_OPEN,
    SURFACE,
    BUDGET,
    SCROLL,
    MODE,
    STRICT,

    SESSION_EXPIRED,
}

/** Text and titles are never stored. */
data class PauseEvent(
    val timestamp: Instant,
    val packageName: String,
    val surface: SurfaceType?,
    val reason: PauseReason,
    val action: PauseAction,
    val durationSec: Int,
) {
    init {
        require(packageName.isNotBlank()) { "packageName must not be blank" }
        require(durationSec >= 0) { "durationSec must be >= 0" }
    }
}
