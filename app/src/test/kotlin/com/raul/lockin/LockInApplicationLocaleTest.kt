package com.raul.lockin

import android.app.LocaleManager
import android.content.Intent
import android.os.LocaleList
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.platform.locale.AppLocaleStore
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = LockInApplication::class)
class LockInApplicationLocaleTest {

    @Test
    fun `predeterminado del sistema elegido en Android con la app viva gana al arrancar`() {
        val application = ApplicationProvider.getApplicationContext<LockInApplication>()
        val manager = application.getSystemService(LocaleManager::class.java)
        AppLocaleStore.choose(application, "en")
        manager.applicationLocales = LocaleList.getEmptyLocaleList()

        application.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT))
        shadowOf(Looper.getMainLooper()).idle()
        AppLocaleStore.restore(application)

        assertThat(manager.applicationLocales.isEmpty).isTrue()
    }
}
