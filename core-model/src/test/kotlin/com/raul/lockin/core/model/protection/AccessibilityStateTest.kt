package com.raul.lockin.core.model.protection

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AccessibilityStateTest {

    @Test
    fun `listed in the settings but not connected is stopped, never running`() {
        // The setting kept the service, Android had it as crashed.
        assertThat(AccessibilityState.of(enabledInSettings = true, connected = false))
            .isEqualTo(AccessibilityState.STOPPED)
    }

    @Test
    fun `listed and connected is running`() {
        assertThat(AccessibilityState.of(enabledInSettings = true, connected = true))
            .isEqualTo(AccessibilityState.RUNNING)
    }

    @Test
    fun `not listed is disabled even while the old connection is being torn down`() {
        assertThat(AccessibilityState.of(enabledInSettings = false, connected = true))
            .isEqualTo(AccessibilityState.DISABLED)
        assertThat(AccessibilityState.of(enabledInSettings = false, connected = false))
            .isEqualTo(AccessibilityState.DISABLED)
    }
}
