package com.raul.lockin.a11y.pause

import android.accessibilityservice.AccessibilityService
import com.raul.lockin.a11y.foreground.ForegroundApp
import kotlinx.coroutines.CoroutineScope

/** Boundary used by the router; PauseCoordinator is the production implementation. */
interface PauseSink {
    fun start(scope: CoroutineScope)
    fun stop()
    suspend fun onForeground(service: AccessibilityService, app: ForegroundApp)
    suspend fun onForegroundLost()
    suspend fun onScreenOff()
    suspend fun onUserPresent()
}
