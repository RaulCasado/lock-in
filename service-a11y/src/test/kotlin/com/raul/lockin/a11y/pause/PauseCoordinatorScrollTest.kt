package com.raul.lockin.a11y.pause

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.a11y.foreground.ForegroundApp
import com.raul.lockin.a11y.testing.FakeScrollStateStore
import com.raul.lockin.a11y.testing.surface
import com.raul.lockin.core.domain.scroll.ScrollState
import com.raul.lockin.core.model.config.BlockMode
import com.raul.lockin.core.model.pause.PauseAction
import com.raul.lockin.core.model.pause.PauseReason
import com.raul.lockin.core.model.rules.SurfaceType
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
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
class PauseCoordinatorScrollTest : PauseCoordinatorHarness() {

    @Test
    fun `TikTok con sesion pone el gris y al salir lo quita`() = runTest(dispatcher) {
        val harness = harness(app(TIKTOK, mode = BlockMode.WHOLE_APP))
        foreground(harness, TIKTOK)
        assertThat(harness.grayscale.gray).isFalse()

        enterPickerSession(harness, 10)
        assertThat(harness.grayscale.gray).isTrue()

        harness.coordinator.onForegroundLost()
        runCurrent()
        assertThat(harness.grayscale.gray).isFalse()
    }

    @Test
    fun `con la pausa o el cierre encima hay color`() = runTest(dispatcher) {
        val paused = harness(app(TIKTOK, mode = BlockMode.WHOLE_APP))
        foreground(paused, TIKTOK)
        assertThat(paused.overlay.request!!.reason).isEqualTo(PauseReason.APP_OPEN)
        assertThat(paused.grayscale.gray).isFalse()

        val closed = harness(app(TIKTOK).copy(enabled = false))
        foreground(closed, TIKTOK)
        assertThat(closed.grayscale.gray).isTrue()
        tick(closed, Duration.ofMinutes(10).toMillis())
        assertThat(closed.overlay.request!!.reason).isEqualTo(PauseReason.SCROLL)
        assertThat(closed.grayscale.gray).isFalse()
    }

    @Test
    fun `Reels pone el gris y el feed de Instagram no`() = runTest(dispatcher) {
        val harness = harness(app(INSTAGRAM).copy(enabled = false))
        foreground(harness, INSTAGRAM)
        assertThat(harness.grayscale.gray).isFalse()

        harness.detector.detection = surface(SurfaceType.REELS)
        foreground(harness, INSTAGRAM)
        assertThat(harness.grayscale.gray).isTrue()

        harness.detector.detection = null
        foreground(harness, INSTAGRAM)
        assertThat(harness.grayscale.gray).isFalse()
    }

    @Test
    fun `YouTube normal no pone el gris`() = runTest(dispatcher) {
        val harness = harness(app(YOUTUBE).copy(enabled = false))
        foreground(harness, YOUTUBE)
        tick(harness, Duration.ofMinutes(20).toMillis())

        assertThat(harness.overlay.isShowing).isFalse()
        assertThat(harness.grayscale.gray).isFalse()
    }

    @Test
    fun `un juego no pone el gris`() = runTest(dispatcher) {
        val harness = harness(app(JUEGO).copy(enabled = false))
        foreground(harness, JUEGO)
        tick(harness, Duration.ofMinutes(20).toMillis())

        assertThat(harness.overlay.isShowing).isFalse()
        assertThat(harness.grayscale.gray).isFalse()
    }

    @Test
    fun `con la pantalla apagada vuelve el color`() = runTest(dispatcher) {
        val harness = harness(app(TIKTOK).copy(enabled = false))
        foreground(harness, TIKTOK)
        assertThat(harness.grayscale.gray).isTrue()

        harness.coordinator.onScreenOff()
        runCurrent()
        assertThat(harness.grayscale.gray).isFalse()
    }

    @Test
    fun `pasar de TikTok a X seguido sigue en gris`() = runTest(dispatcher) {
        val harness = harness(
            app(TIKTOK).copy(enabled = false),
            second = app(X).copy(enabled = false),
        )
        foreground(harness, TIKTOK)
        assertThat(harness.grayscale.gray).isTrue()

        foreground(harness, X)

        assertThat(harness.grayscale.gray).isTrue()
    }

