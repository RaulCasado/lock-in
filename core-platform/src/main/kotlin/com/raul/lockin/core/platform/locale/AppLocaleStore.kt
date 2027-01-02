package com.raul.lockin.core.platform.locale

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList

/**
 * The language chosen in Ajustes, kept by the app itself. Some phones (Xiaomi, HyperOS) drop the
 * per-app language on reboot, so [restore] puts it back whenever the app's process starts.
 */
object AppLocaleStore {
    private const val PREFS = "lockin_locale"
    private const val KEY_TAG = "tag"

    /** Applies [tag] ("" means the language of the phone) and remembers it for the next boot. */
    fun choose(context: Context, tag: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_TAG, tag).apply()
        context.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag)
    }

    /** Puts the remembered language back if the system has lost it. Does nothing if none was chosen. */
    fun restore(context: Context) {
        val tag = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_TAG, null) ?: return
        val manager = context.getSystemService(LocaleManager::class.java)
        val wanted = LocaleList.forLanguageTags(tag)
        if (manager.applicationLocales != wanted) manager.applicationLocales = wanted
    }
}
