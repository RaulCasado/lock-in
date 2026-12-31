package com.raul.lockin.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.raul.lockin.core.data.repository.ConfigRepository
import com.raul.lockin.core.model.messages.Message
import com.raul.lockin.core.model.messages.MessageTone
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MessagesUiState(val tone: MessageTone = MessageTone.DIRECT, val messages: List<Message> = emptyList())

internal const val MAX_MESSAGE_LENGTH = 300

@HiltViewModel
class MessagesViewModel @Inject constructor(private val configRepository: ConfigRepository) : ViewModel() {

    val state: StateFlow<MessagesUiState> = configRepository.config.map { config ->
        MessagesUiState(tone = config.settings.messageTone, messages = config.messages)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, MessagesUiState())

    fun setMessageTone(tone: MessageTone) {
        viewModelScope.launch { configRepository.updateSettings { it.copy(messageTone = tone) } }
    }

    fun addMessage(text: String) {
        val normalized = normalizeMessageText(text) ?: return
        val message = Message(UUID.randomUUID().toString(), state.value.tone, normalized, isDefault = false)
        updateMessages { it + message }
    }

    fun deleteMessage(id: String) = updateMessages { messages -> messages.filterNot { it.id == id && !it.isDefault } }

    fun toggleMessage(id: String, enabled: Boolean) = updateMessage(id) { it.copy(enabled = enabled) }

    fun updateMessage(id: String, text: String) {
        val normalized = normalizeMessageText(text) ?: return
        updateMessage(id) { it.copy(text = normalized) }
    }

    private fun updateMessage(id: String, transform: (Message) -> Message) =
        updateMessages { messages -> messages.map { if (it.id == id) transform(it) else it } }

    private fun updateMessages(transform: (List<Message>) -> List<Message>) {
        viewModelScope.launch { configRepository.updateMessages(transform) }
    }

    private fun normalizeMessageText(text: String): String? = text.trim().take(MAX_MESSAGE_LENGTH).ifEmpty { null }
}
