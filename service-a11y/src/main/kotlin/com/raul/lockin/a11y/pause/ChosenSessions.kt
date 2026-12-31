package com.raul.lockin.a11y.pause

import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal class ChosenSessions {
    private val sessionUntil = ConcurrentHashMap<String, Instant>()
    private val sessionExpiryJobs = ConcurrentHashMap<String, Job>()

    fun start(packageName: String, now: Instant, minutes: Int) {
        sessionUntil[packageName] = now.plus(Duration.ofMinutes(minutes.toLong()))
    }

    fun scheduleExpiry(
        packageName: String,
        minutes: Int,
        scope: CoroutineScope,
        onExpire: suspend () -> Unit,
    ) {
        sessionExpiryJobs.remove(packageName)?.cancel()
        sessionExpiryJobs[packageName] = scope.launch {
            delay(minutes * MILLIS_PER_MINUTE)
            onExpire()
        }
    }

    fun expire(packageName: String): Boolean {
        sessionExpiryJobs.remove(packageName)
        return sessionUntil.remove(packageName) != null
    }

    fun clear(packageName: String) {
        sessionUntil.remove(packageName)
        sessionExpiryJobs.remove(packageName)?.cancel()
    }

    fun clearAll() {
        sessionExpiryJobs.values.forEach { it.cancel() }
        sessionExpiryJobs.clear()
        sessionUntil.clear()
    }

    fun endAt(packageName: String): Instant? = sessionUntil[packageName]

    fun contains(packageName: String): Boolean = sessionUntil.containsKey(packageName)

    private companion object {
        const val MILLIS_PER_MINUTE = 60_000L
    }
}
