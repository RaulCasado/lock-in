package com.raul.lockin.core.domain.config

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.Preset
import com.raul.lockin.core.model.config.Strictness
import org.junit.Test

class PresetResolverTest {

    @Test
    fun `strict preset changes strictness pause and default budget`() {
        val apps = listOf(
            AppConfig(packageName = "com.example", label = "Example", pauseSeconds = 10),
        )

        val (settings, updated) = PresetResolver.apply(Preset.STRICT, AppSettings(), apps)

        assertThat(settings.preset).isEqualTo(Preset.STRICT)
        assertThat(settings.strictness).isEqualTo(Strictness.STRICT)
        assertThat(updated.single().pauseSeconds).isEqualTo(20)
        assertThat(updated.single().dailyBudgetMinutes).isNull()
    }

    @Test
    fun `explicit budget zero is never overwritten`() {
        val apps = listOf(
            AppConfig(packageName = "com.example", label = "Example", dailyBudgetMinutes = 0),
        )

        val (_, updated) = PresetResolver.apply(Preset.SOFT, AppSettings(), apps)

        assertThat(updated.single().dailyBudgetMinutes).isEqualTo(0)
        assertThat(updated.single().pauseSeconds).isEqualTo(10)
    }

    @Test
    fun `changing preset replaces the budget the previous one set but keeps a custom one`() {
        val apps = listOf(
            AppConfig(packageName = "preset", label = "Preset", dailyBudgetMinutes = 45),
            AppConfig(packageName = "custom", label = "Custom", dailyBudgetMinutes = 20),
        )
        val (balanced, balancedApps) = PresetResolver.apply(Preset.BALANCED, AppSettings(), apps)

        val (_, strictApps) = PresetResolver.apply(Preset.STRICT, balanced, balancedApps)

        assertThat(strictApps.map { it.dailyBudgetMinutes }).containsExactly(30, 20).inOrder()
    }

    @Test
    fun `soft and balanced map to coherent strictness`() {
        val soft = PresetResolver.apply(Preset.SOFT, AppSettings(), emptyList())
        val balanced = PresetResolver.apply(Preset.BALANCED, AppSettings(), emptyList())

        assertThat(soft.first.strictness).isEqualTo(Strictness.SOFT)
        assertThat(balanced.first.strictness).isEqualTo(Strictness.BALANCED)
    }
}
