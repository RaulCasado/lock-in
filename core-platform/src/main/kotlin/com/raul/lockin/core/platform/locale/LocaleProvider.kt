package com.raul.lockin.core.platform.locale

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject

interface LocaleProvider {
    fun current(): Locale
}

class SystemLocaleProvider @Inject constructor(@param:ApplicationContext private val context: Context) : LocaleProvider {
    /** A process started by a service can keep the phone's language as default, not the one chosen for the app. */
    override fun current(): Locale {
        val chosen = context.getSystemService(LocaleManager::class.java).applicationLocales
        val locales = if (chosen.isEmpty) LocaleList.getDefault() else chosen
        return locales.getFirstMatch(TEXT_LANGUAGES)?.takeIf { it.language in TEXT_LANGUAGES } ?: Locale.forLanguageTag("es")
    }
}

private val TEXT_LANGUAGES = arrayOf("es", "en")
