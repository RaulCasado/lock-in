package com.raul.lockin.core.model.plan

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DailyGoalsTest {

    @Test
    fun `sin metas todas quedan a null`() {
        val goals = DailyGoals()

        assertThat(goals.screenMinutesMax).isNull()
        assertThat(goals.unlocksMax).isNull()
        assertThat(goals.firstHourMinutesMax).isNull()
        assertThat(goals.preSleepMinutesMax).isNull()
        assertThat(goals.blocksMin).isNull()
    }
}
