package com.raul.lockin.ui.today

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.plan.DailyGoals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "es")
class TodayMetricTextTest {

    private val resources = ApplicationProvider.getApplicationContext<Context>().resources

    @Test
    fun `dentro de la meta no muestra texto de estado`() {
        val row = metricRow(
            metric = MetricKind.SCREEN,
            data = data(screenTimeSec = 7_200),
            goals = DailyGoals(screenMinutesMax = 240),
        )

        assertThat(row.value).isEqualTo("2 h")
        assertThat(row.target).isEqualTo("de 4 h")
        assertThat(row.status).isNull()
    }

    @Test
    fun `pasarse 50 minutos muestra 50 min de mas`() {
        val row = metricRow(
            metric = MetricKind.SCREEN,
            data = data(screenTimeSec = 17_400),
            goals = DailyGoals(screenMinutesMax = 240),
        )

        assertThat(row.value).isEqualTo("4 h 50 min")
        assertThat(row.target).isEqualTo("de 4 h")
        assertThat(row.status).isEqualTo("50 min de más")
    }

    @Test
    fun `mismo valor y misma meta nunca dicen de mas`() {
        val row = metricRow(
            metric = MetricKind.SCREEN,
            data = data(screenTimeSec = 16_200),
            goals = DailyGoals(screenMinutesMax = 270),
        )

        assertThat(row.value).isEqualTo("4 h 30 min")
        assertThat(row.target).isEqualTo("de 4 h 30 min")
        assertThat(row.status).isNull()
        assertThat(row.calc.excess).isEqualTo(0.0)
    }

    @Test
    fun `sin meta muestra el valor y sin meta sin barra ni de mas`() {
        val row = metricRow(
            metric = MetricKind.SCREEN,
            data = data(screenTimeSec = 18_000),
            goals = DailyGoals(),
        )

        assertThat(row.value).isEqualTo("5 h")
        assertThat(row.target).isEqualTo("Sin meta")
        assertThat(row.status).isNull()
        assertThat(row.hasGoal).isFalse()
        assertThat(row.calc.progress).isEqualTo(0f)
    }

    @Test
    fun `sin meta y sin datos no inventa valor ni barra`() {
        val row = metricRow(metric = MetricKind.UNLOCKS, data = null, goals = DailyGoals())

        assertThat(row.value).isNull()
        assertThat(row.target).isEqualTo("Sin meta")
        assertThat(row.status).isNull()
        assertThat(row.hasGoal).isFalse()
    }

    @Test
    fun `el ocio sin limite sigue mostrando sin limite`() {
        val row = metricRow(
            metric = MetricKind.LEISURE,
            data = data(leisureSec = 18_000),
            goals = DailyGoals(),
            leisureBudget = null,
        )

        assertThat(row.value).isEqualTo("5 h")
        assertThat(row.target).isEqualTo("Sin límite")
        assertThat(row.status).isNull()
        assertThat(row.hasGoal).isFalse()
    }

    @Test
    fun `el ocio con limite escribe la meta como el valor`() {
        val row = metricRow(
            metric = MetricKind.LEISURE,
            data = data(leisureSec = 3_600),
            goals = DailyGoals(),
            leisureBudget = 240,
        )

        assertThat(row.value).isEqualTo("1 h")
        assertThat(row.target).isEqualTo("de 4 h")
        assertThat(row.status).isNull()
        assertThat(row.hasGoal).isTrue()
    }

    @Test
    fun `una meta de cero se escribe meta nada y un valor cero se escribe 0 min`() {
        val row = metricRow(
            metric = MetricKind.PRE_SLEEP,
            data = data(preSleepLeisureSec = 0),
            goals = DailyGoals(preSleepMinutesMax = 0),
        )

        assertThat(row.value).isEqualTo("0 min")
        assertThat(row.target).isEqualTo("Meta: nada")
        assertThat(row.status).isNull()
        assertThat(row.hasGoal).isTrue()
    }

    @Test
    fun `primera hora y antes de dormir usan minutos enteros en valor y meta`() {
        val first = metricRow(
            metric = MetricKind.FIRST_HOUR,
            data = data(firstHourSec = 330),
            goals = DailyGoals(firstHourMinutesMax = 5),
        )
        val sleep = metricRow(
            metric = MetricKind.PRE_SLEEP,
            data = data(preSleepLeisureSec = 330),
            goals = DailyGoals(preSleepMinutesMax = 15),
        )

        assertThat(first.value).isEqualTo("5 min")
        assertThat(first.target).isEqualTo("de 5 min")
        assertThat(sleep.value).isEqualTo("5 min")
        assertThat(sleep.target).isEqualTo("de 15 min")
    }

