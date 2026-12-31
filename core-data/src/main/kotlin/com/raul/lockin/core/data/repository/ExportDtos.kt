package com.raul.lockin.core.data.repository

import com.raul.lockin.core.data.datastore.CheckInDto
import com.raul.lockin.core.data.datastore.SettingsDto
import com.raul.lockin.core.data.datastore.WeeklyReviewDto
import kotlinx.serialization.Serializable

@Serializable
internal data class PauseEventExportDto(
    val timestamp: String,
    val packageName: String,
    val surface: String?,
    val reason: String,
    val action: String,
    val durationSec: Int,
)

@Serializable
internal data class ExportDocumentDto(
    val version: Int = 1,
    val generatedAt: String,
    val settings: SettingsDto,
    val dailyMetrics: List<DailyMetricsExportDto>,
    val checkIns: List<CheckInDto>,
    val weeklyReviews: List<WeeklyReviewDto>,
    val pauseEvents: List<PauseEventExportDto> = emptyList(),
)

@Serializable
internal data class DailyMetricsExportDto(
    val date: String,
    val screenTimeSec: Long,
    val unlocks: Int,
    val leisureSec: Long,
    val firstHourSec: Long,
    val preSleepLeisureSec: Long,
    val screenFreeBlocks: Int,
    val coverageStart: String?,
    val coverageEnd: String?,
    val appUsage: List<AppUsageExportDto>,
)

@Serializable
internal data class AppUsageExportDto(val packageName: String, val seconds: Long)
