package com.raul.lockin.ui.today

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.plan.DailyGoals
import org.junit.Test

class GoalRulesTest {

    @Test
    fun `cada fila lee y escribe su meta sin tocar las demas`() {
        val base = DailyGoals(screenMinutesMax = 240, unlocksMax = 40, firstHourMinutesMax = 0, preSleepMinutesMax = 15, blocksMin = 2)
        val changed = MetricKind.UNLOCKS.withGoal(base, 60)

        assertThat(changed.unlocksMax).isEqualTo(60)
        assertThat(changed.screenMinutesMax).isEqualTo(240)
        assertThat(changed.firstHourMinutesMax).isEqualTo(0)
        assertThat(changed.preSleepMinutesMax).isEqualTo(15)
        assertThat(changed.blocksMin).isEqualTo(2)
        assertThat(MetricKind.entries.map { it to it.goalOf(changed) }).containsExactly(
            MetricKind.SCREEN to 240,
            MetricKind.UNLOCKS to 60,
            MetricKind.FIRST_HOUR to 0,
            MetricKind.PRE_SLEEP to 15,
            MetricKind.BLOCKS to 2,
            MetricKind.LEISURE to null,
        )
        assertThat(MetricKind.SCREEN.withGoal(changed, null).screenMinutesMax).isNull()
    }

    @Test
    fun `las opciones de cada meta son las pedidas`() {
        assertThat(MetricKind.SCREEN.options).containsExactly(null, 120, 180, 240, 300, 360).inOrder()
        assertThat(MetricKind.UNLOCKS.options).containsExactly(null, 20, 40, 60, 80, 100).inOrder()
        assertThat(MetricKind.FIRST_HOUR.options).containsExactly(null, 0, 5, 10, 15, 30).inOrder()
        assertThat(MetricKind.PRE_SLEEP.options).containsExactly(null, 0, 5, 10, 15, 30).inOrder()
        assertThat(MetricKind.BLOCKS.options).containsExactly(null, 1, 2, 3, 4).inOrder()
    }

    @Test
    fun `contar metas cuenta solo las puestas`() {
        assertThat(goalCount(DailyGoals())).isEqualTo(0)
        assertThat(goalCount(DailyGoals(unlocksMax = 60))).isEqualTo(1)
        assertThat(goalCount(DailyGoals(unlocksMax = 60, firstHourMinutesMax = 0, blocksMin = 2))).isEqualTo(3)
    }
}
