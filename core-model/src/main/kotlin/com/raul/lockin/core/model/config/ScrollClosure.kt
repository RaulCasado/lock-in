package com.raul.lockin.core.model.config

data class ScrollClosure(
    val enabled: Boolean = false,
    val minutes: Int = 10,
    val closedMinutes: Int = 60,
    val timesPerDay: Int? = 3,
    val opensHour: Int = 9,
    val closesHour: Int = 21,
) {
    init {
        require(minutes > 0) { "minutes must be positive" }
        require(closedMinutes > 0) { "closedMinutes must be positive" }
        require(timesPerDay == null || timesPerDay > 0) { "timesPerDay must be null or positive" }
        require(opensHour in 0..23) { "opensHour must be in 0..23" }
        require(closesHour in 1..24 && closesHour > opensHour) {
            "closesHour must be in 1..24 and after opensHour"
        }
    }
}
