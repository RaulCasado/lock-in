package com.raul.lockin.testing

import android.accessibilityservice.AccessibilityService
import com.raul.lockin.a11y.foreground.ForegroundApp
import com.raul.lockin.a11y.pause.PauseSink
import com.raul.lockin.core.data.importer.ImportResult
import com.raul.lockin.core.data.importer.UsageImporter
import com.raul.lockin.core.data.model.LockInConfig
import com.raul.lockin.core.data.repository.CheckInRepository
import com.raul.lockin.core.data.repository.ConfigRepository
import com.raul.lockin.core.data.repository.DataMaintenanceRepository
import com.raul.lockin.core.data.repository.ExportRepository
import com.raul.lockin.core.data.repository.ImportStateStore
import com.raul.lockin.core.data.repository.MetricsRepository
import com.raul.lockin.core.data.repository.ModeStateStore
import com.raul.lockin.core.data.repository.PauseEventRepository
import com.raul.lockin.core.data.repository.ScrollStateStore
import com.raul.lockin.core.data.repository.WantedConfig
import com.raul.lockin.core.domain.checkin.CheckInValidation
import com.raul.lockin.core.domain.checkin.CheckInValidator
import com.raul.lockin.core.domain.config.PresetResolver
import com.raul.lockin.core.domain.mode.ModeState
import com.raul.lockin.core.domain.scroll.ScrollState
import com.raul.lockin.core.domain.time.Clock
import com.raul.lockin.core.model.checkin.CheckIn
import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.DefaultApps
import com.raul.lockin.core.model.config.LeisureApps
import com.raul.lockin.core.model.config.Preset
import com.raul.lockin.core.model.config.ScrollClosure
import com.raul.lockin.core.model.messages.DefaultMessages
import com.raul.lockin.core.model.messages.Message
import com.raul.lockin.core.model.metrics.DailyMetrics
import com.raul.lockin.core.model.pause.PauseEvent
import com.raul.lockin.core.model.review.WeeklyReview
import com.raul.lockin.core.platform.apps.AppInfoProvider
import com.raul.lockin.core.platform.apps.InstalledApp
import com.raul.lockin.core.platform.apps.InstalledAppsSource
import com.raul.lockin.core.platform.export.FileExporter
import com.raul.lockin.core.platform.locale.LocaleProvider
import com.raul.lockin.core.platform.setup.SetupChecker
import com.raul.lockin.core.platform.setup.SetupSnapshot
import com.raul.lockin.core.platform.setup.UsageAccessStatus
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakeConfigRepository(
    initial: LockInConfig = LockInConfig(
        settings = AppSettings(leisurePackages = LeisureApps.defaultPackages, scroll = ScrollClosure(enabled = true)),
        messages = DefaultMessages.all,
    ),
) : ConfigRepository {
    private val state = MutableStateFlow(initial)
    private val forcedWanted = MutableStateFlow<WantedConfig?>(null)
    override val config: Flow<LockInConfig> = state.asStateFlow()
    override val wanted: Flow<WantedConfig> = combine(state, forcedWanted) { active, pending ->
        pending ?: WantedConfig(active, active, null)
    }
    override val settings: Flow<AppSettings> = state.map { it.settings }
    override val onboardingDone: Flow<Boolean> = state.map { it.onboardingDone }
    override val corruption: StateFlow<Boolean> = MutableStateFlow(false)
    val current: LockInConfig get() = state.value

    fun setWanted(desired: LockInConfig, startsAt: Instant) {
        forcedWanted.value = WantedConfig(state.value, desired, startsAt)
    }

    fun clearWanted() {
        forcedWanted.value = null
    }

    override suspend fun latest(): LockInConfig = state.value

    override suspend fun completeOnboarding(preset: Preset, apps: List<InstalledApp>, scrollEnabled: Boolean) {
        state.update {
            it.copy(
                onboardingDone = true,
                settings = it.settings.copy(
                    preset = preset,
                    leisurePackages = apps.map { app -> app.packageName },
                    scroll = it.settings.scroll.copy(enabled = scrollEnabled),
                ),
                appConfigs = it.appConfigs.map { config ->
                    if (config.packageName in apps.map { app -> app.packageName }) {
                        config.copy(enabled = true, pauseEnabled = true)
                    } else {
                        config.copy(enabled = false)
                    }
                },
            )
        }
    }

    override suspend fun setPreset(preset: Preset) {
        state.update {
            val (settings, apps) = PresetResolver.apply(preset, it.settings, DefaultApps.withCatalogue(it.appConfigs))
            it.copy(settings = settings, appConfigs = apps)
        }
    }

    override suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        state.update { it.copy(settings = transform(it.settings)) }
    }

    override suspend fun updateAppConfigs(transform: (List<AppConfig>) -> List<AppConfig>) {
        state.update { it.copy(appConfigs = transform(it.appConfigs)) }
    }

    override suspend fun updateMessages(transform: (List<Message>) -> List<Message>) {
        state.update { it.copy(messages = transform(it.messages)) }
    }

    override suspend fun saveWeeklyReview(review: WeeklyReview) {
        state.update {
            it.copy(weeklyReviews = it.weeklyReviews.filterNot { saved -> saved.isoWeek == review.isoWeek } + review)
        }
    }

    override fun dismissCorruption() = Unit
}

