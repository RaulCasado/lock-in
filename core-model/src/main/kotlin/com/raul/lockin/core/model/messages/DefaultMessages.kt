package com.raul.lockin.core.model.messages

object DefaultMessages {
    val all: List<Message> = listOf(
        Message(
            id = "onesec_default",
            tone = MessageTone.NEUTRAL,
            text = "Respira. Luego decides.",
        ),
        Message(
            id = "direct_1",
            tone = MessageTone.DIRECT,
            text = "¿Para qué abres esto?",
        ),
        Message(
            id = "direct_2",
            tone = MessageTone.DIRECT,
            text = "¿No ibas a hacer otra cosa?",
        ),
        Message(
            id = "direct_3",
            tone = MessageTone.DIRECT,
            text = "¿Lo has decidido tú o ha sido el dedo?",
        ),
        Message(
            id = "hard_1",
            tone = MessageTone.HARD,
            text = "Otra vez aquí. ¿Qué estás evitando?",
        ),
        Message(
            id = "hard_2",
            tone = MessageTone.HARD,
            text = "Dijiste cinco minutos. Siempre dices cinco minutos.",
        ),
        Message(
            id = "hard_3",
            tone = MessageTone.HARD,
            text = "Nadie te ha llamado. Has venido tú.",
        ),
        Message(
            id = "hard_4",
            tone = MessageTone.HARD,
            text = "Mañana no vas a recordar nada de lo que veas ahora.",
        ),
        Message(
            id = "hard_5",
            tone = MessageTone.HARD,
            text = "Te quejas de que no tienes tiempo. Se va por aquí.",
        ),
        Message(
            id = "compassionate_1",
            tone = MessageTone.COMPASSIONATE,
            text = "Si necesitas descansar, descansa de verdad.",
        ),
        Message(
            id = "compassionate_2",
            tone = MessageTone.COMPASSIONATE,
            text = "Puedes dejarlo aquí. No pasa nada.",
        ),
    ).map { it.copy(isDefault = true) }

    private val legacyTexts: Map<String, String> = mapOf(
        "onesec_default" to "Es hora de respirar profundamente…",
        "direct_1" to "¿Para qué abres esto? Si no hay una razón, no lo abras.",
        "direct_2" to "Esto no es descanso. Es una fuga. ¿Quieres seguir?",
        "direct_3" to "Tienes 10 segundos para decidir. Después, tú mandas.",
        "hard_1" to "Tu tiempo no vuelve. ¿De verdad lo vas a gastar aquí?",
        "hard_2" to "Nadie va a recordar este scroll. Tú sí recordarás lo que dejaste de hacer.",
        "hard_3" to "¿Quieres que tu día lo decida el algoritmo?",
        "hard_4" to "Tu energía mental es finita. Esto se la está comiendo.",
        "hard_5" to "No necesitas más vídeos. Necesitas decidir.",
        "compassionate_1" to "Si estás cansado, descansa de verdad. Esto no te va a descansar.",
        "compassionate_2" to "Puedes parar sin castigarte. El siguiente minuto también cuenta.",
    )

    fun byId(id: String): Message? = all.firstOrNull { it.id == id }

    fun withCatalogue(stored: List<Message>): List<Message> = stored.map { message ->
        val current = byId(message.id)
        val legacy = legacyTexts[message.id]
        if (current != null && legacy != null && message.text == legacy) {
            message.copy(text = current.text)
        } else {
            message
        }
    }
}
