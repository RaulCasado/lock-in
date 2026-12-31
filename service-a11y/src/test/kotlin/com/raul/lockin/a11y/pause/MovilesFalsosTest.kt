package com.raul.lockin.a11y.pause

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.content.res.Resources
import android.graphics.Rect
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inputmethod.InputMethodInfo
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertWithMessage
import com.raul.lockin.a11y.detection.PackageVersionProvider
import com.raul.lockin.a11y.detection.SurfaceDetector
import com.raul.lockin.a11y.foreground.A11ySignal
import com.raul.lockin.a11y.foreground.ForegroundTracker
import com.raul.lockin.a11y.foreground.Prefilters
import com.raul.lockin.a11y.overlay.OverlayKind
import com.raul.lockin.a11y.overlay.OverlayRequest
import com.raul.lockin.a11y.overlay.PauseScreenModel
import com.raul.lockin.a11y.router.EventRouter
import com.raul.lockin.a11y.rules.AssetRuleRepository
import com.raul.lockin.a11y.screen.PauseScreen
import com.raul.lockin.core.designsystem.theme.LockInTheme
import com.raul.lockin.core.model.messages.DefaultMessages
import com.raul.lockin.core.model.pause.PauseAction
import com.raul.lockin.core.model.pause.PauseReason
import com.raul.lockin.core.model.rules.SurfaceType
import com.raul.lockin.core.platform.protection.AccessibilityHeartbeat
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val INSTAGRAM = "com.instagram.android"
private const val YOUTUBE = "com.google.android.youtube"
private const val LOCKIN = "com.raul.lockin"
private data class Movil(
    val nombre: String,
    val ancho: Int,
    val alto: Int,
    val inicio: String,
    val teclado: String,
    val panel: String,
)
private val MOVILES = listOf(
    Movil("Xiaomi", 1080, 2400, "com.miui.home", "com.sohu.inputmethod.sogou.xiaomi", "com.miui.misound"),
    Movil("Samsung", 1080, 2340, "com.sec.android.app.launcher", "com.samsung.android.honeyboard", "com.android.systemui"),
    Movil("Oppo", 1080, 2412, "com.android.launcher", "com.baidu.input_oppo", "com.android.systemui"),
    Movil("Vivo", 1260, 2800, "com.bbk.launcher2", "com.vivo.vivoime", "com.android.systemui"),
    Movil("Pixel", 1080, 2424, "com.google.android.apps.nexuslauncher", "com.google.android.inputmethod.latin", "com.android.systemui"),
)
private fun raizSimple(pkg: String, cls: String = "MainActivity"): AccessibilityNodeInfo =
    mockk<AccessibilityNodeInfo>(relaxed = true).also { root ->
        every { root.packageName } returns pkg
        every { root.className } returns cls
        every { root.findAccessibilityNodeInfosByViewId(any()) } returns emptyList()
        every { root.childCount } returns 0
    }
private fun ventana(
    pkg: String,
    root: AccessibilityNodeInfo = raizSimple(pkg),
    tipo: Int = AccessibilityWindowInfo.TYPE_APPLICATION,
    activa: Boolean = false,
    enfocada: Boolean = false,
    pip: Boolean = false,
    bounds: Rect = Rect(0, 0, 1080, 2400),
): AccessibilityWindowInfo = mockk<AccessibilityWindowInfo>(relaxed = true).also { window ->
    every { window.type } returns tipo
    every { window.isActive } returns activa
    every { window.isFocused } returns enfocada
    every { window.isInPictureInPictureMode } returns pip
    every { window.getBoundsInScreen(any()) } answers { firstArg<Rect>().set(bounds) }
    every { window.root } returns root
}
private fun senal(tipo: Int, pkg: String) = A11ySignal(tipo, pkg, "MainActivity", 1)
private val sinVersion = object : PackageVersionProvider {
    override fun longVersionCode(packageName: String): Long? = null
}
private fun comprobar(
    nombre: String,
    paso: String,
    mensaje: String,
    valor: Boolean,
) {
    assertWithMessage("$nombre · $paso: $mensaje").that(valor).isTrue()
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "es")
class MovilesFalsosTest : PauseCoordinatorHarness() {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var ventanas = listOf<AccessibilityWindowInfo>()
    private lateinit var routerActual: EventRouter

