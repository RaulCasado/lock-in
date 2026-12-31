package com.raul.lockin.a11y.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.raul.lockin.a11y.overlay.OverlayRequest
import com.raul.lockin.core.designsystem.theme.LockInTheme
import com.raul.lockin.core.model.pause.PauseAction
import com.raul.lockin.core.model.pause.PauseReason
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es")
class PauseActionsTest {

    @get:Rule
    val compose = createComposeRule()

    private val elapsed = mutableLongStateOf(0)
    private val actions = mutableListOf<PauseAction>()

    @Test
    fun `no se puede entrar hasta que la cuenta llega a cero`() = assertNoShortcut(ENTER, holdToContinue = false)

    @Test
    fun `el modo estricto tampoco adelanta la entrada`() = assertNoShortcut(HOLD, holdToContinue = true)

    @Test
    fun `cerrar funciona desde el primer instante`() {
        show(holdToContinue = false)

        compose.onNodeWithText(CLOSE).performClick()

        assertThat(actions).containsExactly(PauseAction.EXITED)
    }

    @Test
    fun `el cierre del scroll solo ofrece cerrar`() {
        show(holdToContinue = false, allowContinue = false)

        compose.onNodeWithText(ENTER).assertDoesNotExist()
        compose.onNodeWithText(HOLD).assertDoesNotExist()
        compose.onNodeWithText(CLOSE).performClick()

        assertThat(actions).containsExactly(PauseAction.EXITED)
    }

    @Test
    fun `al acabarse el tiempo seguir un rato espera la cuenta entera`() {
        show(holdToContinue = false, reason = PauseReason.SESSION_EXPIRED)
        compose.onNodeWithText(CLOSE).assertIsDisplayed()
        compose.onNodeWithText(MORE).assertDoesNotExist()
        compose.onNodeWithText(ENTER).assertDoesNotExist()

        elapsed.longValue = 9_999
        compose.onNodeWithText(MORE).assertDoesNotExist()
        compose.onNodeWithText(CLOSE).performClick()
        assertThat(actions).containsExactly(PauseAction.EXITED)

        elapsed.longValue = 10_000
        compose.onNodeWithText(MORE).assertIsDisplayed()
        compose.onNodeWithText(MORE).performClick()
        assertThat(actions).containsExactly(PauseAction.EXITED, PauseAction.CONTINUED)
    }

    private fun assertNoShortcut(continueLabel: String, holdToContinue: Boolean) {
        show(holdToContinue)
        for (millis in listOf(0L, 5_000L, 9_999L)) {
            elapsed.longValue = millis
            compose.onNodeWithText(continueLabel).assertDoesNotExist()
            holdWhereContinueWillAppear()
        }
        val closeBefore = compose.onNodeWithText(CLOSE).getUnclippedBoundsInRoot()

        elapsed.longValue = 10_000

        compose.onNodeWithText(continueLabel).assertIsDisplayed()
        assertWithMessage("«Cerrar» se mueve al aparecer «$continueLabel»: un toque para cerrar acabaría entrando. Reserva el hueco.")
            .that(compose.onNodeWithText(CLOSE).getUnclippedBoundsInRoot())
            .isEqualTo(closeBefore)
        assertWithMessage("Se ha entrado tocando el hueco del botón antes de que la cuenta llegue a cero.")
            .that(actions)
            .isEmpty()

        holdWhereContinueWillAppear()

        assertThat(actions).containsExactly(PauseAction.CONTINUED)
    }

    private fun holdWhereContinueWillAppear() {
        compose.onRoot().performTouchInput { down(bottomCenter - Offset(0f, 20f)) }
        compose.mainClock.advanceTimeBy(3_000)
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
    }

    private fun show(holdToContinue: Boolean, allowContinue: Boolean = true, reason: PauseReason = PauseReason.APP_OPEN) {
        val request = OverlayRequest(
            packageName = "com.example",
            appLabel = "Ejemplo",
            surface = null,
            message = "",
            durationSec = 10,
            allowContinue = allowContinue,
            holdToContinue = holdToContinue,
            reason = reason,
        )
        compose.setContent {
            LockInTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    PauseActions(request, elapsed, reduceMotion = true, { 10 }, { action, _ -> actions += action })
                }
            }
        }
    }

    private companion object {
        const val CLOSE = "Cerrar"
        const val ENTER = "Entrar"
        const val HOLD = "Mantén pulsado para entrar"
        const val MORE = "Seguir un rato"
    }
}
