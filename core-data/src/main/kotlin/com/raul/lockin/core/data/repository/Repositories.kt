package com.raul.lockin.core.data.repository

import com.raul.lockin.core.data.model.LockInConfig
import com.raul.lockin.core.domain.checkin.CheckInValidation
import com.raul.lockin.core.model.checkin.CheckIn
import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.Preset
import com.raul.lockin.core.model.messages.Message
import com.raul.lockin.core.model.metrics.DailyMetrics
import com.raul.lockin.core.model.review.WeeklyReview
import com.raul.lockin.core.platform.apps.InstalledApp
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map

data class WantedConfig(
    val active: LockInConfig,
    val config: LockInConfig,
    val startsAt: Instant?,
)

interface ConfigRepository {
    val config: Flow<LockInConfig>
    val wanted: Flow<WantedConfig> get() = config.map { WantedConfig(it, it, null) }
    val settings: Flow<AppSettings>
    val onboardingDone: Flow<Boolean>
    val corruption: StateFlow<Boolean>

    suspend fun latest(): LockInConfig
    suspend fun completeOnboarding(preset: Preset, apps: List<InstalledApp> = emptyList(), scrollEnabled: Boolean = false)
    suspend fun setPreset(preset: Preset)
    suspend fun updateSettings(transform: (AppSettings) -> AppSettings)
    suspend fun updateAppConfigs(transform: (List<AppConfig>) -> List<AppConfig>)
    suspend fun updateMessages(transform: (List<Message>) -> List<Message>)
    suspend fun saveWeeklyReview(review: WeeklyReview)
    fun dismissCorruption()
}

interface ImportStateStore {
    val lastImport: Flow<Instant?>
    val discardBefore: Flow<Instant?>
    val metricsFingerprint: Flow<String?>
    suspend fun setLastImport(instant: Instant)
    suspend fun setMetricsFingerprint(value: String)

    suspend fun markReset(instant: Instant)
}

interface MetricsRepository {
    fun observeDay(date: LocalDate): Flow<DailyMetrics?>
    fun observeRange(start: LocalDate, end: LocalDate): Flow<List<DailyMetrics>>
    fun observeFirstObservedBefore(date: LocalDate, limit: Int): Flow<List<DailyMetrics>>
    suspend fun getDay(date: LocalDate): DailyMetrics?
}

interface CheckInRepository {
    fun observe(date: LocalDate): Flow<CheckIn?>
    suspend fun upsert(checkIn: CheckIn): CheckInValidation
}

interface ExportRepository {
    suspend fun buildCsv(): String
    suspend fun buildJson(): String
}

interface DataMaintenanceRepository {
    suspend fun deleteMeasurements()
}
