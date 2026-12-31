package com.raul.lockin.a11y.pause

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.a11y.foreground.ForegroundApp
import com.raul.lockin.a11y.testing.surface
import com.raul.lockin.core.model.config.BlockMode
import com.raul.lockin.core.model.pause.PauseAction
import com.raul.lockin.core.model.pause.PauseReason
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PauseCooldownTest : PauseCoordinatorHarness() {

    @Test
    fun `leaving with exit clears the cooldown on return`() = runTest(dispatcher) {
        val harness = harness(app(TIKTOK, mode = BlockMode.WHOLE_APP))
        val start = harness.clock.now()
        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        runCurrent()
        harness.overlay.click(PauseAction.CONTINUED)
        runCurrent()
        harness.overlay.click(PauseAction.EXITED)
        runCurrent()

        // More than EXIT_GRACE after leaving, less than 9 s after "Continuar".
        harness.clock.instant = start.plusSeconds(3)
        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        runCurrent()

        assertThat(harness.overlay.isShowing).isTrue()
        assertThat(harness.overlay.request!!.durationSec).isEqualTo(10)
    }

    @Test
    fun `home without exit clears the cooldown on return`() = runTest(dispatcher) {
        val harness = harness(app(TIKTOK, mode = BlockMode.WHOLE_APP))
        val start = harness.clock.now()
        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        runCurrent()
        harness.overlay.click(PauseAction.CONTINUED)
        runCurrent()

        harness.coordinator.onForegroundLost()
        runCurrent()
        harness.clock.instant = start.plusSeconds(3)
        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        runCurrent()

        assertThat(harness.overlay.isShowing).isTrue()
        assertThat(harness.overlay.request!!.durationSec).isEqualTo(10)
    }

    @Test
    fun `opening another app clears the surface exit cooldown`() = runTest(dispatcher) {
        val harness = harness(
            app(INSTAGRAM),
            second = app(YOUTUBE, mode = BlockMode.WHOLE_APP),
            detection = surface(),
        )
        val start = harness.clock.now()
        harness.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))
        runCurrent()
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.SURFACE)

        harness.overlay.click(PauseAction.EXITED)
        runCurrent()
        assertThat(harness.home.calls).isEqualTo(0)

        harness.clock.instant = start.plusSeconds(3)
        harness.coordinator.onForeground(service, ForegroundApp(YOUTUBE, null))
        runCurrent()

        assertThat(harness.overlay.isShowing).isTrue()
        assertThat(harness.overlay.request!!.packageName).isEqualTo(YOUTUBE)
        assertThat(harness.overlay.request!!.durationSec).isEqualTo(10)
    }

    @Test
    fun `screen off clears the cooldown on return`() = runTest(dispatcher) {
        val harness = harness(app(TIKTOK, mode = BlockMode.WHOLE_APP))
        val start = harness.clock.now()
        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        runCurrent()
        harness.overlay.click(PauseAction.CONTINUED)
        runCurrent()

        harness.coordinator.onScreenOff()
        runCurrent()
        harness.clock.instant = start.plusSeconds(3)
        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        runCurrent()

        assertThat(harness.overlay.isShowing).isTrue()
        assertThat(harness.overlay.request!!.durationSec).isEqualTo(10)
    }

    @Test
    fun `surface exit keeps the cooldown inside the same app`() = runTest(dispatcher) {
        val harness = harness(app(INSTAGRAM), detection = surface())
        val start = harness.clock.now()
        harness.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))
        runCurrent()
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.SURFACE)

        harness.overlay.click(PauseAction.EXITED)
        runCurrent()
        harness.clock.instant = start.plusSeconds(1)
        harness.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))
        runCurrent()
        assertThat(harness.home.backCalls).isEqualTo(1)

        harness.clock.instant = start.plusSeconds(3)
        harness.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))
        runCurrent()
        assertThat(harness.overlay.isShowing).isFalse()

        harness.clock.instant = start.plusSeconds(9)
        harness.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))
        runCurrent()
        assertThat(harness.overlay.isShowing).isTrue()
        assertThat(harness.overlay.request!!.durationSec).isEqualTo(10)
    }

    @Test
    fun `chosen session still applies after leaving and returning`() = runTest(dispatcher) {
        val harness = harness(app(TIKTOK, mode = BlockMode.WHOLE_APP))
        val start = harness.clock.now()
        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        runCurrent()
        harness.overlay.click(PauseAction.CONTINUED)
        runCurrent()
        harness.overlay.click(PauseAction.SESSION_STARTED, 1)
        runCurrent()
        assertThat(harness.coordinator.hasSessionForTesting(TIKTOK)).isTrue()

        harness.coordinator.onForegroundLost()
        runCurrent()
        harness.clock.instant = start.plusSeconds(3)
        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        runCurrent()

        assertThat(harness.overlay.isShowing).isFalse()
        assertThat(harness.coordinator.hasSessionForTesting(TIKTOK)).isTrue()
    }

    private companion object {
        const val YOUTUBE = "com.google.android.youtube"
        const val INSTAGRAM = "com.instagram.android"
        const val TIKTOK = "com.zhiliaoapp.musically"
    }
}
