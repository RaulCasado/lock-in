package com.raul.lockin.core.data.testing

import com.raul.lockin.core.data.model.LockInConfig
import com.raul.lockin.core.data.repository.ConfigRepository
import com.raul.lockin.core.data.repository.ImportStateStore
import com.raul.lockin.core.data.repository.ModeStateStore
import com.raul.lockin.core.domain.mode.ModeState
import com.raul.lockin.core.domain.time.Clock
import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.LeisureApps
import com.raul.lockin.core.model.config.Preset
import com.raul.lockin.core.model.messages.DefaultMessages
import com.raul.lockin.core.model.messages.Message
import com.raul.lockin.core.model.review.WeeklyReview
import com.raul.lockin.core.platform.apps.AppInfoProvider
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class TestClock(var instant: Instant = Instant.parse("2026-11-14T22:00:00Z"), val zone: ZoneId = ZoneId.of("Europe/Madrid")) : Clock {
    var automatic: Boolean = true
    override fun now(): Instant = instant
    override fun zoneId(): ZoneId = zone
    override fun isAutomatic(): Boolean = automatic

    fun set(value: LocalDateTime) {
        instant = value.atZone(zone).toInstant()
    }

    fun advanceSeconds(seconds: Long) {
        instant = instant.plusSeconds(seconds)
    }
}

class TestModeStateStore(initial: ModeState = ModeState()) : ModeStateStore {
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

class TestConfigRepository(
    initial: LockInConfig = LockInConfig(
        settings = AppSettings(leisurePackages = LeisureApps.defaultPackages),
        messages = DefaultMessages.all,
    ),
) : ConfigRepository {
    private val state = MutableStateFlow(initial)
    override val config: Flow<LockInConfig> = state.asStateFlow()
    override val settings: Flow<AppSettings> = state.map { it.settings }
    override val onboardingDone: Flow<Boolean> = state.map { it.onboardingDone }
    override val corruption: StateFlow<Boolean> = MutableStateFlow(false)
    val current: LockInConfig get() = state.value

    override suspend fun latest(): LockInConfig = state.value

    override suspend fun completeOnboarding(
        preset: Preset,
        apps: List<com.raul.lockin.core.platform.apps.InstalledApp>,
        scrollEnabled: Boolean,
    ) {
        state.update { it.copy(onboardingDone = true, settings = it.settings.copy(preset = preset)) }
    }

    override suspend fun setPreset(preset: Preset) = updateSettings { it.copy(preset = preset) }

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
        state.update { it.copy(weeklyReviews = it.weeklyReviews.filterNot { r -> r.isoWeek == review.isoWeek } + review) }
    }

    override fun dismissCorruption() = Unit
}

class FakeAppInfoProvider(var home: Set<String> = emptySet()) : AppInfoProvider {
    override fun label(packageName: String): String? = null
    override fun homePackages(): Set<String> = home
}

class TestImportStateStore(initial: Instant? = null) : ImportStateStore {
    private val state = MutableStateFlow(initial)
    private val discard = MutableStateFlow<Instant?>(null)
    private val fingerprint = MutableStateFlow<String?>(null)
    override val lastImport: Flow<Instant?> = state.asStateFlow()
    override val discardBefore: Flow<Instant?> = discard.asStateFlow()
    override val metricsFingerprint: Flow<String?> = fingerprint.asStateFlow()
    val value: Instant? get() = state.value
    val discardValue: Instant? get() = discard.value
    val fingerprintValue: String? get() = fingerprint.value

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

fun dateAt(date: LocalDate, hour: Int, minute: Int = 0): Instant = date.atTime(hour, minute).atZone(ZoneId.of("Europe/Madrid")).toInstant()
