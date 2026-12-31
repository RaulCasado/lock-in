package com.raul.lockin.core.data.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.raul.lockin.core.data.mapper.defaultEnvelope
import com.raul.lockin.core.data.mapper.migrated
import com.raul.lockin.core.data.mapper.settingsDtoFrom
import com.raul.lockin.core.data.mapper.toDto
import com.raul.lockin.core.data.mapper.toModel
import com.raul.lockin.core.data.mapper.toModelOrNull
import com.raul.lockin.core.data.model.LockInConfig
import com.raul.lockin.core.data.repository.ConfigRepository
import com.raul.lockin.core.data.repository.ImportStateStore
import com.raul.lockin.core.data.repository.WantedConfig
import com.raul.lockin.core.domain.config.PresetResolver
import com.raul.lockin.core.domain.config.alignLeisure
import com.raul.lockin.core.domain.config.hold
import com.raul.lockin.core.domain.time.Clock
import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.BlockMode
import com.raul.lockin.core.model.config.DefaultApps
import com.raul.lockin.core.model.config.LeisureApps
import com.raul.lockin.core.model.config.Preset
import com.raul.lockin.core.model.config.ScrollClosure
import com.raul.lockin.core.model.messages.Message
import com.raul.lockin.core.model.review.WeeklyReview
import com.raul.lockin.core.platform.apps.InstalledApp
import com.raul.lockin.core.platform.log.reportFailure
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

internal object StoreKeys {
    val CONFIG_JSON = stringPreferencesKey("config_json")
    val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
    val ONBOARDING_PRESET = stringPreferencesKey("onboarding_preset")
    val LAST_IMPORT = longPreferencesKey("last_import_ts")
    val DISCARD_BEFORE = longPreferencesKey("discard_before_ts")
    val METRICS_FINGERPRINT = stringPreferencesKey("metrics_fingerprint")
    val GRAYSCALE_PREVIOUS = stringPreferencesKey("grayscale_previous")
    val CALIBRATION_LOG = stringPreferencesKey("calibration_log_json")
    val WANTED_JSON = stringPreferencesKey("wanted_config_json")
    val WANTED_AT = longPreferencesKey("wanted_at")
}

@Singleton
class StoreHealth @Inject constructor() {
    private val mutableCorruption = MutableStateFlow(false)
    val corruption: StateFlow<Boolean> = mutableCorruption.asStateFlow()

    fun reportCorruption() {
        mutableCorruption.value = true
    }

    fun dismiss() {
        mutableCorruption.value = false
    }
}