class FakeMetricsRepository(initial: Map<LocalDate, DailyMetrics> = emptyMap()) : MetricsRepository {
    private val days = MutableStateFlow(initial)
    val values: Map<LocalDate, DailyMetrics> get() = days.value

    fun set(date: LocalDate, metrics: DailyMetrics) {
        days.update { it + (date to metrics) }
    }

    override fun observeDay(date: LocalDate): Flow<DailyMetrics?> = days.map { it[date] }

    override fun observeRange(start: LocalDate, end: LocalDate): Flow<List<DailyMetrics>> = days.map { map ->
        map.values.filter { !it.date.isBefore(start) && !it.date.isAfter(end) }.sortedBy { it.date }
    }

    override fun observeFirstObservedBefore(date: LocalDate, limit: Int): Flow<List<DailyMetrics>> = days.map { map ->
        map.values.filter { it.date.isBefore(date) && it.hasObservedData }.sortedBy { it.date }.take(limit)
    }

    suspend fun clear() {
        days.value = emptyMap()
    }

    override suspend fun getDay(date: LocalDate): DailyMetrics? = days.value[date]
}

class FakeCheckInRepository(private val clock: Clock, private val validator: CheckInValidator = CheckInValidator()) : CheckInRepository {
    private val checkIns = MutableStateFlow<Map<LocalDate, CheckIn>>(emptyMap())
    val values: Map<LocalDate, CheckIn> get() = checkIns.value

    override fun observe(date: LocalDate): Flow<CheckIn?> = checkIns.map { it[date] }

    override suspend fun upsert(checkIn: CheckIn): CheckInValidation {
        val validation = validator.validate(checkIn, clock.today())
        if (validation is CheckInValidation.Valid) checkIns.update { it + (checkIn.date to checkIn) }
        return validation
    }
}

class FakeImportStateStore(initial: Instant? = null) : ImportStateStore {
    private val state = MutableStateFlow(initial)
    private val discard = MutableStateFlow<Instant?>(null)
    private val fingerprint = MutableStateFlow<String?>(null)
    override val lastImport: Flow<Instant?> = state.asStateFlow()
    override val discardBefore: Flow<Instant?> = discard.asStateFlow()
    override val metricsFingerprint: Flow<String?> = fingerprint.asStateFlow()
    val value: Instant? get() = state.value

    override suspend fun setLastImport(instant: Instant) {
        state.value = instant
    }

