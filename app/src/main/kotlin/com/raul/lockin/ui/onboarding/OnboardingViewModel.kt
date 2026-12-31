package com.raul.lockin.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.raul.lockin.core.model.config.DefaultApps
import com.raul.lockin.core.platform.apps.InstalledApp
import com.raul.lockin.core.platform.apps.InstalledAppsSource
import dagger.hilt.android.lifecycle.HiltViewModel
import java.text.Collator
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class OnboardingViewModel @Inject constructor(private val installedAppsSource: InstalledAppsSource) : ViewModel() {
    private val mutableApps = MutableStateFlow(emptyList<InstalledApp>())
    val apps: StateFlow<List<InstalledApp>> = mutableApps.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val installed = installedAppsSource.launchable().associateBy { it.packageName }
            val defaults = DefaultApps.all.mapNotNull { installed[it.packageName] }
            val collator = Collator.getInstance()
            val rest = installed.values.filter { app -> DefaultApps.all.none { it.packageName == app.packageName } }
                .sortedWith { first, second -> collator.compare(first.label, second.label) }
            mutableApps.value = defaults + rest
        }
    }
}
