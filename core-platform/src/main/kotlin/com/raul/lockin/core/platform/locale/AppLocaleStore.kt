package com.raul.lockin.core.platform.locale

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList

// HyperOS drops the per-app language on reboot.
object AppLocaleStore {
    private const val PREFS = "lockin_locale"
    private const val KEY_TAG = "tag"

    fun choose(context: Context, tag: String) {
        save(context, tag)
        context.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag)
    }

    fun restore(context: Context) {
        val manager = context.getSystemService(LocaleManager::class.java)
        if (!manager.applicationLocales.isEmpty) return rememberCurrent(context)
        val tag = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_TAG, null)
        if (!tag.isNullOrEmpty()) manager.applicationLocales = LocaleList.forLanguageTags(tag)
    }

    fun rememberCurrent(context: Context) {
        save(context, context.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags())
    }

    private fun save(context: Context, tag: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_TAG, tag).apply()
    }
}
