package com.raul.lockin.ui.today

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.R
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "es")
class GoalsCopyTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `los textos de metas son los acordados`() {
        assertThat(context.getString(R.string.goal_none)).isEqualTo("Sin meta")
        assertThat(context.getString(R.string.goal_nothing)).isEqualTo("Nada")
        assertThat(context.getString(R.string.goal_blocks_option, 2)).isEqualTo("2 al día")
        assertThat(context.getString(R.string.goal_max_label)).isEqualTo("Como mucho")
        assertThat(context.getString(R.string.goal_min_label)).isEqualTo("Al menos")
        assertThat(context.getString(R.string.goal_average, "2 h")).isEqualTo("Tu media de los últimos 7 días: 2 h")
        assertThat(context.getString(R.string.goal_counted_first_hour)).isEqualTo("Cuánto dura desde que desbloqueas")
        assertThat(context.getString(R.string.goal_counted_pre_sleep)).isEqualTo("Cuánto rato antes de dormirte")
        assertThat(context.getString(R.string.goal_counted_block)).isEqualTo("Cuánto dura un bloque")
        assertThat(context.getString(R.string.goal_done)).isEqualTo("Listo")
        assertThat(context.getString(R.string.today_metric_change)).isEqualTo("Tocar para cambiar")
    }

    @Test
    fun `la fila de metas y su nota usan los textos acordados`() {
        assertThat(context.getString(R.string.settings_goals)).isEqualTo("Metas")
        assertThat(context.getString(R.string.settings_goals_none)).isEqualTo("Ninguna")
        assertThat(context.resources.getQuantityString(R.plurals.settings_goals_count, 1, 1)).isEqualTo("1 puesta")
        assertThat(context.resources.getQuantityString(R.plurals.settings_goals_count, 2, 2)).isEqualTo("2 puestas")
        assertThat(context.getString(R.string.settings_goals_note)).isEqualTo("Solo se muestran en Hoy. No bloquean nada.")
    }

    @Test
    fun `el registro usa la duracion elegida`() {
        assertThat(context.getString(R.string.checkin_block, "30 min")).isEqualTo("¿Bloque sin pantalla de 30 min?")
        assertThat(context.getString(R.string.checkin_block, "1 h")).isEqualTo("¿Bloque sin pantalla de 1 h?")
    }
}
