package com.raul.lockin.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.theme.LockInTheme
import com.raul.lockin.core.platform.setup.UsageAccessStatus
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PermissionsSettingsContentTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun enableAccessibilityChecks() {
        composeRule.enableAccessibilityChecks()
    }

    @Test
    fun usagePermissionCanOpenSystemSettings() {
        val actions = mutableListOf<SettingsPermission>()
        setContent(grantedSetup().copy(usageAccess = UsageAccessStatus.DENIED)) { actions += it }

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.today_permission_action))
            .performClick()
        composeRule.runOnIdle { assertThat(actions).containsExactly(SettingsPermission.USAGE) }
    }

    @Test
    fun permissionStatusIsReadableAndExplanationOnlyShowsWhenMissing() {
        setContent(grantedSetup().copy(usageAccess = UsageAccessStatus.DENIED))

        val expected = composeRule.activity.getString(R.string.settings_permission_usage) + ", " +
            composeRule.activity.getString(R.string.settings_status_denied)
        composeRule.onNodeWithContentDescription(expected, substring = true).assertExists()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_permission_usage_body))
            .assertIsDisplayed()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_permission_notifications_body))
            .assertDoesNotExist()
    }

    @Test
    fun permissionsScreenShowsSecureSettingsWhenMissing() {
        val setup = grantedSetup(writeSecureSettingsGranted = false)
        setContent(setup)

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_permission_secure))
            .assertIsDisplayed()
        val expected = composeRule.activity.getString(R.string.settings_permission_secure) + ", " +
            composeRule.activity.getString(R.string.settings_status_denied)
        composeRule.onNodeWithContentDescription(expected, substring = true).assertExists()
    }

    @Test
    fun grantedPermissionsHideActionAndExplanation() {
        setContent(grantedSetup(writeSecureSettingsGranted = true))

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_permission_usage))
            .assertIsDisplayed()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_permission_usage_body))
            .assertDoesNotExist()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.today_permission_action))
            .assertDoesNotExist()
    }

    private fun setContent(setup: com.raul.lockin.core.platform.setup.SetupSnapshot, onAction: (SettingsPermission) -> Unit = {}) {
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                PermissionsSettingsContent(setup, {}, onAction)
            }
        }
    }
}
