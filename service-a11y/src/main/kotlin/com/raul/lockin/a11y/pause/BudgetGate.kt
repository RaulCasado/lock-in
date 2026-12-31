package com.raul.lockin.a11y.pause

import com.raul.lockin.core.data.importer.UsageImporter
import com.raul.lockin.core.data.repository.ImportStateStore
import com.raul.lockin.core.data.repository.MetricsRepository
import com.raul.lockin.core.domain.pause.BudgetState
import com.raul.lockin.core.domain.pause.BudgetTracker
import com.raul.lockin.core.domain.pause.BudgetUsage
import com.raul.lockin.core.domain.time.Clock
import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.platform.log.reportFailure
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.CancellationException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

@Singleton
class BudgetGate @Inject constructor(
    private val metricsRepository: MetricsRepository,
    private val importStateStore: ImportStateStore,
    private val usageImporter: UsageImporter,
    private val budgetTracker: BudgetTracker,
    private val clock: Clock,
) {
    private var lastUsageRefreshAt: Instant? = null

    // Usage only grows within a day, but the import lags and the live part restarts per visit.
    private val exhaustedToday = mutableMapOf<String, SpentBudget>()
    private var leisureExhausted: SpentBudget? = null

    suspend fun state(config: AppConfig, settings: AppSettings, liveStart: Instant?): BudgetState {
        val today = clock.today()
        val dayStart = today.atStartOfDay(clock.zoneId()).toInstant()
        val leisurePackages = settings.leisurePackagesOn(today)
        val packageName = config.packageName
        val sharedBudget = settings.leisureBudgetMinutes?.takeIf { packageName in leisurePackages }
        if (alreadySpent(config, sharedBudget, today, leisurePackages)) return BudgetState.EXHAUSTED
        if (config.dailyBudgetMinutes != null || sharedBudget != null) refreshUsageIfStale()
        val metrics = metricsRepository.getDay(today)
        val imported = metrics?.appSeconds(packageName) ?: 0
        val now = clock.now()
        val lastImport = importStateStore.lastImport.first()
        val usedSeconds = BudgetUsage.reconciledSeconds(imported, liveStart, lastImport, now, dayStart)
        val appState = budgetTracker.evaluate(config, usedSeconds, today, today)
        if (appState == BudgetState.EXHAUSTED) {
            config.dailyBudgetMinutes?.let { exhaustedToday[packageName] = SpentBudget(today, it) }
        }
        if (appState == BudgetState.BLOCKED || appState == BudgetState.EXHAUSTED) return appState
        if (sharedBudget == null) return appState
        // Shared leisure budget: today's time in every leisure app plus the live part of this one.
        val importedLeisure = leisurePackages.sumOf { metrics?.appSeconds(it) ?: 0 }
        val leisureSeconds = BudgetUsage.reconciledSeconds(importedLeisure, liveStart, lastImport, now, dayStart)
        if (leisureSeconds < sharedBudget * SECONDS_PER_MINUTE) return appState
        leisureExhausted = SpentBudget(today, sharedBudget, leisurePackages)
        return BudgetState.EXHAUSTED
    }

    private fun alreadySpent(
        config: AppConfig,
        sharedBudget: Int?,
        today: LocalDate,
        leisurePackages: Set<String>,
    ): Boolean {
        val app = exhaustedToday[config.packageName]
        if (app != null && app.date == today && app.minutes == config.dailyBudgetMinutes) return true
        val leisure = leisureExhausted
        return leisure != null &&
            leisure.date == today &&
            leisure.minutes == sharedBudget &&
            leisure.leisurePackages == leisurePackages
    }

    // The periodic import lags behind earlier visits; retry at most once a minute even if it fails.
    private suspend fun refreshUsageIfStale() {
        val now = clock.now()
        val lastImport = importStateStore.lastImport.first()
        if (lastImport != null && Duration.between(lastImport, now) < USAGE_FRESHNESS) return
        val lastTry = lastUsageRefreshAt
        if (lastTry != null && Duration.between(lastTry, now) < USAGE_REFRESH_RETRY) return
        lastUsageRefreshAt = now
        try {
            usageImporter.import()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (boundary: Exception) {
            reportFailure("BudgetGate", boundary)
        }
    }

    private data class SpentBudget(
        val date: LocalDate,
        val minutes: Int,
        val leisurePackages: Set<String> = emptySet(),
    )

    private companion object {
        const val SECONDS_PER_MINUTE = 60
        val USAGE_FRESHNESS: Duration = Duration.ofMinutes(3)
        val USAGE_REFRESH_RETRY: Duration = Duration.ofMinutes(1)
    }
}
