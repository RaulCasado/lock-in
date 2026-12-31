package com.raul.lockin.ui.onboarding

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.R
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OnboardingCopyTest {

    @Test
    @Config(qualifiers = "es")
    fun `spanish welcome button says Empezar`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertThat(context.getString(R.string.onboarding_finish)).isEqualTo("Empezar")
    }

    @Test
    @Config(qualifiers = "en")
    fun `english welcome button says Start`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertThat(context.getString(R.string.onboarding_finish)).isEqualTo("Start")
    }
}
