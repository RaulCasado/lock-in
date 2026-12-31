package com.raul.lockin.ui.settings

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.raul.lockin.R
import com.raul.lockin.a11y.rules.SurfaceRulesSource
import com.raul.lockin.core.data.model.LockInConfig
import com.raul.lockin.core.data.model.appConfigFor
import com.raul.lockin.core.data.repository.ConfigRepository
import com.raul.lockin.core.domain.config.PresetResolver
import com.raul.lockin.core.domain.scroll.ScrollApps
import com.raul.lockin.core.domain.time.Clock
import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.BlockMode
import com.raul.lockin.core.model.config.DefaultApps
import com.raul.lockin.core.model.config.HomeApps
import com.raul.lockin.core.model.config.isPauseActive
import com.raul.lockin.core.model.rules.SurfaceType
import com.raul.lockin.core.platform.apps.InstalledApp
import com.raul.lockin.core.platform.apps.InstalledAppsSource
import com.raul.lockin.ui.common.matchesAppQuery
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AppPickerState(
    val active: List<InstalledApp> = emptyList(),
    val available: List<InstalledApp> = emptyList(),
    val activeCount: Int = 0,
    val details: Map<String, AppConfig> = emptyMap(),
    val surfaces: Map<String, List<SurfaceType>> = emptyMap(),
    val leisure: Set<String> = emptySet(),
    val pending: PendingTiming? = null,
    val homeApps: List<InstalledApp> = emptyList(),
    val homeSelected: List<String> = emptyList(),
    val gestureApps: List<InstalledApp> = emptyList(),
    val swipeLeft: String? = null,
    val swipeRight: String? = null,
    val swipeApps: List<InstalledApp> = emptyList(),
) {
    fun swipe(side: HomeSwipe): String? = if (side == HomeSwipe.LEFT) swipeLeft else swipeRight
}

enum class HomeSwipe(@param:StringRes val titleRes: Int) {
    LEFT(R.string.settings_swipe_left),
    RIGHT(R.string.settings_swipe_right),
}

internal fun canUseHomeGesture(config: LockInConfig, packageName: String): Boolean =
    !ScrollApps.isWhole(packageName) && appConfigFor(config, packageName)?.let(::isPauseActive) != true

