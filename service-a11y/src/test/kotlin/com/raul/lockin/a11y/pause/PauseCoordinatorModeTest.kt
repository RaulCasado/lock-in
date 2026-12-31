package com.raul.lockin.a11y.pause

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.a11y.foreground.ForegroundApp
import com.raul.lockin.a11y.overlay.OverlayKind
import com.raul.lockin.a11y.testing.surface
import com.raul.lockin.core.domain.mode.ModePhase
import com.raul.lockin.core.domain.mode.ModeState
import com.raul.lockin.core.domain.mode.startBeforeSleep
import com.raul.lockin.core.domain.mode.startFocus
import com.raul.lockin.core.domain.scroll.ScrollState
import com.raul.lockin.core.model.config.BlockMode
import com.raul.lockin.core.model.config.ScrollClosure
import com.raul.lockin.core.model.pause.PauseAction
import com.raul.lockin.core.model.pause.PauseReason
import com.raul.lockin.core.model.rules.SurfaceType
import java.time.Duration
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class PauseCoordinatorModeTest : PauseCoordinatorHarness() {

    @Test
    fun `cierra una app de ocio sin pausa y sin estar en appConfigs aunque el scroll este apagado`() = runTest(dispatcher) {
        val h = harness(app("com.other"), leisurePackages = listOf(LEISURE))
        h.configRepository.updateSettings { it.copy(scroll = ScrollClosure(enabled = false)) }
        h.modeStore.value = ModeState().startFocus(h.clock.now(), 50)
        runCurrent()

        h.coordinator.onForeground(service, ForegroundApp(LEISURE, null))
        runCurrent()

        assertThat(h.overlay.isShowing).isTrue()
        val request = h.overlay.request!!
        assertThat(request.reason).isEqualTo(PauseReason.MODE)
        assertThat(request.allowContinue).isFalse()
        assertThat(request.modePhase).isEqualTo(ModePhase.FOCUS)
        assertThat(request.modeUntil).isEqualTo(h.clock.now().plus(Duration.ofMinutes(50)))
    }

    @Test
    fun `nunca cierra ignoradas telefono ni Lock In`() = runTest(dispatcher) {
        for (pkg in listOf("com.android.settings", "com.android.dialer", "com.raul.lockin")) {
            val h = harness(app("com.other"), leisurePackages = listOf(pkg))
            h.configRepository.updateSettings { it.copy(scroll = ScrollClosure(enabled = false)) }
            h.modeStore.value = ModeState().startFocus(h.clock.now(), 50)
            runCurrent()

            h.coordinator.onForeground(service, ForegroundApp(pkg, null))
            runCurrent()

            assertThat(h.overlay.isShowing).isFalse()
        }
    }

    @Test
    fun `en YouTube solo cierra Shorts y deja el resto`() = runTest(dispatcher) {
        val youtube = "com.google.android.youtube"
        val h = harness(app(youtube).copy(enabled = false), detection = surface(SurfaceType.SHORTS))
        h.configRepository.updateSettings { it.copy(scroll = ScrollClosure(enabled = false)) }
        h.modeStore.value = ModeState().startFocus(h.clock.now(), 50)
        runCurrent()
        h.coordinator.onForeground(service, ForegroundApp(youtube, null))
        runCurrent()
        assertThat(h.overlay.request!!.reason).isEqualTo(PauseReason.MODE)
        assertThat(h.overlay.request!!.surface).isEqualTo(SurfaceType.SHORTS)

        h.overlay.click(PauseAction.EXITED, 0)
        h.detector.detection = null
        runCurrent()
        h.coordinator.onForeground(service, ForegroundApp(youtube, null))
        runCurrent()
        assertThat(h.overlay.isShowing).isFalse()
    }

    @Test
    fun `un modo que empieza con la app delante la cierra al momento`() = runTest(dispatcher) {
        val h = harness(app("com.other"), leisurePackages = listOf(LEISURE))
        h.configRepository.updateSettings { it.copy(scroll = ScrollClosure(enabled = false)) }
        h.coordinator.onForeground(service, ForegroundApp(LEISURE, null))
        runCurrent()
        assertThat(h.overlay.isShowing).isFalse()

        h.modeStore.value = ModeState().startFocus(h.clock.now(), 50)
        runCurrent()

        assertThat(h.overlay.isShowing).isTrue()
        assertThat(h.overlay.request!!.reason).isEqualTo(PauseReason.MODE)
    }

    @Test
    fun `cuando el modo termina el bloqueo se quita solo`() = runTest(dispatcher) {
        val h = harness(app("com.other"), leisurePackages = listOf(LEISURE))
        h.configRepository.updateSettings { it.copy(scroll = ScrollClosure(enabled = false)) }
        h.modeStore.value = ModeState().startFocus(h.clock.now(), 10)
        runCurrent()
        h.coordinator.onForeground(service, ForegroundApp(LEISURE, null))
        runCurrent()
        assertThat(h.overlay.isShowing).isTrue()

        h.clock.instant = h.clock.now().plus(Duration.ofMinutes(11))
        advanceTimeBy(3_001)
        runCurrent()

        assertThat(h.overlay.isShowing).isFalse()
    }

    @Test
    fun `sin modo no se mira nada mientras una app normal esta delante`() = runTest(dispatcher) {
        val h = harness(app("com.other"))
        h.coordinator.onForeground(service, ForegroundApp("com.other", null))
        runCurrent()
        val reads = h.modeStore.reads

        advanceTimeBy(60_000)
        runCurrent()

        assertThat(h.modeStore.reads).isEqualTo(reads)
    }

    @Test
    fun `al acabar el modo sale la pausa normal de la app y no se entra sin ella`() = runTest(dispatcher) {
        val h = harness(app(LEISURE, mode = BlockMode.WHOLE_APP), leisurePackages = listOf(LEISURE))
        h.modeStore.value = ModeState().startFocus(h.clock.now(), 10)
        runCurrent()
        h.coordinator.onForeground(service, ForegroundApp(LEISURE, null))
        runCurrent()
        assertThat(h.overlay.request!!.reason).isEqualTo(PauseReason.MODE)

        h.clock.instant = h.clock.now().plus(Duration.ofMinutes(11))
        advanceTimeBy(3_001)
        runCurrent()

        assertThat(h.overlay.isShowing).isTrue()
        assertThat(h.overlay.request!!.reason).isEqualTo(PauseReason.APP_OPEN)
    }

    @Test
    fun `cerrar lleva al inicio y el cierre no vuelve a salir mientras se va`() = runTest(dispatcher) {
        val h = harness(app("com.other"), leisurePackages = listOf(LEISURE))
        h.modeStore.value = ModeState().startFocus(h.clock.now(), 50)
        runCurrent()
        h.coordinator.onForeground(service, ForegroundApp(LEISURE, null))
        runCurrent()

        h.overlay.click(PauseAction.EXITED, 0)
        runCurrent()
        assertThat(h.home.calls).isEqualTo(1)
        h.coordinator.onForeground(service, ForegroundApp(LEISURE, null))
        runCurrent()
        assertThat(h.overlay.isShowing).isFalse()

        h.clock.instant = h.clock.now().plusSeconds(3)
        advanceTimeBy(3_001)
        runCurrent()
        assertThat(h.overlay.isShowing).isTrue()
    }

    @Test
    fun `la sesion de otra app que se acaba no tapa el cierre del modo`() = runTest(dispatcher) {
        val h = harness(app("com.other", mode = BlockMode.WHOLE_APP), leisurePackages = listOf(LEISURE))
        h.coordinator.onForeground(service, ForegroundApp("com.other", null))
        runCurrent()
        h.overlay.click(PauseAction.CONTINUED, 10)
        runCurrent()
        h.overlay.click(PauseAction.SESSION_STARTED, 1)
        runCurrent()
        h.modeStore.value = ModeState().startFocus(h.clock.now(), 50)
        h.coordinator.onForeground(service, ForegroundApp(LEISURE, null))
        runCurrent()

        h.clock.instant = h.clock.now().plusSeconds(61)
        advanceTimeBy(61_000)
        runCurrent()

        assertThat(h.overlay.request!!.packageName).isEqualTo(LEISURE)
        assertThat(h.overlay.request!!.reason).isEqualTo(PauseReason.MODE)
    }

    @Test
    fun `la pregunta aguanta aunque llegue otra app y al contestar esa app se cierra`() = runTest(dispatcher) {
        val h = harness(app("com.other"), leisurePackages = listOf(LEISURE))
        h.modeStore.value = ModeState().startBeforeSleep(h.clock.now().minus(Duration.ofHours(3)), 0)
        runCurrent()
        h.coordinator.onScreenOff()
        h.coordinator.onUserPresent()
        runCurrent()

        for (pkg in listOf("com.launcher", LEISURE)) {
            h.coordinator.onForeground(service, ForegroundApp(pkg, null))
            runCurrent()
            assertThat(h.overlay.isShowing).isTrue()
            assertThat(h.overlay.request!!.kind).isEqualTo(OverlayKind.WAKE_QUESTION)
        }
        assertThat(h.events.events).isEmpty()

        h.overlay.click(PauseAction.CONTINUED, 0)
        runCurrent()
        assertThat(h.overlay.isShowing).isTrue()
        assertThat(h.overlay.request!!.reason).isEqualTo(PauseReason.MODE)
        assertThat(h.overlay.request!!.packageName).isEqualTo(LEISURE)
        assertThat(h.overlay.request!!.kind).isEqualTo(OverlayKind.PAUSE)
    }

    @Test
    fun `apagar la pantalla con la pregunta puesta no apunta una pausa`() = runTest(dispatcher) {
        val h = harness(app("com.other"))
        h.modeStore.value = ModeState().startBeforeSleep(h.clock.now().minus(Duration.ofHours(3)), 0)
        runCurrent()
        h.coordinator.onUserPresent()
        runCurrent()
        h.coordinator.onScreenOff()
        runCurrent()

        assertThat(h.overlay.isShowing).isFalse()
        assertThat(h.events.events).isEmpty()
        h.coordinator.onForeground(service, ForegroundApp("com.other", null))
        runCurrent()
        assertThat(h.overlay.request!!.kind).isEqualTo(OverlayKind.WAKE_QUESTION)
        assertThat(h.overlay.isShowing).isTrue()
    }

    @Test
    fun `el modo manda sobre el cierre del scroll y el tiempo no se gasta`() = runTest(dispatcher) {
        val tiktok = "com.zhiliaoapp.musically"
        val h = harness(app(tiktok, mode = BlockMode.WHOLE_APP).copy(enabled = false))
        h.modeStore.value = ModeState().startBeforeSleep(h.clock.now(), 0)
        runCurrent()
        h.coordinator.onForeground(service, ForegroundApp(tiktok, null))
        runCurrent()

        assertThat(h.overlay.request!!.reason).isEqualTo(PauseReason.MODE)
        assertThat(h.overlay.request!!.modePhase).isEqualTo(ModePhase.SLEEPING)
        repeat(4) {
            h.clock.instant = h.clock.now().plus(Duration.ofMinutes(3))
            advanceTimeBy(3_001)
            runCurrent()
        }
        assertThat(h.scrollStore.state).isEqualTo(ScrollState())
        assertThat(h.overlay.request!!.reason).isEqualTo(PauseReason.MODE)
    }

    @Test
    fun `la pregunta sale al desbloquear a las tres horas y no a las dos`() = runTest(dispatcher) {
        val h = harness(app("com.other"))
        h.modeStore.value = ModeState().startBeforeSleep(h.clock.now().minus(Duration.ofHours(2)), 0)
        runCurrent()
        h.coordinator.onUserPresent()
        runCurrent()
        assertThat(h.overlay.isShowing).isFalse()

        h.modeStore.value = ModeState().startBeforeSleep(h.clock.now().minus(Duration.ofHours(3)), 0)
        runCurrent()
        h.coordinator.onUserPresent()
        runCurrent()
        assertThat(h.overlay.isShowing).isTrue()
        assertThat(h.overlay.request!!.kind).isEqualTo(OverlayKind.WAKE_QUESTION)
    }

    @Test
    fun `no sigo durmiendo la quita treinta minutos`() = runTest(dispatcher) {
        val h = harness(app("com.other"))
        h.modeStore.value = ModeState().startBeforeSleep(h.clock.now().minus(Duration.ofHours(3)), 0)
        runCurrent()
        h.coordinator.onUserPresent()
        runCurrent()
        h.overlay.click(PauseAction.CONTINUED, 0)
        runCurrent()
        assertThat(h.overlay.isShowing).isFalse()

        h.clock.instant = h.clock.now().plus(Duration.ofMinutes(29))
        h.coordinator.onUserPresent()
        runCurrent()
        assertThat(h.overlay.isShowing).isFalse()

        h.clock.instant = h.clock.now().plus(Duration.ofMinutes(1))
        h.coordinator.onUserPresent()
        runCurrent()
        assertThat(h.overlay.isShowing).isTrue()
    }

    @Test
    fun `si empiezo el dia anota la noche y arranca la primera hora`() = runTest(dispatcher) {
        val h = harness(app("com.other"))
        val bed = h.clock.now().minus(Duration.ofHours(3))
        h.modeStore.value = ModeState().startBeforeSleep(bed, 0)
        runCurrent()
        h.coordinator.onUserPresent()
        runCurrent()
        h.overlay.click(PauseAction.EXITED, 0)
        runCurrent()

        val state = h.modeStore.value
        assertThat(state.phase).isEqualTo(ModePhase.FIRST_HOUR)
        assertThat(state.nights).hasSize(1)
        assertThat(state.nights.single().asleepAt).isEqualTo(bed)
        assertThat(state.nights.single().wokeAt).isEqualTo(h.clock.now())
        assertThat(state.nights.single().date).isEqualTo(LocalDate.of(2026, 11, 14))
    }

    @Test
    fun `despues de dieciseis horas no pregunta ni queda nada`() = runTest(dispatcher) {
        val h = harness(app("com.other"))
        h.modeStore.value = ModeState().startBeforeSleep(h.clock.now().minus(Duration.ofHours(17)), 0)
        runCurrent()
        h.coordinator.onUserPresent()
        runCurrent()
        assertThat(h.overlay.isShowing).isFalse()
    }
}

private const val LEISURE = "com.example.leisure"
