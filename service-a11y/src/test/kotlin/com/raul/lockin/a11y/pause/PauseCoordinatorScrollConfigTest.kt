package com.raul.lockin.a11y.pause

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.a11y.foreground.ForegroundApp
import com.raul.lockin.a11y.testing.FakeScrollStateStore
import com.raul.lockin.a11y.testing.surface
import com.raul.lockin.core.domain.scroll.ScrollState
import com.raul.lockin.core.model.config.BlockMode
import com.raul.lockin.core.model.config.ScrollClosure
import com.raul.lockin.core.model.pause.PauseReason
import com.raul.lockin.core.model.rules.SurfaceType
import java.time.Duration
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
class PauseCoordinatorScrollConfigTest : PauseCoordinatorHarness() {

    @Test
    fun `apagado no cuenta no cierra no avisa no pone gris y no borra lo contado`() = runTest(dispatcher) {
        val guardado = ScrollState(day = today, spent = Duration.ofMinutes(4))
        val harness = harness(
            app(TIKTOK, mode = BlockMode.WHOLE_APP).copy(enabled = false),
            scrollStore = FakeScrollStateStore(guardado),
        )
        setScroll(harness, ScrollClosure(enabled = false, minutes = 1))
        foreground(harness, TIKTOK)
        tick(harness, Duration.ofMinutes(20).toMillis())

        assertThat(harness.overlay.isShowing).isFalse()
        assertThat(harness.grayscale.gray).isFalse()
        assertThat(harness.notice.calls).isEqualTo(0)
        assertThat(harness.scrollStore.state).isEqualTo(guardado)
        assertThat(harness.scrollStore.saves).isEqualTo(0)
    }

    @Test
    fun `apagado sigue detectando Reels y Shorts para sus pausas`() = runTest(dispatcher) {
        for ((packageName, type) in listOf(INSTAGRAM to SurfaceType.REELS, YOUTUBE to SurfaceType.SHORTS)) {
            val harness = harness(app(packageName), detection = surface(type))
            setScroll(harness, ScrollClosure(enabled = false))
            foreground(harness, packageName)

            assertThat(harness.overlay.isShowing).isTrue()
            assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.SURFACE)
            assertThat(harness.overlay.request!!.surface).isEqualTo(type)
            assertThat(harness.grayscale.gray).isFalse()
            assertThat(harness.notice.calls).isEqualTo(0)
        }
    }

    @Test
    fun `apagar el cierre quita la pantalla de scroll cerrado`() = runTest(dispatcher) {
        val harness = harness(app(TIKTOK, mode = BlockMode.WHOLE_APP).copy(enabled = false))
        foreground(harness, TIKTOK)
        tick(harness, Duration.ofMinutes(10).toMillis())
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.SCROLL)

        setScroll(harness, ScrollClosure(enabled = false))
        advanceTimeBy(3_001)
        runCurrent()

        assertThat(harness.overlay.isShowing).isFalse()
        assertThat(harness.grayscale.gray).isFalse()
    }

    @Test
    fun `encender el cierre empieza a contar en ese momento`() = runTest(dispatcher) {
        val harness = harness(app(TIKTOK, mode = BlockMode.WHOLE_APP).copy(enabled = false))
        setScroll(harness, ScrollClosure(enabled = false))
        foreground(harness, TIKTOK)
        tick(harness, Duration.ofMinutes(5).toMillis())
        assertThat(harness.scrollStore.state.spent).isEqualTo(Duration.ZERO)

        setScroll(harness, ScrollClosure(enabled = true))
        tick(harness, Duration.ofMinutes(1).toMillis())
        tick(harness, Duration.ofMinutes(1).toMillis())

        assertThat(harness.scrollStore.state.spent).isEqualTo(Duration.ofMinutes(1))
    }

    private suspend fun TestScope.setScroll(harness: Harness, scroll: ScrollClosure) {
        harness.configRepository.updateSettings { it.copy(scroll = scroll) }
        runCurrent()
    }

    private suspend fun TestScope.foreground(harness: Harness, packageName: String) {
        harness.coordinator.onForeground(service, ForegroundApp(packageName, null))
        runCurrent()
    }

    private fun TestScope.tick(harness: Harness, millis: Long) {
        harness.clock.instant = harness.clock.now().plusMillis(millis)
        advanceTimeBy(3_001)
        runCurrent()
    }

    private companion object {
        const val TIKTOK = "com.zhiliaoapp.musically"
        const val INSTAGRAM = "com.instagram.android"
        const val YOUTUBE = "com.google.android.youtube"
    }
}
