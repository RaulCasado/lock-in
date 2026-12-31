package com.raul.lockin.core.data.datastore

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal val ConfigJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

internal const val CONFIG_VERSION = 2

@Serializable
data class ConfigEnvelopeDto(
    val version: Int = CONFIG_VERSION,
    val settings: SettingsDto = SettingsDto(),
    val apps: List<AppConfigDto> = emptyList(),
    val messages: List<MessageDto> = emptyList(),
    val weeklyReviews: List<WeeklyReviewDto> = emptyList(),
)

@Serializable
data class SettingsDto(
    val preset: String = "BALANCED",
    val notificationsEnabled: Boolean = true,
    val dailyReminderEnabled: Boolean? = null,
    val dailyReminderTime: String? = null,
    val weeklyReminderEnabled: Boolean? = null,
    val weeklyReminderDay: String? = null,
    val weeklyReminderTime: String? = null,
    val themeMode: String = "SYSTEM",
    val strictness: String = "BALANCED",
    val messageTone: String = "DIRECT",
    val firstHourMinutes: Int = 60,
    val beforeSleepMinutes: Int = 30,
    val focusMinutes: Int = 50,
    val preSleepWindowStart: String = "20:00",
    val preSleepWindowEnd: String = "08:00",
    val preSleepGapMinutes: Int = 180,
    val preSleepBufferMinutes: Int = 30,
    val screenFreeStartHour: Int = 9,
    val screenFreeEndHour: Int = 21,
    val screenFreeBlockMinutes: Int = 60,
    val scroll: ScrollClosureDto = ScrollClosureDto(),
    val callsWho: String = "FAVORITES",
    val messagesWho: String = "FAVORITES",
    val repeatCallers: Boolean = true,
    val appAlertsEnabled: Boolean = false,
    val appAlertsPackages: List<String> = emptyList(),
    val leisurePackages: List<String> = emptyList(),
    val homePackages: List<String> = emptyList(),
    val swipeLeft: String? = null,
    val swipeRight: String? = null,
    val leisureBudgetMinutes: Int? = null,
    val leisureChanges: List<LeisureChangeDto> = emptyList(),
    val goals: DailyGoalsDto = DailyGoalsDto(),
)

@Serializable
data class ScrollClosureDto(
    val enabled: Boolean = false,
    val minutes: Int = 10,
    val closedMinutes: Int = 60,
    val timesPerDay: Int? = 3,
    val opensHour: Int = 9,
    val closesHour: Int = 21,
)

@Serializable
data class DailyGoalsDto(
    val screenMinutesMax: Int? = null,
    val unlocksMax: Int? = null,
    val firstHourMinutesMax: Int? = null,
    val preSleepMinutesMax: Int? = null,
    val blocksMin: Int? = null,
)

@Serializable
data class LeisureChangeDto(
    val packageName: String,
    val counts: Boolean,
    val since: String,
)

@Serializable
data class AppConfigDto(
    val packageName: String,
    val label: String,
    val enabled: Boolean = true,
    val pauseEnabled: Boolean = true,
    val pauseSeconds: Int = 10,
    val dailyBudgetMinutes: Int? = null,
    val blockMode: String = "SURFACE",
    val fallbackBlockWholeApp: Boolean = false,
    val messageIds: List<String> = emptyList(),
    val disabledSurfaces: List<String> = emptyList(),
)

@Serializable
data class MessageDto(
    val id: String,
    val tone: String,
    val text: String,
    val enabled: Boolean = true,
    val isDefault: Boolean = false,
)

@Serializable
data class WeeklyReviewDto(
    val isoWeek: String,
    val weekStart: String,
    val achievement: String,
    val pattern: String,
    val experiment: String,
    val savedAtEpochMilli: Long,
)

@Serializable
data class AppUsageDto(val packageName: String, val seconds: Long)

@Serializable
data class CheckInDto(
    val date: String,
    val screenTimeMin: Int,
    val unlocks: Int,
    val leisureMin: Int,
    val firstHourClean: Boolean,
    val nightClean: Boolean,
    val screenFreeBlock: Boolean,
    val note: String,
    val mood: String? = null,
    val updatedAtEpochMilli: Long,
)

@Serializable
data class GrayscalePreviousDto(
    val enabled: Boolean = false,
    val mode: Int = 0,
    val owned: Boolean = false,
)
