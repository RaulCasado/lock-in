package com.raul.lockin.a11y.foreground

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PrefiltersTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val prefilters = Prefilters(context)

    @Test
    fun `own overlay system ui and ime are transient`() {
        assertThat(prefilters.classify("com.raul.lockin")).isEqualTo(ForegroundFilter.TRANSIENT)
        assertThat(prefilters.classify("com.android.systemui")).isEqualTo(ForegroundFilter.TRANSIENT)
    }

    @Test
    fun `dialer phone clock and settings are non interruptible`() {
        assertThat(prefilters.classify("com.google.android.dialer")).isEqualTo(ForegroundFilter.NON_INTERRUPTIBLE)
        assertThat(prefilters.classify("com.android.incallui")).isEqualTo(ForegroundFilter.NON_INTERRUPTIBLE)
        assertThat(prefilters.classify("com.android.deskclock")).isEqualTo(ForegroundFilter.NON_INTERRUPTIBLE)
        assertThat(prefilters.classify("com.android.settings")).isEqualTo(ForegroundFilter.NON_INTERRUPTIBLE)
    }

    @Test
    fun `regular app is allowed`() {
        assertThat(prefilters.classify("com.example.social")).isEqualTo(ForegroundFilter.ALLOWED)
        assertThat(prefilters.isIgnored("com.example.social")).isFalse()
    }
}
