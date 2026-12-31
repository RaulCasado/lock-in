package com.raul.lockin.core.domain.config

import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.Preset
import com.raul.lockin.core.model.config.Strictness

data class PresetBehavior(
    val strictness: Strictness,
    val pauseSeconds: Int,
    val recommendedBudgetMinutes: Int,
)

object PresetResolver {

    fun behavior(preset: Preset): PresetBehavior = when (preset) {
        Preset.SOFT -> PresetBehavior(Strictness.SOFT, pauseSeconds = 10, recommendedBudgetMinutes = 60)
        Preset.BALANCED -> PresetBehavior(Strictness.BALANCED, pauseSeconds = 10, recommendedBudgetMinutes = 45)
        Preset.STRICT -> PresetBehavior(Strictness.STRICT, pauseSeconds = 20, recommendedBudgetMinutes = 30)
    }

    fun apply(
        preset: Preset,
        settings: AppSettings,
        apps: List<AppConfig>,
        fillUnlimited: Boolean = false,
    ): Pair<AppSettings, List<AppConfig>> {
        val behavior = behavior(preset)
        val previousBudget = behavior(settings.preset).recommendedBudgetMinutes
        val updatedSettings = settings.copy(preset = preset, strictness = behavior.strictness)
        val updatedApps = apps.map { app ->
            app.copy(
                pauseSeconds = behavior.pauseSeconds,
                dailyBudgetMinutes = when (app.dailyBudgetMinutes) {
                    null -> behavior.recommendedBudgetMinutes.takeIf { fillUnlimited }
                    previousBudget -> behavior.recommendedBudgetMinutes
                    else -> app.dailyBudgetMinutes
                },
            )
        }
        return updatedSettings to updatedApps
    }
}
