package com.raul.lockin.a11y.router

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.a11y.LockInAccessibilityService
import com.raul.lockin.a11y.foreground.A11ySignal
import com.raul.lockin.a11y.foreground.ForegroundApp
import com.raul.lockin.a11y.foreground.ForegroundResolution
import com.raul.lockin.a11y.foreground.ForegroundResolver
import com.raul.lockin.a11y.pause.PauseSink
import com.raul.lockin.core.platform.protection.AccessibilityHeartbeat
import com.raul.lockin.core.platform.protection.AndroidAccessibilityControl
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EventRouterTest {

    private val service: AccessibilityService = mockk(relaxed = true)

    @Test
    fun `ignored overlay event does not cancel the foreground`() = runTest {
        val sink = FakeSink()
        val router = EventRouter(
            tracker = FakeResolver(ForegroundResolution.Ignored),
            coordinator = sink,
            heartbeat = AccessibilityHeartbeat(),
        )

        router.processSignal(signal("com.raul.lockin"), service)

        assertThat(sink.foreground).isEqualTo(0)
        assertThat(sink.lost).isEqualTo(0)
    }

    @Test
    fun `clear hides and clears but app shows`() = runTest {
        val sink = FakeSink()
        val router = EventRouter(
            tracker = FakeResolver(ForegroundResolution.Clear),
            coordinator = sink,
            heartbeat = AccessibilityHeartbeat(),
        )

        router.processSignal(signal("com.google.android.dialer"), service)
        assertThat(sink.lost).isEqualTo(1)

        val appRouter = EventRouter(
            tracker = FakeResolver(ForegroundResolution.App(ForegroundApp("com.example", null))),
            coordinator = sink,
            heartbeat = AccessibilityHeartbeat(),
        )
        appRouter.processSignal(signal("com.example"), service)
        assertThat(sink.foreground).isEqualTo(1)
    }

    @Test
    fun `the heartbeat follows the service connection`() {
        // Pauses work only while this is true; a process Android restarted starts with it false.
        val heartbeat = AccessibilityHeartbeat()
        val router = EventRouter(FakeResolver(ForegroundResolution.Ignored), FakeSink(), heartbeat)
        assertThat(heartbeat.connected.value).isFalse()

        router.start(service)
        assertThat(heartbeat.connected.value).isTrue()

        router.stop()
        assertThat(heartbeat.connected.value).isFalse()
    }

    @Test
    fun `the probe looks for the real service class`() {
        // If the service is renamed or moved, the probe would report DISABLED forever.
        assertThat(AndroidAccessibilityControl.SERVICE_CLASS).isEqualTo(LockInAccessibilityService::class.java.name)
    }

    private fun signal(packageName: String) = A11ySignal(
        eventType = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
        packageName = packageName,
        className = "MainActivity",
        windowId = 1,
    )

    private class FakeResolver(private val resolution: ForegroundResolution) : ForegroundResolver {
        override fun attach(service: AccessibilityService) = Unit
        override fun resolve(signal: A11ySignal): ForegroundResolution = resolution
    }

    private class FakeSink : PauseSink {
        var foreground = 0
        var lost = 0
        var screenOff = 0
        var userPresent = 0

        override fun start(scope: CoroutineScope) = Unit
        override fun stop() = Unit
        override suspend fun onForeground(service: AccessibilityService, app: ForegroundApp) {
            foreground += 1
        }

        override suspend fun onForegroundLost() {
            lost += 1
        }

        override suspend fun onScreenOff() {
            screenOff += 1
        }

        override suspend fun onUserPresent() {
            userPresent += 1
        }
    }
}
