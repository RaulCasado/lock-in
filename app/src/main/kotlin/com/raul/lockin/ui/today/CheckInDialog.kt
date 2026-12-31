package com.raul.lockin.ui.today

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.motion.Motion
import com.raul.lockin.ui.common.ToggleRow
import com.raul.lockin.ui.common.durationLabel
import java.time.LocalDate

@Composable
internal fun CheckInDialog(
    checkIn: CheckInDraft?,
    prefill: CheckInDraft,
    screenFreeBlockMinutes: Int,
    onDismiss: () -> Unit,
    onSave: (CheckInDraft) -> Unit,
) {
    val defaults = checkIn ?: prefill
    val openedDay = rememberSaveable { defaults.date.toEpochDay() }
    var screenTime by rememberSaveable { mutableStateOf(defaults.screenTimeMin.toString()) }
    var unlocks by rememberSaveable { mutableStateOf(defaults.unlocks.toString()) }
    var leisure by rememberSaveable { mutableStateOf(defaults.leisureMin.toString()) }
    var firstHourClean by rememberSaveable { mutableStateOf(defaults.firstHourClean) }
    var nightClean by rememberSaveable { mutableStateOf(defaults.nightClean) }
    var screenFreeBlock by rememberSaveable { mutableStateOf(defaults.screenFreeBlock) }
    var note by rememberSaveable { mutableStateOf(defaults.note) }
    var error by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            TodayText(
                stringResource(R.string.checkin_title),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .heightIn(max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                NumberField(screenTime, { screenTime = it }, R.string.checkin_screen_time, minutes = true)
                NumberField(unlocks, { unlocks = it }, R.string.checkin_unlocks)
                NumberField(leisure, { leisure = it }, R.string.checkin_leisure, minutes = true)
                ToggleRow(stringResource(R.string.checkin_first_hour), firstHourClean, { firstHourClean = it })
                ToggleRow(stringResource(R.string.checkin_night), nightClean, { nightClean = it })
                val blockLabel = stringResource(R.string.checkin_block, durationLabel(screenFreeBlockMinutes))
                ToggleRow(blockLabel, screenFreeBlock, { screenFreeBlock = it })
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(MAX_NOTE_LENGTH) },
                    label = { Text(stringResource(R.string.checkin_note)) },
                    minLines = 2,
                    maxLines = 4,
                    supportingText = {
                        Text(stringResource(R.string.checkin_note_counter, note.length, MAX_NOTE_LENGTH))
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                AnimatedVisibility(
                    visible = error,
                    enter = Motion.enterFade(),
                    exit = Motion.exitFade(),
                ) {
                    TodayText(
                        stringResource(R.string.checkin_error_invalid),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val screen = screenTime.toIntOrNull()
                    val unlockCount = unlocks.toIntOrNull()
                    val leisureCount = leisure.toIntOrNull()
                    if (screen == null || unlockCount == null || leisureCount == null) {
                        error = true
                    } else {
                        error = false
                        val date = LocalDate.ofEpochDay(openedDay)
                        onSave(CheckInDraft(date, screen, unlockCount, leisureCount, firstHourClean, nightClean, screenFreeBlock, note))
                    }
                },
            ) {
                Text(stringResource(R.string.checkin_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(if (checkIn == null) R.string.checkin_not_today else R.string.cancel))
            }
        },
    )
}

@Composable
private fun NumberField(
    value: String,
    onValueChange: (String) -> Unit,
    @StringRes label: Int,
    minutes: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.filter(Char::isDigit)) },
        label = { Text(stringResource(label)) },
        suffix = if (minutes) {
            { Text(stringResource(R.string.checkin_minutes)) }
        } else {
            null
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
}

private const val MAX_NOTE_LENGTH = 500
