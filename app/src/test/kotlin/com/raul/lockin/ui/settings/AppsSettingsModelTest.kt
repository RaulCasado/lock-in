package com.raul.lockin.ui.settings

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.R
import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.BlockMode
import org.junit.Test

class AppsSettingsModelTest {

    @Test
    fun `el interruptor de ultimo recurso solo aparece en apps por superficie`() {
        val surface = AppConfig("com.instagram.android", "Instagram", blockMode = BlockMode.SURFACE)
        val whole = AppConfig("com.example", "Example", blockMode = BlockMode.WHOLE_APP)

        assertThat(surface.fallbackTitleRes()).isEqualTo(R.string.settings_app_fallback)
        assertThat(whole.fallbackTitleRes()).isNull()
    }

    @Test
    fun `escribir 90 no confirma hasta confirmar y el campo vacio no cambia nada`() {
        val nothing = BudgetDraft()

        assertThat(nothing.confirm()).isNull()
        assertThat(nothing.edit("9").edit("90").confirm()).isEqualTo(90)
        assertThat(BudgetDraft("90", edited = false).confirm()).isNull()
        assertThat(BudgetDraft("90", edited = true).edit("").confirm()).isNull()
    }
}
