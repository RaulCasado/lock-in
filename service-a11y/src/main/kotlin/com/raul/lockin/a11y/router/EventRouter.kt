package com.raul.lockin.a11y.router

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import com.raul.lockin.a11y.foreground.A11ySignal
import com.raul.lockin.a11y.foreground.ForegroundResolution
import com.raul.lockin.a11y.foreground.ForegroundResolver
import com.raul.lockin.a11y.pause.PauseSink
import com.raul.lockin.core.platform.log.reportFailure
import com.raul.lockin.core.platform.protection.AccessibilityHeartbeat
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Receives accessibility events on the service thread and does no work there:
 * it copies scalar fields and offers them to a conflated channel. Detection and
 * overlay work run in the router's own scope.
 *
 * It also beats the [AccessibilityHeartbeat]: start and stop follow the service's connection, and
 * that, not the settings, is what tells the rest of the app that pauses work.
 */
@Singleton
class EventRouter @Inject constructor(
    private val tracker: ForegroundResolver,
    private val coordinator: PauseSink,
    private val heartbeat: AccessibilityHeartbeat,
) {
    private val channel = Channel<A11ySignal>(Channel.CONFLATED)
    private var scope: CoroutineScope? = null
    private var service: AccessibilityService? = null
    private var loop: Job? = null
    private var lastContentEventAt = 0L

    fun start(service: AccessibilityService) {
        this.service = service
        tracker.attach(service)
        heartbeat.onConnected()
        if (loop != null) return
        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scope = newScope
        coordinator.start(newScope)
        loop = newScope.launch {
            for (signal in channel) {
                try {
                    process(signal)
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (boundary: Exception) {
                    reportFailure("EventRouter", boundary)
                    coordinator.onForegroundLost()
                }
            }
        }
    }

    fun offer(event: AccessibilityEvent) {
        channel.trySend(
            A11ySignal(
                eventType = event.eventType,
                packageName = event.packageName?.toString(),
                className = event.className?.toString(),
                windowId = event.windowId,
            ),
        )
    }

    fun onScreenOff() {
        scope?.launch { coordinator.onScreenOff() }
    }

    fun onUserPresent() {
        scope?.launch { coordinator.onUserPresent() }
    }

    fun stop() {
        loop?.cancel()
        loop = null
        scope?.cancel()
        scope = null
        service = null
        coordinator.stop()
        heartbeat.onDisconnected()
    }

    private suspend fun process(signal: A11ySignal) {
        val currentService = service ?: return
        if (signal.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            // Trailing throttle: a burst is checked once it calms down instead of being
            // dropped, so the newest content (an app that just drew its first screen) is
            // never lost. The channel is conflated, so only the latest signal waits here.
            val elapsed = android.os.SystemClock.uptimeMillis() - lastContentEventAt
            if (elapsed < CONTENT_THROTTLE_MS) delay(CONTENT_THROTTLE_MS - elapsed)
            lastContentEventAt = android.os.SystemClock.uptimeMillis()
            delay(CONTENT_DEBOUNCE_MS)
        }
        processSignal(signal, currentService)
    }

    internal suspend fun processSignal(signal: A11ySignal, service: AccessibilityService) {
        val resolution = withContext(Dispatchers.Main.immediate) {
            tracker.resolve(signal)
        }
        when (resolution) {
            is ForegroundResolution.App -> coordinator.onForeground(service, resolution.app)
            ForegroundResolution.Clear -> coordinator.onForegroundLost()
            ForegroundResolution.Ignored -> Unit
        }
    }

    private companion object {
        const val CONTENT_THROTTLE_MS = 250L
        const val CONTENT_DEBOUNCE_MS = 180L
    }
}
