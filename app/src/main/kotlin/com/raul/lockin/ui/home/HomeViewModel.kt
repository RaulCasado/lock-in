package com.raul.lockin.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.raul.lockin.a11y.pause.PauseSink
import com.raul.lockin.core.data.model.appConfigFor
import com.raul.lockin.core.data.repository.ConfigRepository
import com.raul.lockin.core.data.repository.ModeStateStore
import com.raul.lockin.core.data.repository.ScrollStateStore
import com.raul.lockin.core.domain.mode.active
import com.raul.lockin.core.domain.mode.closedByMode
import com.raul.lockin.core.domain.scroll.ScrollApps
import com.raul.lockin.core.domain.scroll.ScrollStatus
import com.raul.lockin.core.domain.scroll.status
import com.raul.lockin.core.domain.time.Clock
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.HomeApps
import com.raul.lockin.core.model.config.isPauseActive
import com.raul.lockin.core.platform.apps.InstalledApp
import com.raul.lockin.core.platform.apps.InstalledAppsSource
import com.raul.lockin.core.platform.locale.LocaleProvider
import com.raul.lockin.ui.common.matchesAppQuery
import com.raul.lockin.ui.common.normalizeForSearch
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class HomeUiState(
    val time: String = "",
    val date: String = "",
    val homeApps: List<InstalledApp> = emptyList(),
    val results: List<InstalledApp> = emptyList(),
    val query: String = "",
    val allApps: Boolean = false,
    val openPackage: String? = null,
    val swipeLeft: String? = null,
    val swipeRight: String? = null,
    val scrollHint: Boolean = false,
    val scrollClosedUntil: String? = null,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val configRepository: ConfigRepository,
    private val installedAppsSource: InstalledAppsSource,
    private val scrollStateStore: ScrollStateStore,
    private val pauseSink: PauseSink,
    private val clock: Clock,
    private val localeProvider: LocaleProvider,
    private val modeStateStore: ModeStateStore,
) : ViewModel() {
    private val mutableState = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = mutableState
    private var installed: List<InstalledApp> = emptyList()
    private var homePackages: List<String> = emptyList()
    private var closed = false
    private var scrollClosedUntil: Instant? = null
    private var modeActive = false
    private var leisureToday: Set<String> = emptySet()
    private var searchJob: Job? = null

    init {
        refresh()
    }

    fun onResume() = viewModelScope.launch {
        pauseSink.onForegroundLost()
        load()
    }

    fun refresh() = viewModelScope.launch { load() }

    fun setQuery(value: String) {
        val previous = mutableState.value.query.trim().length
        searchJob?.cancel()
        reload { it.copy(query = value) }
        if (!mutableState.value.allApps || value.trim().length <= previous || value.trim().length < 3) return
        searchJob = viewModelScope.launch {
            delay(SEARCH_OPEN_DELAY_MS)
            val state = mutableState.value
            val query = normalizeForSearch(state.query.trim())
            val exact = state.results.filter { normalizeForSearch(it.label) == query }
            val target = when {
                exact.size == 1 -> exact.single()
                exact.isEmpty() -> state.results.singleOrNull()
                else -> null
            } ?: return@launch
            val config = appConfigFor(configRepository.latest(), target.packageName)
            if (config != null && isPauseActive(config)) return@launch
            mutableState.value = mutableState.value.copy(openPackage = target.packageName)
        }
    }

    fun openAllApps() = reload { it.copy(allApps = true) }

    private fun reload(transform: (HomeUiState) -> HomeUiState) {
        mutableState.value = transform(mutableState.value).copy(openPackage = null)
        viewModelScope.launch {
            val settings = configRepository.latest().settings
            markClosed(settings)
            publish()
        }
    }

    fun closeAllApps() {
        searchJob?.cancel()
        mutableState.value = mutableState.value.copy(allApps = false, query = "", results = emptyList(), openPackage = null)
        refresh()
    }

    private suspend fun load() {
        installed = installedAppsSource.all()
        val settings = configRepository.latest().settings
        homePackages = settings.homePackages
        mutableState.value = mutableState.value.copy(swipeLeft = settings.swipeLeft, swipeRight = settings.swipeRight)
        markClosed(settings)
        publish()
    }

    private suspend fun markClosed(settings: AppSettings) {
        val now = clock.now()
        val scrollStatus = scrollStateStore.read().status(now, clock, settings.scroll)
        modeActive = modeStateStore.readMode().active(now) != null
        leisureToday = settings.leisurePackagesOn(clock.today())
        closed = scrollStatus !is ScrollStatus.Open || modeActive
        scrollClosedUntil = (scrollStatus as? ScrollStatus.Closed)?.until?.takeUnless { modeActive }
    }

    private fun publish() {
        val now = clock.now().atZone(clock.zoneId())
        val locale = localeProvider.current()
        val datePattern = if (locale.language == "es") "EEEE, d 'de' MMMM" else "EEEE, d MMMM"
        mutableState.value = mutableState.value.copy(
            time = now.format(DateTimeFormatter.ofPattern("HH:mm", locale)),
            date = now.format(DateTimeFormatter.ofPattern(datePattern, locale)),
            homeApps = homePackages.distinct().filterNot { ScrollApps.isWhole(it) }
                .mapNotNull { name -> installed.firstOrNull { it.packageName == name } }.take(HomeApps.MAX_APPS),
            results = if (mutableState.value.allApps) installed.filter { showsInAllApps(it, mutableState.value.query) } else emptyList(),
            scrollHint = mutableState.value.allApps && scrollHint(mutableState.value.query),
            scrollClosedUntil = scrollClosedUntil?.takeIf { mutableState.value.allApps && searchesScrollApp(mutableState.value.query) }
                ?.atZone(clock.zoneId())?.format(DateTimeFormatter.ofPattern("HH:mm", locale)),
        )
    }

    private fun showsInAllApps(app: InstalledApp, query: String) = matchesAppQuery(app.label, query) &&
        (!closedWhole(app) || (!closed && normalizeForSearch(app.label) == normalizeForSearch(query.trim())))

    private fun closedWhole(app: InstalledApp) =
        if (modeActive) closedByMode(app.packageName, null, leisureToday) else ScrollApps.isWhole(app.packageName)

    private fun scrollHint(query: String): Boolean {
        val normalized = normalizeForSearch(query.trim())
        if (closed || normalized.length < 3) return false
        return installed.any {
            closedWhole(it) &&
                matchesAppQuery(it.label, query) &&
                normalizeForSearch(it.label) != normalized
        }
    }

    private fun searchesScrollApp(query: String): Boolean {
        val normalized = normalizeForSearch(query.trim())
        return installed.any {
            closedWhole(it) &&
                matchesAppQuery(it.label, query) &&
                (normalized.length >= 3 || normalizeForSearch(it.label) == normalized)
        }
    }
}

private const val SEARCH_OPEN_DELAY_MS = 300L
