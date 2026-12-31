package com.raul.lockin.a11y.pause

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.a11y.foreground.ForegroundApp
import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.BlockMode
import com.raul.lockin.core.model.messages.Message
import com.raul.lockin.core.model.messages.MessageTone
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PauseMessageTest : PauseCoordinatorHarness() {

    @Test
    fun `each pause shows the next enabled message of the chosen tone`() = runTest(dispatcher) {
        val harness = harness(tiktok())
        harness.useMessages(
            message("a", MessageTone.HARD),
            message("off", MessageTone.HARD, enabled = false),
            message("other tone", MessageTone.DIRECT),
            message("mine", MessageTone.HARD),
        )

        assertThat(List(3) { openAndLeave(harness) }).containsExactly("a", "mine", "a").inOrder()
    }

    @Test
    fun `a tone without messages falls back to direct`() = runTest(dispatcher) {
        val harness = harness(tiktok())
        harness.useMessages(
            message("off", MessageTone.HARD, enabled = false),
            message("direct", MessageTone.DIRECT),
        )

        assertThat(openAndLeave(harness)).isEqualTo("direct")
    }

    private fun tiktok(): AppConfig = app(TIKTOK, mode = BlockMode.WHOLE_APP)

    private fun message(text: String, tone: MessageTone, enabled: Boolean = true) =
        Message(id = text, tone = tone, text = text, enabled = enabled, isDefault = false)

    private suspend fun Harness.useMessages(vararg messages: Message) {
        configRepository.updateSettings { it.copy(messageTone = MessageTone.HARD) }
        configRepository.updateMessages(messages.toList())
        assertThat(configRepository.config.first().messages).hasSize(messages.size)
    }

    private suspend fun TestScope.openAndLeave(harness: Harness): String {
        harness.coordinator.onForeground(service, ForegroundApp(TIKTOK, null))
        runCurrent()
        val message = harness.overlay.request!!.message
        harness.coordinator.onForegroundLost()
        runCurrent()
        return message
    }

    private companion object {
        const val TIKTOK = "com.zhiliaoapp.musically"
    }
}
