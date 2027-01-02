package com.raul.lockin.core.platform.locale

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppLocaleStoreTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager = context.getSystemService(LocaleManager::class.java)

    @Test
    fun `el idioma elegido vuelve cuando el sistema lo ha perdido`() {
        AppLocaleStore.choose(context, "en")

        manager.applicationLocales = LocaleList.getEmptyLocaleList() // what the phone does after a reboot
        AppLocaleStore.restore(context)

        assertThat(manager.applicationLocales.toLanguageTags()).isEqualTo("en")
    }

    @Test
    fun `el idioma elegido en Android gana y sobrevive al borrado del sistema`() {
        AppLocaleStore.choose(context, "en")
        manager.applicationLocales = LocaleList.forLanguageTags("es")

        AppLocaleStore.restore(context)

        assertThat(manager.applicationLocales.toLanguageTags()).isEqualTo("es")
        manager.applicationLocales = LocaleList.getEmptyLocaleList()
        AppLocaleStore.restore(context)
        assertThat(manager.applicationLocales.toLanguageTags()).isEqualTo("es")
    }

    @Test
    fun `sin idioma elegido no toca el del sistema`() {
        manager.applicationLocales = LocaleList.getEmptyLocaleList()

        AppLocaleStore.restore(context)

        assertThat(manager.applicationLocales.isEmpty).isTrue()
    }

    @Test
    fun `volver al idioma del movil se recuerda y no deja nada que restaurar`() {
        AppLocaleStore.choose(context, "en")
        AppLocaleStore.choose(context, "")

        manager.applicationLocales = LocaleList.getEmptyLocaleList()
        AppLocaleStore.restore(context)

        assertThat(manager.applicationLocales.isEmpty).isTrue()
    }
}
