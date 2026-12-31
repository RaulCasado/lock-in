package com.raul.lockin.core.domain.usage

import com.raul.lockin.core.model.usage.ScreenInterval
import com.raul.lockin.core.model.usage.SessionSource
import com.raul.lockin.core.model.usage.UsageCoverage
import com.raul.lockin.core.model.usage.UsageEvent
import com.raul.lockin.core.model.usage.UsageEventType
import com.raul.lockin.core.model.usage.UsageSession
import java.time.Duration
import java.time.Instant

data class SessionizationResult(
    val screenIntervals: List<ScreenInterval>,
    val keyguardIntervals: List<ScreenInterval>,
    val sessions: List<UsageSession>,
    val unlockTimestamps: List<Instant>,
    val coverage: UsageCoverage,
)

class UsageSessionizer {

    fun sessionize(
        events: List<UsageEvent>,
        windowStart: Instant,
        windowEnd: Instant,
        now: Instant,
        ignoredPackages: Set<String> = emptySet(),
        initiallyInteractive: Boolean = false,
    ): SessionizationResult {
        require(!windowEnd.isBefore(windowStart)) { "windowEnd must be >= windowStart" }

        val ordered = events.asSequence()
            .filter { !it.timestamp.isBefore(windowStart) && it.timestamp.isBefore(windowEnd) }
            .distinctBy { it.key }
            .sortedWith(compareBy<UsageEvent>({ it.timestamp }, { priority(it.eventType) }))
            .toList()

        val state = SessionizerState(
            ignoredPackages = ignoredPackages,
            screenStart = if (initiallyInteractive) windowStart else null,
        )
        for (event in ordered) state.handle(event)

        val end = minOf(now, windowEnd).coerceAtLeast(windowStart)
        val openAtEnd = state.hasOpenObservation()
        state.finish(end, live = end == now)
        return state.toResult(ordered, windowStart, end, openAtEnd)
    }

    private fun priority(type: UsageEventType): Int = when (type) {
        UsageEventType.SCREEN_INTERACTIVE -> 0
        UsageEventType.KEYGUARD_HIDDEN -> 1
        UsageEventType.ACTIVITY_RESUMED -> 2
        UsageEventType.ACTIVITY_PAUSED -> 3
        UsageEventType.ACTIVITY_STOPPED -> 4
        UsageEventType.KEYGUARD_SHOWN -> 5
        UsageEventType.SCREEN_NON_INTERACTIVE -> 6
        UsageEventType.DEVICE_SHUTDOWN -> 7
    }
}

private class SessionizerState(private val ignoredPackages: Set<String>, private var screenStart: Instant?) {
    private val screenIntervals = mutableListOf<ScreenInterval>()
    private val keyguardIntervals = mutableListOf<ScreenInterval>()
    private val sessions = mutableListOf<UsageSession>()
    private val unlocks = mutableListOf<Instant>()
    private val openScreens = mutableMapOf<String, MutableList<String?>>()
    private val pendingPauses = mutableMapOf<PendingPause, Int>()
    private val activeOrder = mutableListOf<String>()

    private var keyguardStart: Instant? = null
    private var keyguardVisible = false
    private var lastUnlock: Instant? = null
    private var focus: String? = null
    private var focusStart: Instant? = null

    fun handle(event: UsageEvent) {
        when (event.eventType) {
            UsageEventType.ACTIVITY_RESUMED -> resume(event)

            UsageEventType.ACTIVITY_PAUSED -> pause(event)

            UsageEventType.ACTIVITY_STOPPED -> stop(event)

            UsageEventType.SCREEN_INTERACTIVE -> {
                if (screenStart == null) screenStart = event.timestamp
                // Android does not repeat KEYGUARD_SHOWN when the screen wakes up still locked.
                if (keyguardVisible && keyguardStart == null) keyguardStart = event.timestamp
            }

            UsageEventType.SCREEN_NON_INTERACTIVE -> {
                closeScreen(event.timestamp)
                closeEverything(event.timestamp)
                closeKeyguard(event.timestamp)
            }

            UsageEventType.KEYGUARD_SHOWN -> {
                keyguardVisible = true
                closeEverything(event.timestamp)
                if (keyguardStart == null) keyguardStart = event.timestamp
            }

            UsageEventType.KEYGUARD_HIDDEN -> unhide(event.timestamp)

            UsageEventType.DEVICE_SHUTDOWN -> shutdown(event.timestamp)
        }
    }

    private fun resume(event: UsageEvent) {
        val screens = openScreens.getOrPut(event.packageName) { mutableListOf() }
        val className = event.className
        if (className == null) {
            screens += null
        } else {
            screens.remove(className)
            screens += className
        }
        activeOrder.remove(event.packageName)
        activeOrder += event.packageName
        moveFocusTo(event.packageName, event.timestamp)
    }

