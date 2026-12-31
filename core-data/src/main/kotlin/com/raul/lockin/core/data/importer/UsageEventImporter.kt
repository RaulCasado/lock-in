package com.raul.lockin.core.data.importer

import androidx.room.withTransaction
import com.raul.lockin.core.data.db.LockInDatabase
import com.raul.lockin.core.data.db.dao.DailyMetricsDao
import com.raul.lockin.core.data.db.dao.PauseEventDao
import com.raul.lockin.core.data.db.dao.UsageEventDao
import com.raul.lockin.core.data.db.dao.UsageSessionDao
import com.raul.lockin.core.data.mapper.toEntity
import com.raul.lockin.core.data.mapper.toModel
import com.raul.lockin.core.data.repository.ConfigRepository
import com.raul.lockin.core.data.repository.DataResetCoordinator
import com.raul.lockin.core.data.repository.ImportStateStore
import com.raul.lockin.core.data.repository.ModeStateStore
import com.raul.lockin.core.domain.metrics.MetricsCalculator
import com.raul.lockin.core.domain.metrics.MetricsContext
import com.raul.lockin.core.domain.metrics.MetricsParams
import com.raul.lockin.core.domain.mode.NightRecord
import com.raul.lockin.core.domain.time.Clock
import com.raul.lockin.core.domain.usage.UsageSessionizer
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.ScreenTimeRules
import com.raul.lockin.core.model.metrics.DailyMetrics
import com.raul.lockin.core.model.usage.UsageEvent
import com.raul.lockin.core.model.usage.UsageSession
import com.raul.lockin.core.platform.apps.AppInfoProvider
import com.raul.lockin.core.platform.coroutines.IoDispatcher
import com.raul.lockin.core.platform.log.reportFailure
import com.raul.lockin.core.platform.usage.UsageEventReader
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.CancellationException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Bumping it forces a full recalculation from stored events. */
internal const val METRICS_RULES_VERSION = 2

sealed interface ImportResult {
    data class Success(
        val importedEvents: Int,
        val sessions: Int,
        val days: Int,
        val windowStart: Instant,
        val windowEnd: Instant,
    ) : ImportResult

    data object NoPermission : ImportResult
    data object UserLocked : ImportResult
    data object UpToDate : ImportResult
    data class Failed(val reason: String) : ImportResult
}

interface UsageImporter {
    suspend fun import(): ImportResult
}

private data class RecalculationPlan(
    val loadStart: Instant,
    val firstDate: LocalDate,
    val beginDate: LocalDate,
    val completeHistory: Boolean,
    val extraDates: Set<LocalDate> = emptySet(),
)

private data class ImportWindow(
    val begin: Instant,
    val end: Instant,
    val endDate: LocalDate,
    val retentionStart: Instant,
    val zone: ZoneId,
)

private data class ImportBatch(
    val events: List<UsageEvent>,
    val window: ImportWindow,
    val plan: RecalculationPlan,
    val settings: AppSettings,
    val ignoredPackages: Set<String>,
    val nights: List<NightRecord>,
)

private data class TranslatedImport(val sessions: List<UsageSession>, val metrics: List<DailyMetrics>)

private data class TransactionOutcome(
    val inserted: Int,
    val sessions: Int,
    val days: Int,
)

internal fun metricsFingerprint(
    leisurePackages: List<String>,
    ignored: Set<String>,
    settings: AppSettings = AppSettings(),
    nights: List<NightRecord> = emptyList(),
): String {
    val leisure = leisurePackages.distinct().sorted().joinToString(",")
    val ignoredList = ignored.sorted().joinToString(",")
    val settingsPart = "${settings.firstHourMinutes},${settings.preSleepBufferMinutes},${settings.screenFreeBlockMinutes}," +
        "${settings.preSleepWindowStart},${settings.preSleepWindowEnd},${settings.screenFreeStartHour},${settings.screenFreeEndHour}"
    val nightPart = nights.sortedBy { it.date }
        .joinToString(",") { "${it.date}=${it.asleepAt?.toEpochMilli() ?: ""}:${it.wokeAt?.toEpochMilli() ?: ""}" }
    return "$METRICS_RULES_VERSION|$leisure|$ignoredList|$settingsPart;n=$nightPart"
}

private fun settingsPart(fingerprint: String?): String? = fingerprint?.substringBefore(";n=")

internal fun nightDatesChanged(old: String?, new: String): Set<LocalDate> {
    if (old == null) return emptySet()
    val before = nightEntries(old)
    val after = nightEntries(new)
    return after.filter { (date, night) -> before[date] != night }.keys.map(LocalDate::parse).toSet()
}

private fun nightEntries(fingerprint: String) =
    fingerprint.substringAfter(";n=", "").split(",").filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }

