package com.raul.lockin.ui.settings

import android.app.Activity
import android.provider.Settings
import androidx.core.net.toUri
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OpenSettingsForTest {

    private val activity = Robolectric.buildActivity(Activity::class.java).get()

    /** The list of every app is what `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` opens: the user has to look for Lock In. */
    @Test
    fun `abrir bateria lleva a la bateria de lock in y no a la lista de todas las apps`() {
        activity.openSettingsFor(SettingsPermission.BATTERY)

        val opened = shadowOf(activity).nextStartedActivity
        assertThat(opened.action).isEqualTo(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
        assertThat(opened.data).isEqualTo("package:${activity.packageName}".toUri())
    }
}
