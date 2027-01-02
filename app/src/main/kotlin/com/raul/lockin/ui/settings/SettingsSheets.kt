package com.raul.lockin.ui.settings

import android.app.LocaleManager
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.raul.lockin.R
import com.raul.lockin.core.domain.config.PresetBehavior
import com.raul.lockin.core.domain.config.PresetResolver
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.Preset
import com.raul.lockin.core.model.config.ScrollClosure
import com.raul.lockin.core.model.config.Strictness
import com.raul.lockin.core.model.config.ThemeMode
import com.raul.lockin.core.platform.locale.AppLocaleStore
import com.raul.lockin.ui.common.ChoiceChips
import com.raul.lockin.ui.common.ToggleRow
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

internal val HourFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
internal val LeisureBudgetOptions: List<Int?> = listOf(null, 120, 180, 240, 300)

@Composable
internal fun LeisureBudgetSheet(onDismiss: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pending = state.pending?.takeIf { state.leisurePending }?.let { pendingLabel(leisureBudgetLabel(state.leisureBudgetMinutes), it) }
    LeisureBudgetSheetContent(state.leisureBudgetMinutes, viewModel::setLeisureBudget, onDismiss, pending)
}

@Composable
internal fun LeisureBudgetSheetContent(
    selected: Int?,
    onSelect: (Int?) -> Unit,
    onDismiss: () -> Unit,
    pending: String? = null,
) {
    SettingsSheet(title = stringResource(R.string.settings_leisure_budget), onDismiss = onDismiss) { close ->
        ChoiceChips(
            options = LeisureBudgetOptions,
            selected = { it == selected },
            label = { minutes ->
                if (minutes == null) {
                    stringResource(R.string.settings_leisure_budget_off)
                } else {
                    stringResource(R.string.settings_leisure_budget_hours, minutes / MINUTES_PER_HOUR)
                }
            },
            onSelected = { minutes ->
                onSelect(minutes)
                close()
            },
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        )
        pending?.let { SettingsNoteText(it, Modifier.padding(top = 12.dp)) }
    }
}

@Composable
internal fun IntensitySheet(onDismiss: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pending = state.pending?.takeIf { state.presetPending }?.let { pendingLabel(presetLabel(state.preset), it) }
    IntensitySheetContent(state.preset, viewModel::setPreset, onDismiss, pending)
}

@Composable
internal fun IntensitySheetContent(
    selected: Preset,
    onSelect: (Preset) -> Unit,
    onDismiss: () -> Unit,
    pending: String? = null,
) {
    SettingsSheet(title = stringResource(R.string.settings_preset), onDismiss = onDismiss) { close ->
        PresetOptions(selected, {
            onSelect(it)
            close()
        })
        pending?.let { SettingsNoteText(it, Modifier.padding(top = 12.dp)) }
    }
}

@Composable
internal fun PresetOptions(selected: Preset, onSelect: (Preset) -> Unit, rowModifier: (Preset) -> Modifier = { Modifier }) = Column {
    Preset.entries.forEach { preset ->
        SettingsRadioRow(
            label = presetLabel(preset),
            supporting = presetBehaviorLine(PresetResolver.behavior(preset)),
            selected = selected == preset,
            onClick = { onSelect(preset) },
            modifier = rowModifier(preset).padding(top = 4.dp),
        )
    }
}

@Composable
internal fun ThemeSheet(onDismiss: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ThemeSheetContent(state.themeMode, viewModel::setTheme, onDismiss)
}

