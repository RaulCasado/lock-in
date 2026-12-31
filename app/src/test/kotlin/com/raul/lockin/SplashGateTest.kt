package com.raul.lockin

import android.app.Activity
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SplashGateTest {

    @Test
    fun `the splash stays until the config is loaded and then never comes back`() {
        var loaded = false
        val controller = Robolectric.buildActivity(Activity::class.java).create()
        val root = controller.get().window.decorView
        root.holdDrawingUntil { loaded }
        controller.start().resume().visible()

        fun drawingHeld() = root.viewTreeObserver.dispatchOnPreDraw()

        assertThat(drawingHeld()).isTrue()

        loaded = true
        assertThat(drawingHeld()).isFalse()

        loaded = false
        assertThat(drawingHeld()).isFalse()
    }
}
