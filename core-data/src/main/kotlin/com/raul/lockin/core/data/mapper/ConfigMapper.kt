package com.raul.lockin.core.data.mapper

import com.raul.lockin.core.data.datastore.AppConfigDto
import com.raul.lockin.core.data.datastore.AppUsageDto
import com.raul.lockin.core.data.datastore.CONFIG_VERSION
import com.raul.lockin.core.data.datastore.CheckInDto
import com.raul.lockin.core.data.datastore.ConfigEnvelopeDto
import com.raul.lockin.core.data.datastore.ConfigJson
import com.raul.lockin.core.data.datastore.DailyGoalsDto
import com.raul.lockin.core.data.datastore.LeisureChangeDto
import com.raul.lockin.core.data.datastore.MessageDto
import com.raul.lockin.core.data.datastore.ScrollClosureDto
import com.raul.lockin.core.data.datastore.SettingsDto
import com.raul.lockin.core.data.datastore.WeeklyReviewDto
import com.raul.lockin.core.data.db.entity.CheckInEntity
import com.raul.lockin.core.data.db.entity.DailyMetricsEntity
import com.raul.lockin.core.data.model.LockInConfig
import com.raul.lockin.core.model.checkin.CheckIn
import com.raul.lockin.core.model.checkin.Mood
import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.BlockMode
import com.raul.lockin.core.model.config.DefaultApps
import com.raul.lockin.core.model.config.LeisureApps
import com.raul.lockin.core.model.config.LeisureChange
import com.raul.lockin.core.model.config.Preset
import com.raul.lockin.core.model.config.ScrollClosure
import com.raul.lockin.core.model.config.SoundWho
import com.raul.lockin.core.model.config.Strictness
import com.raul.lockin.core.model.config.ThemeMode
import com.raul.lockin.core.model.messages.DefaultMessages
import com.raul.lockin.core.model.messages.Message
import com.raul.lockin.core.model.messages.MessageTone
import com.raul.lockin.core.model.metrics.AppUsage
import com.raul.lockin.core.model.metrics.DailyMetrics
import com.raul.lockin.core.model.plan.DailyGoals
import com.raul.lockin.core.model.review.WeeklyReview
import com.raul.lockin.core.model.rules.SurfaceType
import com.raul.lockin.core.model.usage.UsageEvent
import com.raul.lockin.core.model.usage.UsageEventType
import com.raul.lockin.core.model.usage.UsageSession
import com.raul.lockin.core.platform.log.reportFailure
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.serialization.SerializationException
import kotlinx.serialization.decodeFromString

private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

fun defaultEnvelope(): ConfigEnvelopeDto = ConfigEnvelopeDto(
    settings = settingsDtoFrom(AppSettings()),
    apps = DefaultApps.all.map { it.toDto() },
    messages = DefaultMessages.all.map { it.toDto() },
    weeklyReviews = emptyList(),
)

fun ConfigEnvelopeDto.migrated(): ConfigEnvelopeDto = if (version >= CONFIG_VERSION) {
    this
} else {
    copy(
        version = CONFIG_VERSION,
        settings = settings.copy(
            scroll = settings.scroll.copy(enabled = true),
            leisurePackages = LeisureApps.migrate(settings.leisurePackages.ifEmpty { LeisureApps.defaultPackages }),
        ),
    )
}

fun ConfigEnvelopeDto.toModel(onboardingDone: Boolean = false): LockInConfig = LockInConfig(
    settings = settings.toModel(),
    appConfigs = DefaultApps.withCatalogue(apps.mapNotNull { it.toModelOrNull() }),
    messages = DefaultMessages.withCatalogue(messages.map { it.toModel() }),
    weeklyReviews = weeklyReviews.mapNotNull { it.toModelOrNull() },
    onboardingDone = onboardingDone,
)

fun LockInConfig.toDto(): ConfigEnvelopeDto = ConfigEnvelopeDto(
    settings = settingsDtoFrom(settings),
    apps = appConfigs.map { it.toDto() },
    messages = messages.map { it.toDto() },
    weeklyReviews = weeklyReviews.map { it.toDto() },
)