    private fun pause(event: UsageEvent) {
        val requested = event.className
        if (requested != null) recordPendingPause(event.packageName, requested)
        val screens = openScreens[event.packageName] ?: return
        if (screens.isEmpty()) return
        val closed = when {
            requested == null -> {
                val last = screens.lastOrNull()
                screens.removeAt(screens.lastIndex)
                last
            }

            requested in screens -> {
                screens.remove(requested)
                requested
            }

            null in screens -> removeLastNullScreen(screens)

            else -> return
        }
        if (requested == null && closed != null) recordPendingPause(event.packageName, closed)
        if (screens.isEmpty()) {
            openScreens.remove(event.packageName)
            deactivatePackage(event.packageName, event.timestamp)
        }
    }

    private fun recordPendingPause(packageName: String, className: String) {
        val key = PendingPause(packageName, className)
        pendingPauses[key] = (pendingPauses[key] ?: 0) + 1
    }

    private fun stop(event: UsageEvent) {
        val className = event.className ?: return
        val key = PendingPause(event.packageName, className)
        val pending = pendingPauses[key] ?: 0
        if (pending > 0) {
            if (pending == 1) pendingPauses.remove(key) else pendingPauses[key] = pending - 1
            return
        }
        val screens = openScreens[event.packageName] ?: return
        if (!screens.remove(className)) return
        if (screens.isEmpty()) {
            openScreens.remove(event.packageName)
            deactivatePackage(event.packageName, event.timestamp)
        }
    }

    private fun removeLastNullScreen(screens: MutableList<String?>): String? {
        screens.removeAt(screens.indexOfLast { it == null })
        return null
    }

    private fun deactivatePackage(packageName: String, at: Instant) {
        activeOrder.remove(packageName)
        if (focus != packageName) return
        closeFocus(at)
        val next = activeOrder.lastOrNull()
        if (next != null) {
            beginFocus(next, at)
        } else {
            focus = null
            focusStart = null
        }
    }

    private fun unhide(at: Instant) {
        if (keyguardVisible || screenStart != null) countUnlock(at)
        keyguardVisible = false
        closeKeyguard(at)
        if (screenStart == null) screenStart = at
    }

    private fun shutdown(at: Instant) {
        closeScreen(at)
        closeEverything(at)
        closeKeyguard(at)
        keyguardVisible = false
    }

    fun hasOpenObservation(): Boolean = screenStart != null || focusStart != null || keyguardStart != null

    fun finish(end: Instant, live: Boolean) {
        closeEverything(end, live)
        closeScreen(end)
        closeKeyguard(end)
    }

    fun toResult(
        ordered: List<UsageEvent>,
        windowStart: Instant,
        observationEnd: Instant,
        openAtEnd: Boolean,
    ): SessionizationResult {
        val coverageStart = ordered.firstOrNull()?.timestamp ?: windowStart
        val coverageEnd = if (openAtEnd) observationEnd else ordered.lastOrNull()?.timestamp ?: windowStart
        return SessionizationResult(
            screenIntervals = screenIntervals.toList(),
            keyguardIntervals = keyguardIntervals.toList(),
            sessions = sessions.toList(),
            unlockTimestamps = unlocks.toList(),
            coverage = UsageCoverage(coverageStart, coverageEnd),
        )
    }

    private fun closeScreen(at: Instant) {
        val start = screenStart ?: return
        if (at.isAfter(start)) screenIntervals += ScreenInterval(start, at)
        screenStart = null
    }

    private fun closeKeyguard(at: Instant) {
        val start = keyguardStart ?: return
        if (at.isAfter(start)) keyguardIntervals += ScreenInterval(start, at)
        keyguardStart = null
    }

    private fun closeFocus(at: Instant, live: Boolean = false) {
        val packageName = focus ?: return
        val start = focusStart ?: return
        if (at.isAfter(start) && packageName !in ignoredPackages) {
            sessions += UsageSession(
                packageName = packageName,
                start = start,
                end = at,
                source = SessionSource.USAGE_STATS,
                isLive = live,
            )
        }
        focusStart = null
    }

    private fun closeEverything(at: Instant, live: Boolean = false) {
        closeFocus(at, live)
        focus = null
        focusStart = null
        activeOrder.clear()
        openScreens.clear()
        pendingPauses.clear()
    }

    private fun beginFocus(packageName: String, at: Instant) {
        focus = packageName
        focusStart = at
    }

    private fun moveFocusTo(packageName: String, at: Instant) {
        if (focus == packageName) return
        closeFocus(at)
        beginFocus(packageName, at)
    }

    private fun countUnlock(at: Instant) {
        val previous = lastUnlock
        if (previous == null || Duration.between(previous, at).toMillis() >= UNLOCK_DEDUPE_MS) {
            unlocks += at
            lastUnlock = at
        }
    }

    private companion object {
        const val UNLOCK_DEDUPE_MS = 1_000L
    }
}

private data class PendingPause(val packageName: String, val className: String)
