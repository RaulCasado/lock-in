package com.raul.lockin.ui.today

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.components.LockInPrimaryButton
import com.raul.lockin.core.designsystem.components.LockInTextButton
import com.raul.lockin.core.designsystem.theme.LockInTheme
import com.raul.lockin.core.domain.mode.ActiveMode
import com.raul.lockin.core.domain.mode.ModePhase
import com.raul.lockin.core.model.config.SoundWho
import com.raul.lockin.ui.common.ChoiceChips
import com.raul.lockin.ui.common.ScreenHeader
import com.raul.lockin.ui.common.durationLabel
import com.raul.lockin.ui.settings.HourFormat
import com.raul.lockin.ui.settings.SettingsBodyText
import com.raul.lockin.ui.settings.SettingsNoteText
import com.raul.lockin.ui.settings.SettingsSheet
import com.raul.lockin.ui.sound.openDndSettings
import com.raul.lockin.ui.sound.soundWhoLabel

internal enum class ModeSheet { BEDTIME, FOCUS }
internal enum class ModeAction { OPEN, BEDTIME, FOCUS, SOUND, CLOSE, SLEEP_NOW, WAKE, EXIT, STAY, FINISH, YES, NO }

private val BeforeOptions = listOf(0, 15, 30, 60, 90)
private val FirstOptions = listOf(15, 30, 60, 90)
private val FocusOptions = listOf(25, 50, 90, 0)
private val PhaseTitles =
    intArrayOf(R.string.goal_pre_sleep, R.string.mode_phase_sleeping, R.string.goal_first_hour, R.string.mode_phase_focus)
private val QuietPhrases =
    intArrayOf(R.string.mode_phrase_before, R.string.mode_phrase_sleeping, R.string.mode_phrase_first_hour, R.string.mode_phrase_focus)
private val OffPhrases = intArrayOf(
    R.string.mode_phrase_before,
    R.string.mode_phrase_sleeping_off,
    R.string.mode_phrase_first_hour_off,
    R.string.mode_phrase_focus_off,
)

@Composable
internal fun TodayModes(state: TodayUiState, onAction: (ModeAction) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        val mode = state.mode
        if (mode != null) {
            ModeRow(stringResource(PhaseTitles[mode.phase.ordinal]), timeText(mode, state)) {
                onAction(ModeAction.OPEN)
            }
        } else {
            val s = state.settings
            ModeRow(stringResource(R.string.mode_before_title), beforeText(s.beforeSleepMinutes)) { onAction(ModeAction.BEDTIME) }
            ModeRow(stringResource(R.string.mode_focus_title), focusText(s.focusMinutes)) { onAction(ModeAction.FOCUS) }
            ModeRow(stringResource(R.string.sound_title), stringResource(R.string.sound_change)) { onAction(ModeAction.SOUND) }
        }
    }
}

@Composable
private fun beforeText(minutes: Int): String =
    if (minutes == 0) stringResource(R.string.mode_now) else stringResource(R.string.mode_before_summary, minutes)

@Composable
private fun focusText(minutes: Int): String = if (minutes == 0) stringResource(R.string.mode_focus_endless) else minutesText(minutes)

@Composable
private fun minutesText(minutes: Int): String = stringResource(R.string.settings_minutes, minutes)