fun SettingsDto.toModel(): AppSettings = try {
    AppSettings(
        preset = enumOr(preset, Preset.BALANCED),
        notificationsEnabled = notificationsEnabled,
        dailyReminderEnabled = dailyReminderEnabled ?: notificationsEnabled,
        dailyReminderTime = parseTime(dailyReminderTime ?: "22:00", LocalTime.of(22, 0)),
        weeklyReminderEnabled = weeklyReminderEnabled ?: notificationsEnabled,
        weeklyReminderDay = enumOr(weeklyReminderDay ?: java.time.DayOfWeek.SUNDAY.name, java.time.DayOfWeek.SUNDAY),
        weeklyReminderTime = parseTime(weeklyReminderTime ?: "17:00", LocalTime.of(17, 0)),
        themeMode = enumOr(themeMode, ThemeMode.SYSTEM),
        strictness = enumOr(strictness, Strictness.BALANCED),
        messageTone = enumOr(messageTone, MessageTone.DIRECT),
        firstHourMinutes = firstHourMinutes,
        beforeSleepMinutes = beforeSleepMinutes,
        focusMinutes = focusMinutes,
        preSleepWindowStart = parseTime(preSleepWindowStart, LocalTime.of(20, 0)),
        preSleepWindowEnd = parseTime(preSleepWindowEnd, LocalTime.of(8, 0)),
        preSleepGapMinutes = preSleepGapMinutes,
        preSleepBufferMinutes = preSleepBufferMinutes,
        screenFreeStartHour = screenFreeStartHour,
        screenFreeEndHour = screenFreeEndHour,
        screenFreeBlockMinutes = screenFreeBlockMinutes,
        scroll = ScrollClosure(
            enabled = scroll.enabled,
            minutes = scroll.minutes,
            closedMinutes = scroll.closedMinutes,
            timesPerDay = scroll.timesPerDay,
            opensHour = scroll.opensHour,
            closesHour = scroll.closesHour,
        ),
        callsWho = enumOr(callsWho, SoundWho.FAVORITES),
        messagesWho = enumOr(messagesWho, SoundWho.FAVORITES),
        repeatCallers = repeatCallers,
        appAlertsEnabled = appAlertsEnabled,
        appAlertsPackages = appAlertsPackages,
        leisurePackages = leisurePackages,
        homePackages = homePackages,
        swipeLeft = swipeLeft,
        swipeRight = swipeRight,
        leisureBudgetMinutes = leisureBudgetMinutes?.takeIf { it in 1..AppSettings.MAX_LEISURE_BUDGET_MINUTES },
        leisureChanges = leisureChanges.mapNotNull { it.toModelOrNull() },
        goals = DailyGoals(
            screenMinutesMax = goals.screenMinutesMax?.takeIf { it in 1..1_440 },
            unlocksMax = goals.unlocksMax?.takeIf { it in 1..1_000 },
            firstHourMinutesMax = goals.firstHourMinutesMax?.takeIf { it in 0..240 },
            preSleepMinutesMax = goals.preSleepMinutesMax?.takeIf { it in 0..240 },
            blocksMin = goals.blocksMin?.takeIf { it in 1..48 },
        ),
    )
} catch (expected: IllegalArgumentException) {
    reportFailure("ConfigMapper", expected)
    AppSettings()
}

fun settingsDtoFrom(settings: AppSettings): SettingsDto = SettingsDto(
    preset = settings.preset.name,
    notificationsEnabled = settings.notificationsEnabled,
    dailyReminderEnabled = settings.dailyReminderEnabled,
    dailyReminderTime = settings.dailyReminderTime.format(timeFormatter),
    weeklyReminderEnabled = settings.weeklyReminderEnabled,
    weeklyReminderDay = settings.weeklyReminderDay.name,
    weeklyReminderTime = settings.weeklyReminderTime.format(timeFormatter),
    themeMode = settings.themeMode.name,
    strictness = settings.strictness.name,
    messageTone = settings.messageTone.name,
    firstHourMinutes = settings.firstHourMinutes,
    beforeSleepMinutes = settings.beforeSleepMinutes,
    focusMinutes = settings.focusMinutes,
    preSleepWindowStart = settings.preSleepWindowStart.format(timeFormatter),
    preSleepWindowEnd = settings.preSleepWindowEnd.format(timeFormatter),
    preSleepGapMinutes = settings.preSleepGapMinutes,
    preSleepBufferMinutes = settings.preSleepBufferMinutes,
    screenFreeStartHour = settings.screenFreeStartHour,
    screenFreeEndHour = settings.screenFreeEndHour,
    screenFreeBlockMinutes = settings.screenFreeBlockMinutes,
    scroll = settings.scroll.let {
        ScrollClosureDto(it.enabled, it.minutes, it.closedMinutes, it.timesPerDay, it.opensHour, it.closesHour)
    },
    callsWho = settings.callsWho.name,
    messagesWho = settings.messagesWho.name,
    repeatCallers = settings.repeatCallers,
    appAlertsEnabled = settings.appAlertsEnabled,
    appAlertsPackages = settings.appAlertsPackages,
    leisurePackages = settings.leisurePackages,
    homePackages = settings.homePackages,
    swipeLeft = settings.swipeLeft,
    swipeRight = settings.swipeRight,
    leisureBudgetMinutes = settings.leisureBudgetMinutes,
    leisureChanges = settings.leisureChanges.map { LeisureChangeDto(it.packageName, it.counts, it.since.toString()) },
    goals = settings.goals.toDto(),
)

