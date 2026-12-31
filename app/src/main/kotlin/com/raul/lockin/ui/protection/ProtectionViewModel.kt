package com.raul.lockin.ui.protection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.raul.lockin.core.domain.time.Clock
import com.raul.lockin.core.model.protection.AccessibilityState
import com.raul.lockin.core.model.protection.ExitCause
import com.raul.lockin.core.platform.coroutines.IoDispatcher
import com.raul.lockin.core.platform.locale.LocaleProvider
import com.raul.lockin.core.platform.protection.AccessibilityHeartbeat
import com.raul.lockin.core.platform.protection.AccessibilityProbe
import com.raul.lockin.core.platform.protection.AccessibilityRestarter
import com.raul.lockin.core.platform.protection.ProcessExitReader
import com.raul.lockin.monitor.AccessibilityGuardian
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class RepairState { IDLE, REPAIRING, FAILED }

/**
 * What the banner on every main screen needs. [accessibility] is null while checking; nothing is
 * shown until the probe has answered, and RUNNING shows nothing at all.
 */
data class ProtectionUiState(
    val accessibility: AccessibilityState? = null,
    val lastExitCause: ExitCause? = null,
    val lastExitLabel: String? = null,
    val canRepair: Boolean = false,
    val repair: RepairState = RepairState.IDLE,
) {
    val broken: Boolean get() = accessibility != null && accessibility != AccessibilityState.RUNNING
}

@HiltViewModel
class ProtectionViewModel @Inject constructor(
    private val probe: AccessibilityProbe,
    private val restarter: AccessibilityRestarter,
    private val exits: ProcessExitReader,
    private val guardian: AccessibilityGuardian,
    heartbeat: AccessibilityHeartbeat,
    private val clock: Clock,
    private val localeProvider: LocaleProvider,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val mutableState = MutableStateFlow(ProtectionUiState())
    val state: StateFlow<ProtectionUiState> = mutableState.asStateFlow()
    private var refreshing: Job? = null

    init {
        viewModelScope.launch { heartbeat.connected.drop(1).collect { refresh() } }
    }

    fun refresh() {
        // An older check that answers late must not overwrite a newer one.
        refreshing?.cancel()
        refreshing = viewModelScope.launch {
            val accessibility = withContext(ioDispatcher) { probe.state() }
            val exit = if (accessibility == AccessibilityState.STOPPED) withContext(ioDispatcher) { exits.lastExit() } else null
            val canRepair = withContext(ioDispatcher) { restarter.canRestart() }
            val formatter = DateTimeFormatter.ofPattern("d MMM, HH:mm", localeProvider.current())
            mutableState.update {
                it.copy(
                    accessibility = accessibility,
                    lastExitCause = exit?.cause,
                    lastExitLabel = exit?.at?.atZone(clock.zoneId())?.format(formatter),
                    canRepair = canRepair,
                    repair = if (accessibility == AccessibilityState.RUNNING) RepairState.IDLE else it.repair,
                )
            }
        }
    }

    /** "Reactivar ahora": the same toggle the guardian uses, then waits for Android to bind it. */
    fun repair() {
        if (mutableState.value.repair == RepairState.REPAIRING) return
        mutableState.update { it.copy(repair = RepairState.REPAIRING) }
        viewModelScope.launch {
            val running = withContext(ioDispatcher) {
                guardian.repairNow() && waitUntilRunning()
            }
            mutableState.update { it.copy(repair = if (running) RepairState.IDLE else RepairState.FAILED) }
            refresh()
        }
    }

    private suspend fun waitUntilRunning(): Boolean {
        repeat(BIND_CHECKS) {
            if (probe.state() == AccessibilityState.RUNNING) return true
            delay(BIND_CHECK_MS)
        }
        return probe.state() == AccessibilityState.RUNNING
    }

    private companion object {
        const val BIND_CHECKS = 12
        const val BIND_CHECK_MS = 500L
    }
}
