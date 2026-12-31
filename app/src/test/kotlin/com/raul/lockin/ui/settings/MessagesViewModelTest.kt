package com.raul.lockin.ui.settings

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.messages.MessageTone
import com.raul.lockin.testing.FakeConfigRepository
import com.raul.lockin.testing.MainDispatcherRule
import java.util.UUID
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MessagesViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @Test
    fun `el tono de los mensajes se guarda`() = runTest(dispatcher) {
        val harness = harness()

        harness.viewModel.setMessageTone(MessageTone.HARD)
        advanceUntilIdle()

        assertThat(harness.config.current.settings.messageTone).isEqualTo(MessageTone.HARD)
    }

    @Test
    fun `addMessage crea un mensaje propio con el tono elegido y recorta a 300`() = runTest(dispatcher) {
        val harness = harness()
        harness.viewModel.setMessageTone(MessageTone.HARD)
        advanceUntilIdle()

        harness.viewModel.addMessage("  Respira hondo  ")
        advanceUntilIdle()

        val created = harness.config.current.messages.single { !it.isDefault }
        assertThat(created.text).isEqualTo("Respira hondo")
        assertThat(created.tone).isEqualTo(MessageTone.HARD)
        assertThat(created.enabled).isTrue()
        assertThat(created.isDefault).isFalse()
        assertThat(UUID.fromString(created.id).toString()).isEqualTo(created.id)

        harness.viewModel.addMessage("   ")
        advanceUntilIdle()
        assertThat(harness.config.current.messages.count { !it.isDefault }).isEqualTo(1)

        harness.viewModel.addMessage("x".repeat(305))
        advanceUntilIdle()
        val long = harness.config.current.messages.filter { !it.isDefault }.single { it.text.startsWith("x") }
        assertThat(long.text).hasLength(300)
        assertThat(long.text).isEqualTo("x".repeat(300))
    }

    @Test
    fun `deleteMessage borra solo los mensajes propios`() = runTest(dispatcher) {
        val harness = harness()
        harness.viewModel.addMessage("Mío")
        advanceUntilIdle()
        val custom = harness.config.current.messages.single { !it.isDefault }

        harness.viewModel.deleteMessage("direct_1")
        advanceUntilIdle()
        assertThat(harness.config.current.messages.map { it.id }).contains("direct_1")

        harness.viewModel.deleteMessage(custom.id)
        advanceUntilIdle()
        assertThat(harness.config.current.messages.map { it.id }).doesNotContain(custom.id)
    }

    @Test
    fun `updateMessage guarda el texto editado`() = runTest(dispatcher) {
        val harness = harness()

        harness.viewModel.updateMessage("direct_2", "  Nuevo texto  ")
        advanceUntilIdle()

        assertThat(harness.config.current.messages.single { it.id == "direct_2" }.text)
            .isEqualTo("Nuevo texto")
    }

    @Test
    fun `toggleMessage cambia si un mensaje se muestra`() = runTest(dispatcher) {
        val harness = harness()

        harness.viewModel.toggleMessage("direct_3", false)
        advanceUntilIdle()
        assertThat(harness.config.current.messages.single { it.id == "direct_3" }.enabled).isFalse()

        harness.viewModel.toggleMessage("direct_3", true)
        advanceUntilIdle()
        assertThat(harness.config.current.messages.single { it.id == "direct_3" }.enabled).isTrue()
    }

    private fun harness(): Harness {
        val config = FakeConfigRepository()
        val viewModel = MessagesViewModel(config)
        return Harness(config, viewModel)
    }

    private data class Harness(val config: FakeConfigRepository, val viewModel: MessagesViewModel)
}
