package com.raul.lockin.ui.settings

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.R
import com.raul.lockin.a11y.rules.SurfaceRulesSource
import com.raul.lockin.core.data.model.LockInConfig
import com.raul.lockin.core.designsystem.theme.LockInTheme
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.HomeApps
import com.raul.lockin.core.model.messages.DefaultMessages
import com.raul.lockin.core.model.rules.AppSurfaceRules
import com.raul.lockin.core.platform.apps.InstalledApp
import com.raul.lockin.testing.FakeClock
import com.raul.lockin.testing.FakeConfigRepository
import com.raul.lockin.testing.FakeInstalledAppsSource
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h800dp-notnight")
class HomeAppsSettingsScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `escribir en apps del inicio filtra la lista y al volver el campo esta vacio`() {
        val installed = listOf(
            InstalledApp("com.cafe", "Café"),
            InstalledApp("com.otro", "Otro"),
        )
        val viewModel = createViewModel(installed, listOf("com.cafe"))
        var open by mutableStateOf(true)
        compose.setContent {
            LockInTheme(darkTheme = false) {
                if (open) HomeAppsSettingsScreen(onBack = { open = false }, viewModel = viewModel)
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Café").assertIsDisplayed()
        compose.onNodeWithText("Otro").assertIsDisplayed()
        compose.onNodeWithTag("home_apps_search").performTextInput("CAFE")
        compose.waitForIdle()
        compose.onNodeWithText("Café").assertIsDisplayed()
        compose.onNodeWithText("Otro").assertDoesNotExist()
        compose.onNodeWithTag("home_apps_search").performTextReplacement("zzz")
        compose.waitForIdle()
        compose.onNodeWithText(compose.activity.getString(R.string.settings_apps_no_results)).assertIsDisplayed()

        compose.runOnIdle { open = false }
        compose.waitForIdle()
        compose.runOnIdle { open = true }
        compose.waitForIdle()
        assertThat(editableText()).isEmpty()
        compose.onNodeWithText("Otro").assertIsDisplayed()
    }

    @Test
    fun `el buscador de apps del inicio sigue visible al desplazar la lista`() {
        val installed = (1..20).map { InstalledApp("com.app$it", "App $it") }
        val viewModel = createViewModel(installed)
        compose.setContent {
            LockInTheme(darkTheme = false) {
                HomeAppsSettingsScreen(onBack = {}, viewModel = viewModel)
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag("home_apps_list").performScrollToIndex(19)
        compose.waitForIdle()
        compose.onNodeWithTag("home_apps_search").assertIsDisplayed()
    }

    @Test
    fun `con seis marcadas el septimo no se puede marcar hasta desmarcar una visible`() {
        val installed = (1..7).map { InstalledApp("com.app$it", "App $it") }
        val marked = installed.take(6).map { it.packageName }
        val viewModel = createViewModel(installed, marked)
        compose.setContent {
            LockInTheme(darkTheme = false) {
                HomeAppsSettingsScreen(onBack = {}, viewModel = viewModel)
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag("home_apps_search").performTextInput("App 7")
        compose.waitForIdle()
        row("App 7").assertIsOff().assertIsNotEnabled()

        compose.onNodeWithTag("home_apps_search").performTextReplacement("App 1")
        compose.waitForIdle()
        row("App 1").assertIsOn().assertIsEnabled().performClick()
        compose.waitForIdle()
        row("App 1").assertIsOff()

        compose.onNodeWithTag("home_apps_search").performTextReplacement("App 7")
        compose.waitForIdle()
        row("App 7").assertIsOff().assertIsEnabled().performClick()
        compose.waitForIdle()
        row("App 7").assertIsOn()
    }

    @Test
    fun `elegir camara app y nada desde ajustes vuelve a apps del inicio y cada lado es independiente`() {
        val installed = listOf(
            InstalledApp("com.cafe", "Café"),
            InstalledApp("com.otro", "Otro"),
        )
        val config = FakeConfigRepository(
            LockInConfig(messages = DefaultMessages.all, settings = AppSettings()),
        )
        val viewModel = createViewModel(installed, config = config)
        compose.setContent {
            LockInTheme(darkTheme = false) {
                HomeAppsSettingsScreen(onBack = {}, viewModel = viewModel)
            }
        }
        compose.waitForIdle()
        val left = compose.activity.getString(R.string.settings_swipe_left)
        val right = compose.activity.getString(R.string.settings_swipe_right)
        val nothing = compose.activity.getString(R.string.settings_swipe_nothing)
        val camera = compose.activity.getString(R.string.settings_swipe_camera)

        compose.onNodeWithTag("swipe_LEFT").assertTextContains(left).assertTextContains(nothing)
        compose.onNodeWithTag("swipe_RIGHT").assertTextContains(right).assertTextContains(nothing)

        compose.onNodeWithTag("swipe_LEFT").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(camera).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("swipe_LEFT").assertTextContains(camera)
        compose.onNodeWithTag("swipe_RIGHT").assertTextContains(nothing)
        assertThat(config.current.settings.swipeLeft).isEqualTo(HomeApps.CAMERA)

        compose.onNodeWithTag("swipe_RIGHT").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Café").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("swipe_RIGHT").assertTextContains("Café")
        compose.onNodeWithTag("swipe_LEFT").assertTextContains(camera)
        assertThat(config.current.settings.swipeRight).isEqualTo("com.cafe")

        compose.onNodeWithTag("swipe_LEFT").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(nothing).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("swipe_LEFT").assertTextContains(nothing)
        compose.onNodeWithTag("swipe_RIGHT").assertTextContains("Café")
        assertThat(config.current.settings.swipeLeft).isNull()
        assertThat(config.current.settings.swipeRight).isEqualTo("com.cafe")
    }

    @Test
    fun `el buscador de gestos filtra y queda vacio al entrar y al salir`() {
        val installed = listOf(
            InstalledApp("com.cafe", "Café"),
            InstalledApp("com.otro", "Otro"),
        )
        val config = FakeConfigRepository(
            LockInConfig(messages = DefaultMessages.all, settings = AppSettings()),
        )
        val viewModel = createViewModel(installed, config = config)
        compose.setContent {
            LockInTheme(darkTheme = false) {
                HomeAppsSettingsScreen(onBack = {}, viewModel = viewModel)
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag("swipe_LEFT").performClick()
        compose.waitForIdle()
        assertThat(editableText("gesture_search")).isEmpty()
        compose.onNodeWithTag("gesture_search").performTextInput("CAFE")
        compose.waitForIdle()
        compose.onNodeWithText("Café").assertIsDisplayed()
        compose.onNodeWithText("Otro").assertDoesNotExist()

        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        compose.onNodeWithTag("swipe_LEFT").assertIsDisplayed()
        assertThat(config.current.settings.swipeLeft).isNull()

        compose.onNodeWithTag("swipe_LEFT").performClick()
        compose.waitForIdle()
        assertThat(editableText("gesture_search")).isEmpty()
        compose.onNodeWithText("Otro").assertIsDisplayed()
        compose.onNodeWithTag("gesture_search").performTextInput("CAFE")
        compose.waitForIdle()
        compose.onNodeWithText("Café").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("swipe_LEFT").assertTextContains("Café")
        compose.onNodeWithTag("swipe_LEFT").performClick()
        compose.waitForIdle()
        assertThat(editableText("gesture_search")).isEmpty()
    }

    @Test
    fun `escribir rapido no pierde letras aunque la lista tarde en filtrarse`() {
        compose.setContent { AppSearchField(onQueryChange = {}, modifier = Modifier.testTag("search")) }

        "Reddit".forEach { compose.onNodeWithTag("search").performTextInput(it.toString()) }

        assertThat(editableText("search")).isEqualTo("Reddit")
    }

    @Test
    fun `si la app elegida ya no esta instalada el ajuste muestra nada`() {
        val installed = listOf(InstalledApp("com.otro", "Otro"))
        val config = FakeConfigRepository(
            LockInConfig(
                messages = DefaultMessages.all,
                settings = AppSettings(swipeLeft = "com.missing", swipeRight = HomeApps.CAMERA),
            ),
        )
        val viewModel = createViewModel(installed, config = config)
        compose.setContent {
            LockInTheme(darkTheme = false) {
                HomeAppsSettingsScreen(onBack = {}, viewModel = viewModel)
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag("swipe_LEFT")
            .assertTextContains(compose.activity.getString(R.string.settings_swipe_nothing))
        compose.onNodeWithTag("swipe_RIGHT")
            .assertTextContains(compose.activity.getString(R.string.settings_swipe_camera))
    }

    private fun row(label: String) = compose.onNode(hasText(label) and isToggleable())

    private fun createViewModel(
        installed: List<InstalledApp>,
        homePackages: List<String> = emptyList(),
        config: FakeConfigRepository = FakeConfigRepository(
            LockInConfig(
                messages = DefaultMessages.all,
                settings = AppSettings(homePackages = homePackages),
            ),
        ),
    ): AppPickerViewModel {
        val viewModel = AppPickerViewModel(
            configRepository = config,
            installedAppsSource = FakeInstalledAppsSource(apps = installed, allApps = installed),
            surfaceRulesSource = object : SurfaceRulesSource {
                override suspend fun rulesFor(packageName: String): AppSurfaceRules? = null
                override suspend fun all(): List<AppSurfaceRules> = emptyList()
            },
            clock = FakeClock(),
        )
        shadowOf(Looper.getMainLooper()).idle()
        return viewModel
    }

    private fun editableText(tag: String = "home_apps_search"): String = compose.onNodeWithTag(tag).fetchSemanticsNode()
        .config[SemanticsProperties.EditableText].text
}
