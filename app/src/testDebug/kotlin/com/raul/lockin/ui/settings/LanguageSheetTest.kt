package com.raul.lockin.ui.settings

import android.app.LocaleManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.theme.LockInTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "es-w400dp-h800dp")
class LanguageSheetTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `elegir ingles o volver al del movil cambia el idioma con la hoja ya cerrada`() {
        val manager = compose.activity.getSystemService(LocaleManager::class.java)
        val localesAtDismiss = mutableListOf<String>()
        compose.setContent {
            LockInTheme(darkTheme = false) {
                LanguageSheet(onDismiss = { localesAtDismiss += manager.applicationLocales.toLanguageTags() })
            }
        }

        compose.onNodeWithText(compose.activity.getString(R.string.settings_language_en)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(compose.activity.getString(R.string.settings_language_system)).performClick()
        compose.waitForIdle()
        assertThat(manager.applicationLocales.isEmpty).isTrue()
        assertThat(localesAtDismiss).containsExactly("", "en").inOrder()
    }
}
