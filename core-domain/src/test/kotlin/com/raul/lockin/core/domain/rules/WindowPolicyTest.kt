package com.raul.lockin.core.domain.rules

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.rules.WindowBounds
import org.junit.Test

class WindowPolicyTest {

    private val display = WindowBounds(1080, 2400)

    @Test
    fun `full screen window is eligible`() {
        assertThat(WindowPolicy.isLargeEnough(WindowBounds(1080, 2337), display)).isTrue()
    }

    @Test
    fun `picture in picture sized window is rejected`() {
        assertThat(WindowPolicy.isLargeEnough(WindowBounds(360, 640), display)).isFalse()
    }

    @Test
    fun `one dimension below sixty percent is accepted when the other spans the display`() {
        assertThat(WindowPolicy.isLargeEnough(WindowBounds(1080, 1400), display)).isTrue()
        assertThat(WindowPolicy.isLargeEnough(WindowBounds(600, 2400), display)).isTrue()
    }

    @Test
    fun `split screen half is accepted`() {
        assertThat(WindowPolicy.isLargeEnough(WindowBounds(1080, 1200), display)).isTrue()
    }

    @Test
    fun `ninety five percent span and thirty percent thickness are accepted`() {
        assertThat(WindowPolicy.isLargeEnough(WindowBounds(1026, 720), display)).isTrue()
        assertThat(WindowPolicy.isLargeEnough(WindowBounds(324, 2280), display)).isTrue()
    }

    @Test
    fun `less than ninety five percent span and less than thirty percent is rejected`() {
        assertThat(WindowPolicy.isLargeEnough(WindowBounds(1025, 720), display)).isFalse()
        assertThat(WindowPolicy.isLargeEnough(WindowBounds(1080, 719), display)).isFalse()
    }

    @Test
    fun `small floating window not spanning the display is rejected`() {
        assertThat(WindowPolicy.isLargeEnough(WindowBounds(500, 1000), display)).isFalse()
    }

    @Test
    fun `floating window above half but below sixty percent and not spanning is rejected`() {
        assertThat(WindowPolicy.isLargeEnough(WindowBounds(600, 2200), display)).isFalse()
        assertThat(WindowPolicy.isLargeEnough(WindowBounds(1000, 1300), display)).isFalse()
    }

    @Test
    fun `zero sized display rejects every window`() {
        assertThat(WindowPolicy.isLargeEnough(WindowBounds(0, 0), WindowBounds(0, 0))).isFalse()
        assertThat(WindowPolicy.isLargeEnough(WindowBounds(0, 2400), WindowBounds(0, 2400))).isFalse()
        assertThat(WindowPolicy.isLargeEnough(WindowBounds(1080, 0), WindowBounds(1080, 0))).isFalse()
    }

    @Test
    fun `exact sixty percent is accepted`() {
        assertThat(WindowPolicy.isLargeEnough(WindowBounds(648, 1440), display)).isTrue()
    }
}
