package com.raul.lockin.core.model.messages

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MessageTest {

    @Test
    fun `default library is complete and unique`() {
        val all = DefaultMessages.all

        assertThat(all).isNotEmpty()
        assertThat(all.map { it.id }.toSet()).hasSize(all.size)
        assertThat(all.map { it.text }.toSet()).hasSize(all.size)
        assertThat(all.filter { it.text.isBlank() }).isEmpty()
        assertThat(all.filterNot { it.isDefault }).isEmpty()
    }

    @Test
    fun `every tone is represented`() {
        assertThat(DefaultMessages.all.map { it.tone }.toSet()).containsExactlyElementsIn(
            MessageTone.entries,
        )
    }

    @Test
    fun `onesec seed message exists`() {
        val message = DefaultMessages.byId("onesec_default")

        assertThat(message).isNotNull()
        assertThat(message?.tone).isEqualTo(MessageTone.NEUTRAL)
        assertThat(message?.isDefault).isTrue()
    }

    @Test
    fun `byId returns null for unknown ids`() {
        assertThat(DefaultMessages.byId("missing")).isNull()
    }

    @Test
    fun `an old default with its exact old text migrates to the new text`() {
        val stored = Message(
            id = "direct_1",
            tone = MessageTone.DIRECT,
            text = "¿Para qué abres esto? Si no hay una razón, no lo abras.",
            isDefault = true,
        )

        val migrated = DefaultMessages.withCatalogue(listOf(stored)).single()

        assertThat(migrated.text).isEqualTo("¿Para qué abres esto?")
        assertThat(migrated.tone).isEqualTo(MessageTone.DIRECT)
        assertThat(migrated.enabled).isTrue()
    }

    @Test
    fun `an edited default keeps the user text`() {
        val stored = Message(
            id = "direct_2",
            tone = MessageTone.DIRECT,
            text = "Mi frase propia",
            enabled = false,
            isDefault = true,
        )

        val migrated = DefaultMessages.withCatalogue(listOf(stored)).single()

        assertThat(migrated.text).isEqualTo("Mi frase propia")
        assertThat(migrated.enabled).isFalse()
    }

    @Test
    fun `a disabled old default migrates and stays disabled`() {
        val stored = Message(
            id = "hard_2",
            tone = MessageTone.HARD,
            text = "Nadie va a recordar este scroll. Tú sí recordarás lo que dejaste de hacer.",
            enabled = false,
            isDefault = true,
        )

        val migrated = DefaultMessages.withCatalogue(listOf(stored)).single()

        assertThat(migrated.text).isEqualTo("Dijiste cinco minutos. Siempre dices cinco minutos.")
        assertThat(migrated.enabled).isFalse()
    }

    @Test
    fun `custom messages are not defaults by default`() {
        val message = Message(
            id = "custom_1",
            tone = MessageTone.COMPASSIONATE,
            text = "Puedes parar.",
        )

        assertThat(message.enabled).isTrue()
        assertThat(message.isDefault).isFalse()
    }

    @Test
    fun `tones cover neutral direct hard and compassionate`() {
        assertThat(MessageTone.entries).containsExactly(
            MessageTone.NEUTRAL,
            MessageTone.DIRECT,
            MessageTone.HARD,
            MessageTone.COMPASSIONATE,
        ).inOrder()
    }

    @Test
    fun `every default has english text that saves back as default and user text never changes`() {
        val english = DefaultMessages.all.map { it.copy(text = DefaultMessages.shown(it.text, "en")) }

        assertThat(english.map { it.text }.toSet()).hasSize(DefaultMessages.all.size)
        assertThat(english.map { it.text }.intersect(DefaultMessages.all.map { it.text }.toSet())).isEmpty()
        assertThat(DefaultMessages.withCatalogue(english)).isEqualTo(DefaultMessages.all)
        assertThat(DefaultMessages.shown("Mi frase propia", "en")).isEqualTo("Mi frase propia")
        assertThat(DefaultMessages.shown("¿Para qué abres esto?", "es")).isEqualTo("¿Para qué abres esto?")
    }
}
