package com.raul.lockin.core.domain.rules

import com.raul.lockin.core.model.rules.WindowBounds

/** Rejects windows too small for surface rules so they cannot match inside PiP or small floating windows. */
object WindowPolicy {

    const val MIN_DISPLAY_RATIO = 0.6
    const val SPAN_DISPLAY_RATIO = 0.95
    const val MIN_SPAN_THICKNESS_RATIO = 0.3

    fun isLargeEnough(window: WindowBounds, display: WindowBounds): Boolean {
        if (display.width <= 0 || display.height <= 0) return false
        val fillsBoth = window.width >= display.width * MIN_DISPLAY_RATIO &&
            window.height >= display.height * MIN_DISPLAY_RATIO
        val spansWidth = window.width >= display.width * SPAN_DISPLAY_RATIO &&
            window.height >= display.height * MIN_SPAN_THICKNESS_RATIO
        val spansHeight = window.height >= display.height * SPAN_DISPLAY_RATIO &&
            window.width >= display.width * MIN_SPAN_THICKNESS_RATIO
        return fillsBoth || spansWidth || spansHeight
    }
}
