package com.raul.lockin.ui.sound

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.theme.LockInTheme
import com.raul.lockin.core.domain.mode.ActiveMode
import com.raul.lockin.core.domain.mode.ModePhase
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.SoundWho
import com.raul.lockin.core.model.plan.DailyGoals
import com.raul.lockin.core.model.protection.AccessibilityState
import com.raul.lockin.core.platform.apps.InstalledApp
import com.raul.lockin.core.platform.setup.SetupSnapshot
import com.raul.lockin.core.platform.setup.UsageAccessStatus
import com.raul.lockin.ui.today.CheckInDraft
import com.raul.lockin.ui.today.ModeAction
import com.raul.lockin.ui.today.ModeScreen
import com.raul.lockin.ui.today.ModeSheet
import com.raul.lockin.ui.today.ModeSheetContent
import com.raul.lockin.ui.today.TodayContent
import com.raul.lockin.ui.today.TodayUiState
import java.time.Instant
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuietContentTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun hoySinModoTieneLaTerceraFilaQueAbreQuePuedeSonar() {
        var actions = emptyList<ModeAction>()
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                TodayContent(state(), false, {}, {}, {}, {}, {}, onModeAction = { actions = actions + it })
            }
        }

        composeRule.onNodeWithText("Qué puede sonar").assertIsDisplayed()
        composeRule.onNodeWithText("Cambiar").assertIsDisplayed()
        composeRule.onNodeWithText("Qué puede sonar").performClick()
        composeRule.runOnIdle { assertThat(actions).containsExactly(ModeAction.SOUND) }
    }

    @Test
    fun elBuscadorDeAppsEmpiezaDondeEmpiezaLaLista() {
        val state = sheetState(AppSettings(appAlertsEnabled = true), dnd = true, listener = true)
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                SoundContent(state, listOf(InstalledApp("com.example.chat", "Chat")), SoundActions())
            }
        }

        val search = composeRule.onNodeWithText("Buscar app").getUnclippedBoundsInRoot().left
        val row = composeRule.onNodeWithText("Chat", useUnmergedTree = true).getUnclippedBoundsInRoot().left
        assertThat(search.value).isWithin(1f).of(row.value)
    }

    @Test
    fun quePuedeSonarMuestraOpcionesAvisosYListaDeApps() {
        val state = sheetState(
            AppSettings(appAlertsEnabled = true, appAlertsPackages = listOf("com.example.chat")),
            dnd = true,
            listener = true,
        )
        val apps = listOf(InstalledApp("com.example.chat", "Chat"), InstalledApp("com.example.mapas", "Mapas"))
        var calls: SoundWho? = null
        var repeat: Boolean? = null
        var toggled: Pair<String, Boolean>? = null
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                SoundContent(
                    state,
                    apps,
                    SoundActions(
                        calls = { calls = it },
                        repeat = { repeat = it },
                        app = { pkg, on -> toggled = pkg to on },
                    ),
                )
            }
        }

        listOf(
            R.string.sound_intro,
            R.string.sound_calls,
            R.string.sound_repeat,
            R.string.settings_messages_title,
            R.string.sound_messages_note,
            R.string.sound_apps,
            R.string.sound_apps_choose,
            R.string.sound_apps_read,
            R.string.sound_apps_privacy,
            R.string.sound_favorites_note,
        ).forEach { composeRule.onNodeWithText(string(it)).assertIsDisplayed() }
        assertThat(composeRule.onAllNodesWithText("Favoritos").fetchSemanticsNodes()).hasSize(2)
        composeRule.onAllNodesWithText("Todos")[0].performClick()
        composeRule.onNodeWithText("Chat").assertIsDisplayed()
        composeRule.onNodeWithText("Mapas").performClick()
        composeRule.onNodeWithText(string(R.string.sound_repeat)).performClick()
        composeRule.runOnIdle {
            assertThat(calls).isEqualTo(SoundWho.ALL)
            assertThat(repeat).isFalse()
            assertThat(toggled).isEqualTo("com.example.mapas" to true)
        }
    }

    @Test
    fun sinPermisoDeNoMolestarAvisaYOfreceDarPermiso() {
        var granted = false
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                SoundContent(
                    sheetState(AppSettings(), dnd = false, listener = true),
                    emptyList(),
                    SoundActions(grant = { granted = true }),
                )
            }
        }

        composeRule.onNodeWithText(string(R.string.sound_no_dnd)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.sound_grant)).performClick()
        composeRule.runOnIdle { assertThat(granted).isTrue() }
    }

    @Test
    fun sinAccesoAListenerElInterruptorDeAppsPareceApagadoYNoEnseñaLista() {
        var enabled: Boolean? = null
        var listener = false
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                SoundContent(
                    sheetState(
                        AppSettings(appAlertsEnabled = true, appAlertsPackages = listOf("com.example.chat")),
                        dnd = true,
                        listener = false,
                    ),
                    listOf(InstalledApp("com.example.chat", "Chat")),
                    SoundActions(apps = { enabled = it }, listener = { listener = true }),
                )
            }
        }

        composeRule.onNodeWithText(string(R.string.sound_apps_choose)).assertIsOff()
        composeRule.onNodeWithText("Chat").assertDoesNotExist()
        composeRule.onNodeWithText(string(R.string.sound_apps_choose)).performClick()
        composeRule.runOnIdle {
            assertThat(enabled).isTrue()
            assertThat(listener).isTrue()
        }
    }

    @Test
    fun conAccesoElInterruptorDeAppsPuedeEstarEncendido() {
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                SoundContent(
                    sheetState(AppSettings(appAlertsEnabled = true), dnd = true, listener = true),
                    emptyList(),
                    SoundActions(),
                )
            }
        }

        composeRule.onNodeWithText(string(R.string.sound_apps_choose)).assertIsOn()
    }

    @Test
    fun conAppsElegidasPeroSinPermisoDeAvisarLoDiceYOfreceDarlo() {
        var asked = false
        val base = sheetState(AppSettings(appAlertsEnabled = true), dnd = true)
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                SoundContent(
                    base.copy(setup = base.setup?.copy(notificationsGranted = false)),
                    emptyList(),
                    SoundActions(alerts = { asked = true }),
                )
            }
        }

        composeRule.onNodeWithText(string(R.string.sound_no_alerts)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.sound_grant)).performClick()
        composeRule.runOnIdle { assertThat(asked).isTrue() }
    }

    @Test
    fun hojasMuestranLoQuePodraSonarSoloConPermiso() {
        val settings = AppSettings(
            callsWho = SoundWho.FAVORITES,
            messagesWho = SoundWho.CONTACTS,
            appAlertsEnabled = true,
            appAlertsPackages = listOf("com.example.chat"),
        )
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                ModeSheetContent(ModeSheet.FOCUS, sheetState(settings, dnd = true), {}, { _, _ -> })
            }
        }
        composeRule.onNodeWithText(string(R.string.sound_can_sound)).assertIsDisplayed()
        composeRule.onNodeWithText("Llamadas: Favoritos").assertIsDisplayed()
        composeRule.onNodeWithText("Quien llama dos veces: Suena").assertIsDisplayed()
        composeRule.onNodeWithText("Mensajes: Contactos").assertIsDisplayed()
        composeRule.onNodeWithText("Chat").assertIsDisplayed()
        composeRule.onNodeWithText("Alarmas: Siempre").assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.sound_focus_body)).assertIsDisplayed()
    }

    @Test
    fun hojaSinPermisoNoAfirmaQueCallaYEnsenaBoton() {
        var started = false
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                ModeSheetContent(ModeSheet.FOCUS, sheetState(AppSettings(), dnd = false), {}, { _, _ -> started = true })
            }
        }

        composeRule.onNodeWithText(string(R.string.sound_no_dnd)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.sound_grant)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.mode_focus_body)).assertIsDisplayed()
        composeRule.onNodeWithText("Llamadas: Favoritos").assertDoesNotExist()
        composeRule.onNodeWithText(string(R.string.onboarding_finish)).performClick()
        composeRule.runOnIdle { assertThat(started).isTrue() }
    }

    @Test
    fun conPermisoLaFraseDeDormirDiceQueSoloSuenaLoElegido() {
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                ModeScreen(
                    sheetState(AppSettings(), dnd = true).copy(mode = ActiveMode(ModePhase.SLEEPING, Instant.EPOCH, null)),
                    {},
                )
            }
        }
        composeRule.onNodeWithText("Solo suena lo que elegiste. Mirar la hora no cuenta como despertarse.").assertIsDisplayed()
    }

    @Test
    fun sinPermisoLaFraseDeDormirNoAfirmaQueCalla() {
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                ModeScreen(
                    sheetState(AppSettings(), dnd = false).copy(mode = ActiveMode(ModePhase.SLEEPING, Instant.EPOCH, null)),
                    {},
                )
            }
        }
        composeRule.onNodeWithText("El ocio y el scroll siguen cerrados.").assertIsDisplayed()
        composeRule.onNodeWithText("Solo suena lo que elegiste. Mirar la hora no cuenta como despertarse.").assertDoesNotExist()
    }

    private fun string(id: Int) = composeRule.activity.getString(id)

    private fun state() = TodayUiState(
        goals = DailyGoals(),
        settings = AppSettings(),
        metrics = TodayUiState.MetricsUi.NoData,
        checkIn = null,
        checkInPrefill = draft(),
        lastSyncLabel = null,
        todayLabel = "Sábado 14 nov",
    )

    private fun sheetState(settings: AppSettings, dnd: Boolean, listener: Boolean = true) = TodayUiState(
        goals = DailyGoals(),
        settings = settings,
        metrics = TodayUiState.MetricsUi.NoData,
        checkIn = null,
        checkInPrefill = draft(),
        lastSyncLabel = null,
        todayLabel = "Sábado 14 nov",
        setup = setup(dnd, listener),
        soundAppLabels = listOf("Chat"),
    )

    private fun draft() = CheckInDraft(
        date = LocalDate.of(2026, 11, 14),
        screenTimeMin = 0,
        unlocks = 0,
        leisureMin = 0,
        firstHourClean = false,
        nightClean = false,
        screenFreeBlock = false,
    )

    private fun setup(dnd: Boolean, listener: Boolean) = SetupSnapshot(
        usageAccess = UsageAccessStatus.GRANTED,
        hasRecentUsageData = true,
        notificationsGranted = true,
        accessibility = AccessibilityState.DISABLED,
        batteryUnrestricted = false,
        writeSecureSettingsGranted = false,
        dndAccessGranted = dnd,
        notificationListenerGranted = listener,
    )
}
