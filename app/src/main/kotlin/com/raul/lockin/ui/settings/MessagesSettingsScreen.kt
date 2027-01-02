package com.raul.lockin.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.components.LockInTextButton
import com.raul.lockin.core.designsystem.components.ScreenMargin
import com.raul.lockin.core.designsystem.components.bleed
import com.raul.lockin.core.model.messages.DefaultMessages
import com.raul.lockin.core.model.messages.Message
import com.raul.lockin.core.model.messages.MessageTone
import com.raul.lockin.ui.common.ChoiceChips

private const val NEW_MESSAGE_ID = "__new_message__"

internal data class MessageCallbacks(
    val onTone: (MessageTone) -> Unit = {},
    val onToggle: (String, Boolean) -> Unit = { _, _ -> },
    val onUpdate: (String, String) -> Unit = { _, _ -> },
    val onAdd: (String) -> Unit = {},
    val onDelete: (String) -> Unit = {},
)

@Composable
internal fun MessagesSettingsScreen(onBack: () -> Unit, viewModel: MessagesViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val callbacks = MessageCallbacks(
        onTone = viewModel::setMessageTone,
        onToggle = viewModel::toggleMessage,
        onUpdate = viewModel::updateMessage,
        onAdd = viewModel::addMessage,
        onDelete = viewModel::deleteMessage,
    )
    MessagesSettingsContent(state, onBack, callbacks)
}

@Composable
internal fun MessagesSettingsContent(state: MessagesUiState, onBack: () -> Unit, callbacks: MessageCallbacks) {
    var dialogId by rememberSaveable { mutableStateOf<String?>(null) }
    var dialogText by rememberSaveable { mutableStateOf("") }
    val language = LocalConfiguration.current.locales[0].language
    val messages = state.messages.map { it.copy(text = DefaultMessages.shown(it.text, language)) }
    val visible = messages.filter { it.tone == state.tone }
    Column(Modifier.fillMaxSize()) {
        SettingsDetailHeader(stringResource(R.string.settings_messages_title), onBack, Modifier.padding(horizontal = 16.dp))
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f).testTag("messages_list"),
            contentPadding = PaddingValues(start = ScreenMargin, end = ScreenMargin, bottom = 32.dp),
        ) {
            item(key = "tone") {
                SettingsNoteText(stringResource(R.string.settings_message_tone), Modifier.padding(top = 8.dp))
                ChoiceChips(
                    options = MessageTone.entries,
                    selected = { state.tone == it },
                    label = { messageToneLabel(it) },
                    onSelected = callbacks.onTone,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 8.dp),
                )
            }
            items(visible, key = { it.id }) { message ->
                MessageRow(message, onEdit = {
                    dialogId = message.id
                    dialogText = message.text
                }, onToggle = { callbacks.onToggle(message.id, it) })
            }
            item(key = "add") {
                LockInTextButton(
                    text = stringResource(R.string.settings_message_add),
                    onClick = {
                        dialogId = NEW_MESSAGE_ID
                        dialogText = ""
                    },
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }

    val editing = dialogId?.takeIf { it != NEW_MESSAGE_ID }?.let { id ->
        messages.firstOrNull { it.id == id }
    }
    if (dialogId != null && (dialogId == NEW_MESSAGE_ID || editing != null)) {
        MessageEditDialog(
            message = editing,
            text = dialogText,
            onTextChange = { dialogText = it.take(MAX_MESSAGE_LENGTH) },
            onDelete = {
                editing?.let { callbacks.onDelete(it.id) }
                dialogId = null
            },
            onDismiss = { dialogId = null },
            onSave = {
                if (dialogId == NEW_MESSAGE_ID) {
                    callbacks.onAdd(dialogText)
                } else {
                    dialogId?.let {
                        callbacks.onUpdate(it, dialogText)
                    }
                }
                dialogId = null
            },
        )
    }
}

@Composable
private fun MessageRow(message: Message, onEdit: () -> Unit, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsBodyText(
            text = message.text,
            modifier = Modifier.weight(1f)
                .bleed(start = ScreenMargin)
                .clickable(onClickLabel = stringResource(R.string.settings_message_edit), role = Role.Button, onClick = onEdit)
                .padding(start = ScreenMargin, top = 12.dp, end = 12.dp, bottom = 12.dp),
        )
        Switch(message.enabled, onToggle, Modifier.semantics { contentDescription = message.text })
    }
}

@Composable
private fun MessageEditDialog(
    message: Message?,
    text: String,
    onTextChange: (String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    val language = LocalConfiguration.current.locales[0].language
    val original = message?.let { DefaultMessages.byId(it.id) }?.let { DefaultMessages.shown(it.text, language) }
    val isCustom = message != null && !message.isDefault
    val canRestore = message != null && message.isDefault && original != null && text != original
    val title = stringResource(if (message == null) R.string.settings_message_add else R.string.settings_message_edit)
    val focusRequester = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("message_dialog"),
        title = { Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = onTextChange,
                    label = { Text(stringResource(R.string.settings_message_field)) },
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester).testTag("message_dialog_field"),
                )
                LaunchedEffect(Unit) { focusRequester.requestFocus() }
                if (isCustom) {
                    TextButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.settings_message_delete), color = MaterialTheme.colorScheme.error)
                    }
                } else if (canRestore) {
                    TextButton(onClick = { original?.let(onTextChange) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.settings_message_restore))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onSave, enabled = text.isNotBlank()) {
                Text(stringResource(R.string.settings_message_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
internal fun messageToneLabel(tone: MessageTone): String = when (tone) {
    MessageTone.NEUTRAL -> stringResource(R.string.tone_neutral)
    MessageTone.DIRECT -> stringResource(R.string.tone_direct)
    MessageTone.HARD -> stringResource(R.string.tone_hard)
    MessageTone.COMPASSIONATE -> stringResource(R.string.tone_compassionate)
}
