package com.raul.lockin.a11y.pause

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.a11y.foreground.A11ySignal
import com.raul.lockin.a11y.foreground.ForegroundApp
import com.raul.lockin.a11y.foreground.ForegroundFilter
import com.raul.lockin.a11y.foreground.ForegroundTracker
import com.raul.lockin.a11y.foreground.PackageClassifier
import com.raul.lockin.a11y.overlay.OverlayKind
import com.raul.lockin.a11y.router.EventRouter
import com.raul.lockin.a11y.testing.surface
import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.BlockMode
import com.raul.lockin.core.model.pause.PauseAction
import com.raul.lockin.core.model.pause.PauseReason
import com.raul.lockin.core.model.rules.SurfaceType
import com.raul.lockin.core.platform.protection.AccessibilityHeartbeat
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PauseCoordinatorShortsTest : PauseCoordinatorHarness() {

    @Test
    fun `cerrar un short con atras no reabre la pausa y cierra el pip`() = runTest(dispatcher) {
        val normalRoot = node(YOUTUBE)
        val normal = window(YOUTUBE, active = true, root = normalRoot)
        val pipRoot = node(YOUTUBE)
        val pip = window(YOUTUBE, active = true, focused = true, pip = true, root = pipRoot)
        var windows = listOf<AccessibilityWindowInfo>(normal)
        every { service.windows } answers { windows }
        every { pipRoot.performAction(AccessibilityNodeInfo.ACTION_DISMISS) } returns true
        val harness = shortsHarness()

        val classifier = object : PackageClassifier {
            override fun classify(packageName: String): ForegroundFilter = ForegroundFilter.ALLOWED
        }
        val tracker = ForegroundTracker(classifier)
        tracker.attach(service)
        val router = EventRouter(tracker, harness.coordinator, AccessibilityHeartbeat())

        router.processSignal(signal(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, YOUTUBE), service)
        runCurrent()
        assertThat(harness.overlay.isShowing).isTrue()
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.SURFACE)
        assertThat(harness.overlay.request!!.surface).isEqualTo(SurfaceType.SHORTS)

        harness.overlay.click(PauseAction.CONTINUED)
        runCurrent()
        assertThat(harness.overlay.request!!.kind).isEqualTo(OverlayKind.SESSION_PICKER)

        harness.overlay.click(PauseAction.EXITED)
        runCurrent()
        assertThat(harness.overlay.isShowing).isFalse()

        router.processSignal(signal(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, YOUTUBE), service)
        runCurrent()
        verify(exactly = 1) { service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) }

        advanceTimeBy(200)
        runCurrent()
        windows = listOf(pip)
        harness.detector.detection = null
        harness.coordinator.onForegroundLost()
        runCurrent()
        router.processSignal(signal(AccessibilityEvent.TYPE_WINDOWS_CHANGED, YOUTUBE), service)
        runCurrent()
        advanceTimeBy(500)
        runCurrent()

        windows = listOf(normal)
        harness.coordinator.onForegroundLost()
        runCurrent()
        router.processSignal(signal(AccessibilityEvent.TYPE_WINDOWS_CHANGED, YOUTUBE), service)
        runCurrent()

        assertThat(harness.overlay.isShowing).isFalse()
        assertThat(harness.events.events.map { it.action })
            .containsExactly(PauseAction.SHOWN, PauseAction.CONTINUED, PauseAction.SHOWN, PauseAction.EXITED)
            .inOrder()
        verify(exactly = 1) { service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) }
        verify(exactly = 1) { pipRoot.performAction(AccessibilityNodeInfo.ACTION_DISMISS) }
    }

    @Test
    fun `pasados los 2 s de cerrar el short el siguiente evento de youtube muestra pausa`() = runTest(dispatcher) {
        every { service.windows } returns emptyList()
        val harness = shortsHarness()
        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        runCurrent()
        assertThat(harness.overlay.isShowing).isTrue()
        harness.overlay.click(PauseAction.EXITED)
        runCurrent()
        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        runCurrent()
        assertThat(harness.overlay.isShowing).isFalse()
        harness.coordinator.onForegroundLost()
        runCurrent()

        harness.clock.instant = harness.clock.now().plusSeconds(2)
        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        runCurrent()

        assertThat(harness.overlay.isShowing).isTrue()
        assertThat(harness.events.events.count { it.action == PauseAction.SHOWN }).isEqualTo(2)
    }

    @Test
    fun `abrir otra app con pausa entre el atras y volver a youtube muestra las dos pausas`() = runTest(dispatcher) {
        every { service.windows } returns emptyList()
        val harness = shortsHarness(second = app(INSTAGRAM, mode = BlockMode.WHOLE_APP))
        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        runCurrent()
        harness.overlay.click(PauseAction.EXITED)
        runCurrent()
        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        runCurrent()
        harness.coordinator.onForegroundLost()
        runCurrent()

        harness.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))
        runCurrent()
        assertThat(harness.overlay.isShowing).isTrue()
        assertThat(harness.overlay.request!!.packageName).isEqualTo(INSTAGRAM)
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.APP_OPEN)

        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        runCurrent()
        assertThat(harness.overlay.isShowing).isTrue()
        assertThat(harness.overlay.request!!.packageName).isEqualTo(YOUTUBE)
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.SURFACE)
    }

    @Test
    fun `salir al inicio y volver antes de 2 s muestra la pausa al momento`() = runTest(dispatcher) {
        val harness = harness(app(YOUTUBE, mode = BlockMode.WHOLE_APP))
        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        runCurrent()
        harness.overlay.click(PauseAction.EXITED)
        runCurrent()
        assertThat(harness.home.calls).isEqualTo(1)
        assertThat(harness.overlay.isShowing).isFalse()
        harness.coordinator.onForegroundLost()
        runCurrent()

        harness.clock.instant = harness.clock.now().plusMillis(500)
        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        runCurrent()

        assertThat(harness.overlay.isShowing).isTrue()
        assertThat(harness.overlay.request!!.durationSec).isEqualTo(10)
        assertThat(harness.events.events.count { it.action == PauseAction.SHOWN }).isEqualTo(2)
    }

    @Test
    fun `la espera cierra el pip que aparece tarde aunque llegue onForegroundLost`() = runTest(dispatcher) {
        var windows = emptyList<AccessibilityWindowInfo>()
        var windowReads = 0
        every { service.windows } answers {
            windowReads += 1
            windows
        }
        val pipRoot = node(YOUTUBE)
        var dismissals = 0
        every { pipRoot.performAction(AccessibilityNodeInfo.ACTION_DISMISS) } answers {
            dismissals += 1
            true
        }
        val harness = shortsHarness()

        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        runCurrent()
        advanceTimeBy(1_000)
        runCurrent()
        assertThat(windowReads).isEqualTo(0)

        harness.overlay.click(PauseAction.EXITED)
        runCurrent()
        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        runCurrent()
        advanceTimeBy(300)
        runCurrent()
        assertThat(windowReads).isAtLeast(1)

        harness.coordinator.onForegroundLost()
        runCurrent()
        advanceTimeBy(300)
        runCurrent()
        windows = listOf(window(YOUTUBE, active = true, focused = true, pip = true, root = pipRoot))
        advanceTimeBy(100)
        runCurrent()
        assertThat(dismissals).isEqualTo(1)

        val readsAfterClose = windowReads
        advanceTimeBy(2_000)
        runCurrent()
        assertThat(dismissals).isEqualTo(1)
        assertThat(windowReads).isEqualTo(readsAfterClose)
    }

    @Test
    fun `la espera deja de mirar a los 1_5 s si el pip nunca aparece`() = runTest(dispatcher) {
        var windowReads = 0
        every { service.windows } answers {
            windowReads += 1
            emptyList()
        }
        val harness = shortsHarness()

        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        runCurrent()
        harness.overlay.click(PauseAction.EXITED)
        runCurrent()
        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        runCurrent()

        advanceTimeBy(1_500)
        runCurrent()
        assertThat(windowReads).isEqualTo(15)

        advanceTimeBy(5_000)
        runCurrent()
        assertThat(windowReads).isEqualTo(15)
    }

    @Test
    fun `AndroidHomeNavigator solo cierra el pip del paquete pedido`() = runTest(dispatcher) {
        val otherRoot = node(INSTAGRAM)
        val normalRoot = node(YOUTUBE)
        val requestedRoot = node(YOUTUBE)
        every { otherRoot.performAction(AccessibilityNodeInfo.ACTION_DISMISS) } returns true
        every { normalRoot.performAction(AccessibilityNodeInfo.ACTION_DISMISS) } returns true
        every { requestedRoot.performAction(AccessibilityNodeInfo.ACTION_DISMISS) } returns true
        val windows = listOf(
            window(INSTAGRAM, pip = true, root = otherRoot),
            window(YOUTUBE, pip = false, root = normalRoot),
            window(YOUTUBE, pip = true, root = requestedRoot),
        )
        every { service.windows } returns windows
        val harness = shortsHarness()

        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        runCurrent()
        harness.overlay.click(PauseAction.EXITED)
        runCurrent()
        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        runCurrent()
        advanceTimeBy(100)
        runCurrent()
        advanceTimeBy(500)
        runCurrent()

        verify(exactly = 1) { requestedRoot.performAction(AccessibilityNodeInfo.ACTION_DISMISS) }
        verify(exactly = 0) { otherRoot.performAction(any()) }
        verify(exactly = 0) { normalRoot.performAction(any()) }
    }

    private fun TestScope.shortsHarness(second: AppConfig? = null): Harness {
        homeNavigatorOverride = AndroidHomeNavigator()
        return harness(
            first = app(YOUTUBE, mode = BlockMode.SURFACE).copy(fallbackBlockWholeApp = true),
            second = second,
            detection = surface(SurfaceType.SHORTS),
        )
    }

    private fun node(packageName: String): AccessibilityNodeInfo {
        val root = mockk<AccessibilityNodeInfo>(relaxed = true)
        every { root.packageName } returns packageName
        every { root.className } returns "MainActivity"
        return root
    }

    private fun window(
        packageName: String,
        active: Boolean = false,
        focused: Boolean = false,
        pip: Boolean = false,
        root: AccessibilityNodeInfo = node(packageName),
    ): AccessibilityWindowInfo {
        val window = mockk<AccessibilityWindowInfo>(relaxed = true)
        every { window.type } returns AccessibilityWindowInfo.TYPE_APPLICATION
        every { window.isActive } returns active
        every { window.isFocused } returns focused
        every { window.isInPictureInPictureMode } returns pip
        every { window.root } returns root
        return window
    }

    private fun signal(type: Int, packageName: String) = A11ySignal(
        eventType = type,
        packageName = packageName,
        className = "MainActivity",
        windowId = 1,
    )

    private companion object {
        const val YOUTUBE = "com.google.android.youtube"
        const val INSTAGRAM = "com.instagram.android"
    }
}