    @Test
    fun `Xiaomi recorre inicio Reels panel cerrar minutos y Shorts`() = recorrido(MOVILES[0])

    @Test
    fun `Samsung recorre inicio Reels panel cerrar minutos y Shorts`() = recorrido(MOVILES[1])

    @Test
    fun `Oppo recorre inicio Reels panel cerrar minutos y Shorts`() = recorrido(MOVILES[2])

    @Test
    fun `Vivo recorre inicio Reels panel cerrar minutos y Shorts`() = recorrido(MOVILES[3])

    @Test
    fun `Pixel recorre inicio Reels panel cerrar minutos y Shorts`() = recorrido(MOVILES[4])

    @Test
    fun `pantalla partida arriba detecta Reels`() = escena("mitad de arriba", 1080, 2400, 0, 1200)

    @Test
    fun `pantalla partida abajo detecta Reels`() = escena("mitad de abajo", 1080, 2400, 1200, 1200)

    @Test
    fun `plegable abierto 1812x2176 detecta Reels`() = escena("Plegable abierto", 1812, 2176)

    @Test
    fun `plegable cerrado 904x2316 detecta Reels`() = escena("Plegable cerrado", 904, 2316)
    private fun TestScope.mundo(movil: Movil, ancho: Int = movil.ancho, alto: Int = movil.alto): Harness {
        val prefiltros = Prefilters(prepararContexto(movil))
        val rules = AssetRuleRepository(context)
        val detector = SurfaceDetector(rules, sinVersion)
        homeNavigatorOverride = AndroidHomeNavigator()
        surfaceOverride = SurfaceDeps(detector, rules)
        val harness = harness(first = app(INSTAGRAM), second = app(YOUTUBE))
        every { service.resources } returns recursos(ancho, alto)
        val tracker = ForegroundTracker(prefiltros).apply { attach(service) }
        routerActual = EventRouter(tracker, harness.coordinator, AccessibilityHeartbeat())
        return harness
    }
    private fun ventanaApp(
        movil: Movil,
        pantalla: Pantalla,
        activa: Boolean = true,
        enfocada: Boolean = true,
    ) = ventana(INSTAGRAM, pantalla.root, activa = activa, enfocada = enfocada, bounds = Rect(0, 0, movil.ancho, movil.alto))

    private fun ventanaSistema(
        movil: Movil,
        pkg: String,
        cls: String,
        tipo: Int = AccessibilityWindowInfo.TYPE_APPLICATION,
        activa: Boolean = false,
        enfocada: Boolean = false,
    ) = ventana(pkg, raizSimple(pkg, cls), tipo = tipo, activa = activa, enfocada = enfocada, bounds = Rect(0, 0, movil.ancho, movil.alto))

    private suspend fun TestScope.evento(tipo: Int, pkg: String) {
        routerActual.processSignal(senal(tipo, pkg), service)
        runCurrent()
    }

