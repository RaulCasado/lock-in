package com.raul.lockin.a11y.screen

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PauseCountdownTest {

    @Test
    fun `countdown only reaches zero after the whole pause has run`() {
        assertThat(remainingSeconds(0, durationSec = 10)).isEqualTo(10)
        assertThat(remainingSeconds(999, durationSec = 10)).isEqualTo(10)
        assertThat(remainingSeconds(1_000, durationSec = 10)).isEqualTo(9)
        assertThat(remainingSeconds(9_999, durationSec = 10)).isEqualTo(1)
        assertThat(remainingSeconds(10_000, durationSec = 10)).isEqualTo(0)
        assertThat(remainingSeconds(10_001, durationSec = 10)).isEqualTo(0)
    }
}
