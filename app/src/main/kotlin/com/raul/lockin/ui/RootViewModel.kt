package com.raul.lockin.ui

import android.app.UiModeManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.raul.lockin.core.data.repository.ConfigRepository
import com.raul.lockin.core.model.config.Preset
import com.raul.lockin.core.model.config.ThemeMode
import com.raul.lockin.core.platform.apps.InstalledApp
import com.raul.lockin.quiet.QuietSync
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RootUiState(
    val loaded: Boolean = false,
    val onboardingDone: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
)

internal fun ThemeMode.toNightMode(): Int = when (this) {
    ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
    ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
    ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
}

@HiltViewModel
class RootViewModel @Inject constructor(private val configRepository: ConfigRepository, private val quietSync: QuietSync = QuietSync {}) :
    ViewModel() {

    val state: StateFlow<RootUiState> = configRepository.config
        .map { config ->
            RootUiState(
                loaded = true,
                onboardingDone = config.onboardingDone,
                themeMode = config.settings.themeMode,
            )
        }
        .catch { emit(RootUiState(loaded = true)) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = RootUiState(),
        )

    fun onOpen() = quietSync.sync()

    fun completeOnboarding(preset: Preset, apps: List<InstalledApp>, scrollEnabled: Boolean) {
        viewModelScope.launch { configRepository.completeOnboarding(preset, apps, scrollEnabled) }
    }
}
