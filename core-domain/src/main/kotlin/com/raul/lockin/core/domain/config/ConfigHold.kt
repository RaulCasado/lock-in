package com.raul.lockin.core.domain.config

import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.ScrollClosure
import java.time.LocalDate

fun hold(from: AppSettings, to: AppSettings, today: LocalDate): AppSettings {
    val base = to.copy(
        preset = maxOf(to.preset, from.preset),
        strictness = maxOf(to.strictness, from.strictness),
        scroll = holdScroll(from.scroll, to.scroll),
        leisureBudgetMinutes = holdLimit(from.leisureBudgetMinutes, to.leisureBudgetMinutes),
        leisurePackages = from.leisurePackages,
        leisureChanges = from.leisureChanges,
    )
    return (to.leisurePackagesOn(today) - from.leisurePackagesOn(today))
        .fold(base) { settings, packageName -> settings.withLeisure(packageName, true, today) }
}

fun hold(from: List<AppConfig>, to: List<AppConfig>): List<AppConfig> {
    val before = from.associateBy { it.packageName }
    return to.map { app ->
        val old = before[app.packageName] ?: return@map app
        app.copy(
            enabled = app.enabled || old.enabled,
            pauseEnabled = app.pauseEnabled || old.pauseEnabled,
            pauseSeconds = maxOf(app.pauseSeconds, old.pauseSeconds),
            dailyBudgetMinutes = holdLimit(old.dailyBudgetMinutes, app.dailyBudgetMinutes),
            fallbackBlockWholeApp = app.fallbackBlockWholeApp || old.fallbackBlockWholeApp,
            disabledSurfaces = app.disabledSurfaces.filter { it in old.disabledSurfaces },
        )
    } + from.filterNot { old -> to.any { it.packageName == old.packageName } }
}

fun alignLeisure(active: AppSettings, wanted: AppSettings, today: LocalDate): AppSettings {
    val activeOn = active.leisurePackagesOn(today)
    val wantedOn = wanted.leisurePackagesOn(today)
    val base = wanted.copy(leisurePackages = active.leisurePackages, leisureChanges = active.leisureChanges)
    val removed = (activeOn - wantedOn).fold(base) { settings, packageName -> settings.withLeisure(packageName, false, today) }
    return (wantedOn - activeOn).fold(removed) { settings, packageName -> settings.withLeisure(packageName, true, today) }
}

private fun holdLimit(from: Int?, to: Int?): Int? = if (to == null || (from != null && to > from)) from else to

private fun holdScroll(from: ScrollClosure, to: ScrollClosure): ScrollClosure {
    if (!from.enabled) return to
    val opens = maxOf(from.opensHour, to.opensHour)
    val closes = minOf(from.closesHour, to.closesHour)
    val crossed = closes <= opens
    return ScrollClosure(
        enabled = true,
        minutes = minOf(from.minutes, to.minutes),
        closedMinutes = maxOf(from.closedMinutes, to.closedMinutes),
        timesPerDay = holdLimit(from.timesPerDay, to.timesPerDay),
        opensHour = if (crossed) from.opensHour else opens,
        closesHour = if (crossed) from.closesHour else closes,
    )
}
