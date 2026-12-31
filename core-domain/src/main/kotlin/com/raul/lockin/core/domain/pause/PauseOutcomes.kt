package com.raul.lockin.core.domain.pause

import com.raul.lockin.core.model.pause.PauseAction
import com.raul.lockin.core.model.pause.PauseEvent
import com.raul.lockin.core.model.pause.PauseReason
import java.time.Duration
import java.time.Instant

data class PauseOutcomeCounts(
    val pauses: Int = 0,
    val closed: Int = 0,
    val entered: Int = 0,
    val left: Int = 0,
    val leftApp: Int = 0,
    val reopenedSoon: Int = 0,
) {
    operator fun plus(other: PauseOutcomeCounts) = PauseOutcomeCounts(
        pauses = pauses + other.pauses,
        closed = closed + other.closed,
        entered = entered + other.entered,
        left = left + other.left,
        leftApp = leftApp + other.leftApp,
        reopenedSoon = reopenedSoon + other.reopenedSoon,
    )
}

data class PauseOutcomeSummary(val total: PauseOutcomeCounts, val byPackage: Map<String, PauseOutcomeCounts>)

object PauseOutcomes {
    val REOPEN_WINDOW: Duration = Duration.ofMinutes(5)

    fun summarize(events: List<PauseEvent>): PauseOutcomeSummary {
        val tally = Tally()
        events.sortedBy { it.timestamp }.forEach(tally::add)
        return tally.summary()
    }

    private enum class Step { WAITING, PICKING }

    private enum class Outcome { CLOSED, ENTERED, LEFT }

    private class Tally {
        private val open = HashMap<String, Step>()
        private val lastClose = HashMap<String, Instant>()
        private val counts = HashMap<String, PauseOutcomeCounts>()

        fun add(event: PauseEvent) {
            val pkg = event.packageName
            when (event.action) {
                PauseAction.SHOWN -> shown(event)
                PauseAction.CONTINUED, PauseAction.SESSION_CONFIRMED -> open.computeIfPresent(pkg) { _, _ -> Step.PICKING }
                PauseAction.SESSION_STARTED -> finish(pkg, Outcome.ENTERED)
                PauseAction.EXITED, PauseAction.BLOCKED -> closed(event)
                PauseAction.CANCELLED -> finish(pkg, Outcome.LEFT)
            }
        }

        fun summary(): PauseOutcomeSummary =
            PauseOutcomeSummary(counts.values.fold(PauseOutcomeCounts()) { sum, item -> sum + item }, counts.toMap())

        private fun shown(event: PauseEvent) {
            val pkg = event.packageName
            if (open[pkg] == Step.PICKING) return
            finish(pkg, Outcome.LEFT)
            if (event.reason == PauseReason.BUDGET || event.reason == PauseReason.SCROLL || event.reason == PauseReason.MODE) return
            open[pkg] = Step.WAITING
            val closedAt = lastClose.remove(pkg)
            if (closedAt != null && Duration.between(closedAt, event.timestamp) <= REOPEN_WINDOW) {
                count(pkg, PauseOutcomeCounts(reopenedSoon = 1))
            }
        }

        private fun closed(event: PauseEvent) {
            val pkg = event.packageName
            if (!finish(pkg, Outcome.CLOSED) || event.reason == PauseReason.SURFACE || event.reason == PauseReason.MODE) return
            count(pkg, PauseOutcomeCounts(leftApp = 1))
            lastClose[pkg] = event.timestamp
        }

        private fun finish(pkg: String, outcome: Outcome): Boolean {
            open.remove(pkg) ?: return false
            count(
                pkg,
                PauseOutcomeCounts(
                    pauses = 1,
                    closed = if (outcome == Outcome.CLOSED) 1 else 0,
                    entered = if (outcome == Outcome.ENTERED) 1 else 0,
                    left = if (outcome == Outcome.LEFT) 1 else 0,
                ),
            )
            return true
        }

        private fun count(pkg: String, delta: PauseOutcomeCounts) {
            counts[pkg] = (counts[pkg] ?: PauseOutcomeCounts()) + delta
        }
    }
}