@HiltViewModel
class AppPickerViewModel @Inject constructor(
    private val configRepository: ConfigRepository,
    private val installedAppsSource: InstalledAppsSource,
    private val surfaceRulesSource: SurfaceRulesSource,
    private val clock: Clock,
) : ViewModel() {

    private val installedApps = MutableStateFlow(emptyList<InstalledApp>() to emptyList<InstalledApp>())
    private val surfacesByPackage = MutableStateFlow<Map<String, List<SurfaceType>>>(emptyMap())
    private val pickerQuery = MutableStateFlow("")
    private val retainedPackages = MutableStateFlow<Set<String>>(emptySet())

    val state: StateFlow<AppPickerState> = combine(
        configRepository.wanted,
        installedApps,
        pickerQuery,
        surfacesByPackage,
        retainedPackages,
    ) { wanted, installedPair, query, surfaces, retained ->
        val (installed, allInstalled) = installedPair
        val (activeConfig, config, startsAt) = wanted
        val configured = config.appConfigs.ifEmpty { DefaultApps.all }
        val active = configured.filter { it.enabled }.map { InstalledApp(it.packageName, it.label) }
        val activePackages = active.mapTo(HashSet()) { it.packageName }
        val installedPackages = installed.mapTo(HashSet()) { it.packageName }
        val uninstalledDisabled = configured
            .filter { !it.enabled && it.packageName in retained && it.packageName !in installedPackages }
            .map { InstalledApp(it.packageName, it.label) }
        val available = installed.filter { it.packageName !in activePackages } + uninstalledDisabled
        val pending = startsAt?.takeIf {
            config.appConfigs != activeConfig.appConfigs || config.settings.leisurePackages != activeConfig.settings.leisurePackages ||
                config.settings.leisureChanges != activeConfig.settings.leisureChanges
        }?.let { pendingTiming(it, clock) }
        AppPickerState(
            active = active.filter { matchesAppQuery(it.label, query) },
            available = available.filter { matchesAppQuery(it.label, query) },
            activeCount = active.size,
            details = configured.associateBy { it.packageName },
            surfaces = surfaces,
            leisure = config.settings.leisurePackagesOn(clock.today()),
            pending = pending,
            homeApps = allInstalled.filterNot { ScrollApps.isWhole(it.packageName) }
                .filter { matchesAppQuery(it.label, query) },
            homeSelected = config.settings.homePackages.filter { pkg -> allInstalled.any { it.packageName == pkg } }.distinct(),
            gestureApps = allInstalled.filter { canUseHomeGesture(activeConfig, it.packageName) && matchesAppQuery(it.label, query) },
            swipeLeft = config.settings.swipeLeft,
            swipeRight = config.settings.swipeRight,
            swipeApps = allInstalled.filter { it.packageName == config.settings.swipeLeft || it.packageName == config.settings.swipeRight },
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AppPickerState())

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            installedApps.value = installedAppsSource.launchable() to installedAppsSource.all()
            surfacesByPackage.value = surfaceRulesSource.all().associate { rules ->
                rules.packageName to rules.surfaces.map { it.type }
            }
        }
    }

    fun setAppPickerQuery(query: String) {
        pickerQuery.value = query
    }

    fun setAppEnabled(packageName: String, enabled: Boolean) {
        if (!enabled) retainedPackages.update { it + packageName }
        viewModelScope.launch {
            val added = newAppConfig(packageName)
            updateApps { apps ->
                when {
                    apps.any { it.packageName == packageName } ->
                        apps.map { if (it.packageName == packageName) it.copy(enabled = enabled) else it }

                    enabled -> apps + added

                    else -> apps
                }
            }
        }
    }

    fun setAppPause(packageName: String, enabled: Boolean) = updateApp(packageName) { it.copy(pauseEnabled = enabled) }

    fun setAppLeisure(packageName: String, counts: Boolean) {
        viewModelScope.launch {
            configRepository.updateSettings { it.withLeisure(packageName, counts, clock.today()) }
        }
    }

    fun setHomeApp(pkg: String, selected: Boolean) {
        if (ScrollApps.isWhole(pkg) || (selected && state.value.homeSelected.size >= HomeApps.MAX_APPS)) return
        viewModelScope.launch {
            configRepository.updateSettings { s ->
                s.copy(homePackages = (if (selected) s.homePackages + pkg else s.homePackages - pkg).distinct())
            }
        }
    }

    fun setSwipe(side: HomeSwipe, value: String?) {
        viewModelScope.launch {
            val config = configRepository.latest()
            if (value != null && value != HomeApps.CAMERA && !canUseHomeGesture(config, value)) return@launch
            configRepository.updateSettings { s ->
                if (side == HomeSwipe.LEFT) s.copy(swipeLeft = value) else s.copy(swipeRight = value)
            }
        }
    }

    fun setAppBudget(packageName: String, minutes: Int?) =
        updateApp(packageName) { it.copy(dailyBudgetMinutes = minutes?.coerceAtLeast(0)) }

    fun setAppFallback(packageName: String, enabled: Boolean) = updateApp(packageName) { it.copy(fallbackBlockWholeApp = enabled) }

    fun toggleSurface(packageName: String, surface: SurfaceType) {
        updateApp(packageName) { app ->
            val disabled = if (surface in app.disabledSurfaces) {
                app.disabledSurfaces - surface
            } else {
                app.disabledSurfaces + surface
            }
            app.copy(disabledSurfaces = disabled)
        }
    }

    private fun updateApp(packageName: String, transform: (AppConfig) -> AppConfig) {
        viewModelScope.launch {
            updateApps { apps -> apps.map { if (it.packageName == packageName) transform(it) else it } }
        }
    }

    private suspend fun updateApps(transform: (List<AppConfig>) -> List<AppConfig>) =
        configRepository.updateAppConfigs { transform(it.ifEmpty { DefaultApps.all }) }

    private suspend fun newAppConfig(packageName: String): AppConfig {
        val installed = installedApps.value.first.ifEmpty {
            installedAppsSource.launchable().also { installedApps.value = it to installedApps.value.second }
        }
        val label = installed.firstOrNull { it.packageName == packageName }?.label
            ?: DefaultApps.forPackage(packageName)?.label
            ?: packageName
        val behavior = PresetResolver.behavior(configRepository.latest().settings.preset)
        return AppConfig(
            packageName = packageName,
            label = label,
            blockMode = BlockMode.WHOLE_APP,
            fallbackBlockWholeApp = true,
            pauseSeconds = behavior.pauseSeconds,
            dailyBudgetMinutes = behavior.recommendedBudgetMinutes,
        )
    }
}
