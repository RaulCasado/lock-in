package com.raul.lockin.core.model.messages

enum class MessageTone {
    NEUTRAL,
    DIRECT,
    HARD,
    COMPASSIONATE,
}

data class Message(
    val id: String,
    val tone: MessageTone,
    val text: String,
    val enabled: Boolean = true,
    val isDefault: Boolean = false,
)
