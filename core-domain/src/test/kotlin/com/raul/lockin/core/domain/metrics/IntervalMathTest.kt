package com.raul.lockin.core.domain.metrics

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.usage.ScreenInterval
import java.time.Instant
import org.junit.Test

class IntervalMathTest {

    @Test
    fun `merge sorts intervals before joining overlapping ones`() {
        val early = ScreenInterval(Instant.parse("2026-11-14T09:00:00Z"), Instant.parse("2026-11-14T09:30:00Z"))
        val late = ScreenInterval(Instant.parse("2026-11-14T10:00:00Z"), Instant.parse("2026-11-14T11:00:00Z"))

        assertThat(IntervalMath.merge(listOf(late, early))).containsExactly(early, late).inOrder()
    }
}
