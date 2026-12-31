package com.raul.lockin.core.model.usage

import java.time.Instant

/** Platform constants are kept here so `core-model` stays free of Android. */
enum class UsageEventType(val platformValue: Int) {
    ACTIVITY_RESUMED(1),
    ACTIVITY_PAUSED(2),
    ACTIVITY_STOPPED(23),
    SCREEN_INTERACTIVE(15),
    SCREEN_NON_INTERACTIVE(16),
    KEYGUARD_SHOWN(17),
    KEYGUARD_HIDDEN(18),
    DEVICE_SHUTDOWN(26),
    ;

    companion object {
        fun fromPlatformValue(value: Int): UsageEventType? = entries.firstOrNull { it.platformValue == value }
    }
}

data class UsageEventKey(
    val packageName: String,
    val eventType: UsageEventType,
    val timestampEpochMilli: Long,
    val className: String,
)

data class UsageEvent(
    val packageName: String,
    val eventType: UsageEventType,
    val timestamp: Instant,
    val className: String? = null,
) {
    init {
        require(packageName.isNotBlank()) { "packageName must not be blank" }
    }

    val key: UsageEventKey
        get() = UsageEventKey(packageName, eventType, timestamp.toEpochMilli(), className.orEmpty())
}
