package com.raul.lockin.ui.today

import com.raul.lockin.core.domain.mode.ActiveMode
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.metrics.DailyMetrics
import com.raul.lockin.core.model.plan.DailyGoals
import com.raul.lockin.core.platform.setup.SetupSnapshot
import java.time.LocalDate
import java.time.LocalTime

data class TodayUiState(
    val goals: DailyGoals,
    val leisureBudgetMinutes: Int? = null,
    val hasLeisure: Boolean = true,
    val settings: AppSettings = AppSettings(),
    val weekMetrics: List<DailyMetrics> = emptyList(),
    val metrics: MetricsUi,
    val checkIn: CheckInDraft?,
    val checkInPrefill: CheckInDraft,
    val lastSyncLabel: String?,
    val todayLabel: String,
    val topApps: List<AppUsageUi> = emptyList(),
    val importError: Boolean = false,
    val mode: ActiveMode? = null,
    val modeQuestion: Boolean = false,
    val modeRemainingSec: Long? = null,
    val modeSince: LocalTime? = null,
    val exitRemaining: Int? = null,
    val setup: SetupSnapshot? = null,
    val soundAppLabels: List<String> = emptyList(),
) {
    sealed interface MetricsUi {
        data object Loading : MetricsUi
        data object PermissionMissing : MetricsUi
        data object NoData : MetricsUi

        data class Data(
            val screenTimeSec: Long,
            val unlocks: Int,
            val leisureSec: Long,
            val firstHourSec: Long,
            val preSleepLeisureSec: Long,
            val screenFreeBlocks: Int,
        ) : MetricsUi
    }
}

internal const val MAX_TOP_APPS = 3

data class AppUsageUi(val label: String, val minutes: Int)

data class CheckInDraft(
    val date: LocalDate,
    val screenTimeMin: Int,
    val unlocks: Int,
    val leisureMin: Int,
    val firstHourClean: Boolean,
    val nightClean: Boolean,
    val screenFreeBlock: Boolean,
    val note: String = "",
)

sealed interface TodayEvent {
    data object CheckInSaved : TodayEvent
    data object CheckInInvalid : TodayEvent
}
