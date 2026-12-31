package com.raul.lockin.a11y

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import com.raul.lockin.a11y.overlay.OverlayPresenter
import com.raul.lockin.a11y.router.EventRouter
import com.raul.lockin.core.platform.log.reportFailure
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class LockInAccessibilityService : AccessibilityService() {

    @Inject
    lateinit var router: EventRouter

    @Inject
    lateinit var overlay: OverlayPresenter

    private var screenReceiver: BroadcastReceiver? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        overlay.attach(this)
        router.start(this)
        registerScreenReceiver()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event != null) router.offer(event)
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        unregisterScreenReceiver()
        router.stop()
        overlay.detach()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        unregisterScreenReceiver()
        router.stop()
        overlay.detach()
        super.onDestroy()
    }

    private fun registerScreenReceiver() {
        if (screenReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_SCREEN_OFF) router.onScreenOff()
                if (intent.action == Intent.ACTION_USER_PRESENT) router.onUserPresent()
            }
        }
        screenReceiver = receiver
        ContextCompat.registerReceiver(
            this,
            receiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_USER_PRESENT) },
            ContextCompat.RECEIVER_EXPORTED,
        )
    }

    private fun unregisterScreenReceiver() {
        screenReceiver?.let { receiver ->
            try {
                unregisterReceiver(receiver)
            } catch (expected: IllegalArgumentException) {
                reportFailure("LockInAccessibilityService", expected)
                // Already unregistered.
            }
        }
        screenReceiver = null
    }
}