@Composable
private fun ModeRow(title: String, value: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick)) {
        TodayText(title)
        TodayText(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun ModeSheetContent(
    kind: ModeSheet,
    state: TodayUiState,
    onDismiss: () -> Unit,
    onStart: (Int, Int) -> Unit,
) {
    val s = state.settings
    var value by rememberSaveable(kind) {
        mutableIntStateOf(
            if (kind == ModeSheet.BEDTIME) {
                s.beforeSleepMinutes.takeIf { it in BeforeOptions } ?: 30
            } else {
                s.focusMinutes.takeIf { it in FocusOptions } ?: 50
            },
        )
    }
    var first by rememberSaveable(kind) { mutableIntStateOf(s.firstHourMinutes.takeIf { it in FirstOptions } ?: 60) }
    val title = stringResource(if (kind == ModeSheet.BEDTIME) R.string.mode_before_title else R.string.mode_focus_title)
    val context = LocalContext.current
    val dnd = state.setup?.dndAccessGranted == true
    val body = stringResource(
        if (kind == ModeSheet.BEDTIME) {
            R.string.mode_before_body
        } else if (dnd) {
            R.string.sound_focus_body
        } else {
            R.string.mode_focus_body
        },
    )
    SettingsSheet(title, onDismiss) { close ->
        SettingsNoteText(body, Modifier.padding(top = 12.dp))
        if (kind == ModeSheet.BEDTIME) {
            SettingsBodyText(stringResource(R.string.mode_before_when), Modifier.padding(top = 24.dp))
            val before: @Composable (Int) -> String = { if (it == 0) stringResource(R.string.mode_now) else minutesText(it) }
            ChoiceChips(BeforeOptions, { it == value }, before, { value = it }, Modifier.fillMaxWidth().padding(top = 8.dp))
            SettingsBodyText(stringResource(R.string.mode_before_first_hour), Modifier.padding(top = 24.dp))
            ChoiceChips(FirstOptions, { it == first }, { minutesText(it) }, { first = it }, Modifier.fillMaxWidth().padding(top = 8.dp))
        } else {
            SettingsBodyText(stringResource(R.string.mode_focus_duration), Modifier.padding(top = 24.dp))
            ChoiceChips(FocusOptions, { it == value }, { focusText(it) }, { value = it }, Modifier.fillMaxWidth().padding(top = 8.dp))
        }
        SettingsBodyText(stringResource(R.string.sound_can_sound), Modifier.padding(top = 24.dp))
        if (!dnd) {
            SettingsNoteText(stringResource(R.string.sound_no_dnd), Modifier.padding(top = 8.dp))
            LockInTextButton(stringResource(R.string.sound_grant), { context.openDndSettings() }, Modifier.fillMaxWidth())
        } else {
            SoundSummary(state, Modifier.padding(top = 8.dp))
        }
        val start = {
            onStart(value, first)
            close()
        }
        LockInPrimaryButton(stringResource(R.string.onboarding_finish), start, Modifier.fillMaxWidth().padding(top = 24.dp))
    }
}

@Composable
private fun SoundSummary(state: TodayUiState, modifier: Modifier = Modifier) {
    val s = state.settings
    Column(modifier) {
        if (s.callsWho != SoundWho.NOBODY) {
            TodayText(stringResource(R.string.sound_line, stringResource(R.string.sound_calls), soundWhoLabel(s.callsWho)))
        }
        if (s.repeatCallers) TodayText(stringResource(R.string.sound_repeat_who))
        if (s.messagesWho != SoundWho.NOBODY) {
            TodayText(
                stringResource(R.string.sound_line, stringResource(R.string.settings_messages_title), soundWhoLabel(s.messagesWho)),
            )
        }
        if (s.appAlertsEnabled && state.setup?.notificationListenerGranted == true) {
            state.soundAppLabels.forEach { TodayText(it) }
        }
        TodayText(stringResource(R.string.sound_alarms))
    }
}

@Composable
private fun ModeButtons(actions: List<Triple<Int, Boolean, ModeAction>>, onAction: (ModeAction) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        actions.forEach { (label, primary, action) ->
            val click = { onAction(action) }
            if (primary) {
                LockInPrimaryButton(stringResource(label), click, Modifier.fillMaxWidth())
            } else {
                LockInTextButton(stringResource(label), click, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
internal fun ModeScreen(state: TodayUiState, onAction: (ModeAction) -> Unit) {
    val mode = state.mode ?: return
    val exiting = state.exitRemaining
    val back = { onAction(if (exiting != null) ModeAction.STAY else ModeAction.CLOSE) }
    Dialog(back, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val dark = mode.phase == ModePhase.SLEEPING || isSystemInDarkTheme()
        val view = LocalView.current
        SideEffect {
            val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
        LockInTheme(darkTheme = dark) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(
                    Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 40.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    BackHandler(onBack = back)
                    val title = if (exiting != null) R.string.mode_exit_early else PhaseTitles[mode.phase.ordinal]
                    ScreenHeader(stringResource(title), if (exiting != null) null else timeText(mode, state))
                    if (exiting != null) {
                        TodayText(stringResource(R.string.mode_exit_detail))
                        TodayText(stringResource(R.string.mode_seconds, exiting), style = MaterialTheme.typography.displayLarge)
                        ModeButtons(listOf(Triple(R.string.mode_stay, true, ModeAction.STAY)), onAction)
                    } else if (state.modeQuestion) {
                        TodayText(stringResource(R.string.mode_wake_title), style = MaterialTheme.typography.headlineMedium)
                        TodayText(stringResource(R.string.mode_wake_detail))
                        val yes = Triple(R.string.mode_wake_yes, true, ModeAction.YES)
                        ModeButtons(listOf(yes, Triple(R.string.mode_wake_no, false, ModeAction.NO)), onAction)
                    } else {
                        val phrases = if (state.setup?.dndAccessGranted == true) QuietPhrases else OffPhrases
                        TodayText(stringResource(phrases[mode.phase.ordinal]))
                        ModeButtons(actionsFor(mode), onAction)
                    }
                }
            }
        }
    }
}

private fun actionsFor(mode: ActiveMode) = when (mode.phase) {
    ModePhase.BEFORE_SLEEP -> listOf(
        Triple(R.string.mode_sleep_now, true, ModeAction.SLEEP_NOW),
        Triple(R.string.mode_exit_early, false, ModeAction.EXIT),
    )

    ModePhase.SLEEPING -> listOf(
        Triple(R.string.mode_woke, true, ModeAction.WAKE),
        Triple(R.string.mode_exit_early, false, ModeAction.EXIT),
    )

    ModePhase.FIRST_HOUR -> listOf(Triple(R.string.mode_exit_early, true, ModeAction.EXIT))

    ModePhase.FOCUS -> listOf(
        if (mode.endsAt == null) {
            Triple(R.string.mode_finish, true, ModeAction.FINISH)
        } else {
            Triple(R.string.mode_exit_early, true, ModeAction.EXIT)
        },
    )
}

@Composable
private fun timeText(mode: ActiveMode, state: TodayUiState): String {
    val seconds = state.modeRemainingSec
    return when {
        mode.phase == ModePhase.SLEEPING -> stringResource(R.string.mode_since, state.modeSince?.format(HourFormat).orEmpty())
        seconds == null -> stringResource(R.string.mode_focus_endless)
        seconds < 60 -> stringResource(R.string.mode_seconds, seconds.toInt())
        else -> durationLabel(((seconds + 59) / 60).toInt())
    }
}