    private fun recorrido(movil: Movil) = runTest(dispatcher) {
        val harness = mundo(movil)
        every { service.windows } answers { ventanas }
        var atras = 0
        every { service.performGlobalAction(any()) } answers {
            if (firstArg<Int>() == AccessibilityService.GLOBAL_ACTION_BACK) atras += 1
            true
        }
        val inicio = pantalla("instagram_inicio.tsv", INSTAGRAM, movil.ancho, movil.alto)
        val reels = pantalla("instagram_reels.tsv", INSTAGRAM, movil.ancho, movil.alto)
        ventanas = listOf(ventanaApp(movil, inicio))
        evento(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, INSTAGRAM)
        comprobar(movil.nombre, "1 inicio de Instagram", "no debería salir la pausa", !harness.overlay.isShowing)
        ventanas = listOf(ventanaApp(movil, reels))
        evento(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, INSTAGRAM)
        val pausaReels = harness.overlay.request
        comprobar(
            movil.nombre,
            "2 Reels",
            "no ha salido la pausa de Reels",
            harness.overlay.isShowing && pausaReels?.surface == SurfaceType.REELS &&
                pausaReels.reason == PauseReason.SURFACE && pausaReels.packageName == INSTAGRAM,
        )
        panelYTeclado(movil, harness, reels, pausaReels)
        harness.overlay.click(PauseAction.EXITED)
        runCurrent()
        ventanas = listOf(ventanaApp(movil, reels))
        evento(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, INSTAGRAM)
        evento(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, INSTAGRAM)
        comprobar(movil.nombre, "4 cerrar", "la orden de ir atrás ha salido $atras veces", atras == 1)
        harness.clock.instant = harness.clock.now().plusSeconds(3)
        evento(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, INSTAGRAM)
        comprobar(movil.nombre, "4 cerrar", "el margen tras cerrar deja volver la pausa", !harness.overlay.isShowing)
        ventanas = listOf(ventanaApp(movil, inicio))
        evento(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, INSTAGRAM)
        comprobar(movil.nombre, "4 volver al inicio de Instagram", "la pausa se repite", !harness.overlay.isShowing)
        comprobar(movil.nombre, "4 volver al inicio de Instagram", "la orden de ir atrás ha salido $atras veces", atras == 1)
        harness.clock.instant = harness.clock.now().plusSeconds(10)
        ventanas = listOf(ventanaApp(movil, reels))
        evento(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, INSTAGRAM)
        comprobar(movil.nombre, "5 entrar", "no sale la pausa para elegir minutos", harness.overlay.isShowing)
        harness.overlay.click(PauseAction.CONTINUED)
        runCurrent()
        comprobar(movil.nombre, "5 entrar", "no se abre la rueda de minutos", harness.overlay.request?.kind == OverlayKind.SESSION_PICKER)
        harness.overlay.click(PauseAction.SESSION_STARTED, 3)
        runCurrent()
        comprobar(
            movil.nombre,
            "5 minutos elegidos",
            "no se guardan los 3 minutos",
            harness.events.events.last { it.action == PauseAction.SESSION_STARTED }.durationSec == 180,
        )
        harness.clock.instant = harness.clock.now().plusSeconds(120)
        advanceTimeBy(120_000)
        runCurrent()
        evento(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, INSTAGRAM)
        comprobar(movil.nombre, "5 minutos elegidos", "la pausa vuelve antes de que se acaben", !harness.overlay.isShowing)
        harness.clock.instant = harness.clock.now().plusSeconds(61)
        advanceTimeBy(61_000)
        runCurrent()
        comprobar(
            movil.nombre,
            "5 minutos elegidos",
            "la pausa no vuelve al acabarse",
            harness.overlay.isShowing && harness.overlay.request?.reason == PauseReason.SESSION_EXPIRED,
        )
        shortsYVentanita(movil, harness)
    }

    private suspend fun TestScope.panelYTeclado(
        movil: Movil,
        harness: Harness,
        reels: Pantalla,
        pausa: OverlayRequest?,
    ) {
        val appDetras = ventanaApp(movil, reels, activa = false, enfocada = false)
        val propia = ventanaSistema(movil, LOCKIN, "PauseActivity")
        val panel = ventanaSistema(movil, movil.panel, "VolumePanel", AccessibilityWindowInfo.TYPE_SYSTEM)
        val mostradas = harness.events.events.count { it.action == PauseAction.SHOWN }
        val ocultadas = harness.overlay.hideCalls
        ventanas = listOf(ventanaSistema(movil, LOCKIN, "PauseActivity", activa = true, enfocada = true), appDetras)
        evento(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, LOCKIN)
        comprobar(movil.nombre, "3 ventana propia", "la pausa ha desaparecido", harness.overlay.isShowing)
        comprobar(movil.nombre, "3 ventana propia", "la cuenta ha empezado de nuevo", harness.overlay.request === pausa)
        val panelActivo = ventanaSistema(movil, movil.panel, "VolumePanel", AccessibilityWindowInfo.TYPE_SYSTEM, true, true)
        ventanas = listOf(panelActivo, propia, appDetras)
        evento(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, movil.panel)
        comprobar(movil.nombre, "3 panel de volumen", "la pausa ha desaparecido", harness.overlay.isShowing)
        comprobar(movil.nombre, "3 panel de volumen", "la cuenta ha empezado de nuevo", harness.overlay.request === pausa)
        ventanas = listOf(
            ventanaSistema(movil, movil.teclado, "InputMethod", AccessibilityWindowInfo.TYPE_INPUT_METHOD, true, true),
            panel,
            propia,
            appDetras,
        )
        evento(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, movil.teclado)
        advanceTimeBy(2_000)
        runCurrent()
        comprobar(movil.nombre, "3 teclado", "la pausa ha desaparecido", harness.overlay.isShowing)
        comprobar(movil.nombre, "3 teclado", "la cuenta ha empezado de nuevo", harness.overlay.request === pausa)
        comprobar(
            movil.nombre,
            "3 panel de volumen",
            "se ha contado otra pausa",
            harness.events.events.count { it.action == PauseAction.SHOWN } == mostradas,
        )
        comprobar(movil.nombre, "3 panel de volumen", "la pausa se ha ocultado", harness.overlay.hideCalls == ocultadas)
        ventanas = listOf(ventanaApp(movil, reels))
        evento(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, INSTAGRAM)
        comprobar(movil.nombre, "3 capa de respaldo", "la pausa ha desaparecido", harness.overlay.isShowing)
        comprobar(movil.nombre, "3 capa de respaldo", "la cuenta ha empezado de nuevo", harness.overlay.request === pausa)
    }