    @Test
    fun `stop olvida el scroll y el repaso de fondo devuelve el color`() = runTest(dispatcher) {
        val harness = harness(app(TIKTOK).copy(enabled = false))
        foreground(harness, TIKTOK)
        assertThat(harness.grayscale.gray).isTrue()

        harness.coordinator.stop()
        harness.grayscale.restore()

        assertThat(harness.grayscale.forgetCalls).isEqualTo(1)
        assertThat(harness.grayscale.gray).isFalse()
    }

    @Test
    fun `TikTok cuatro minutos y X seis minutos cierran el scroll`() = runTest(dispatcher) {
        val harness = harness(app(TIKTOK, mode = BlockMode.WHOLE_APP), second = app(X, mode = BlockMode.WHOLE_APP))
        enterScroll(harness, TIKTOK)
        tick(harness, Duration.ofMinutes(4).toMillis())
        assertThat(harness.overlay.isShowing).isFalse()
        assertThat(harness.scrollStore.state.spent).isEqualTo(Duration.ofMinutes(4))

        harness.coordinator.onForeground(service, ForegroundApp(X, null))
        runCurrent()
        enterPickerSession(harness, 10)
        tick(harness, Duration.ofMinutes(6).toMillis())

        assertThat(harness.overlay.isShowing).isTrue()
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.SCROLL)
        assertThat(harness.overlay.request!!.packageName).isEqualTo(X)
        assertThat(harness.scrollStore.state.shifts).isEqualTo(1)
        assertThat(harness.scrollStore.state.spent).isEqualTo(Duration.ZERO)
    }

    @Test
    fun `una app apagada o con la pausa apagada se cierra igual`() = runTest(dispatcher) {
        val configs = listOf(
            app(TIKTOK, mode = BlockMode.WHOLE_APP).copy(enabled = false),
            app(TIKTOK, mode = BlockMode.WHOLE_APP).copy(pauseEnabled = false),
        )
        for (config in configs) {
            val harness = harness(config)
            foreground(harness, TIKTOK)
            tick(harness, Duration.ofMinutes(10).toMillis())

            assertThat(harness.overlay.isShowing).isTrue()
            assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.SCROLL)
        }
    }

    @Test
    fun `Shorts cerrado y YouTube normal abierto`() = runTest(dispatcher) {
        val shorts = harness(app(YOUTUBE).copy(enabled = false), detection = surface(SurfaceType.SHORTS))
        foreground(shorts, YOUTUBE)
        tick(shorts, Duration.ofMinutes(10).toMillis())
        assertThat(shorts.overlay.request!!.reason).isEqualTo(PauseReason.SCROLL)
        assertThat(shorts.overlay.request!!.surface).isEqualTo(SurfaceType.SHORTS)

        val normal = harness(app(YOUTUBE), detection = null)
        foreground(normal, YOUTUBE)
        tick(normal, Duration.ofMinutes(20).toMillis())
        assertThat(normal.overlay.isShowing).isFalse()
        assertThat(normal.scrollStore.state).isEqualTo(ScrollState())
    }

    @Test
    fun `Reels cerrado aunque quede una sesion viva`() = runTest(dispatcher) {
        val harness = harness(
            app(TIKTOK, mode = BlockMode.WHOLE_APP).copy(enabled = false),
            second = app(INSTAGRAM),
            detection = surface(SurfaceType.REELS),
        )
        foreground(harness, TIKTOK)
        tick(harness, Duration.ofMinutes(4).toMillis())
        assertThat(harness.scrollStore.state.spent).isEqualTo(Duration.ofMinutes(4))

        harness.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))
        runCurrent()
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.SURFACE)
        enterPickerSession(harness, 10)
        assertThat(harness.coordinator.hasSessionForTesting(INSTAGRAM)).isTrue()

        tick(harness, Duration.ofMinutes(6).toMillis())

        assertThat(harness.coordinator.hasSessionForTesting(INSTAGRAM)).isFalse()
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.SCROLL)
        assertThat(harness.overlay.request!!.surface).isEqualTo(SurfaceType.REELS)
    }

    @Test
    fun `X se cierra entero aunque en el catalogo sea por superficies`() = runTest(dispatcher) {
        val harness = harness(app(X, mode = BlockMode.SURFACE).copy(enabled = false))
        foreground(harness, X)
        tick(harness, Duration.ofMinutes(10).toMillis())

        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.SCROLL)
        assertThat(harness.overlay.request!!.surface).isNull()
        harness.overlay.click(PauseAction.EXITED)
        runCurrent()
        assertThat(harness.home.calls).isEqualTo(1)
    }

    @Test
    fun `no cuenta tiempo con la pausa encima`() = runTest(dispatcher) {
        val harness = harness(app(TIKTOK, mode = BlockMode.WHOLE_APP))
        foreground(harness, TIKTOK)
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.APP_OPEN)

        repeat(3) { tick(harness, 3_000) }

        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.APP_OPEN)
        assertThat(harness.scrollStore.state.spent).isEqualTo(Duration.ZERO)
        assertThat(harness.scrollStore.state.shifts).isEqualTo(0)
    }

    @Test
    fun `el pulso muere al salir de la app`() = runTest(dispatcher) {
        val harness = harness(app(TIKTOK, mode = BlockMode.WHOLE_APP).copy(enabled = false))
        runCurrent()
        val scopeJob = backgroundScope.coroutineContext[Job]!!
        val baselineChildren = scopeJob.children.count { it.isActive }
        foreground(harness, TIKTOK)
        tick(harness, Duration.ofMinutes(4).toMillis())
        assertThat(harness.scrollStore.state.spent).isEqualTo(Duration.ofMinutes(4))

        harness.coordinator.onForegroundLost()
        runCurrent()
        assertThat(scopeJob.children.count { it.isActive }).isEqualTo(baselineChildren)
        harness.clock.instant = harness.clock.now().plusSeconds(600)
        advanceTimeBy(10_000)
        runCurrent()

        assertThat(harness.overlay.isShowing).isFalse()
        assertThat(harness.scrollStore.state.spent).isEqualTo(Duration.ofMinutes(4))
        assertThat(harness.scrollStore.state.shifts).isEqualTo(0)
    }

    @Test
    fun `el tiempo fuera con la app en segundo plano no cuenta`() = runTest(dispatcher) {
        assertTimeAwayNotCounted { it.coordinator.onForegroundLost() }
    }

    @Test
    fun `el tiempo con la pantalla apagada no cuenta`() = runTest(dispatcher) {
        assertTimeAwayNotCounted { it.coordinator.onScreenOff() }
    }

    private suspend fun TestScope.assertTimeAwayNotCounted(leave: suspend (Harness) -> Unit) {
        val harness = harness(app(TIKTOK, mode = BlockMode.WHOLE_APP))
        foreground(harness, TIKTOK)
        harness.overlay.click(PauseAction.CONTINUED)
        runCurrent()
        harness.overlay.click(PauseAction.SESSION_STARTED, 10)
        runCurrent()
        tick(harness, Duration.ofMinutes(4).toMillis())
        assertThat(harness.scrollStore.state.spent).isEqualTo(Duration.ofMinutes(4))
        leave(harness)
        runCurrent()
        harness.clock.instant = harness.clock.now().plus(Duration.ofMinutes(30))
        foreground(harness, TIKTOK)
        tick(harness, 0)
        assertThat(harness.overlay.request?.reason).isNotEqualTo(PauseReason.SCROLL)
        assertThat(harness.scrollStore.state.spent).isEqualTo(Duration.ofMinutes(4))
        assertThat(harness.scrollStore.state.shifts).isEqualTo(0)
    }

    @Test
    fun `cerrar el cierre en TikTok va al inicio`() = runTest(dispatcher) {
        val harness = harness(app(TIKTOK, mode = BlockMode.WHOLE_APP).copy(enabled = false))
        foreground(harness, TIKTOK)
        tick(harness, Duration.ofMinutes(10).toMillis())
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.SCROLL)

        harness.overlay.click(PauseAction.EXITED)
        runCurrent()

        assertThat(harness.overlay.isShowing).isFalse()
        assertThat(harness.home.calls).isEqualTo(1)
        assertThat(harness.home.backCalls).isEqualTo(0)
        assertThat(harness.events.events.last().action).isEqualTo(PauseAction.BLOCKED)
    }

    @Test
    fun `cerrar el cierre en Reels hace atras`() = runTest(dispatcher) {
        val harness = harness(app(INSTAGRAM).copy(enabled = false), detection = surface(SurfaceType.REELS))
        foreground(harness, INSTAGRAM)
        tick(harness, Duration.ofMinutes(10).toMillis())
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.SCROLL)

        harness.overlay.click(PauseAction.EXITED)
        runCurrent()
        assertThat(harness.overlay.isShowing).isFalse()
        assertThat(harness.home.calls).isEqualTo(0)
        assertThat(harness.home.backCalls).isEqualTo(0)

        harness.coordinator.onForeground(service, ForegroundApp(INSTAGRAM, null))
        runCurrent()
        assertThat(harness.home.backCalls).isEqualTo(1)
        assertThat(harness.home.calls).isEqualTo(0)
    }

    @Test
    fun `con la hora automatica apagada el scroll esta cerrado`() = runTest(dispatcher) {
        val harness = harness(app(TIKTOK, mode = BlockMode.WHOLE_APP).copy(enabled = false))
        harness.clock.automatic = false
        foreground(harness, TIKTOK)
        tick(harness, Duration.ofMinutes(10).toMillis())

        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.SCROLL)
        assertThat(harness.overlay.request!!.reopenAt).isNull()
        assertThat(harness.scrollStore.saves).isEqualTo(0)
        assertThat(harness.notice.calls).isEqualTo(0)
    }

    @Test
    fun `un juego no se cierra`() = runTest(dispatcher) {
        val harness = harness(app(JUEGO, mode = BlockMode.WHOLE_APP).copy(enabled = false))
        foreground(harness, JUEGO)
        tick(harness, Duration.ofMinutes(20).toMillis())

        assertThat(harness.overlay.isShowing).isFalse()
        assertThat(harness.scrollStore.state).isEqualTo(ScrollState())
        assertThat(harness.scrollStore.saves).isEqualTo(0)
    }

    @Test
    fun `el cierre no se recrea a cada evento y se quita cuando abre la puerta`() = runTest(dispatcher) {
        val harness = harness(app(TIKTOK, mode = BlockMode.WHOLE_APP).copy(enabled = false))
        foreground(harness, TIKTOK)
        tick(harness, Duration.ofMinutes(10).toMillis())
        val shown = harness.events.events.count { it.action == PauseAction.SHOWN }

        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        runCurrent()
        assertThat(harness.overlay.isShowing).isTrue()
        assertThat(harness.events.events.count { it.action == PauseAction.SHOWN }).isEqualTo(shown)

        harness.overlay.lose()
        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        runCurrent()
        assertThat(harness.overlay.isShowing).isTrue()
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.SCROLL)

        harness.clock.instant = harness.clock.now().plusSeconds(3_601)
        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        runCurrent()
        assertThat(harness.overlay.isShowing).isFalse()
    }

    @Test
    fun `el turno que cruza las 21_00 se cierra solo con el pulso y sin ningun evento`() = runTest(dispatcher) {
        val harness = harness(app(TIKTOK, mode = BlockMode.WHOLE_APP).copy(enabled = false))
        harness.setClock(20, 58)
        foreground(harness, TIKTOK)
        assertThat(harness.overlay.isShowing).isFalse()

        harness.setClock(21, 1)
        advanceTimeBy(3_001)
        runCurrent()

        assertThat(harness.overlay.isShowing).isTrue()
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.SCROLL)
        assertThat(harness.overlay.request!!.reopenAt).isEqualTo(LocalTime.of(9, 0))
    }

    @Test
    fun `un solo aviso aunque el pulso pase veinte veces`() = runTest(dispatcher) {
        val harness = harness(
            app(TIKTOK).copy(enabled = false),
            scrollStore = scrollStore(Duration.ofMinutes(9)),
        )
        foreground(harness, TIKTOK)
        assertThat(harness.notice.calls).isEqualTo(1)

        repeat(20) {
            advanceTimeBy(3_001)
            runCurrent()
        }

        assertThat(harness.notice.calls).isEqualTo(1)
    }

    @Test
    fun `no avisa con 61 segundos`() = runTest(dispatcher) {
        val harness = harness(
            app(TIKTOK).copy(enabled = false),
            scrollStore = scrollStore(Duration.ofSeconds(539)),
        )
        foreground(harness, TIKTOK)

        assertThat(harness.notice.calls).isEqualTo(0)
    }

    @Test
    fun `avisa por las 21_00 igual que por el turno`() = runTest(dispatcher) {
        val turno = harness(
            app(TIKTOK).copy(enabled = false),
            scrollStore = scrollStore(Duration.ofMinutes(9)),
        )
        foreground(turno, TIKTOK)
        val noche = harness(app(TIKTOK).copy(enabled = false))
        noche.setClock(20, 59)
        foreground(noche, TIKTOK)

        assertThat(turno.notice.calls).isEqualTo(1)
        assertThat(noche.notice.calls).isEqualTo(1)
    }

    @Test
    fun `pasar de TikTok a X con 40 segundos no repite el aviso`() = runTest(dispatcher) {
        val harness = harness(
            app(TIKTOK).copy(enabled = false),
            second = app(X).copy(enabled = false),
            scrollStore = scrollStore(Duration.ofSeconds(560)),
        )
        foreground(harness, TIKTOK)
        assertThat(harness.notice.calls).isEqualTo(1)

        harness.clock.instant = harness.clock.now().plusSeconds(1)
        foreground(harness, X)

        assertThat(harness.notice.calls).isEqualTo(1)
    }

    @Test
    fun `pasar por Instagram normal con 40 segundos no repite el aviso al volver a TikTok`() = runTest(dispatcher) {
        val harness = harness(
            app(TIKTOK).copy(enabled = false),
            second = app(INSTAGRAM).copy(enabled = false),
            scrollStore = scrollStore(Duration.ofSeconds(560)),
        )
        foreground(harness, TIKTOK)
        assertThat(harness.notice.calls).isEqualTo(1)

        foreground(harness, INSTAGRAM)
        harness.clock.instant = harness.clock.now().plusSeconds(1)
        foreground(harness, TIKTOK)

        assertThat(harness.notice.calls).isEqualTo(1)
    }

    @Test
    fun `el turno siguiente vuelve a avisar`() = runTest(dispatcher) {
        val harness = harness(
            app(TIKTOK).copy(enabled = false),
            scrollStore = scrollStore(Duration.ofMinutes(9)),
        )
        foreground(harness, TIKTOK)
        assertThat(harness.notice.calls).isEqualTo(1)

        tick(harness, Duration.ofMinutes(1).toMillis())
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.SCROLL)
        tick(harness, Duration.ofMinutes(61).toMillis())
        assertThat(harness.overlay.isShowing).isFalse()
        tick(harness, 3_000)
        tick(harness, Duration.ofMinutes(9).toMillis())

        assertThat(harness.notice.calls).isEqualTo(2)
    }

    @Test
    fun `ni un juego ni Instagram normal avisan`() = runTest(dispatcher) {
        val harness = harness(
            app(JUEGO).copy(enabled = false),
            second = app(INSTAGRAM).copy(enabled = false),
            scrollStore = scrollStore(Duration.ofMinutes(9)),
        )
        foreground(harness, JUEGO)
        foreground(harness, INSTAGRAM)

        assertThat(harness.notice.calls).isEqualTo(0)
    }

    @Test
    fun `no avisa con la pausa encima`() = runTest(dispatcher) {
        val harness = harness(
            app(TIKTOK, mode = BlockMode.WHOLE_APP),
            scrollStore = scrollStore(Duration.ofMinutes(8)),
        )
        foreground(harness, TIKTOK)
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.APP_OPEN)

        harness.scrollStore.save(ScrollState(day = today, spent = Duration.ofMinutes(9)))
        advanceTimeBy(3_001)
        runCurrent()

        assertThat(harness.notice.calls).isEqualTo(0)
    }

    @Test
    fun `Instagram normal se abre a las 22_00 y Reels no`() = runTest(dispatcher) {
        val harness = harness(app(INSTAGRAM).copy(enabled = false))
        harness.setClock(22, 0)
        foreground(harness, INSTAGRAM)
        assertThat(harness.overlay.isShowing).isFalse()

        harness.detector.detection = surface(SurfaceType.REELS)
        foreground(harness, INSTAGRAM)

        assertThat(harness.overlay.isShowing).isTrue()
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.SCROLL)
        assertThat(harness.overlay.request!!.reopenAt).isEqualTo(LocalTime.of(9, 0))
    }

    @Test
    fun `los juegos no tienen horario`() = runTest(dispatcher) {
        val harness = harness(app(JUEGO, mode = BlockMode.WHOLE_APP).copy(enabled = false))
        harness.setClock(22, 0)
        foreground(harness, JUEGO)

        assertThat(harness.overlay.isShowing).isFalse()
        assertThat(harness.scrollStore.state).isEqualTo(ScrollState())
        assertThat(harness.scrollStore.saves).isEqualTo(0)
    }

    private fun Harness.setClock(hour: Int, minute: Int) {
        clock.instant = today.atTime(hour, minute).atZone(clock.zone).toInstant()
    }

    private fun scrollStore(spent: Duration) = FakeScrollStateStore(
        ScrollState(day = today, spent = spent),
    )

    private suspend fun TestScope.foreground(harness: Harness, packageName: String) {
        harness.coordinator.onForeground(service, ForegroundApp(packageName, null))
        runCurrent()
    }

    private suspend fun TestScope.enterScroll(harness: Harness, packageName: String) {
        foreground(harness, packageName)
        enterPickerSession(harness, 10)
    }

    private suspend fun TestScope.enterPickerSession(harness: Harness, minutes: Int) {
        val packageName = harness.overlay.request!!.packageName
        harness.overlay.click(PauseAction.CONTINUED)
        runCurrent()
        harness.overlay.click(PauseAction.SESSION_STARTED, minutes)
        runCurrent()
        foreground(harness, packageName)
    }

    private fun TestScope.tick(harness: Harness, millis: Long) {
        harness.clock.instant = harness.clock.now().plusMillis(millis)
        advanceTimeBy(3_001)
        runCurrent()
    }

    @Test
    fun `con el turno cerrado Instagram y YouTube normales siguen abiertos por evento y por pulso`() = runTest(dispatcher) {
        for (packageName in listOf(INSTAGRAM, YOUTUBE)) {
            val harness = harness(app(packageName), scrollStore = closedStore())
            foreground(harness, packageName)
            assertThat(harness.overlay.isShowing).isFalse()
            advanceTimeBy(3_001)
            runCurrent()
            assertThat(harness.overlay.isShowing).isFalse()
            assertThat(harness.overlay.request?.reason).isNotEqualTo(PauseReason.SCROLL)
        }
    }

    @Test
    fun `con la hora automatica apagada YouTube normal sigue abierto`() = runTest(dispatcher) {
        val harness = harness(app(YOUTUBE), scrollStore = closedStore())
        harness.clock.automatic = false
        foreground(harness, YOUTUBE)
        assertThat(harness.overlay.isShowing).isFalse()
        advanceTimeBy(3_001)
        runCurrent()
        assertThat(harness.overlay.isShowing).isFalse()
    }

    @Test
    fun `con sesion viva pasar de Reels al feed con eventos cada 500 ms deja de contar`() = runTest(dispatcher) {
        val harness = harness(app(INSTAGRAM), detection = surface(SurfaceType.REELS))
        foreground(harness, INSTAGRAM)
        enterPickerSession(harness, 10)
        assertThat(harness.coordinator.hasSessionForTesting(INSTAGRAM)).isTrue()
        harness.detector.detection = null
        harness.clock.instant = harness.clock.now().plusMillis(500)
        foreground(harness, INSTAGRAM)
        val spent = harness.scrollStore.state.spent
        assertThat(spent).isGreaterThan(Duration.ZERO)
        repeat(4) {
            harness.clock.instant = harness.clock.now().plusMillis(500)
            foreground(harness, INSTAGRAM)
        }
        assertThat(harness.scrollStore.state.spent).isEqualTo(spent)
        assertThat(harness.coordinator.hasSessionForTesting(INSTAGRAM)).isTrue()
    }

    @Test
    fun `tras cerrar Reels la gracia tras el atras evita reabrir el cierre`() = runTest(dispatcher) {
        val harness = harness(app(INSTAGRAM).copy(enabled = false), detection = surface(SurfaceType.REELS))
        foreground(harness, INSTAGRAM)
        tick(harness, Duration.ofMinutes(10).toMillis())
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.SCROLL)
        harness.overlay.click(PauseAction.EXITED)
        runCurrent()
        assertThat(harness.overlay.isShowing).isFalse()
        harness.clock.instant = harness.clock.now().plusMillis(500)
        foreground(harness, INSTAGRAM)
        assertThat(harness.home.backCalls).isEqualTo(1)
        foreground(harness, INSTAGRAM)
        assertThat(harness.overlay.isShowing).isFalse()
        harness.clock.instant = harness.clock.now().plusSeconds(3)
        foreground(harness, INSTAGRAM)
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.SCROLL)
    }

    @Test
    fun `el cierre de Reels sigue puesto aunque el detector devuelva null debajo`() = runTest(dispatcher) {
        val harness = harness(app(INSTAGRAM).copy(enabled = false), detection = surface(SurfaceType.REELS))
        foreground(harness, INSTAGRAM)
        tick(harness, Duration.ofMinutes(10).toMillis())
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.SCROLL)
        val shown = harness.events.events.count { it.action == PauseAction.SHOWN }
        harness.detector.detection = null
        foreground(harness, INSTAGRAM)
        assertThat(harness.overlay.isShowing).isTrue()
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.SCROLL)
        advanceTimeBy(3_001)
        runCurrent()
        assertThat(harness.overlay.isShowing).isTrue()
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.SCROLL)
        assertThat(harness.events.events.count { it.action == PauseAction.SHOWN }).isEqualTo(shown)
    }

    @Test
    fun `al vencer el cierre con la pantalla puesta el pulso la quita`() = runTest(dispatcher) {
        val harness = harness(app(INSTAGRAM).copy(enabled = false), detection = surface(SurfaceType.REELS))
        foreground(harness, INSTAGRAM)
        tick(harness, Duration.ofMinutes(10).toMillis())
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.SCROLL)
        harness.clock.instant = harness.clock.now().plusSeconds(3_601)
        advanceTimeBy(3_001)
        runCurrent()
        assertThat(harness.overlay.isShowing).isFalse()
    }

    @Test
    fun `elegir minutos empieza a contar sin esperar otro evento`() = runTest(dispatcher) {
        val harness = harness(app(TIKTOK, mode = BlockMode.WHOLE_APP))
        foreground(harness, TIKTOK)
        harness.overlay.click(PauseAction.CONTINUED)
        runCurrent()
        harness.overlay.click(PauseAction.SESSION_STARTED, 10)
        runCurrent()
        assertThat(harness.coordinator.hasSessionForTesting(TIKTOK)).isTrue()
        tick(harness, Duration.ofMinutes(10).toMillis())
        assertThat(harness.overlay.request!!.reason).isEqualTo(PauseReason.SCROLL)
    }

    private fun closedStore() = FakeScrollStateStore(
        ScrollState(
            day = today,
            shifts = 1,
            spent = Duration.ZERO,
            closedUntil = Instant.parse("2026-11-14T21:00:00Z"),
        ),
    )

    private companion object {
        const val TIKTOK = "com.zhiliaoapp.musically"
        const val X = "com.twitter.android"
        const val INSTAGRAM = "com.instagram.android"
        const val YOUTUBE = "com.google.android.youtube"
        const val JUEGO = "com.example.juego"
    }
}