private fun DailyGoals.toDto() = DailyGoalsDto(screenMinutesMax, unlocksMax, firstHourMinutesMax, preSleepMinutesMax, blocksMin)

private fun LeisureChangeDto.toModelOrNull(): LeisureChange? = try {
    LeisureChange(packageName, counts, LocalDate.parse(since))
} catch (expected: IllegalArgumentException) {
    reportFailure("ConfigMapper", expected)
    null
} catch (expected: java.time.format.DateTimeParseException) {
    reportFailure("ConfigMapper", expected)
    null
}

fun AppConfigDto.toModelOrNull(): AppConfig? = try {
    AppConfig(
        packageName = packageName,
        label = label,
        enabled = enabled,
        pauseEnabled = pauseEnabled,
        pauseSeconds = pauseSeconds,
        dailyBudgetMinutes = dailyBudgetMinutes,
        blockMode = enumOr(blockMode, BlockMode.SURFACE),
        fallbackBlockWholeApp = fallbackBlockWholeApp,
        messageIds = messageIds,
        disabledSurfaces = disabledSurfaces.mapNotNull { name ->
            SurfaceType.entries.firstOrNull { it.name == name }
        },
    )
} catch (expected: IllegalArgumentException) {
    reportFailure("ConfigMapper", expected)
    null
}

fun AppConfig.toDto(): AppConfigDto = AppConfigDto(
    packageName = packageName,
    label = label,
    enabled = enabled,
    pauseEnabled = pauseEnabled,
    pauseSeconds = pauseSeconds,
    dailyBudgetMinutes = dailyBudgetMinutes,
    blockMode = blockMode.name,
    fallbackBlockWholeApp = fallbackBlockWholeApp,
    messageIds = messageIds,
    disabledSurfaces = disabledSurfaces.map { it.name },
)

fun MessageDto.toModel(): Message = Message(
    id = id,
    tone = enumOr(tone, MessageTone.NEUTRAL),
    text = text,
    enabled = enabled,
    isDefault = isDefault,
)

fun Message.toDto(): MessageDto = MessageDto(
    id = id,
    tone = tone.name,
    text = text,
    enabled = enabled,
    isDefault = isDefault,
)

fun WeeklyReviewDto.toModelOrNull(): WeeklyReview? = try {
    WeeklyReview(
        isoWeek = isoWeek,
        weekStart = LocalDate.parse(weekStart),
        achievement = achievement,
        pattern = pattern,
        experiment = experiment,
        savedAt = Instant.ofEpochMilli(savedAtEpochMilli),
    )
} catch (expected: IllegalArgumentException) {
    reportFailure("ConfigMapper", expected)
    null
} catch (expected: java.time.format.DateTimeParseException) {
    reportFailure("ConfigMapper", expected)
    null
}

fun WeeklyReview.toDto(): WeeklyReviewDto = WeeklyReviewDto(
    isoWeek = isoWeek,
    weekStart = weekStart.toString(),
    achievement = achievement,
    pattern = pattern,
    experiment = experiment,
    savedAtEpochMilli = savedAt.toEpochMilli(),
)