    private suspend fun TestScope.shortsYVentanita(movil: Movil, harness: Harness) {
        val shorts = pantalla("youtube_shorts.tsv", YOUTUBE, movil.ancho, movil.alto)
        ventanas = listOf(ventana(YOUTUBE, shorts.root, activa = true, enfocada = true, bounds = Rect(0, 0, movil.ancho, movil.alto)))
        evento(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, YOUTUBE)
        comprobar(
            movil.nombre,
            "6 Shorts",
            "no ha salido la pausa de Shorts",
            harness.overlay.isShowing && harness.overlay.request?.surface == SurfaceType.SHORTS,
        )
        val pipRoot = pantalla("youtube_shorts.tsv", YOUTUBE, 800, 1700).root
        val pipBounds = Rect(150, 350, 950, 2050)
        val pipTocada = ventana(YOUTUBE, pipRoot, activa = true, pip = true, bounds = pipBounds)
        val inicioFoco = ventana(movil.inicio, enfocada = true, bounds = Rect(0, 0, movil.ancho, movil.alto))
        ventanas = listOf(pipTocada, inicioFoco)
        evento(AccessibilityEvent.TYPE_WINDOWS_CHANGED, YOUTUBE)
        comprobar(movil.nombre, "6 tocar la ventanita con el inicio delante", "la pausa no se va", !harness.overlay.isShowing)
        harness.clock.instant = harness.clock.now().plusSeconds(10)
        val youtubeFoco = ventana(YOUTUBE, raizSimple(YOUTUBE), enfocada = true, bounds = Rect(0, 0, movil.ancho, movil.alto))
        ventanas = listOf(pipTocada, youtubeFoco)
        evento(AccessibilityEvent.TYPE_WINDOWS_CHANGED, YOUTUBE)
        advanceTimeBy(1_600)
        runCurrent()
        comprobar(movil.nombre, "6 tocar la ventanita con YouTube delante", "sale la pausa", !harness.overlay.isShowing)
    }

    private fun escena(
        nombre: String,
        ancho: Int,
        alto: Int,
        top: Int = 0,
        altoContenido: Int = alto,
    ) = runTest(dispatcher) {
        val harness = mundo(MOVILES[0], ancho, alto)
        every { service.windows } answers { ventanas }
        val bounds = Rect(0, top, ancho, top + altoContenido)
        val otra = if (altoContenido < alto) {
            listOf(
                ventana(YOUTUBE, bounds = if (top == 0) Rect(0, altoContenido, ancho, alto) else Rect(0, 0, ancho, top)),
            )
        } else {
            emptyList()
        }
        val inicio = pantalla("instagram_inicio.tsv", INSTAGRAM, ancho, altoContenido, 0, top)
        ventanas = listOf(ventana(INSTAGRAM, inicio.root, activa = true, enfocada = true, bounds = bounds)) + otra
        evento(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, INSTAGRAM)
        comprobar(nombre, "inicio de Instagram", "no debería salir la pausa", !harness.overlay.isShowing)
        val reels = pantalla("instagram_reels.tsv", INSTAGRAM, ancho, altoContenido, 0, top)
        ventanas = listOf(ventana(INSTAGRAM, reels.root, activa = true, enfocada = true, bounds = bounds)) + otra
        evento(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, INSTAGRAM)
        comprobar(nombre, "Reels", "la pausa no ha salido", harness.overlay.isShowing)
    }

