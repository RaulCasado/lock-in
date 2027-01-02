package com.raul.lockin.ui.settings

import android.database.sqlite.SQLiteException
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.raul.lockin.R
import com.raul.lockin.core.data.importer.ImportStatusStore
import com.raul.lockin.core.data.repository.ConfigRepository
import com.raul.lockin.core.data.repository.DataMaintenanceRepository
import com.raul.lockin.core.data.repository.ExportRepository
import com.raul.lockin.core.data.repository.ImportStateStore
import com.raul.lockin.core.domain.time.Clock
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.Preset
import com.raul.lockin.core.model.config.ScrollClosure
import com.raul.lockin.core.model.config.ThemeMode
import com.raul.lockin.core.model.plan.DailyGoals
import com.raul.lockin.core.platform.coroutines.IoDispatcher
import com.raul.lockin.core.platform.export.FileExporter
import com.raul.lockin.core.platform.locale.LocaleProvider
import com.raul.lockin.core.platform.log.reportFailure
import com.raul.lockin.core.platform.protection.AccessibilityHeartbeat
import com.raul.lockin.core.platform.setup.SetupChecker
import com.raul.lockin.core.platform.setup.SetupSnapshot
import com.raul.lockin.work.ReminderScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val MINUTES_PER_HOUR = 60

internal enum class SettingsSection(@param:StringRes val titleRes: Int, val fullScreen: Boolean) {
    APPS(R.string.settings_apps_title, true),
    HOME_APPS(R.string.settings_home_apps_title, true),
    LEISURE(R.string.settings_leisure_budget, false),
    SCROLL(R.string.settings_scroll, false),
    GOALS(R.string.settings_goals, true),
    HOURS(R.string.settings_hours_title, false),
    MESSAGES(R.string.settings_messages_title, true),
    INTENSITY(R.string.settings_preset, false),
    REMINDERS(R.string.settings_reminders_title, false),
    THEME(R.string.settings_theme_title, false),
    LANGUAGE(R.string.settings_language_title, false),
    DATA(R.string.settings_data_title, true),
    PERMISSIONS(R.string.settings_permissions_title, true),
}

data class SettingsUiState(
    val themeMode: ThemeMode,
    val setup: SetupSnapshot?,
    val lastImportLabel: String?,
    val corruption: Boolean,
    val exportFileName: String,
    val deleting: Boolean = false,
    val importError: Boolean = false,
    val preset: Preset = Preset.BALANCED,
    val settings: AppSettings = AppSettings(),
    val leisureBudgetMinutes: Int? = null,
    val scroll: ScrollClosure = ScrollClosure(),
    val goals: DailyGoals = DailyGoals(),
    val presetPending: Boolean = false,
    val leisurePending: Boolean = false,
    val scrollPending: Boolean = false,
    val pending: PendingTiming? = null,
)

enum class SettingsEvent(@param:StringRes val messageRes: Int) {
    ExportSuccess(R.string.settings_export_success),
    ExportError(R.string.settings_export_error),
    DataDeleted(R.string.settings_delete_done),
    DataDeleteError(R.string.settings_delete_error),
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val configRepository: ConfigRepository,
    private val setupChecker: SetupChecker,
    heartbeat: AccessibilityHeartbeat,
    private val importStateStore: ImportStateStore,
    private val importStatusStore: ImportStatusStore,
    private val exportRepository: ExportRepository,
    private val fileExporter: FileExporter,
    private val maintenanceRepository: DataMaintenanceRepository,
    private val clock: Clock,
    private val localeProvider: LocaleProvider,
    private val reminderScheduler: ReminderScheduler,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val setup = MutableStateFlow<SetupSnapshot?>(null)
    private val locale = MutableStateFlow(localeProvider.current())
    private val deleting = MutableStateFlow(false)
    private val mutableEvents = MutableSharedFlow<SettingsEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<SettingsEvent> = mutableEvents.asSharedFlow()

