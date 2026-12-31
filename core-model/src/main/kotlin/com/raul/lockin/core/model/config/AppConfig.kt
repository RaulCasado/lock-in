package com.raul.lockin.core.model.config

import com.raul.lockin.core.model.messages.MessageTone
import com.raul.lockin.core.model.plan.DailyGoals
import com.raul.lockin.core.model.rules.SurfaceType
import java.time.LocalDate
import java.time.LocalTime

enum class BlockMode {
    OFF,
    SURFACE,
    WHOLE_APP,
}

data class AppConfig(
    val packageName: String,
    val label: String,
    val enabled: Boolean = true,
    val pauseEnabled: Boolean = true,
    val pauseSeconds: Int = 10,
    val dailyBudgetMinutes: Int? = null,
    val blockMode: BlockMode = BlockMode.SURFACE,
    val fallbackBlockWholeApp: Boolean = false,
    val messageIds: List<String> = emptyList(),
    val disabledSurfaces: List<SurfaceType> = emptyList(),
) {
    init {
        require(pauseSeconds in 3..45) { "pauseSeconds must be in 3..45" }
        require(dailyBudgetMinutes == null || dailyBudgetMinutes >= 0) {
            "dailyBudgetMinutes must be null or >= 0"
        }
    }
}

fun isPauseActive(config: AppConfig): Boolean = config.blockMode != BlockMode.OFF && config.enabled && config.pauseEnabled

enum class Preset { SOFT, BALANCED, STRICT }

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class Strictness { SOFT, BALANCED, STRICT }

enum class SoundWho { NOBODY, FAVORITES, CONTACTS, ALL }

data class LeisureChange(
    val packageName: String,
    val counts: Boolean,
    val since: LocalDate,
) {
    init {
        require(packageName.isNotBlank()) { "packageName must not be blank" }
    }
}

data class AppSettings(
    val preset: Preset = Preset.BALANCED,
    val notificationsEnabled: Boolean = true,
    val dailyReminderEnabled: Boolean = true,
    val dailyReminderTime: LocalTime = LocalTime.of(22, 0),
    val weeklyReminderEnabled: Boolean = true,
    val weeklyReminderDay: java.time.DayOfWeek = java.time.DayOfWeek.SUNDAY,
    val weeklyReminderTime: LocalTime = LocalTime.of(17, 0),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val strictness: Strictness = Strictness.BALANCED,
    val messageTone: MessageTone = MessageTone.DIRECT,
    val firstHourMinutes: Int = 60,
    val beforeSleepMinutes: Int = 30,
    val focusMinutes: Int = 50,
    val preSleepWindowStart: LocalTime = LocalTime.of(20, 0),
    val preSleepWindowEnd: LocalTime = LocalTime.of(8, 0),
    val preSleepGapMinutes: Int = 180,
    val preSleepBufferMinutes: Int = 30,
    val screenFreeStartHour: Int = 9,
    val screenFreeEndHour: Int = 21,
    val screenFreeBlockMinutes: Int = 60,
    val scroll: ScrollClosure = ScrollClosure(),
    val callsWho: SoundWho = SoundWho.FAVORITES,
    val messagesWho: SoundWho = SoundWho.FAVORITES,
    val repeatCallers: Boolean = true,
    val appAlertsEnabled: Boolean = false,
    val appAlertsPackages: List<String> = emptyList(),
    val leisurePackages: List<String> = emptyList(),
    val homePackages: List<String> = emptyList(),
    val swipeLeft: String? = null,
    val swipeRight: String? = null,
    val leisureChanges: List<LeisureChange> = emptyList(),
    /** Shared across leisure apps so time does not just move from one app to another. */
    val leisureBudgetMinutes: Int? = null,
    val goals: DailyGoals = DailyGoals(),
) {
    init {
        require(firstHourMinutes in 1..240) { "firstHourMinutes must be in 1..240" }
        require(beforeSleepMinutes in 0..240) { "beforeSleepMinutes must be in 0..240" }
        require(focusMinutes in 0..240) { "focusMinutes must be in 0..240" }
        require(preSleepWindowStart != preSleepWindowEnd) { "preSleepWindowStart and End must differ" }
        require(preSleepGapMinutes in 30..600) { "preSleepGapMinutes must be in 30..600" }
        require(preSleepBufferMinutes in 0..240) { "preSleepBufferMinutes must be in 0..240" }
        require(screenFreeStartHour in 0..23) { "screenFreeStartHour must be in 0..23" }
        require(screenFreeEndHour in 1..24 && screenFreeEndHour > screenFreeStartHour) {
            "screenFreeEndHour must be in 1..24 and after start"
        }
        require(screenFreeBlockMinutes in 15..240) { "screenFreeBlockMinutes must be in 15..240" }
        require(leisurePackages.all { it.isNotBlank() }) { "leisurePackages must not contain blanks" }
        require(leisureBudgetMinutes == null || leisureBudgetMinutes in 1..MAX_LEISURE_BUDGET_MINUTES) {
            "leisureBudgetMinutes must be null or in 1..$MAX_LEISURE_BUDGET_MINUTES"
        }
    }

    /** With no starting list, the first day of choices is the list for earlier days too; otherwise they would read as zero leisure. */
    fun leisurePackagesOn(date: LocalDate): Set<String> {
        val firstChoice = if (leisurePackages.isEmpty()) leisureChanges.minOfOrNull { it.since } else null
        val day = maxOf(date, firstChoice ?: date)
        return leisureChanges
            .filter { !it.since.isAfter(day) }
            .fold(leisurePackages.toSet()) { packages, change ->
                if (change.counts) packages + change.packageName else packages - change.packageName
            }
    }

    fun withLeisure(packageName: String, counts: Boolean, today: LocalDate): AppSettings {
        val earlier = copy(leisureChanges = leisureChanges.filterNot { it.packageName == packageName && !it.since.isBefore(today) })
        if ((packageName in earlier.leisurePackagesOn(today)) == counts) return earlier
        return earlier.copy(leisureChanges = earlier.leisureChanges + LeisureChange(packageName, counts, today))
    }

    companion object {
        const val MAX_LEISURE_BUDGET_MINUTES = 24 * 60
    }
}