    private fun prepararContexto(movil: Movil): Context {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val info = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply { packageName = movil.inicio }.also { it.name = "${movil.inicio}.Home" }
        }
        shadowOf(context.packageManager).setResolveInfosForIntent(home, listOf(info))
        val teclado = mockk<InputMethodInfo>()
        every { teclado.packageName } returns movil.teclado
        shadowOf(context.getSystemService(InputMethodManager::class.java)).setEnabledInputMethodInfoList(listOf(teclado))
        return context
    }

    private fun recursos(ancho: Int, alto: Int): Resources = mockk<Resources>().also { resources ->
        val metrics = DisplayMetrics().apply { widthPixels = ancho }.also { it.heightPixels = alto }
        every { resources.displayMetrics } returns metrics
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], fontScale = 2f, qualifiers = "es-w411dp-h891dp-xxhdpi")
class PausaLetraGrandeTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `letra grande 200 por ciento pantalla normal Cerrar se ve entero y se puede pulsar`() = cerrar("pantalla normal")

    @Test
    @Config(sdk = [35], fontScale = 2f, qualifiers = "es-w360dp-h640dp-xxhdpi")
    fun `letra grande 200 por ciento pantalla pequena Cerrar se ve entero y se puede pulsar`() = cerrar("pantalla pequeña")

    @Test
    fun `letra grande 200 por ciento pantalla normal Firme seguir se ve entero y se puede pulsar`() = mantener("pantalla normal")

    @Test
    @Config(sdk = [35], fontScale = 2f, qualifiers = "es-w360dp-h640dp-xxhdpi")
    fun `letra grande 200 por ciento pantalla pequena Firme seguir se ve entero y se puede pulsar`() = mantener("pantalla pequeña")

    private fun cerrar(etiqueta: String) {
        var accion: PauseAction? = null
        mostrar(hold = false, terminada = false) { accion = it }
        comprobarEntero("Cerrar", etiqueta)
        compose.onNodeWithText("Cerrar").performClick()
        assertWithMessage("Letra grande 200 % · $etiqueta: «Cerrar» no se puede pulsar").that(accion).isEqualTo(PauseAction.EXITED)
    }

    private fun mantener(etiqueta: String) {
        var accion: PauseAction? = null
        mostrar(hold = true, terminada = true) { accion = it }
        comprobarEntero(HOLD, etiqueta)
        compose.onNodeWithText(HOLD).performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(2_000)
        compose.onNodeWithText(HOLD).performTouchInput { up() }
        compose.waitForIdle()
        assertWithMessage("Letra grande 200 % · $etiqueta: «$HOLD» no se puede pulsar").that(accion).isEqualTo(PauseAction.CONTINUED)
    }

    private fun mostrar(hold: Boolean, terminada: Boolean, onAction: (PauseAction) -> Unit) {
        val request = OverlayRequest(
            packageName = INSTAGRAM,
            appLabel = "Instagram",
            surface = SurfaceType.REELS,
            message = DefaultMessages.all.maxBy { it.text.length }.text,
            durationSec = 10,
            allowContinue = true,
            holdToContinue = hold,
            reason = PauseReason.SURFACE,
        )
        val inicio = if (terminada) SystemClock.elapsedRealtime() - 11_000L else 0L
        compose.setContent {
            LockInTheme(darkTheme = true) { PauseScreen(PauseScreenModel(1, request, inicio), reduceMotion = true) { a, _ -> onAction(a) } }
        }
    }

    private fun comprobarEntero(texto: String, etiqueta: String) {
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val boton = compose.onNodeWithText(texto).assertIsDisplayed().getUnclippedBoundsInRoot()
        val entero = boton.left >= root.left && boton.right <= root.right && boton.top >= root.top && boton.bottom <= root.bottom
        assertWithMessage("Letra grande 200 % · $etiqueta: «$texto» no se ve entero").that(entero).isTrue()
    }

    private companion object {
        const val HOLD = "Mantén pulsado para entrar"
    }
}

// Esto no demuestra que un móvil real de esa marca no cierre Lock In por ahorro de batería.
