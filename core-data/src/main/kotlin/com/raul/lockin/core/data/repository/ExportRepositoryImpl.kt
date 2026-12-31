package com.raul.lockin.core.data.repository

import com.raul.lockin.core.data.datastore.ConfigJson
import com.raul.lockin.core.data.db.dao.CheckInDao
import com.raul.lockin.core.data.db.dao.DailyMetricsDao
import com.raul.lockin.core.data.db.dao.PauseEventDao
import com.raul.lockin.core.data.export.escapeCsv
import com.raul.lockin.core.data.mapper.settingsDtoFrom
import com.raul.lockin.core.data.mapper.toDto
import com.raul.lockin.core.data.mapper.toModel
import com.raul.lockin.core.domain.time.Clock
import com.raul.lockin.core.model.metrics.DailyMetrics
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.encodeToString

@Singleton
class ExportRepositoryImpl @Inject constructor(
    private val dailyMetricsDao: DailyMetricsDao,
    private val checkInDao: CheckInDao,
    private val pauseEventDao: PauseEventDao,
    private val configRepository: ConfigRepository,
    private val clock: Clock,
) : ExportRepository {

    override suspend fun buildCsv(): String {
        val metrics = dailyMetricsDao.getAll().map { it.toModel() }.filter { it.hasObservedData }
        val checkIns = checkInDao.getAll().associate { it.date to it.toModel() }
        val builder = StringBuilder()
        builder.append(CSV_HEADER).append('\n')
        for (day in metrics) {
            val checkIn = checkIns[day.date.toString()]
            val row = listOf(
                day.date.toString(),
                minutes(day.screenTimeSec),
                day.unlocks.toString(),
                minutes(day.leisureSec),
                minutes(day.firstHourSec),
                minutes(day.preSleepLeisureSec),
                day.screenFreeBlocks.toString(),
                day.coverageStart?.let(DateTimeFormatter.ISO_INSTANT::format).orEmpty(),
                day.coverageEnd?.let(DateTimeFormatter.ISO_INSTANT::format).orEmpty(),
                day.appUsage.joinToString(";") { "${it.packageName}:${it.seconds}" },
                checkIn?.screenTimeMin?.toString().orEmpty(),
                checkIn?.unlocks?.toString().orEmpty(),
                checkIn?.leisureMin?.toString().orEmpty(),
                checkIn?.firstHourClean?.toString().orEmpty(),
                checkIn?.nightClean?.toString().orEmpty(),
                checkIn?.screenFreeBlock?.toString().orEmpty(),
                checkIn?.note.orEmpty(),
            )
            builder.append(row.joinToString(",") { escapeCsv(it) }).append('\n')
        }
        val pauses = pauseEventDao.getAll()
        if (pauses.isNotEmpty()) {
            builder.append('\n').append(PAUSE_CSV_HEADER).append('\n')
            for (pause in pauses) {
                val row = listOf(
                    Instant.ofEpochMilli(pause.timestamp).toString(),
                    pause.packageName,
                    pause.surface.orEmpty(),
                    pause.reason,
                    pause.action,
                    pause.durationSec.toString(),
                )
                builder.append(row.joinToString(",") { escapeCsv(it) }).append('\n')
            }
        }
        return builder.toString()
    }

    override suspend fun buildJson(): String {
        val config = configRepository.latest()
        val metrics = dailyMetricsDao.getAll().map { it.toModel() }.filter { it.hasObservedData }
        val checkIns = checkInDao.getAll().map { it.toModel() }
        val pauses = pauseEventDao.getAll().map {
            PauseEventExportDto(
                timestamp = Instant.ofEpochMilli(it.timestamp).toString(),
                packageName = it.packageName,
                surface = it.surface,
                reason = it.reason,
                action = it.action,
                durationSec = it.durationSec,
            )
        }
        val document = ExportDocumentDto(
            generatedAt = clock.now().toString(),
            settings = settingsDtoFrom(config.settings),
            dailyMetrics = metrics.map { it.toExportDto() },
            checkIns = checkIns.map { it.toDto() },
            weeklyReviews = config.weeklyReviews.map { it.toDto() },
            pauseEvents = pauses,
        )
        return ConfigJson.encodeToString(document)
    }

    private fun DailyMetrics.toExportDto(): DailyMetricsExportDto = DailyMetricsExportDto(
        date = date.toString(),
        screenTimeSec = screenTimeSec,
        unlocks = unlocks,
        leisureSec = leisureSec,
        firstHourSec = firstHourSec,
        preSleepLeisureSec = preSleepLeisureSec,
        screenFreeBlocks = screenFreeBlocks,
        coverageStart = coverageStart?.toString(),
        coverageEnd = coverageEnd?.toString(),
        appUsage = appUsage.map { AppUsageExportDto(it.packageName, it.seconds) },
    )

    private fun minutes(seconds: Long): String = String.format(Locale.ROOT, "%.1f", seconds / 60.0)

    private companion object {
        const val CSV_HEADER = "date,screen_time_min,unlocks,leisure_min,first_hour_min," +
            "pre_sleep_leisure_min,screen_free_blocks,coverage_start,coverage_end,top_apps," +
            "checkin_screen_time_min,checkin_unlocks,checkin_leisure_min,checkin_first_hour_clean," +
            "checkin_night_clean,checkin_screen_free_block,checkin_note"
        const val PAUSE_CSV_HEADER = "pause_timestamp,package,surface,reason,action,duration_sec"
    }
}