fun CheckInEntity.toModel(): CheckIn = CheckIn(
    date = LocalDate.parse(date),
    screenTimeMin = screenTimeMin,
    unlocks = unlocks,
    leisureMin = leisureMin,
    firstHourClean = firstHourClean,
    nightClean = nightClean,
    screenFreeBlock = screenFreeBlock,
    note = note,
    mood = mood?.let { enumOr(it, Mood.NEUTRAL) },
    updatedAt = Instant.ofEpochMilli(updatedAt),
)

fun CheckIn.toEntity(): CheckInEntity = CheckInEntity(
    date = date.toString(),
    screenTimeMin = screenTimeMin,
    unlocks = unlocks,
    leisureMin = leisureMin,
    firstHourClean = firstHourClean,
    nightClean = nightClean,
    screenFreeBlock = screenFreeBlock,
    note = note,
    mood = mood?.name,
    updatedAt = updatedAt.toEpochMilli(),
)

fun CheckIn.toDto(): CheckInDto = CheckInDto(
    date = date.toString(),
    screenTimeMin = screenTimeMin,
    unlocks = unlocks,
    leisureMin = leisureMin,
    firstHourClean = firstHourClean,
    nightClean = nightClean,
    screenFreeBlock = screenFreeBlock,
    note = note,
    mood = mood?.name,
    updatedAtEpochMilli = updatedAt.toEpochMilli(),
)

fun DailyMetricsEntity.toModel(): DailyMetrics = DailyMetrics(
    date = LocalDate.parse(date),
    screenTimeSec = screenTimeSec,
    unlocks = unlocks,
    leisureSec = leisureSec,
    firstHourSec = firstHourSec,
    preSleepLeisureSec = preSleepLeisureSec,
    screenFreeBlocks = screenFreeBlocks,
    coverageStart = coverageStart?.let(Instant::ofEpochMilli),
    coverageEnd = coverageEnd?.let(Instant::ofEpochMilli),
    appUsage = decodeAppUsage(appUsageJson),
)

fun DailyMetrics.toEntity(): DailyMetricsEntity = DailyMetricsEntity(
    date = date.toString(),
    screenTimeSec = screenTimeSec,
    unlocks = unlocks,
    leisureSec = leisureSec,
    firstHourSec = firstHourSec,
    preSleepLeisureSec = preSleepLeisureSec,
    screenFreeBlocks = screenFreeBlocks,
    coverageStart = coverageStart?.toEpochMilli(),
    coverageEnd = coverageEnd?.toEpochMilli(),
    appUsageJson = ConfigJson.encodeToString(appUsage.map { AppUsageDto(it.packageName, it.seconds) }),
)

fun UsageEvent.toEntity(): com.raul.lockin.core.data.db.entity.UsageEventEntity = com.raul.lockin.core.data.db.entity.UsageEventEntity(
    packageName = packageName,
    eventType = eventType.name,
    timestamp = timestamp.toEpochMilli(),
    className = className.orEmpty(),
)

fun com.raul.lockin.core.data.db.entity.UsageEventEntity.toModel(): UsageEvent? {
    val type = UsageEventType.entries.firstOrNull { it.name == eventType } ?: return null
    return UsageEvent(
        packageName = packageName,
        eventType = type,
        timestamp = Instant.ofEpochMilli(timestamp),
        className = className.ifEmpty { null },
    )
}

fun UsageSession.toEntity(): com.raul.lockin.core.data.db.entity.UsageSessionEntity =
    com.raul.lockin.core.data.db.entity.UsageSessionEntity(
        packageName = packageName,
        startTs = start.toEpochMilli(),
        endTs = end.toEpochMilli(),
        source = source.name,
        isLive = isLive,
    )

private fun decodeAppUsage(json: String): List<AppUsage> = try {
    ConfigJson.decodeFromString<List<AppUsageDto>>(json).map { AppUsage(it.packageName, it.seconds) }
} catch (expected: SerializationException) {
    reportFailure("ConfigMapper", expected)
    emptyList()
}

private fun parseTime(value: String, fallback: LocalTime): LocalTime = try {
    LocalTime.parse(value, timeFormatter)
} catch (expected: java.time.format.DateTimeParseException) {
    reportFailure("ConfigMapper", expected)
    fallback
}

private inline fun <reified T : Enum<T>> enumOr(name: String, fallback: T): T = enumValues<T>().firstOrNull { it.name == name } ?: fallback
