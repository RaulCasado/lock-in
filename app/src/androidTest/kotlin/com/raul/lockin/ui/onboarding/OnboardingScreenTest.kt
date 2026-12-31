package com.raul.lockin.ui.onboarding

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.theme.LockInTheme
import com.raul.lockin.core.model.config.Preset
import com.raul.lockin.core.model.config.ScrollClosure
import com.raul.lockin.core.model.protection.AccessibilityState
import com.raul.lockin.core.platform.apps.InstalledApp
import com.raul.lockin.core.platform.setup.SetupSnapshot
import com.raul.lockin.core.platform.setup.UsageAccessStatus
import com.raul.lockin.ui.settings.SettingsPermission
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OnboardingScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun enableAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()
    }

    @Test
    fun primaryButtonCompletesAllStepsWithBalancedPresetAndNoApps() {
        var done: Triple<Preset, List<InstalledApp>, Boolean>? = null
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                OnboardingContent(
                    null,
                    isXiaomi = false,
                    onDone = { preset, apps, scroll -> done = Triple(preset, apps, scroll) },
                    onOpenPermission = {},
                    onOpenAutostart = {},
                )
            }
        }

        assertThat(OnboardingStep.entries.size).isEqualTo(4)
        OnboardingStep.entries.forEach { step ->
            composeRule.onNodeWithTag(OnboardingTestTags.step(step)).assertIsDisplayed()
            composeRule.onNodeWithTag(OnboardingTestTags.PRIMARY).performClick()
        }

        composeRule.runOnIdle {
            assertThat(done).isEqualTo(Triple(Preset.BALANCED, emptyList<InstalledApp>(), false))
        }
    }

    @Test
    fun missingPermissionOpensItsSettings() {
        var opened: SettingsPermission? = null
        val setup = SetupSnapshot(
            usageAccess = UsageAccessStatus.DENIED,
            hasRecentUsageData = false,
            notificationsGranted = true,
            accessibility = AccessibilityState.RUNNING,
            batteryUnrestricted = true,
        )
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                OnboardingContent(
                    setup,
                    isXiaomi = false,
                    onDone = { _, _, _ -> },
                    onOpenPermission = { opened = it },
                    onOpenAutostart = {},
                )
            }
        }
        repeat(3) { composeRule.onNodeWithTag(OnboardingTestTags.PRIMARY).performClick() }

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.today_permission_action)).performClick()

        composeRule.runOnIdle { assertThat(opened).isEqualTo(SettingsPermission.USAGE) }
    }

    @Test
    fun accessibilityOffSaysHowToGetPastTheRestrictedSetting() {
        var setup by mutableStateOf(
            SetupSnapshot(
                usageAccess = UsageAccessStatus.GRANTED,
                hasRecentUsageData = true,
                notificationsGranted = true,
                accessibility = AccessibilityState.DISABLED,
                batteryUnrestricted = true,
            ),
        )
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                OnboardingContent(
                    setup,
                    isXiaomi = false,
                    onDone = { _, _, _ -> },
                    onOpenPermission = {},
                    onOpenAutostart = {},
                )
            }
        }
        repeat(3) { composeRule.onNodeWithTag(OnboardingTestTags.PRIMARY).performClick() }
        val hint = composeRule.activity.getString(R.string.protection_restricted_hint)
        composeRule.onNodeWithText(hint).assertIsDisplayed()

        composeRule.runOnIdle { setup = setup.copy(accessibility = AccessibilityState.RUNNING) }

        composeRule.onNodeWithText(hint).assertDoesNotExist()
    }

    @Test
    fun selectedPresetIsReturned() {
        var done: Triple<Preset, List<InstalledApp>, Boolean>? = null
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                OnboardingContent(
                    null,
                    isXiaomi = false,
                    onDone = { preset, apps, scroll -> done = Triple(preset, apps, scroll) },
                    onOpenPermission = {},
                    onOpenAutostart = {},
                )
            }
        }

        repeat(2) { composeRule.onNodeWithTag(OnboardingTestTags.PRIMARY).performClick() }
        composeRule.onNodeWithTag(OnboardingTestTags.preset(Preset.STRICT)).performClick()
        repeat(2) { composeRule.onNodeWithTag(OnboardingTestTags.PRIMARY).performClick() }

        composeRule.runOnIdle {
            assertThat(done?.first).isEqualTo(Preset.STRICT)
            assertThat(done?.third).isFalse()
        }
    }

    @Test
    fun appsStepSelectsInstalledAppsNoneByDefaultAndKeepsThemBackAndForth() {
        val instagram = InstalledApp("com.instagram.android", "Instagram")
        val youtube = InstalledApp("com.google.android.youtube", "YouTube")
        var done: Triple<Preset, List<InstalledApp>, Boolean>? = null
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                OnboardingContent(
                    null,
                    isXiaomi = false,
                    onDone = { preset, apps, scroll -> done = Triple(preset, apps, scroll) },
                    onOpenPermission = {},
                    onOpenAutostart = {},
                    apps = listOf(youtube, instagram),
                    scroll = ScrollClosure(),
                )
            }
        }

        composeRule.onNodeWithTag(OnboardingTestTags.PRIMARY).performClick()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.onboarding_apps_title)).assertIsDisplayed()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.onboarding_apps_body)).assertIsDisplayed()
        composeRule.onNodeWithTag(OnboardingTestTags.app(youtube.packageName)).assertIsOff()
        composeRule.onNodeWithTag(OnboardingTestTags.app(instagram.packageName)).assertIsOff()
        val none = composeRule.activity.getString(R.string.onboarding_apps_continue_none)
        composeRule.onNodeWithText(none).assertIsDisplayed().performClick()

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.onboarding_goal_title)).assertIsDisplayed()
        composeRule.onNodeWithTag(OnboardingTestTags.BACK).performClick()
        composeRule.onNodeWithTag(OnboardingTestTags.app(instagram.packageName)).performClick()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.onboarding_apps_continue_selected, 1))
            .assertIsDisplayed()
        composeRule.onNodeWithTag(OnboardingTestTags.PRIMARY).performClick()

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_scroll_enable)).assertIsDisplayed()
        composeRule.onNodeWithTag(OnboardingTestTags.SCROLL_TOGGLE).assertIsOff()
        composeRule.onNodeWithText("10 min cada vez, 3 veces al día, de 9:00 a 21:00. Se cambia en Ajustes.")
            .assertIsDisplayed()
        composeRule.onNodeWithTag(OnboardingTestTags.SCROLL_TOGGLE).performClick()
        composeRule.onNodeWithTag(OnboardingTestTags.SCROLL_TOGGLE).assertIsOn()
        composeRule.onNodeWithTag(OnboardingTestTags.PRIMARY).performClick()
        composeRule.onNodeWithTag(OnboardingTestTags.PRIMARY).performClick()

        composeRule.runOnIdle {
            assertThat(done).isEqualTo(Triple(Preset.BALANCED, listOf(instagram), true))
        }
    }

    @Test
    fun systemBackReturnsToThePreviousStep() {
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                OnboardingContent(
                    null,
                    isXiaomi = false,
                    onDone = { _, _, _ -> },
                    onOpenPermission = {},
                    onOpenAutostart = {},
                )
            }
        }

        composeRule.onNodeWithTag(OnboardingTestTags.PRIMARY).performClick()
        composeRule.onNodeWithTag(OnboardingTestTags.step(OnboardingStep.APPS)).assertIsDisplayed()

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }

        composeRule.onNodeWithTag(OnboardingTestTags.step(OnboardingStep.WELCOME)).assertIsDisplayed()
    }

    @Test
    fun backButtonReturnsToThePreviousStep() {
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                OnboardingContent(
                    null,
                    isXiaomi = false,
                    onDone = { _, _, _ -> },
                    onOpenPermission = {},
                    onOpenAutostart = {},
                )
            }
        }

        composeRule.onNodeWithTag(OnboardingTestTags.PRIMARY).performClick()
        composeRule.onNodeWithTag(OnboardingTestTags.step(OnboardingStep.APPS)).assertIsDisplayed()

        composeRule.onNodeWithTag(OnboardingTestTags.BACK).assertIsDisplayed().performClick()

        composeRule.onNodeWithTag(OnboardingTestTags.step(OnboardingStep.WELCOME)).assertIsDisplayed()
    }

    @Test
    fun lightThemePaintsALightBackground() {
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                OnboardingContent(null, false, { _, _, _ -> }, {}, {})
            }
        }

        val pixel = composeRule.onRoot().captureToImage().toPixelMap()[10, 400]

        assertThat(pixel.luminance()).isGreaterThan(0.8f)
    }

    @Test
    fun darkThemePaintsADarkBackground() {
        composeRule.setContent {
            LockInTheme(darkTheme = true) {
                OnboardingContent(null, false, { _, _, _ -> }, {}, {})
            }
        }

        val pixel = composeRule.onRoot().captureToImage().toPixelMap()[10, 400]

        assertThat(pixel.luminance()).isLessThan(0.1f)
    }
}