/** Keeps a launcher excluded after it is uninstalled; its stored events would otherwise be screen time. */
internal fun ignoredPackagesOf(fingerprint: String?): Set<String> {
    val parts = fingerprint?.split("|").orEmpty()
    // Fingerprints before version 2 held the pause list, not screen exclusions.
    if (parts.size !in setOf(3, 4) || (parts[0].toIntOrNull() ?: 0) < 2) return emptySet()
    return parts[2].split(",").filter { it.isNotBlank() }.toSet()
}

@Singleton
@Suppress("LongParameterList")
class UsageEventImporter @Inject constructor(
    private val reader: UsageEventReader,
    private val appInfoProvider: AppInfoProvider,
    private val database: LockInDatabase,
    private val usageEventDao: UsageEventDao,
    private val usageSessionDao: UsageSessionDao,
    private val dailyMetricsDao: DailyMetricsDao,
    private val pauseEventDao: PauseEventDao,
    private val configRepository: ConfigRepository,
    private val importStateStore: ImportStateStore,
    private val sessionizer: UsageSessionizer,
    private val metricsCalculator: MetricsCalculator,
    private val resetCoordinator: DataResetCoordinator,
    private val importStatusStore: ImportStatusStore,
    private val modeStateStore: ModeStateStore,
    private val clock: Clock,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : UsageImporter {

    override suspend fun import(): ImportResult {
        val result = resetCoordinator.withLock {
            withContext(ioDispatcher) { importLocked() }
        }
        importStatusStore.report(result, clock.now())
        return result
    }

    private suspend fun importLocked(): ImportResult {
        if (!reader.isUserUnlocked()) return ImportResult.UserLocked
        if (!reader.isPermissionGranted()) return ImportResult.NoPermission

        val now = clock.now()
        val end = now.minusSeconds(END_MARGIN_SECONDS)
        val retentionStart = now.minusSeconds(RETENTION_DAYS * SECONDS_PER_DAY)
        val lastImport = importStateStore.lastImport.first()
        val discardBefore = importStateStore.discardBefore.first()
        val requestedStart = lastImport?.minusSeconds(OVERLAP_SECONDS) ?: retentionStart
        val begin = maxOf(requestedStart, retentionStart, discardBefore ?: retentionStart)
        if (!end.isAfter(begin)) return ImportResult.UpToDate

        return try {
            val events = reader.readEvents(begin, end)
            val settings = configRepository.settings.first()
            val zone = clock.zoneId()
            val endDate = end.atZone(zone).toLocalDate()
            val storedFingerprint = importStateStore.metricsFingerprint.first()
            val ignored = ScreenTimeRules.excludedPackages(appInfoProvider.homePackages()) +
                ignoredPackagesOf(storedFingerprint)
            val nights = modeStateStore.readMode().nights
            val startingLeisure = settings.leisurePackagesOn(LocalDate.MIN).toList()
            val baseFingerprint = metricsFingerprint(startingLeisure, ignored, settings)
            val fingerprint = metricsFingerprint(startingLeisure, ignored, settings, nights)
            val rulesChanged = settingsPart(storedFingerprint) != settingsPart(baseFingerprint)
            val fingerprintChanged = storedFingerprint != fingerprint
            val extraDates = if (rulesChanged) emptySet() else nightDatesChanged(storedFingerprint, fingerprint)
            val window = ImportWindow(
                begin = begin,
                end = end,
                endDate = endDate,
                retentionStart = retentionStart,
                zone = zone,
            )
            val batch = ImportBatch(
                events = events,
                window = window,
                plan = planRecalculation(window, discardBefore, rulesChanged, extraDates),
                settings = settings,
                ignoredPackages = ignored,
                nights = nights,
            )

            val outcome = runTransaction(batch)
            importStateStore.setLastImport(end)
            if (fingerprintChanged) {
                importStateStore.setMetricsFingerprint(fingerprint)
            }
            ImportResult.Success(
                importedEvents = outcome.inserted,
                sessions = outcome.sessions,
                days = outcome.days,
                windowStart = begin,
                windowEnd = end,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (boundary: Exception) {
            reportFailure("UsageEventImporter", boundary)
            ImportResult.Failed(boundary::class.java.simpleName)
        }
    }

    private suspend fun runTransaction(batch: ImportBatch): TransactionOutcome {
        var outcome = TransactionOutcome(inserted = 0, sessions = 0, days = 0)
        database.withTransaction {
            val inserted = saveEvents(batch.events)
            val stored = readStoredEvents(batch)
            val translated = translate(stored, batch)
            saveTranslated(translated, batch)
            prune(batch.window)
            outcome = TransactionOutcome(
                inserted = inserted,
                sessions = translated.sessions.size,
                days = translated.metrics.size,
            )
        }
        return outcome
    }

    private suspend fun saveEvents(events: List<UsageEvent>): Int = usageEventDao.insertAll(events.map { it.toEntity() }).count { it >= 0 }

    private suspend fun readStoredEvents(batch: ImportBatch): List<UsageEvent> =
        usageEventDao.getRange(batch.plan.loadStart.toEpochMilli(), batch.window.end.toEpochMilli() + 1)
            .mapNotNull { it.toModel() }

    private fun translate(events: List<UsageEvent>, batch: ImportBatch): TranslatedImport {
        val sessionized = sessionizer.sessionize(
            events = events,
            windowStart = batch.plan.loadStart,
            windowEnd = batch.window.end,
            now = batch.window.end,
            ignoredPackages = batch.ignoredPackages,
            // PowerManager only describes the current day; older days must not inherit it as fallback.
            initiallyInteractive = false,
        )
        val metrics = calculateMetrics(events = events, batch = batch, interactive = reader.isScreenInteractive())
        return TranslatedImport(sessions = sessionized.sessions, metrics = metrics)
    }

    private suspend fun saveTranslated(translated: TranslatedImport, batch: ImportBatch) {
        val from = batch.plan.loadStart.toEpochMilli()
        val to = batch.window.end.toEpochMilli() + 1
        usageSessionDao.deleteOverlapping(from, to)
        usageSessionDao.insertAll(translated.sessions.map { it.toEntity() })
        dailyMetricsDao.upsertAll(translated.metrics.map { it.toEntity() })
    }

    private suspend fun prune(window: ImportWindow) {
        val before = window.retentionStart.toEpochMilli()
        usageEventDao.deleteBefore(before)
        usageSessionDao.deleteBefore(before)
        pauseEventDao.deleteBefore(before)
        dailyMetricsDao.deleteBefore(window.endDate.minusDays(METRICS_RETENTION_DAYS).toString())
    }

    private fun planRecalculation(
        window: ImportWindow,
        discardBefore: Instant?,
        completeHistory: Boolean,
        extraDates: Set<LocalDate>,
    ): RecalculationPlan {
        val beginDate = window.begin.atZone(window.zone).toLocalDate()
        if (!completeHistory) {
            val anchor = minOf(beginDate, extraDates.minOrNull() ?: beginDate)
            val loadStart = anchor.minusDays(LOOKBACK_DAYS).atStartOfDay(window.zone).toInstant()
            return RecalculationPlan(
                loadStart = loadStart,
                firstDate = beginDate,
                beginDate = beginDate,
                completeHistory = false,
                extraDates = extraDates,
            )
        }
        val earliestComplete = window.retentionStart.atZone(window.zone).toLocalDate().plusDays(COMPLETE_DAY_MARGIN_DAYS)
        val discardDate = discardBefore?.atZone(window.zone)?.toLocalDate()
        val firstComplete = if (discardDate == null) {
            earliestComplete
        } else {
            maxOf(earliestComplete, discardDate)
        }
        val firstDate = minOf(beginDate, firstComplete)
        val plannedStart = firstDate.minusDays(LOOKBACK_DAYS).atStartOfDay(window.zone).toInstant()
        val loadStart = if (discardBefore == null) plannedStart else maxOf(plannedStart, discardBefore)
        return RecalculationPlan(
            loadStart = loadStart,
            firstDate = firstDate,
            beginDate = beginDate,
            completeHistory = true,
        )
    }

    private fun calculateMetrics(events: List<UsageEvent>, batch: ImportBatch, interactive: Boolean): List<DailyMetrics> {
        val dates = if (batch.plan.completeHistory) {
            val eventDates = events.map { it.timestamp.atZone(batch.window.zone).toLocalDate() }.toSet()
            datesToRecalculate(batch.plan.firstDate, batch.window.endDate).filter { !it.isBefore(batch.plan.beginDate) || it in eventDates }
        } else {
            (datesToRecalculate(batch.plan.beginDate, batch.window.endDate) + batch.plan.extraDates).distinct().sorted()
        }
        return dates.map { date ->
            val params = MetricsParams.from(batch.settings, batch.ignoredPackages, date, batch.nights.firstOrNull { it.date == date })
            metricsCalculator.calculate(events, MetricsContext(date, batch.window.end, batch.window.zone, params, interactive))
        }.filter { it.hasObservedData }
    }

    private fun datesToRecalculate(firstDate: LocalDate, endDate: LocalDate): List<LocalDate> {
        val first = maxOf(firstDate, endDate.minusDays(METRICS_RETENTION_DAYS))
        if (first.isAfter(endDate)) return emptyList()
        val dates = mutableListOf<LocalDate>()
        var cursor = first
        while (!cursor.isAfter(endDate)) {
            dates += cursor
            cursor = cursor.plusDays(1)
        }
        return dates
    }

    private companion object {
        const val END_MARGIN_SECONDS = 60L
        const val OVERLAP_SECONDS = 10L * 60L
        const val RETENTION_DAYS = 14L
        const val LOOKBACK_DAYS = 2L
        const val COMPLETE_DAY_MARGIN_DAYS = 2L
        const val METRICS_RETENTION_DAYS = 400L
        const val SECONDS_PER_DAY = 86_400L
    }
}