@Composable
internal fun ThemeSheetContent(selected: ThemeMode, onSelect: (ThemeMode) -> Unit, onDismiss: () -> Unit) {
    SettingsSheet(title = stringResource(R.string.settings_theme_title), onDismiss = onDismiss) { close ->
        ThemeMode.entries.forEach { mode ->
            SettingsRadioRow(
                label = themeLabel(mode),
                selected = selected == mode,
                onClick = {
                    onSelect(mode)
                    close()
                },
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

internal enum class AppLanguage(val tag: String, @param:StringRes val labelRes: Int) {
    SYSTEM("", R.string.settings_language_system),
    SPANISH("es", R.string.settings_language_es),
    ENGLISH("en", R.string.settings_language_en),
}

@Composable
internal fun localeManager(): LocaleManager = LocalContext.current.getSystemService(LocaleManager::class.java)

internal fun LocaleManager.appLanguage(): AppLanguage =
    AppLanguage.entries.firstOrNull { it.tag == applicationLocales[0]?.language } ?: AppLanguage.SYSTEM

@Composable
internal fun LanguageSheet(onDismiss: () -> Unit) {
    val manager = localeManager()
    val context = LocalContext.current
    var picked by remember { mutableStateOf<AppLanguage?>(null) }
    // A new language recreates the screen, so apply it once the sheet is closed or it would come back open.
    val dismiss: () -> Unit = {
        onDismiss()
        picked?.let { AppLocaleStore.choose(context, it.tag) }
    }
    SettingsSheet(title = stringResource(R.string.settings_language_title), onDismiss = dismiss) { close ->
        AppLanguage.entries.forEach { language ->
            SettingsRadioRow(
                label = stringResource(language.labelRes),
                selected = manager.appLanguage() == language,
                onClick = {
                    picked = language
                    close()
                },
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
internal fun RemindersSheet(onDismiss: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RemindersSheetContent(state.settings, viewModel::updateReminder, onDismiss)
}

@Composable
internal fun HoursSheet(onDismiss: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    HoursSheetContent(state.settings, viewModel::updateSettings, onDismiss)
}

@Composable
internal fun RemindersSheetContent(s: AppSettings, onChange: (Boolean, (AppSettings) -> AppSettings) -> Unit, onDismiss: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val dayName = s.weeklyReminderDay.getDisplayName(TextStyle.FULL, locale).replaceFirstChar { it.titlecase(locale) }
    val pad = Modifier.padding(top = 12.dp)
    fun toggle(weekly: Boolean, on: Boolean) = onChange(weekly) {
        if (weekly) it.copy(weeklyReminderEnabled = on) else it.copy(dailyReminderEnabled = on)
    }
    fun hour(weekly: Boolean, h: Int) = onChange(weekly) {
        if (weekly) it.copy(weeklyReminderTime = LocalTime.of(h, 0)) else it.copy(dailyReminderTime = LocalTime.of(h, 0))
    }
    fun day(delta: Long) = onChange(true) { it.copy(weeklyReminderDay = it.weeklyReminderDay.plus(delta)) }
    SettingsSheet(title = stringResource(R.string.settings_reminders_title), onDismiss = onDismiss) {
        ToggleRow(stringResource(R.string.today_checkin_action), s.dailyReminderEnabled, { on -> toggle(false, on) }, pad)
        if (s.dailyReminderEnabled) HourStepperRow(s.dailyReminderTime.hour) { h -> hour(false, h) }
        ToggleRow(stringResource(R.string.reminders_weekly_title), s.weeklyReminderEnabled, { on -> toggle(true, on) }, pad)
        if (s.weeklyReminderEnabled) {
            StepperRow(stringResource(R.string.settings_reminder_day), dayName, onDecrease = { day(-1) }, onIncrease = { day(1) })
            HourStepperRow(s.weeklyReminderTime.hour) { h -> hour(true, h) }
        }
    }
}

@Composable
internal fun HoursSheetContent(s: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit, onDismiss: () -> Unit) {
    val start = stringResource(R.string.settings_hours_start)
    val end = stringResource(R.string.settings_hours_end)
    fun night(start: Boolean, delta: Int) {
        val current = (if (start) s.preSleepWindowStart else s.preSleepWindowEnd).hour
        val other = (if (start) s.preSleepWindowEnd else s.preSleepWindowStart).hour
        val next = Math.floorMod(current + delta, 24).let { if (it == other) Math.floorMod(it + delta, 24) else it }
        onUpdate { if (start) it.copy(preSleepWindowStart = LocalTime.of(next, 0)) else it.copy(preSleepWindowEnd = LocalTime.of(next, 0)) }
    }
    fun day(start: Boolean, next: Int) = onUpdate { if (start) it.copy(screenFreeStartHour = next) else it.copy(screenFreeEndHour = next) }
    SettingsSheet(title = stringResource(R.string.settings_hours_title), onDismiss = onDismiss) {
        SettingsNoteText(stringResource(R.string.settings_hours_note), Modifier.padding(top = 12.dp))
        SettingsBodyText(stringResource(R.string.settings_hours_night), Modifier.padding(top = 12.dp))
        StepperRow(start, hourText(s.preSleepWindowStart.hour), onDecrease = { night(true, -1) }, onIncrease = { night(true, 1) })
        StepperRow(end, hourText(s.preSleepWindowEnd.hour), onDecrease = { night(false, -1) }, onIncrease = { night(false, 1) })
        SettingsBodyText(stringResource(R.string.settings_hours_day), Modifier.padding(top = 12.dp))
        val (dayStart, dayEnd) = s.screenFreeStartHour to s.screenFreeEndHour
        StepperRow(start, hourText(dayStart), dayStart > 0, dayStart + 1 < dayEnd, { day(true, dayStart - 1) }, { day(true, dayStart + 1) })
        StepperRow(end, hourText(dayEnd), dayEnd - 1 > dayStart, dayEnd < 24, { day(false, dayEnd - 1) }, { day(false, dayEnd + 1) })
    }
}

@Composable
private fun HourStepperRow(hour: Int, onHour: (Int) -> Unit) = StepperRow(
    stringResource(R.string.settings_reminder_time),
    hourText(hour),
    onDecrease = { onHour(Math.floorMod(hour - 1, 24)) },
    onIncrease = { onHour(Math.floorMod(hour + 1, 24)) },
)
private val MinuteOptions = listOf(5, 10, 15, 20, 30)
private val ClosedOptions = listOf(30, 60, 120)
private val TimeOptions = listOf<Int?>(1, 2, 3, 5, null)

internal data class ScrollSheetUi(val scroll: ScrollClosure, val pending: String? = null)

@Composable
internal fun ScrollSheet(onDismiss: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pending = state.pending?.takeIf { state.scrollPending }?.let { pendingLabel(scrollLabel(state.scroll), it) }
    ScrollSheetContent(ScrollSheetUi(state.scroll, pending), { next -> viewModel.updateScroll { next } }, onDismiss)
}

@Composable
internal fun ScrollSheetContent(ui: ScrollSheetUi, onUpdate: (ScrollClosure) -> Unit, onDismiss: () -> Unit) {
    val s = ui.scroll
    val set = onUpdate
    val wide = Modifier.fillMaxWidth()
    SettingsSheet(title = stringResource(R.string.settings_scroll), onDismiss = onDismiss) {
        ToggleRow(
            title = stringResource(R.string.settings_scroll_enable),
            supporting = stringResource(R.string.settings_scroll_enable_note),
            checked = s.enabled,
            onCheckedChange = { set(s.copy(enabled = it)) },
            modifier = Modifier.padding(top = 12.dp),
        )
        ui.pending?.let { SettingsNoteText(it, Modifier.padding(top = 8.dp)) }
        if (s.enabled) {
            SettingsBodyText(stringResource(R.string.settings_scroll_minutes), Modifier.padding(top = 12.dp))
            ChoiceChips(MinuteOptions, { it == s.minutes }, { minutes(it) }, { set(s.copy(minutes = it)) }, wide)
            SettingsBodyText(stringResource(R.string.settings_scroll_closed), Modifier.padding(top = 12.dp))
            ChoiceChips(ClosedOptions, { it == s.closedMinutes }, { minutes(it) }, { set(s.copy(closedMinutes = it)) }, wide)
            SettingsBodyText(stringResource(R.string.settings_scroll_times), Modifier.padding(top = 12.dp))
            ChoiceChips(TimeOptions, { it == s.timesPerDay }, { timesChip(it) }, { set(s.copy(timesPerDay = it)) }, wide)
            SettingsBodyText(stringResource(R.string.settings_scroll_schedule), Modifier.padding(top = 12.dp))
            HourStepper(true, s, set)
            HourStepper(false, s, set)
        }
    }
}

@Composable
private fun minutes(value: Int): String = stringResource(R.string.settings_minutes, value)

@Composable
private fun timesChip(times: Int?): String = when (times) {
    null -> stringResource(R.string.settings_scroll_times_none)
    1 -> stringResource(R.string.settings_scroll_times_chip_one)
    else -> stringResource(R.string.settings_scroll_times_chip_many, times)
}

@Composable
private fun timesLabel(times: Int?, unlimited: Boolean): String = when (times) {
    null -> stringResource(if (unlimited) R.string.settings_scroll_times_unlimited else R.string.settings_scroll_times_none)
    1 -> stringResource(R.string.settings_scroll_times_one)
    else -> stringResource(R.string.settings_scroll_times_many, times)
}

@Composable
internal fun scrollLabel(scroll: ScrollClosure): String = if (!scroll.enabled) {
    stringResource(R.string.settings_scroll_off)
} else {
    stringResource(R.string.settings_scroll_value, scroll.minutes, timesLabel(scroll.timesPerDay, false))
}

@Composable
internal fun scrollSummary(scroll: ScrollClosure): String {
    val times = timesLabel(scroll.timesPerDay, true)
    return stringResource(R.string.settings_scroll_summary, scroll.minutes, times, "${scroll.opensHour}:00", "${scroll.closesHour}:00")
}

@Composable
private fun HourStepper(opens: Boolean, scroll: ScrollClosure, onUpdate: (ScrollClosure) -> Unit) {
    val value = if (opens) scroll.opensHour else scroll.closesHour
    val label = stringResource(if (opens) R.string.settings_scroll_opens else R.string.settings_scroll_closes)
    val canDecrease = if (opens) scroll.opensHour > 0 else scroll.closesHour - 1 > scroll.opensHour
    val canIncrease = if (opens) scroll.opensHour + 1 < scroll.closesHour else scroll.closesHour < 24
    fun change(next: Int) = onUpdate(if (opens) scroll.copy(opensHour = next) else scroll.copy(closesHour = next))
    StepperRow(label, hourText(value), canDecrease, canIncrease, { change(value - 1) }, { change(value + 1) })
}

@Composable
private fun StepperRow(
    label: String,
    value: String,
    canDecrease: Boolean = true,
    canIncrease: Boolean = true,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SettingsBodyText(label, Modifier.weight(1f))
        StepButton("−", stringResource(R.string.settings_scroll_decrease, label), canDecrease, onDecrease)
        SettingsBodyText(value, Modifier.padding(horizontal = 4.dp))
        StepButton("+", stringResource(R.string.settings_scroll_increase, label), canIncrease, onIncrease)
    }
}

@Composable
private fun StepButton(
    symbol: String,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IconButton(
        onClick,
        modifier = Modifier.size(48.dp).semantics { contentDescription = description },
        enabled = enabled,
    ) {
        Text(symbol, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun presetBehaviorLine(behavior: PresetBehavior): String {
    val base = stringResource(R.string.settings_preset_behavior, behavior.pauseSeconds, behavior.recommendedBudgetMinutes)
    return if (behavior.strictness == Strictness.STRICT) base + stringResource(R.string.settings_preset_strict_extra) else base
}
