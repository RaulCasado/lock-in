package com.raul.lockin

import android.app.LocaleManager
import android.os.Bundle
import android.os.LocaleList
import androidx.test.runner.AndroidJUnitRunner

class SpanishAndroidJUnitRunner : AndroidJUnitRunner() {
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        targetContext.getSystemService(LocaleManager::class.java).applicationLocales =
            LocaleList.forLanguageTags("es")
    }
}
