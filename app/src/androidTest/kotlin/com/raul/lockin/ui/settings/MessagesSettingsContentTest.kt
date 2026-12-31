package com.raul.lockin.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.theme.LockInTheme
import com.raul.lockin.core.model.messages.MessageTone
import com.raul.lockin.ui.assertPressedAreasClearTheirText
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MessagesSettingsContentTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun enableAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()
    }

    @Test
    fun pressedRowClearsItsText() {
        val message = testMessage(id = "direct_1", text = "Un mensaje largo que ocupa todo el ancho. ".repeat(3))
        setContent(MessagesUiState(tone = MessageTone.DIRECT, messages = listOf(message)), MessageCallbacks())

        composeRule.assertPressedAreasClearTheirText()
    }

    @Test
    fun messageToneAndDialogEditWork() {
        var tone: MessageTone? = null
        var edited: Pair<String, String>? = null
        val message = testMessage(id = "direct_1", text = "Texto viejo", tone = MessageTone.DIRECT)
        setContent(
            MessagesUiState(tone = MessageTone.DIRECT, messages = listOf(message)),
            MessageCallbacks(
                onTone = { tone = it },
                onUpdate = { id, text -> edited = id to text },
            ),
        )

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.tone_hard)).performClick()

        composeRule.onNodeWithText("Texto viejo").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("message_dialog_field").assertIsFocused()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_message_restore))
            .assertIsDisplayed()
        composeRule.onNodeWithTag("message_dialog_field").performTextReplacement("Texto nuevo")
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_message_save))
            .performClick()

        composeRule.runOnIdle {
            assertThat(tone).isEqualTo(MessageTone.HARD)
            assertThat(edited).isEqualTo("direct_1" to "Texto nuevo")
        }
    }

    @Test
    fun customMessageDialogOffersDelete() {
        var deleted: String? = null
        val message = testMessage(id = "custom-1", text = "Mensaje propio", isDefault = false)
        setContent(
            MessagesUiState(tone = MessageTone.DIRECT, messages = listOf(message)),
            MessageCallbacks(onDelete = { deleted = it }),
        )

        composeRule.onNodeWithText("Mensaje propio").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_message_delete))
            .performClick()

        composeRule.runOnIdle { assertThat(deleted).isEqualTo("custom-1") }
    }

    @Test
    fun messageToggleAndToneCallbackWork() {
        var toggled: Pair<String, Boolean>? = null
        val message = testMessage(id = "direct_1", text = "Texto")
        setContent(
            MessagesUiState(tone = MessageTone.DIRECT, messages = listOf(message)),
            MessageCallbacks(onToggle = { id, enabled -> toggled = id to enabled }),
        )

        composeRule.onNodeWithContentDescription("Texto").performClick()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.tone_neutral)).performClick()

        composeRule.runOnIdle {
            assertThat(toggled).isEqualTo("direct_1" to false)
        }
    }

    private fun setContent(state: MessagesUiState, callbacks: MessageCallbacks) {
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                MessagesSettingsContent(state, {}, callbacks)
            }
        }
    }
}
