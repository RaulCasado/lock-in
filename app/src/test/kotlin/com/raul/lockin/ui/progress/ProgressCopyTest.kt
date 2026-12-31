package com.raul.lockin.ui.progress

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ProgressCopyTest {

    @Test
    fun `more than the start is shown in minutes and flagged as more`() {
        val more = progressDifference(345, 300, hasData = true)
        assertThat(more).isEqualTo(ProgressDifference(DifferenceKind.MORE, 45))
    }

    @Test
    fun `less than the start is shown in minutes`() {
        val less = progressDifference(240, 300, hasData = true)
        assertThat(less).isEqualTo(ProgressDifference(DifferenceKind.LESS, 60))
    }

    @Test
    fun `equal to the start is written without minutes`() {
        val equal = progressDifference(300, 300, hasData = true)
        assertThat(equal).isEqualTo(ProgressDifference(DifferenceKind.EQUAL))
    }

    @Test
    fun `without a baseline there is no comparison even with data`() {
        val noBaseline = progressDifference(240, null, hasData = true)
        assertThat(noBaseline).isNull()
    }

    @Test
    fun `without initial data there is no difference`() {
        val noData = progressDifference(0, 300, hasData = false)
        assertThat(noData).isEqualTo(ProgressDifference(DifferenceKind.NO_DATA))
    }
}
