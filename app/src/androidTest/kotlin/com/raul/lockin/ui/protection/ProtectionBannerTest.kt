package com.raul.lockin.ui.protection

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.theme.LockInTheme
import com.raul.lockin.core.model.protection.AccessibilityState
import com.raul.lockin.core.model.protection.ExitCause
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProtectionBannerTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun enableAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()
    }

    @Test
    fun runningServiceShowsNoBanner() {
        setContent(ProtectionUiState(accessibility = AccessibilityState.RUNNING))

        composeRule.onNodeWithText(text(R.string.protection_stopped_title)).assertDoesNotExist()
        composeRule.onNodeWithText(text(R.string.protection_disabled_title)).assertDoesNotExist()
    }

    @Test
    fun stoppedServiceOffersReactivateNowOnly() {
        var repaired = false
        var openedSettings = false
        setContent(stopped(canRepair = true)) {
            onRepair = { repaired = true }
            onOpenAccessibility = { openedSettings = true }
        }

        composeRule.onNodeWithText(text(R.string.protection_stopped_title)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.settings_open_accessibility)).assertDoesNotExist()
        composeRule.onNodeWithText(text(R.string.protection_repair)).performClick()

        composeRule.runOnIdle {
            assertThat(repaired).isTrue()
            assertThat(openedSettings).isFalse()
        }
    }

    @Test
    fun stoppedWithoutRepairPermissionOpensAccessibility() {
        var repaired = false
        var openedSettings = false
        setContent(stopped(canRepair = false)) {
            onRepair = { repaired = true }
            onOpenAccessibility = { openedSettings = true }
        }

        composeRule.onNodeWithText(text(R.string.protection_manual_fix)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.protection_repair)).assertDoesNotExist()
        composeRule.onNodeWithText(text(R.string.settings_open_accessibility)).performClick()

        composeRule.runOnIdle {
            assertThat(repaired).isFalse()
            assertThat(openedSettings).isTrue()
        }
    }

    @Test
    fun missingPermissionOffersAccessibilitySettingsOnly() {
        var repaired = false
        var openedSettings = false
        setContent(ProtectionUiState(accessibility = AccessibilityState.DISABLED, canRepair = true)) {
            onRepair = { repaired = true }
            onOpenAccessibility = { openedSettings = true }
        }

        composeRule.onNodeWithText(text(R.string.protection_disabled_title)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.protection_restricted_hint)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.protection_stopped_title)).assertDoesNotExist()
        composeRule.onNodeWithText(text(R.string.protection_repair)).assertDoesNotExist()
        composeRule.onNodeWithText(text(R.string.settings_open_accessibility)).performClick()

        composeRule.runOnIdle {
            assertThat(repaired).isFalse()
            assertThat(openedSettings).isTrue()
        }
    }

    @Test
    fun failedRepairFallsBackToAccessibilitySettings() {
        var openedSettings = false
        setContent(stopped(canRepair = true, repair = RepairState.FAILED)) {
            onOpenAccessibility = { openedSettings = true }
        }

        composeRule.onNodeWithText(text(R.string.protection_repair_failed)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.protection_repair)).assertDoesNotExist()
        composeRule.onNodeWithText(text(R.string.settings_open_accessibility)).performClick()

        composeRule.runOnIdle { assertThat(openedSettings).isTrue() }
    }

    @Test
    fun stoppedOnXiaomiOpensAutostart() {
        var openedAutostart = false
        setContent(stopped(canRepair = true), isXiaomi = true) { onOpenAutostart = { openedAutostart = true } }

        composeRule.onNodeWithText(text(R.string.protection_repair)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.protection_open_autostart)).performClick()

        composeRule.runOnIdle { assertThat(openedAutostart).isTrue() }
    }

    private fun stopped(canRepair: Boolean, repair: RepairState = RepairState.IDLE) = ProtectionUiState(
        accessibility = AccessibilityState.STOPPED,
        lastExitCause = ExitCause.SYSTEM_CLEANUP,
        lastExitLabel = "10 ene, 09:05",
        canRepair = canRepair,
        repair = repair,
    )

    private fun text(res: Int): String = composeRule.activity.getString(res)

    private fun setContent(state: ProtectionUiState, isXiaomi: Boolean = false, configure: Handlers.() -> Unit = {}) {
        val handlers = Handlers().apply(configure)
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                ProtectionBannerContent(
                    state = state,
                    isXiaomi = isXiaomi,
                    onRepair = handlers.onRepair,
                    onOpenAccessibility = handlers.onOpenAccessibility,
                    onOpenAutostart = handlers.onOpenAutostart,
                )
            }
        }
    }

    private class Handlers {
        var onRepair: () -> Unit = {}
        var onOpenAccessibility: () -> Unit = {}
        var onOpenAutostart: () -> Unit = {}
    }
}
