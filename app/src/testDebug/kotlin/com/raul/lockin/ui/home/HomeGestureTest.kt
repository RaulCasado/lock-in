package com.raul.lockin.ui.home

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.R
import com.raul.lockin.core.data.model.LockInConfig
import com.raul.lockin.core.domain.scroll.ScrollState
import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.BlockMode
import com.raul.lockin.core.model.config.HomeApps
import com.raul.lockin.core.model.config.ScrollClosure
import com.raul.lockin.core.platform.apps.InstalledApp
import com.raul.lockin.testing.FakeClock
import com.raul.lockin.testing.FakeConfigRepository
import com.raul.lockin.testing.FakeInstalledAppsSource
import com.raul.lockin.testing.FakeLocaleProvider
import com.raul.lockin.testing.FakeModeStateStore
import com.raul.lockin.testing.FakePauseSink
import com.raul.lockin.testing.FakeScrollStateStore
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.TimeUnit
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
class HomeGestureTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `una configuracion nueva sin apps en el inicio enseña hora fecha y todas las apps`() {
        val viewModel = showHome(installed = listOf(InstalledApp("com.whatsapp", "WhatsApp")))

        compose.onNodeWithText("10:00").assertIsDisplayed()
        compose.onNodeWithText("sábado, 14 de noviembre").assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.home_all_apps)).assertIsDisplayed()
        compose.onNodeWithText("WhatsApp").assertDoesNotExist()
        assertThat(viewModel.state.value.homeApps).isEmpty()
    }

    @Test
    fun `con la pista el buscador no dice tambien que no hay ninguna app`() {
        val viewModel = showHome(installed = listOf(InstalledApp("com.reddit.frontpage", "Reddit")), openAllApps = true)
        val hint = compose.activity.getString(R.string.home_scroll_hint)
        val empty = compose.activity.getString(R.string.settings_apps_no_results)

        viewModel.setQuery("red")
        compose.waitForIdle()
        compose.onNodeWithText(hint).assertIsDisplayed()
        compose.onNodeWithText(empty).assertDoesNotExist()

        viewModel.setQuery("zzz")
        compose.waitForIdle()
        compose.onNodeWithText(hint).assertDoesNotExist()
        compose.onNodeWithText(empty).assertIsDisplayed()
    }

    @Test
    fun `con el scroll cerrado el buscador dice la hora y no que no hay ninguna app`() {
        val viewModel = showHome(
            installed = listOf(InstalledApp("com.reddit.frontpage", "Reddit")),
            openAllApps = true,
            scroll = ScrollClosure(enabled = true),
            scrollState = ScrollState(LocalDate.of(2026, 11, 14), closedUntil = Instant.parse("2026-11-14T12:22:00Z")),
        )
        val empty = compose.activity.getString(R.string.settings_apps_no_results)

        viewModel.setQuery("reddit")
        compose.waitForIdle()
        compose.onNodeWithText("13:22", substring = true).assertIsDisplayed()
        compose.onNodeWithText(empty).assertDoesNotExist()

        viewModel.setQuery("zzz")
        compose.waitForIdle()
        compose.onNodeWithText("13:22", substring = true).assertDoesNotExist()
        compose.onNodeWithText(empty).assertIsDisplayed()
    }

    @Test
    fun `swiping up from the clock opens all apps`() {
        val viewModel = showHome()

        compose.onNodeWithText("10:00").performTouchInput {
            swipe(start = center, end = center - Offset(0f, 90.dp.toPx()), durationMillis = 200)
        }
        compose.waitForIdle()

        assertThat(viewModel.state.value.allApps).isTrue()
    }

    @Test
    fun `swiping up from an app name opens all apps without launching it`() {
        val viewModel = showHome(
            installed = listOf(InstalledApp("com.example", "Example")),
            homePackages = listOf("com.example"),
        )
        installLauncher("com.example")

        compose.onNodeWithText("Example").performTouchInput {
            swipe(start = center, end = center - Offset(0f, 100.dp.toPx()), durationMillis = 200)
        }
        compose.waitForIdle()

        assertThat(viewModel.state.value.allApps).isTrue()
        assertThat(startedActivities()).isEmpty()
    }

    @Test
    fun `a twisted swipe on an app name does not launch it`() {
        val viewModel = showHome(
            installed = listOf(InstalledApp("com.example", "Example")),
            homePackages = listOf("com.example"),
        )
        installLauncher("com.example")

        compose.onNodeWithText("Example").performTouchInput {
            swipe(start = center, end = center + Offset(24.dp.toPx(), 18.dp.toPx()), durationMillis = 100)
        }
        compose.waitForIdle()

        assertThat(viewModel.state.value.allApps).isFalse()
        assertThat(startedActivities()).isEmpty()
    }

    @Test
    fun `swiping up less than 72 dp does nothing`() {
        val viewModel = showHome()

        compose.onNodeWithText("10:00").performTouchInput {
            swipe(start = center, end = center - Offset(0f, 60.dp.toPx()), durationMillis = 200)
        }
        compose.waitForIdle()

        assertThat(viewModel.state.value.allApps).isFalse()
        assertThat(startedActivities()).isEmpty()
    }

    @Test
    fun `swiping down closes all apps when the list was at the top`() {
        val viewModel = showHome(installed = manyApps(20), openAllApps = true)

        compose.onRoot().performTouchInput {
            swipe(start = center, end = center + Offset(0f, 120.dp.toPx()), durationMillis = 200)
        }
        compose.waitForIdle()

        assertThat(viewModel.state.value.allApps).isFalse()
    }

    @Test
    fun `a twisted swipe in all apps moves the list`() {
        showHome(installed = manyApps(20), openAllApps = true)
        val before = scrollValue()

        compose.onRoot().performTouchInput {
            swipe(
                start = center + Offset(-100.dp.toPx(), 250.dp.toPx()),
                end = center + Offset(100.dp.toPx(), 0f),
                durationMillis = 300,
            )
        }
        compose.waitForIdle()

        assertThat(scrollValue()).isGreaterThan(before)
    }

    @Test
    fun `a swipe that starts up and ends down in all apps does not close`() {
        val viewModel = showHome(installed = manyApps(20), openAllApps = true)

        compose.onRoot().performTouchInput {
            down(center)
            moveBy(Offset(0f, -150.dp.toPx()))
            moveBy(Offset(0f, 250.dp.toPx()))
            up()
        }
        compose.waitForIdle()

        assertThat(viewModel.state.value.allApps).isTrue()
    }

    @Test
    fun `a swipe that starts down and returns up in all apps does not close`() {
        val viewModel = showHome(installed = manyApps(20), openAllApps = true)
        val before = scrollValue()

        compose.onRoot().performTouchInput {
            down(center)
            moveBy(Offset(0f, 150.dp.toPx()))
            moveBy(Offset(0f, -250.dp.toPx()))
            up()
        }
        compose.waitForIdle()

        assertThat(viewModel.state.value.allApps).isTrue()
        assertThat(scrollValue()).isEqualTo(before)
    }

    @Test
    fun `swiping down with the list halfway only moves it until the next swipe`() {
        val viewModel = showHome(installed = manyApps(20), openAllApps = true)
        compose.onRoot().performTouchInput {
            swipe(start = center, end = center - Offset(0f, 250.dp.toPx()), durationMillis = 300)
        }
        compose.waitForIdle()
        val halfway = scrollValue()
        assertThat(viewModel.state.value.allApps).isTrue()
        assertThat(halfway).isGreaterThan(0f)

        compose.onRoot().performTouchInput {
            swipe(
                start = center - Offset(0f, 150.dp.toPx()),
                end = center + Offset(0f, 250.dp.toPx()),
                durationMillis = 300,
            )
        }
        compose.waitForIdle()
        val afterDown = scrollValue()

        assertThat(viewModel.state.value.allApps).isTrue()
        assertThat(afterDown).isLessThan(halfway)
        compose.onRoot().performTouchInput {
            swipe(start = center, end = center + Offset(0f, 120.dp.toPx()), durationMillis = 200)
        }
        compose.waitForIdle()
        assertThat(viewModel.state.value.allApps).isFalse()
    }

    @Test
    fun `typing the only matching app opens it after 300 ms`() {
        val viewModel = showHome(
            installed = listOf(InstalledApp("com.example", "Example")),
            openAllApps = true,
        )
        installLauncher("com.example")
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.settings_apps_search))
            .performTextInput("exa")
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idleFor(300, TimeUnit.MILLISECONDS)
        compose.waitForIdle()

        assertThat(viewModel.state.value.query).isEqualTo("exa")
        val started = startedActivities()
        assertThat(started).hasSize(1)
        assertThat(started.single().component?.packageName).isEqualTo("com.example")
    }

    @Test
    fun `swiping left opens the chosen app`() {
        showHome(
            installed = listOf(InstalledApp("com.example", "Example")),
            homePackages = listOf("com.example"),
            swipeLeft = "com.example",
        )
        installLauncher("com.example")

        compose.onNodeWithText("Example").performTouchInput {
            swipe(
                start = center + Offset(100.dp.toPx(), 0f),
                end = center - Offset(100.dp.toPx(), 0f),
                durationMillis = 200,
            )
        }
        compose.waitForIdle()

        val started = startedActivities()
        assertThat(started).hasSize(1)
        assertThat(started.single().component?.packageName).isEqualTo("com.example")
    }

    @Test
    fun `swiping right opens the chosen app`() {
        showHome(
            installed = listOf(InstalledApp("com.example", "Example")),
            homePackages = listOf("com.example"),
            swipeRight = "com.example",
        )
        installLauncher("com.example")

        compose.onNodeWithText("Example").performTouchInput {
            swipe(
                start = center - Offset(100.dp.toPx(), 0f),
                end = center + Offset(100.dp.toPx(), 0f),
                durationMillis = 200,
            )
        }
        compose.waitForIdle()

        val started = startedActivities()
        assertThat(started).hasSize(1)
        assertThat(started.single().component?.packageName).isEqualTo("com.example")
    }

    @Test
    fun `swiping right opens the camera when it is chosen`() {
        showHome(
            installed = listOf(InstalledApp("com.example", "Example")),
            homePackages = listOf("com.example"),
            swipeRight = HomeApps.CAMERA,
        )
        installLauncher("com.example")

        compose.onNodeWithText("Example").performTouchInput {
            swipe(
                start = center - Offset(100.dp.toPx(), 0f),
                end = center + Offset(100.dp.toPx(), 0f),
                durationMillis = 200,
            )
        }
        compose.waitForIdle()

        val started = startedActivities()
        assertThat(started).hasSize(1)
        assertThat(started.single().action).isEqualTo(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
    }

    @Test
    fun `swiping left opens the camera when it is chosen`() {
        showHome(swipeLeft = HomeApps.CAMERA)

        compose.onNodeWithText("10:00").performTouchInput {
            swipe(
                start = center + Offset(100.dp.toPx(), 0f),
                end = center - Offset(100.dp.toPx(), 0f),
                durationMillis = 200,
            )
        }
        compose.waitForIdle()

        val started = startedActivities()
        assertThat(started).hasSize(1)
        assertThat(started.single().action).isEqualTo(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
    }

    @Test
    fun `both sides are independent`() {
        showHome(
            installed = listOf(InstalledApp("com.example", "Example")),
            homePackages = listOf("com.example"),
            swipeLeft = "com.example",
            swipeRight = HomeApps.CAMERA,
        )
        installLauncher("com.example")

        compose.onNodeWithText("Example").performTouchInput {
            swipe(
                start = center + Offset(100.dp.toPx(), 0f),
                end = center - Offset(100.dp.toPx(), 0f),
                durationMillis = 200,
            )
        }
        compose.waitForIdle()
        val leftStarted = startedActivities()
        assertThat(leftStarted).hasSize(1)
        assertThat(leftStarted.single().component?.packageName).isEqualTo("com.example")

        compose.onNodeWithText("Example").performTouchInput {
            swipe(
                start = center - Offset(100.dp.toPx(), 0f),
                end = center + Offset(100.dp.toPx(), 0f),
                durationMillis = 200,
            )
        }
        compose.waitForIdle()
        val rightStarted = startedActivities()
        assertThat(rightStarted).hasSize(1)
        assertThat(rightStarted.single().action).isEqualTo(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
    }

    @Test
    fun `with nothing chosen swiping either side opens nothing`() {
        showHome()

        compose.onNodeWithText("10:00").performTouchInput {
            swipe(
                start = center + Offset(100.dp.toPx(), 0f),
                end = center - Offset(100.dp.toPx(), 0f),
                durationMillis = 200,
            )
        }
        compose.waitForIdle()
        compose.onNodeWithText("10:00").performTouchInput {
            swipe(
                start = center - Offset(100.dp.toPx(), 0f),
                end = center + Offset(100.dp.toPx(), 0f),
                durationMillis = 200,
            )
        }
        compose.waitForIdle()

        assertThat(startedActivities()).isEmpty()
    }

    @Test
    fun `a chosen app that is not installed does nothing`() {
        showHome(swipeLeft = "com.missing")

        compose.onNodeWithText("10:00").performTouchInput {
            swipe(
                start = center + Offset(100.dp.toPx(), 0f),
                end = center - Offset(100.dp.toPx(), 0f),
                durationMillis = 200,
            )
        }
        compose.waitForIdle()

        assertThat(startedActivities()).isEmpty()
    }

    @Test
    fun `a chosen app that later has pause active still opens`() {
        showHome(
            swipeLeft = "com.example",
            appConfigs = listOf(
                AppConfig(
                    packageName = "com.example",
                    label = "Example",
                    enabled = true,
                    pauseEnabled = true,
                    blockMode = BlockMode.WHOLE_APP,
                ),
            ),
        )
        installLauncher("com.example")

        compose.onNodeWithText("10:00").performTouchInput {
            swipe(
                start = center + Offset(100.dp.toPx(), 0f),
                end = center - Offset(100.dp.toPx(), 0f),
                durationMillis = 200,
            )
        }
        compose.waitForIdle()

        val started = startedActivities()
        assertThat(started).hasSize(1)
        assertThat(started.single().component?.packageName).isEqualTo("com.example")
    }

    @Test
    fun `tapping an app opens it`() {
        showHome(
            installed = listOf(InstalledApp("com.example", "Example")),
            homePackages = listOf("com.example"),
        )
        installLauncher("com.example")

        compose.onNodeWithText("Example").performTouchInput { click() }
        compose.waitForIdle()

        val started = startedActivities()
        assertThat(started).hasSize(1)
        assertThat(started.single().component?.packageName).isEqualTo("com.example")
    }

    @Test
    fun `a diagonal swipe does not open two things`() {
        val viewModel = showHome(
            installed = listOf(InstalledApp("com.example", "Example")),
            swipeLeft = "com.example",
            swipeRight = HomeApps.CAMERA,
        )
        installLauncher("com.example")

        compose.onRoot().performTouchInput {
            swipe(
                start = center,
                end = center + Offset(-100.dp.toPx(), -120.dp.toPx()),
                durationMillis = 200,
            )
        }
        compose.waitForIdle()

        assertThat(viewModel.state.value.allApps).isFalse()
        assertThat(startedActivities()).isEmpty()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w400dp-h800dp-notnight", fontScale = 2.5f)
    fun `with large text a long home list moves before all apps opens`() {
        val viewModel = showHome(
            installed = manyApps(6),
            homePackages = manyApps(6).map { it.packageName },
        )
        val before = scrollValue()

        compose.onNodeWithText("App 0").performTouchInput {
            swipe(start = center, end = center - Offset(0f, 220.dp.toPx()), durationMillis = 300)
        }
        compose.waitForIdle()
        val afterFirst = scrollValue()

        assertThat(viewModel.state.value.allApps).isFalse()
        assertThat(afterFirst).isGreaterThan(before)
        compose.onRoot().performTouchInput {
            swipe(start = center, end = center - Offset(0f, 100.dp.toPx()), durationMillis = 200)
        }
        compose.waitForIdle()
        assertThat(viewModel.state.value.allApps).isTrue()
    }

    private fun manyApps(count: Int) = (0 until count).map { InstalledApp("com.app$it", "App $it") }

    private fun showHome(
        installed: List<InstalledApp> = emptyList(),
        homePackages: List<String>? = null,
        openAllApps: Boolean = false,
        swipeLeft: String? = null,
        swipeRight: String? = null,
        appConfigs: List<AppConfig> = emptyList(),
        scroll: ScrollClosure = ScrollClosure(),
        scrollState: ScrollState = ScrollState(),
    ): HomeViewModel {
        val viewModel = HomeViewModel(
            configRepository = FakeConfigRepository(
                LockInConfig(
                    settings = AppSettings(
                        homePackages = homePackages.orEmpty(),
                        swipeLeft = swipeLeft,
                        swipeRight = swipeRight,
                        scroll = scroll,
                    ),
                    appConfigs = appConfigs,
                ),
            ),
            installedAppsSource = FakeInstalledAppsSource(apps = installed, allApps = installed),
            scrollStateStore = FakeScrollStateStore(scrollState),
            pauseSink = FakePauseSink(),
            clock = FakeClock(),
            localeProvider = FakeLocaleProvider(),
            modeStateStore = FakeModeStateStore(),
        )
        shadowOf(Looper.getMainLooper()).idle()
        if (openAllApps) viewModel.openAllApps()
        compose.setContent {
            val state by viewModel.state.collectAsState()
            HomeScreen(state, viewModel)
        }
        compose.waitForIdle()
        return viewModel
    }

    private fun installLauncher(packageName: String) {
        val component = ComponentName(packageName, "$packageName.Main")
        val packages = shadowOf(compose.activity.packageManager)
        packages.addActivityIfNotPresent(component)
        packages.addIntentFilterForActivity(
            component,
            IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) },
        )
    }

    private fun startedActivities(): List<Intent> {
        val shadow = shadowOf(compose.activity)
        return generateSequence { shadow.nextStartedActivity }.toList()
    }

    private fun scrollValue(): Float {
        val range = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        return range.value()
    }
}