/** Stores the whole config as one versioned JSON document so each write is atomic. */
@Singleton
class ConfigDataStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val health: StoreHealth,
    private val clock: Clock,
) : ConfigRepository,
    ImportStateStore {
    private val mutex = Mutex()

    @OptIn(ExperimentalCoroutinesApi::class)
    override val wanted: Flow<WantedConfig> = dataStore.data.transformLatest { preferences ->
        val pending = wantedIn(preferences)
        val active = decode(preferences)
        if (pending == null) {
            emit(WantedConfig(active, active, null))
            return@transformLatest
        }
        while (true) {
            if (clock.isAutomatic() && clock.now().toEpochMilli() >= pending.second) {
                editLocked { activateDue(it) }
            } else {
                emit(WantedConfig(active, pending.first.toModel(active.onboardingDone), Instant.ofEpochMilli(pending.second)))
            }
            delay(WANTED_POLL_MS)
        }
    }
    override val config: Flow<LockInConfig> = wanted.map { it.active }.distinctUntilChanged()

    override val settings: Flow<AppSettings> = config.map { it.settings }.distinctUntilChanged()
    override val onboardingDone: Flow<Boolean> = config.map { it.onboardingDone }.distinctUntilChanged()
    override val corruption: StateFlow<Boolean> = health.corruption

    override val lastImport: Flow<Instant?> = dataStore.data
        .map { preferences -> preferences[StoreKeys.LAST_IMPORT]?.let(Instant::ofEpochMilli) }
        .distinctUntilChanged()

    override val discardBefore: Flow<Instant?> = dataStore.data
        .map { preferences -> preferences[StoreKeys.DISCARD_BEFORE]?.let(Instant::ofEpochMilli) }
        .distinctUntilChanged()

    override val metricsFingerprint: Flow<String?> = dataStore.data
        .map { preferences -> preferences[StoreKeys.METRICS_FINGERPRINT] }
        .distinctUntilChanged()

    val grayscalePrevious: Flow<GrayscalePreviousDto?> = dataStore.data
        .map { preferences -> preferences[StoreKeys.GRAYSCALE_PREVIOUS]?.let(::decodeGrayscale) }
        .distinctUntilChanged()

    override suspend fun latest(): LockInConfig = config.first()

    override suspend fun completeOnboarding(preset: Preset, apps: List<InstalledApp>, scrollEnabled: Boolean) {
        editLocked { preferences ->
            preferences[StoreKeys.ONBOARDING_DONE] = true
            preferences[StoreKeys.ONBOARDING_PRESET] = preset.name
            clearWanted(preferences)
            val current = decodeEnvelope(preferences)
            val selected = apps.associate { it.packageName to it.label }
            val base = current.settings.toModel().copy(
                scroll = current.settings.toModel().scroll.copy(enabled = scrollEnabled),
                leisurePackages = selected.keys.toList(),
                leisureChanges = emptyList(),
            )
            val existing = DefaultApps.withCatalogue(current.apps.mapNotNull { it.toModelOrNull() })
            val added = selected.filterKeys { pkg -> existing.none { it.packageName == pkg } }.map { (pkg, label) ->
                AppConfig(pkg, label, blockMode = BlockMode.WHOLE_APP)
            }
            val (settings, configured) = PresetResolver.apply(preset, base, existing + added, fillUnlimited = true)
            val finalApps = configured.map { app ->
                if (app.packageName in selected) {
                    app.copy(
                        label = selected.getValue(app.packageName),
                        enabled = true,
                        pauseEnabled = true,
                        fallbackBlockWholeApp = true,
                    )
                } else {
                    app.copy(enabled = false)
                }
            }
            val envelope = current.copy(
                version = CONFIG_VERSION,
                settings = settingsDtoFrom(settings),
                apps = finalApps.map { it.toDto() },
            )
            preferences[StoreKeys.CONFIG_JSON] = ConfigJson.encodeToString(envelope)
        }
    }

    override suspend fun setPreset(preset: Preset) = editLocked { preferences ->
        writeChange(preferences) { presetEnvelope(it, preset) }
    }

    private fun presetEnvelope(current: ConfigEnvelopeDto, preset: Preset, fillUnlimited: Boolean = false): ConfigEnvelopeDto {
        val (settings, apps) = PresetResolver.apply(
            preset = preset,
            settings = current.settings.toModel(),
            apps = DefaultApps.withCatalogue(current.apps.mapNotNull { it.toModelOrNull() }),
            fillUnlimited = fillUnlimited,
        )
        return current.copy(
            version = CONFIG_VERSION,
            settings = settingsDtoFrom(settings),
            apps = apps.map { it.toDto() },
        )
    }

    override suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        update { envelope ->
            envelope.copy(settings = settingsDtoFrom(transform(envelope.settings.toModel())))
        }
    }

    override suspend fun updateAppConfigs(transform: (List<AppConfig>) -> List<AppConfig>) {
        update { envelope -> envelope.copy(apps = transform(envelope.toModel().appConfigs).map { it.toDto() }) }
    }

    override suspend fun updateMessages(transform: (List<Message>) -> List<Message>) {
        update { envelope -> envelope.copy(messages = transform(envelope.toModel().messages).map { it.toDto() }) }
    }

    override suspend fun saveWeeklyReview(review: WeeklyReview) {
        update { envelope ->
            envelope.copy(
                weeklyReviews = envelope.weeklyReviews.filterNot { it.isoWeek == review.isoWeek } +
                    review.toDto(),
            )
        }
    }

    override suspend fun setLastImport(instant: Instant) {
        editLocked { preferences -> preferences[StoreKeys.LAST_IMPORT] = instant.toEpochMilli() }
    }

    override suspend fun setMetricsFingerprint(value: String) {
        editLocked { preferences -> preferences[StoreKeys.METRICS_FINGERPRINT] = value }
    }

    override suspend fun markReset(instant: Instant) {
        editLocked { preferences ->
            val millis = instant.toEpochMilli()
            preferences[StoreKeys.LAST_IMPORT] = millis
            preferences[StoreKeys.DISCARD_BEFORE] = millis
            preferences[StoreKeys.CONFIG_JSON] = ConfigJson.encodeToString(
                decodeEnvelope(preferences).copy(weeklyReviews = emptyList()),
            )
            wantedIn(preferences)?.let { (desired, _) ->
                preferences[StoreKeys.WANTED_JSON] =
                    ConfigJson.encodeToString(desired.copy(weeklyReviews = emptyList()))
            }
        }
    }

    suspend fun saveGrayscalePrevious(enabled: Boolean, mode: Int, owned: Boolean = true) {
        editLocked { preferences ->
            preferences[StoreKeys.GRAYSCALE_PREVIOUS] =
                ConfigJson.encodeToString(GrayscalePreviousDto(enabled = enabled, mode = mode, owned = owned))
        }
    }

    suspend fun clearGrayscalePrevious() {
        editLocked { preferences -> preferences.remove(StoreKeys.GRAYSCALE_PREVIOUS) }
    }

    override fun dismissCorruption() {
        health.dismiss()
    }

    private suspend fun update(transform: (ConfigEnvelopeDto) -> ConfigEnvelopeDto) {
        editLocked { preferences -> writeChange(preferences, transform) }
    }

    private fun writeChange(preferences: MutablePreferences, transform: (ConfigEnvelopeDto) -> ConfigEnvelopeDto) {
        activateDue(preferences)
        val activeEnvelope = decodeEnvelope(preferences)
        val previous = wantedIn(preferences)?.first
        val active = activeEnvelope.toModel()
        val today = clock.today()
        val raw = transform(previous ?: activeEnvelope).copy(version = CONFIG_VERSION).toModel()
        val desired = raw.copy(settings = alignLeisure(active.settings, raw.settings, today))
        val held = holdConfig(active, desired)
        preferences[StoreKeys.CONFIG_JSON] = ConfigJson.encodeToString(held.toDto())
        if (held == desired) return clearWanted(preferences)
        val old = previous?.toModel()?.let { it.copy(settings = alignLeisure(active.settings, it.settings, today)) }
        val due = clock.now().plusSeconds(HOLD_SECONDS).toEpochMilli()
        val deadline = if (old == null || holdConfig(old, desired) != desired) due else preferences[StoreKeys.WANTED_AT] ?: due
        preferences[StoreKeys.WANTED_JSON] = ConfigJson.encodeToString(desired.toDto())
        preferences[StoreKeys.WANTED_AT] = deadline
    }

    private fun activateDue(preferences: MutablePreferences) {
        val pending = wantedIn(preferences) ?: return
        if (!clock.isAutomatic() || clock.now().toEpochMilli() < pending.second) return
        val active = decodeEnvelope(preferences).settings.toModel()
        val aligned = alignLeisure(active, pending.first.settings.toModel(), clock.today())
        val envelope = pending.first.copy(version = CONFIG_VERSION, settings = settingsDtoFrom(aligned))
        preferences[StoreKeys.CONFIG_JSON] = ConfigJson.encodeToString(envelope)
        clearWanted(preferences)
    }

    private fun clearWanted(preferences: MutablePreferences) {
        preferences.remove(StoreKeys.WANTED_JSON)
        preferences.remove(StoreKeys.WANTED_AT)
    }

    private fun wantedIn(preferences: Preferences): Pair<ConfigEnvelopeDto, Long>? {
        val raw = preferences[StoreKeys.WANTED_JSON] ?: return null
        val at = preferences[StoreKeys.WANTED_AT] ?: return null
        val envelope = runCatching { decodeStored(raw) }
            .onFailure { reportFailure("ConfigDataStore", it) }.getOrNull() ?: return null
        return (envelope to at).takeIf { envelope.version <= CONFIG_VERSION }
    }

    private fun decodeStored(raw: String): ConfigEnvelopeDto {
        val envelope = ConfigJson.decodeFromString<ConfigEnvelopeDto>(raw)
        return if (envelope.version > CONFIG_VERSION) envelope else envelope.migrated()
    }

    private fun holdConfig(from: LockInConfig, to: LockInConfig): LockInConfig = to.copy(
        settings = hold(from.settings, to.settings, clock.today()),
        appConfigs = hold(from.appConfigs, to.appConfigs),
    )

    private suspend fun editLocked(transform: (MutablePreferences) -> Unit) {
        mutex.withLock {
            dataStore.edit { preferences ->
                transform(preferences)
                preferences.remove(StoreKeys.CALIBRATION_LOG)
            }
        }
    }

    private companion object {
        const val HOLD_SECONDS = 24 * 60 * 60L
        const val WANTED_POLL_MS = 2_000L
    }

    private fun decode(preferences: Preferences): LockInConfig {
        val onboardingDone = preferences[StoreKeys.ONBOARDING_DONE] ?: false
        val envelope = decodeEnvelope(preferences)
        return envelope.toModel(onboardingDone)
    }

    private fun decodeEnvelope(preferences: Preferences): ConfigEnvelopeDto {
        val raw = preferences[StoreKeys.CONFIG_JSON] ?: return defaultFor(preferences)
        return try {
            val envelope = decodeStored(raw)
            if (envelope.version > CONFIG_VERSION) {
                health.reportCorruption()
                defaultFor(preferences)
            } else {
                envelope
            }
        } catch (expected: SerializationException) {
            reportFailure("ConfigDataStore", expected)
            health.reportCorruption()
            defaultFor(preferences)
        } catch (expected: IllegalArgumentException) {
            reportFailure("ConfigDataStore", expected)
            health.reportCorruption()
            defaultFor(preferences)
        }
    }

    private fun defaultFor(preferences: Preferences): ConfigEnvelopeDto {
        val presetName = preferences[StoreKeys.ONBOARDING_PRESET]
        val preset = presetName?.let { name -> Preset.entries.firstOrNull { it.name == name } } ?: Preset.BALANCED
        val done = preferences[StoreKeys.ONBOARDING_DONE] ?: false
        val settings = if (done) {
            AppSettings(
                preset = preset,
                scroll = ScrollClosure(enabled = true),
                leisurePackages = LeisureApps.defaultPackages,
            )
        } else {
            AppSettings(preset = preset)
        }
        return defaultEnvelope().copy(settings = settingsDtoFrom(settings))
    }

    private fun decodeGrayscale(raw: String): GrayscalePreviousDto? = try {
        ConfigJson.decodeFromString<GrayscalePreviousDto>(raw)
    } catch (expected: SerializationException) {
        reportFailure("ConfigDataStore", expected)
        null
    }
}
