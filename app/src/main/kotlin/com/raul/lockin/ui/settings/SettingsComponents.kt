package com.raul.lockin.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.components.ScreenMargin
import com.raul.lockin.core.designsystem.components.SheetDragHandle
import com.raul.lockin.core.designsystem.components.bleed
import com.raul.lockin.core.domain.time.Clock
import java.time.Instant
import kotlinx.coroutines.launch

@Composable
internal fun SettingsDetailScreen(
    title: String,
    onBack: () -> Unit,
    spacing: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        SettingsDetailHeader(title, onBack, Modifier.padding(horizontal = 16.dp))
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                .padding(start = ScreenMargin, end = ScreenMargin, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(spacing),
            content = content,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsSheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val close: () -> Unit = { scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() } }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, dragHandle = { SheetDragHandle() }) {
        Column(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())
                .padding(horizontal = ScreenMargin).padding(bottom = 32.dp),
        ) {
            SettingsSheetTitle(title)
            content(close)
        }
    }
}

@Composable
internal fun SettingsDetailHeader(title: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.settings_back),
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
        Text(
            text = title,
            modifier = Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
internal fun SettingsSheetTitle(text: String) = Text(
    text = text,
    modifier = Modifier.semantics { heading() },
    style = MaterialTheme.typography.titleLarge,
    color = MaterialTheme.colorScheme.onSurface,
)

@Composable
internal fun SettingsBodyText(text: String, modifier: Modifier = Modifier) =
    Text(text = text, modifier = modifier, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)

@Composable
internal fun SettingsNoteText(text: String, modifier: Modifier = Modifier, small: Boolean = false) = Text(
    text = text,
    modifier = modifier,
    style = if (small) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
internal fun SettingsRadioRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp)
            .bleed(ScreenMargin, ScreenMargin)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = ScreenMargin, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.weight(1f)) {
            SettingsBodyText(label)
            supporting?.let { SettingsNoteText(it, small = true) }
        }
    }
}

@Composable
internal fun SettingsRow(
    title: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 52.dp)
            .bleed(ScreenMargin, ScreenMargin)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = ScreenMargin, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsBodyText(text = title, modifier = Modifier.weight(1.25f))
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
        )
    }
}

enum class PendingWhen { TODAY, TOMORROW, AUTOMATIC }

data class PendingTiming(val moment: PendingWhen, val time: String)

internal fun pendingTiming(startsAt: Instant, clock: Clock): PendingTiming {
    val moment = when {
        !clock.isAutomatic() && clock.now() >= startsAt -> PendingWhen.AUTOMATIC
        startsAt.atZone(clock.zoneId()).toLocalDate() == clock.today() -> PendingWhen.TODAY
        else -> PendingWhen.TOMORROW
    }
    return PendingTiming(moment, startsAt.atZone(clock.zoneId()).toLocalTime().format(HourFormat))
}

@Composable
internal fun pendingWhen(timing: PendingTiming): String = when (timing.moment) {
    PendingWhen.TODAY -> stringResource(R.string.settings_when_today, timing.time)
    PendingWhen.TOMORROW -> stringResource(R.string.settings_when_tomorrow, timing.time)
    PendingWhen.AUTOMATIC -> stringResource(R.string.settings_when_automatic)
}

@Composable
internal fun pendingLabel(value: String, timing: PendingTiming?, pending: Boolean = true): String {
    val format = if (timing?.moment == PendingWhen.AUTOMATIC) R.string.settings_pending_auto else R.string.settings_pending_from
    return if (pending && timing != null) stringResource(format, value, pendingWhen(timing)) else value
}
