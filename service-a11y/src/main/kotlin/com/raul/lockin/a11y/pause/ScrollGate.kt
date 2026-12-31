package com.raul.lockin.a11y.pause

import com.raul.lockin.core.data.repository.ScrollStateStore
import com.raul.lockin.core.domain.scroll.ScrollStatus
import com.raul.lockin.core.domain.scroll.add
import com.raul.lockin.core.domain.scroll.settle
import com.raul.lockin.core.domain.scroll.status
import com.raul.lockin.core.domain.time.Clock
import com.raul.lockin.core.model.config.ScrollClosure
import com.raul.lockin.core.platform.grayscale.GrayscaleController
import java.time.Instant
import javax.inject.Inject

class ScrollGate @Inject constructor(
    private val store: ScrollStateStore,
    private val clock: Clock,
    private val gray: GrayscaleController,
) {
    private var countingFrom: Instant? = null

    suspend fun check(counting: Boolean, closure: ScrollClosure): ScrollStatus {
        val now = clock.now()
        val automatic = clock.isAutomatic()
        val previous = store.read()
        val from = countingFrom.takeIf { automatic && closure.enabled }
        val counted = if (from != null) previous.add(from, now, clock, closure) else previous
        val next = counted.settle(now, clock, closure)
        if (next != previous) store.save(next)
        countingFrom = if (closure.enabled && counting && automatic) now else null
        val status = next.status(now, clock, closure)
        gray.set(closure.enabled && counting && status is ScrollStatus.Open)
        return status
    }

    fun reset() {
        countingFrom = null
        gray.forgetScroll()
    }
}
