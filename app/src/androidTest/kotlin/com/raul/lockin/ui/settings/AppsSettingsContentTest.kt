package com.raul.lockin.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityViewCheckResult
import com.google.android.apps.common.testing.accessibility.framework.integrations.espresso.AccessibilityValidator
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.theme.LockInTheme
import com.raul.lockin.core.model.config.BlockMode
import com.raul.lockin.core.model.rules.SurfaceType
import com.raul.lockin.core.platform.apps.InstalledApp
import com.raul.lockin.ui.assertPressedAreasClearTheirText
import org.hamcrest.Description
import org.hamcrest.TypeSafeMatcher
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppsSettingsContentTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun enableAccessibilityChecks() {
        composeRule.enableAccessibilityChecks(
            AccessibilityValidator().setRunChecksFromRootView(true).setSuppressingResultMatcher(sheetScrim()),
        )
    }

    // Behind a tall sheet, Material reports its scrim as the thin strip left under the gesture bar.
    private fun sheetScrim() = object : TypeSafeMatcher<AccessibilityViewCheckResult>() {
        private val label = composeRule.activity.getString(androidx.compose.ui.R.string.close_sheet)

        override fun matchesSafely(result: AccessibilityViewCheckResult): Boolean =
            result.accessibilityHierarchyCheckResult.element?.contentDescription?.toString() == label

        override fun describeTo(description: Description) {
            description.appendText("the scrim of a bottom sheet")
        }
    }

    @Test
    fun pressedRowClearsItsText() {
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                AppsSettingsContent(
                    state = AppPickerState(active = listOf(InstalledApp("com.example", "Example App"))),
                    callbacks = AppPickerCallbacks(),
                    onBack = {},
                )
            }
        }

        composeRule.assertPressedAreasClearTheirText()
    }

    @Test
    fun appsSearchFiltersAndActivatesAnApp() {
        val picker = mutableStateOf(
            AppPickerState(
                active = listOf(InstalledApp("com.instagram.android", "Instagram")),
                available = listOf(InstalledApp("com.example", "Example App")),
                details = mapOf("com.example" to appConfig("com.example", "Example App", enabled = false)),
            ),
        )
        var activated: Pair<String, Boolean>? = null
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                AppsSettingsContent(
                    state = picker.value,
                    callbacks = AppPickerCallbacks(
                        onQueryChange = { query ->
                            val needle = query.trim().lowercase()
                            picker.value = picker.value.copy(
                                active = listOf(InstalledApp("com.instagram.android", "Instagram"))
                                    .filter { it.label.lowercase().contains(needle) },
                                available = listOf(InstalledApp("com.example", "Example App"))
                                    .filter { it.label.lowercase().contains(needle) },
                            )
                        },
                        onEnabledChange = { packageName, enabled ->
                            activated = packageName to enabled
                            val app = picker.value.available.firstOrNull { it.packageName == packageName }
                                ?: picker.value.active.firstOrNull { it.packageName == packageName }
                            if (app != null) {
                                picker.value = picker.value.copy(
                                    active = if (enabled) picker.value.active + app else picker.value.active - app,
                                    available = if (enabled) {
                                        picker.value.available - app
                                    } else {
                                        picker.value.available + app
                                    },
                                )
                            }
                        },
                    ),
                    onBack = {},
                )
            }
        }

        composeRule.onNodeWithTag("apps_search").performTextInput("zzz")
        composeRule.waitForIdle()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_apps_no_results))
            .assertIsDisplayed()

        composeRule.onNodeWithTag("apps_search").performTextReplacement("example")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Example App").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Example App").performClick()

        composeRule.runOnIdle { assertThat(activated).isEqualTo("com.example" to true) }
        composeRule.onNodeWithContentDescription("Example App").assertIsDisplayed()
    }

    @Test
    fun activatingAnAppMovesItAndItStaysTappableWithClockPaused() {
        composeRule.mainClock.autoAdvance = false
        val picker = mutableStateOf(
            AppPickerState(
                available = listOf(InstalledApp("com.example", "Example App")),
                details = mapOf("com.example" to appConfig("com.example", "Example App", enabled = false)),
            ),
        )
        var activated: Pair<String, Boolean>? = null
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                AppsSettingsContent(
                    state = picker.value,
                    callbacks = AppPickerCallbacks(
                        onEnabledChange = { packageName, enabled ->
                            activated = packageName to enabled
                            val app = picker.value.available.firstOrNull { it.packageName == packageName }
                            if (app != null) {
                                picker.value = picker.value.copy(
                                    active = if (enabled) picker.value.active + app else picker.value.active - app,
                                    available = if (enabled) picker.value.available - app else picker.value.available + app,
                                )
                            }
                        },
                    ),
                    onBack = {},
                )
            }
        }

        composeRule.onNodeWithContentDescription("Example App").performClick()
        composeRule.runOnIdle { assertThat(activated).isEqualTo("com.example" to true) }
        composeRule.onNodeWithContentDescription("Example App").assertExists()
    }

    @Test
    fun activeAppSheetShowsOnlyItsOwnSurfaces() {
        var toggled: Pair<String, SurfaceType>? = null
        val instagram = appConfig("com.instagram.android", "Instagram", blockMode = BlockMode.SURFACE)
        setApps(
            AppPickerState(
                active = listOf(InstalledApp("com.instagram.android", "Instagram")),
                details = mapOf("com.instagram.android" to instagram),
                surfaces = mapOf("com.instagram.android" to listOf(SurfaceType.REELS, SurfaceType.STORIES)),
            ),
            AppPickerCallbacks(onToggleSurface = { pkg, surface -> toggled = pkg to surface }),
        )

        composeRule.onNodeWithText("Instagram").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_app_pause)).assertIsDisplayed()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_app_budget)).assertIsDisplayed()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.surface_reels)).assertIsDisplayed()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.surface_stories)).assertIsDisplayed()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.surface_shorts)).assertDoesNotExist()

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.surface_reels)).performClick()
        composeRule.runOnIdle {
            assertThat(toggled).isEqualTo("com.instagram.android" to SurfaceType.REELS)
        }
    }

    @Test
    fun appToggleAndSurfaceChipsEmitChanges() {
        var enabled: Pair<String, Boolean>? = null
        var surface: Pair<String, SurfaceType>? = null
        val instagram = appConfig("com.instagram.android", "Instagram", blockMode = BlockMode.SURFACE)
        setApps(
            AppPickerState(
                active = listOf(InstalledApp("com.instagram.android", "Instagram")),
                details = mapOf("com.instagram.android" to instagram),
                surfaces = mapOf("com.instagram.android" to listOf(SurfaceType.REELS)),
            ),
            AppPickerCallbacks(
                onEnabledChange = { pkg, value -> enabled = pkg to value },
                onToggleSurface = { pkg, value -> surface = pkg to value },
            ),
        )

        composeRule.onNodeWithContentDescription("Instagram").performClick()
        composeRule.runOnIdle { assertThat(enabled).isEqualTo("com.instagram.android" to false) }

        composeRule.onNodeWithText("Instagram").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.surface_reels)).performClick()
        composeRule.runOnIdle {
            assertThat(surface).isEqualTo("com.instagram.android" to SurfaceType.REELS)
        }
    }

    @Test
    fun surfaceAppSheetShowsFallbackToggle() {
        val instagram = appConfig("com.instagram.android", "Instagram", blockMode = BlockMode.SURFACE)
        var fallback: Boolean? = null
        setApps(
            AppPickerState(
                active = listOf(InstalledApp("com.instagram.android", "Instagram")),
                details = mapOf("com.instagram.android" to instagram),
            ),
            AppPickerCallbacks(onFallbackChange = { _, value -> fallback = value }),
        )

        composeRule.onNodeWithText("Instagram").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_app_fallback))
            .assertIsDisplayed()
            .performClick()
        composeRule.runOnIdle { assertThat(fallback).isTrue() }
    }

    @Test
    fun appSheetShowsWhetherItCountsAsLeisureAndEmitsTheChange() {
        var change: Pair<String, Boolean>? = null
        setApps(
            AppPickerState(
                active = listOf(InstalledApp("com.example", "Example")),
                details = mapOf("com.example" to appConfig("com.example", "Example", blockMode = BlockMode.WHOLE_APP)),
                leisure = setOf("com.example"),
            ),
            AppPickerCallbacks(onLeisureChange = { pkg, counts -> change = pkg to counts }),
        )

        composeRule.onNodeWithText("Example").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_app_leisure))
            .assertIsOn()
            .performClick()

        composeRule.runOnIdle { assertThat(change).isEqualTo("com.example" to false) }
    }

    @Test
    fun wholeAppSheetHidesFallbackToggle() {
        val app = appConfig("com.example", "Example", blockMode = BlockMode.WHOLE_APP)
        setApps(
            AppPickerState(
                active = listOf(InstalledApp("com.example", "Example")),
                details = mapOf("com.example" to app),
            ),
            AppPickerCallbacks(),
        )

        composeRule.onNodeWithText("Example").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_app_fallback))
            .assertDoesNotExist()
    }

    @Test
    fun otherBudgetSavesOnDoneNotOnEachKey() {
        val changes = mutableListOf<Int?>()
        val app = appConfig("com.example", "Example", blockMode = BlockMode.SURFACE)
        setApps(
            AppPickerState(
                active = listOf(InstalledApp("com.example", "Example")),
                details = mapOf("com.example" to app),
            ),
            AppPickerCallbacks(onBudgetChange = { _, minutes -> changes += minutes }),
        )

        composeRule.onNodeWithText("Example").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_app_budget_other)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_budget_custom").performTextInput("9")
        composeRule.onNodeWithTag("app_budget_custom").performTextInput("0")
        composeRule.runOnIdle { assertThat(changes).isEmpty() }

        composeRule.onNodeWithTag("app_budget_custom").performImeAction()
        composeRule.runOnIdle { assertThat(changes).containsExactly(90) }
    }

    @Test
    fun emptyBudgetDoesNotChangeLimitOnConfirmOrDismiss() {
        val changes = mutableListOf<Int?>()
        val app = appConfig("com.example", "Example", blockMode = BlockMode.SURFACE, dailyBudgetMinutes = 90)
        setApps(
            AppPickerState(
                active = listOf(InstalledApp("com.example", "Example")),
                details = mapOf("com.example" to app),
            ),
            AppPickerCallbacks(onBudgetChange = { _, minutes -> changes += minutes }),
        )

        composeRule.onNodeWithText("Example").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_budget_custom").performTextReplacement("")
        composeRule.onNodeWithTag("app_budget_custom").performImeAction()
        composeRule.runOnIdle { assertThat(changes).isEmpty() }

        pressBack()
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertThat(changes).isEmpty() }
    }

    @Test
    fun closingSheetSavesTheTypedBudget() {
        val changes = mutableListOf<Int?>()
        val app = appConfig("com.example", "Example", blockMode = BlockMode.SURFACE)
        setApps(
            AppPickerState(
                active = listOf(InstalledApp("com.example", "Example")),
                details = mapOf("com.example" to app),
            ),
            AppPickerCallbacks(onBudgetChange = { _, minutes -> changes += minutes }),
        )

        composeRule.onNodeWithText("Example").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_app_budget_other)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_budget_custom").performTextInput("45")
        closeSoftKeyboard()
        pressBack()
        composeRule.waitForIdle()
        // A keyboard that is still coming up takes the first back for itself.
        if (composeRule.onAllNodesWithTag("app_detail_sheet").fetchSemanticsNodes().isNotEmpty()) pressBack()
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertThat(changes).containsExactly(45) }
    }

    @Test
    fun appsAndSurfaceChipsRemainUsableAtTwoHundredPercentFontScale() {
        val instagram = appConfig("com.instagram.android", "Instagram", blockMode = BlockMode.SURFACE)
        val picker = AppPickerState(
            active = listOf(InstalledApp("com.instagram.android", "Instagram")),
            details = mapOf("com.instagram.android" to instagram),
            surfaces = mapOf("com.instagram.android" to listOf(SurfaceType.REELS)),
        )
        composeRule.setContent {
            val current = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(current.density, fontScale = 2f)) {
                LockInTheme(darkTheme = false) {
                    AppsSettingsContent(picker, AppPickerCallbacks(), {})
                }
            }
        }

        composeRule.onNodeWithText("Instagram").assertIsDisplayed()
        composeRule.onNodeWithText("Instagram").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.surface_reels))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun appsBackButtonCallsOnBack() {
        var back = false
        setApps(AppPickerState(), AppPickerCallbacks(), onBack = { back = true })

        composeRule.onNodeWithContentDescription(composeRule.activity.getString(R.string.settings_back))
            .performClick()
        composeRule.runOnIdle { assertThat(back).isTrue() }
    }

    private fun setApps(state: AppPickerState, callbacks: AppPickerCallbacks, onBack: () -> Unit = {}) {
        composeRule.setContent {
            LockInTheme(darkTheme = false) {
                AppsSettingsContent(state, callbacks, onBack)
            }
        }
    }
}