    private val baseState = combine(
        configRepository.wanted,
        setup,
        importStateStore.lastImport.combine(locale) { at, locale ->
            at?.atZone(clock.zoneId())?.format(DateTimeFormatter.ofPattern("d MMM HH:mm", locale))
        },
        configRepository.corruption,
        deleting,
    ) { wanted, snapshot, lastImport, corruption, isDeleting ->
        val (active, config, startsAt) = wanted
        SettingsUiState(
            themeMode = config.settings.themeMode,
            setup = snapshot,
            lastImportLabel = lastImport,
            corruption = corruption,
            exportFileName = "lockin-export-${clock.today()}",
            deleting = isDeleting,
            preset = config.settings.preset,
            presetPending = startsAt != null && active.settings.preset != config.settings.preset,
            settings = config.settings,
            leisureBudgetMinutes = config.settings.leisureBudgetMinutes,
            scroll = config.settings.scroll,
            goals = config.settings.goals,
            leisurePending = startsAt != null && active.settings.leisureBudgetMinutes != config.settings.leisureBudgetMinutes,
            scrollPending = startsAt != null && active.settings.scroll != config.settings.scroll,
            pending = startsAt?.let { pendingTiming(it, clock) },
        )
    }

    val state: StateFlow<SettingsUiState> = combine(
        baseState,
        importStatusStore.failure,
    ) { current, failure ->
        current.copy(importError = failure != null)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        SettingsUiState(
            themeMode = ThemeMode.SYSTEM,
            setup = null,
            lastImportLabel = null,
            corruption = false,
            exportFileName = "lockin-export-${clock.today()}",
        ),
    )

    init {
        viewModelScope.launch { heartbeat.connected.drop(1).collect { refresh() } }
    }

    fun refresh() {
        locale.value = localeProvider.current()
        viewModelScope.launch { setup.value = withContext(ioDispatcher) { setupChecker.check() } }
    }

    fun setTheme(mode: ThemeMode) = updateSettings { it.copy(themeMode = mode) }

    fun setPreset(preset: Preset) {
        viewModelScope.launch { configRepository.setPreset(preset) }
    }

    fun updateReminder(weekly: Boolean, transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            configRepository.updateSettings(transform)
            reminderScheduler.reschedule(configRepository.latest().settings, weekly)
        }
    }

    fun setLeisureBudget(minutes: Int?) = updateSettings { it.copy(leisureBudgetMinutes = minutes) }

    fun updateScroll(transform: (ScrollClosure) -> ScrollClosure) = updateSettings { it.copy(scroll = transform(it.scroll)) }

    fun exportCsv(uri: String) = export(uri, "text/csv") { exportRepository.buildCsv() }

    fun exportJson(uri: String) = export(uri, "application/json") { exportRepository.buildJson() }

    fun deleteMeasurements() {
        viewModelScope.launch {
            deleting.value = true
            try {
                maintenanceRepository.deleteMeasurements()
                importStatusStore.clear()
                mutableEvents.emit(SettingsEvent.DataDeleted)
            } catch (expected: SQLiteException) {
                reportFailure("SettingsViewModel", expected)
                mutableEvents.emit(SettingsEvent.DataDeleteError)
            } catch (expected: IOException) {
                reportFailure("SettingsViewModel", expected)
                mutableEvents.emit(SettingsEvent.DataDeleteError)
            } finally {
                deleting.value = false
            }
        }
    }

    fun dismissCorruption() = configRepository.dismissCorruption()

    internal fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { configRepository.updateSettings(transform) }
    }

    private fun export(uri: String, mimeType: String, content: suspend () -> String) {
        viewModelScope.launch {
            val ok = exportOrFalse {
                val text = withContext(ioDispatcher) { content() }
                fileExporter.writeText(uri, mimeType, text)
            }
            mutableEvents.emit(if (ok) SettingsEvent.ExportSuccess else SettingsEvent.ExportError)
        }
    }

    private suspend fun exportOrFalse(block: suspend () -> Boolean): Boolean = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (boundary: Exception) {
        reportFailure("SettingsViewModel", boundary)
        false
    }
}
