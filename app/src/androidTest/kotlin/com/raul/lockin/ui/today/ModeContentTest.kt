package com.raul.lockin.ui.today

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.theme.LockInTheme
import com.raul.lockin.core.domain.mode.ActiveMode
import com.raul.lockin.core.domain.mode.ModePhase
import com.raul.lockin.core.model.config.AppSettings
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ModeContentTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun enableAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()
    }

    @Test
    fun sinModoHoyMuestraLasDosFilas() {
        setContent(state()) {}

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.mode_before_title)).assertIsDisplayed()
        composeRule.onNodeWithText("30 min antes").assertIsDisplayed()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.mode_focus_title)).assertIsDisplayed()
        composeRule.onNodeWithText("50 min").assertIsDisplayed()
    }

    @Test
    fun antesDeDormirTieneSusDosBotones() {
        var actions = emptyList<ModeAction>()
        setContent(state(mode = ActiveMode(ModePhase.BEFORE_SLEEP, Instant.EPOCH, Instant.EPOCH.plusSeconds(1800)))) {
            actions = actions + it
        }

        composeRule.onNodeWithText("Antes de dormir").assertIsDisplayed()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.mode_sleep_now)).performClick()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.mode_exit_early)).performClick()
        composeRule.runOnIdle { assertThat(actions).containsExactly(ModeAction.SLEEP_NOW, ModeAction.EXIT).inOrder() }
    }

    @Test
    fun dormiendoMuestraSusBotonesYOscura() {
        setContent(state(mode = ActiveMode(ModePhase.SLEEPING, Instant.EPOCH, null))) {}

        composeRule.onNodeWithText("Estás durmiendo").assertIsDisplayed()
        composeRule.onNodeWithText("Desde las 23:30").assertIsDisplayed()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.mode_woke)).assertIsDisplayed()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.mode_exit_early)).assertIsDisplayed()
    }

    @Test
    fun concentradoSinFinTieneTerminar() {
        var actions = emptyList<ModeAction>()
        setContent(state(mode = ActiveMode(ModePhase.FOCUS, Instant.EPOCH, null))) { actions = actions + it }

        composeRule.onNodeWithText("Concentración").assertIsDisplayed()
        composeRule.onNodeWithText("Hasta que lo pare").assertIsDisplayed()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.mode_finish)).performClick()
        composeRule.runOnIdle { assertThat(actions).containsExactly(ModeAction.FINISH) }
    }

    @Test
    fun laPreguntaMuestraSiYNo() {
        var actions = emptyList<ModeAction>()
        setContent(state(mode = ActiveMode(ModePhase.SLEEPING, Instant.EPOCH, null), question = true)) { actions = actions + it }

        composeRule.onNodeWithText("¿Te has despertado?").assertIsDisplayed()
        composeRule.onNodeWithText("Han pasado más de 3 horas desde que te acostaste.").assertIsDisplayed()
        composeRule.onNodeWithText("Sí, empezar el día").performClick()
        composeRule.onNodeWithText("No, sigo durmiendo").performClick()
        composeRule.runOnIdle { assertThat(actions).containsExactly(ModeAction.YES, ModeAction.NO).inOrder() }
    }

    @Test
    fun salirAntesMuestraLaCuentaYMeQuedo() {
        var actions = emptyList<ModeAction>()
        setContent(state(mode = ActiveMode(ModePhase.FIRST_HOUR, Instant.EPOCH, Instant.EPOCH.plusSeconds(3600)), exit = 30)) {
            actions = actions + it
        }

        composeRule.onNodeWithText("Salir antes").assertIsDisplayed()
        composeRule.onNodeWithText("Hay que esperar la cuenta atrás entera. Puedes quedarte cuando quieras.").assertIsDisplayed()
        composeRule.onNodeWithText("30 s").assertIsDisplayed()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.mode_stay)).performClick()
        composeRule.runOnIdle { assertThat(actions).containsExactly(ModeAction.STAY) }
    }

    @Test
    fun conModoHoyMuestraLaFaseYLoQueQueda() {
        setContent(
            state(mode = ActiveMode(ModePhase.FOCUS, Instant.EPOCH, Instant.EPOCH.plusSeconds(3000)), remaining = 3000),
            today = true,
        ) {
        }

        composeRule.onNodeWithText("Concentración").assertIsDisplayed()
        composeRule.onNodeWithText("50 min").assertIsDisplayed()
    }

    private fun setContent(state: TodayUiState, today: Boolean = false, onAction: (ModeAction) -> Unit) {
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                if (state.mode != null && !today) {
                    ModeScreen(state, onAction)
                } else {
                    TodayContent(state, false, {}, {}, {}, {}, {}, onModeAction = onAction)
                }
            }
        }
        if (state.mode != null && !today) {
            composeRule.waitUntil(WINDOW_WAIT_MS) { composeRule.onNode(isDialog()).isDisplayed() }
        }
    }

    private fun state(
        mode: ActiveMode? = null,
        question: Boolean = false,
        remaining: Long? = null,
        exit: Int? = null,
    ) = TodayUiState(
        goals = com.raul.lockin.core.model.plan.DailyGoals(),
        settings = AppSettings(),
        metrics = TodayUiState.MetricsUi.NoData,
        checkIn = null,
        checkInPrefill = CheckInDraft(
            date = LocalDate.of(2026, 11, 14),
            screenTimeMin = 0,
            unlocks = 0,
            leisureMin = 0,
            firstHourClean = false,
            nightClean = false,
            screenFreeBlock = false,
        ),
        lastSyncLabel = null,
        todayLabel = "Sábado 14 nov",
        mode = mode,
        modeQuestion = question,
        modeRemainingSec = remaining,
        modeSince = LocalTime.of(23, 30),
        exitRemaining = exit,
    )

    private companion object {
        const val WINDOW_WAIT_MS = 5_000L
    }
}