    override suspend fun setMetricsFingerprint(value: String) {
        fingerprint.value = value
    }

    override suspend fun markReset(instant: Instant) {
        state.value = instant
        discard.value = instant
    }
}

class FakeSetupChecker(
    var snapshot: SetupSnapshot = SetupSnapshot(
        usageAccess = UsageAccessStatus.GRANTED,
        hasRecentUsageData = true,
        notificationsGranted = true,
        accessibility = com.raul.lockin.core.model.protection.AccessibilityState.DISABLED,
        batteryUnrestricted = false,
    ),
) : SetupChecker {
    override fun check(): SetupSnapshot = snapshot
}

class FakeUsageImporter : UsageImporter {
    var result: ImportResult = ImportResult.Success(0, 0, 0, Instant.EPOCH, Instant.EPOCH)
    var calls: Int = 0
    override suspend fun import(): ImportResult {
        calls += 1
        return result
    }
}

class FakeExportRepository(var csv: String = "date,screen_time_min\n", var json: String = "{}") : ExportRepository {
    override suspend fun buildCsv(): String = csv
    override suspend fun buildJson(): String = json
}

class FakeFileExporter : FileExporter {
    data class Written(
        val uri: String,
        val mimeType: String,
        val text: String,
    )
    val writes = mutableListOf<Written>()
    var success: Boolean = true

    override suspend fun writeText(uri: String, mimeType: String, text: String): Boolean {
        writes += Written(uri, mimeType, text)
        return success
    }
}

class FakeDataMaintenanceRepository : DataMaintenanceRepository {
    var deletes: Int = 0
    override suspend fun deleteMeasurements() {
        deletes += 1
    }
}

class FakeAppInfoProvider(private val labels: Map<String, String> = emptyMap()) : AppInfoProvider {
    override fun label(packageName: String): String? = labels[packageName]
    override fun homePackages(): Set<String> = emptySet()
}

class FakeInstalledAppsSource(var apps: List<InstalledApp> = emptyList(), var allApps: List<InstalledApp> = apps) : InstalledAppsSource {
    override suspend fun all(): List<InstalledApp> = allApps

    override suspend fun launchable(): List<InstalledApp> = apps
}

class FakeScrollStateStore(var state: ScrollState = ScrollState()) : ScrollStateStore {
    override suspend fun read(): ScrollState = state

    override suspend fun save(state: ScrollState) {
        this.state = state
    }
}

class FakeModeStateStore(initial: ModeState = ModeState()) : ModeStateStore {
    private val flow = MutableStateFlow(initial)
    var value: ModeState
        get() = flow.value
        set(state) {
            flow.value = state
        }

    override val mode: Flow<ModeState> get() = flow

    override suspend fun readMode(): ModeState = flow.value

    override suspend fun updateMode(transform: (ModeState) -> ModeState) {
        flow.value = transform(flow.value)
    }
}

class FakePauseSink : PauseSink {
    var foregroundLost = 0

    override fun start(scope: CoroutineScope) = Unit

    override fun stop() = Unit

    override suspend fun onForeground(service: AccessibilityService, app: ForegroundApp) = Unit

    override suspend fun onForegroundLost() {
        foregroundLost++
    }

    override suspend fun onScreenOff() = Unit

    override suspend fun onUserPresent() = Unit
}

class FakeLocaleProvider(private var locale: Locale = Locale.forLanguageTag("es-ES")) : LocaleProvider {
    override fun current(): Locale = locale
    fun set(value: Locale) {
        locale = value
    }
}

class FakePauseEventRepository(initial: List<PauseEvent> = emptyList()) : PauseEventRepository {
    private val state = MutableStateFlow(initial)

    override suspend fun record(event: PauseEvent) {
        state.value = state.value + event
    }

    override fun observeSince(from: Instant): Flow<List<PauseEvent>> = state.map { list ->
        list.filter { !it.timestamp.isBefore(from) }
    }
}