    @Test
    fun `los bloques son al dia y sin meta no tienen barra`() {
        val withGoal = metricRow(
            metric = MetricKind.BLOCKS,
            data = data(screenFreeBlocks = 1),
            goals = DailyGoals(blocksMin = 2),
        )
        val noGoal = metricRow(
            metric = MetricKind.BLOCKS,
            data = data(screenFreeBlocks = 1),
            goals = DailyGoals(),
        )

        assertThat(withGoal.value).isEqualTo("1 bloque")
        assertThat(withGoal.target).isEqualTo("Meta: 2 al día")
        assertThat(noGoal.target).isEqualTo("Sin meta")
        assertThat(noGoal.hasGoal).isFalse()
        assertThat(noGoal.status).isNull()
    }

    @Test
    fun `los desbloqueos con y sin meta leen su numero`() {
        val withGoal = metricRow(
            metric = MetricKind.UNLOCKS,
            data = data(unlocks = 70),
            goals = DailyGoals(unlocksMax = 60),
        )

        assertThat(withGoal.value).isEqualTo("70")
        assertThat(withGoal.target).isEqualTo("de 60")
        assertThat(withGoal.status).isEqualTo("10 de más")
    }

    @Test
    fun `sin datos las seis filas llevan su meta y ningun valor`() {
        val rows = resources.metricRows(
            data = null,
            goals = DailyGoals(240, 60, 5, 0, 2),
            leisureBudget = 120,
        )
        val expected = mapOf(
            MetricKind.SCREEN to "de 4 h",
            MetricKind.LEISURE to "de 2 h",
            MetricKind.UNLOCKS to "de 60",
            MetricKind.FIRST_HOUR to "de 5 min",
            MetricKind.PRE_SLEEP to "Meta: nada",
            MetricKind.BLOCKS to "Meta: 2 al día",
        )

        assertThat(rows.map { it.kind to it.target }.toMap()).isEqualTo(expected)
        assertThat(rows.all { it.value == null }).isTrue()
        assertThat(rows.all { it.status == null }).isTrue()
        assertThat(rows.all { it.calc.progress == 0f }).isTrue()
    }

    @Test
    fun `el calculo puro separa valor meta exceso y progreso`() {
        val over = metricCalc(17_400.0, 16_200.0)
        assertThat(over.value).isEqualTo(17_400.0)
        assertThat(over.goal).isEqualTo(16_200.0)
        assertThat(over.excess).isEqualTo(1_200.0)
        assertThat(over.progress).isEqualTo(1f)

        val half = metricCalc(8_100.0, 16_200.0)
        assertThat(half.excess).isEqualTo(0.0)
        assertThat(half.progress).isEqualTo(0.5f)

        val missing = metricCalc(0.0, 1.0, minimumGoal = true)
        assertThat(missing.excess).isEqualTo(1.0)
        assertThat(missing.progress).isEqualTo(0f)

        val reached = metricCalc(2.0, 2.0, minimumGoal = true)
        assertThat(reached.excess).isEqualTo(0.0)
        assertThat(reached.progress).isEqualTo(1f)
    }

    private fun metricRow(
        metric: MetricKind,
        data: TodayUiState.MetricsUi.Data?,
        goals: DailyGoals,
        leisureBudget: Int? = null,
    ): MetricRowUi = resources.metricRows(data, goals, leisureBudget).first { it.kind == metric }

    private fun data(
        screenTimeSec: Long = 0,
        unlocks: Int = 0,
        leisureSec: Long = 0,
        firstHourSec: Long = 0,
        preSleepLeisureSec: Long = 0,
        screenFreeBlocks: Int = 0,
    ) = TodayUiState.MetricsUi.Data(
        screenTimeSec = screenTimeSec,
        unlocks = unlocks,
        leisureSec = leisureSec,
        firstHourSec = firstHourSec,
        preSleepLeisureSec = preSleepLeisureSec,
        screenFreeBlocks = screenFreeBlocks,
    )
}
