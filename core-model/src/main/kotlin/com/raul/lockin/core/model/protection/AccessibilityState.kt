package com.raul.lockin.core.model.protection

import java.time.Instant

/**
 * On HyperOS a crashed accessibility service can stay listed in settings without ever rebinding,
 * so only a connection in this process proves pauses work.
 */
enum class AccessibilityState {
    RUNNING,

    DISABLED,

    STOPPED,
    ;

    companion object {
        fun of(enabledInSettings: Boolean, connected: Boolean): AccessibilityState = when {
            !enabledInSettings -> DISABLED
            connected -> RUNNING
            else -> STOPPED
        }
    }
}

enum class ExitCause {
    /** HyperOS's OneKeyClean, "clear all" in Recents or a booster closed it. */
    SYSTEM_CLEANUP,
    LOW_MEMORY,
    CRASH,
    NOT_RESPONDING,
    FORCE_STOP,
    APP_UPDATE,
    OTHER,
}

data class ProcessExit(
    val at: Instant,
    val cause: ExitCause,
    val detail: String?,
)
