package com.raul.lockin.core.platform.locale

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SystemLocaleProviderTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val provider = SystemLocaleProvider(context)
    private val phoneBefore = LocaleList.getDefault()

    @After
    fun tearDown() = LocaleList.setDefault(phoneBefore)

    @Test
    fun `movil en ingles y app en espanol da fechas en espanol`() {
        assertThat(languageFor(phone = "en-US", app = "es-ES")).isEqualTo("es-ES")
    }

    @Test
    fun `sin idioma propio de la app manda el del movil`() {
        assertThat(languageFor(phone = "en-GB", app = "")).isEqualTo("en-GB")
        assertThat(languageFor(phone = "es-MX", app = "")).isEqualTo("es-MX")
    }

    @Test
    fun `un movil en un idioma sin textos usa el espanol como el resto de la pantalla`() {
        assertThat(languageFor(phone = "fr-FR", app = "")).isEqualTo("es")
    }

    private fun languageFor(phone: String, app: String): String {
        LocaleList.setDefault(LocaleList.forLanguageTags(phone))
        context.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(app)
        return provider.current().toLanguageTag()
    }
}
