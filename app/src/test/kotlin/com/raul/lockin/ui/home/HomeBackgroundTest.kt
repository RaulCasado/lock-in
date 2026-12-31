package com.raul.lockin.ui.home

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.raul.lockin.core.platform.apps.InstalledApp
import com.raul.lockin.testing.FakeClock
import com.raul.lockin.testing.FakeConfigRepository
import com.raul.lockin.testing.FakeInstalledAppsSource
import com.raul.lockin.testing.FakeLocaleProvider
import com.raul.lockin.testing.FakeModeStateStore
import com.raul.lockin.testing.FakePauseSink
import com.raul.lockin.testing.FakeScrollStateStore
import kotlin.math.abs
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeBackgroundTest {

    @Test
    @Config(sdk = [35], qualifiers = "notnight")
    fun `HomeActivity theme asks for the phone wallpaper and transparent window`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val info = context.packageManager.getActivityInfo(ComponentName(context, HomeActivity::class.java), 0)
        val attrs = context.obtainStyledAttributes(
            info.theme,
            intArrayOf(android.R.attr.windowShowWallpaper, android.R.attr.windowBackground),
        )
        attrs.use {
            assertThat(it.getBoolean(0, false)).isTrue()
            assertThat(it.getColor(1, Color.BLACK)).isEqualTo(Color.TRANSPARENT)
        }
    }

    @Test
    @Config(sdk = [35], qualifiers = "notnight")
    fun `home content lets the wallpaper red show through darkened`() {
        val pixel = paintOver(ComposeColor.Red, HomeUiState(allApps = false)).getPixel(396, 796)
        assertNear(Color.red(pixel), 180, "red on home")
        assertNear(Color.green(pixel), 0, "green on home")
        assertNear(Color.blue(pixel), 0, "blue on home")
    }

    @Test
    @Config(sdk = [35], qualifiers = "notnight")
    fun `all apps content lets the wallpaper red show through darker`() {
        val pixel = paintOver(ComposeColor.Red, HomeUiState(allApps = true)).getPixel(396, 796)
        assertNear(Color.red(pixel), 94, "red on all apps")
        assertNear(Color.green(pixel), 10, "green on all apps")
        assertNear(Color.blue(pixel), 11, "blue on all apps")
    }

    @Test
    @Config(sdk = [35], qualifiers = "notnight")
    fun `home text draws a dark shadow over the light veil`() {
        val image = paintOver(ComposeColor.White, homeState())
        val pixel = image.getPixel(396, 796)
        assertNear(Color.red(pixel), 180, "veil on white")
        assertWithMessage("shadow pixels near home texts")
            .that(darkerPixels(image, 130)).isGreaterThan(0)
    }

    @Test
    @Config(sdk = [35], qualifiers = "notnight")
    fun `all apps text draws a dark shadow over the light veil`() {
        val image = paintOver(ComposeColor.White, allAppsState())
        val pixel = image.getPixel(396, 796)
        assertNear(Color.red(pixel), 94, "veil on white")
        assertWithMessage("shadow pixels near all apps texts")
            .that(darkerPixels(image, 75)).isGreaterThan(0)
    }

    @Test
    @Config(sdk = [35], qualifiers = "notnight")
    fun `search text draws a dark shadow over the light veil`() {
        val image = paintOver(ComposeColor.White, allAppsState())
        assertWithMessage("shadow pixels on the search field")
            .that(darkerPixels(image, 88, top = 82, bottom = 132)).isGreaterThan(0)
    }

    private fun homeState() = HomeUiState(
        time = "09:00",
        date = "lunes, 1 de enero",
        homeApps = listOf(InstalledApp("com.example", "Example")),
    )

    private fun allAppsState() = HomeUiState(
        allApps = true,
        query = "Example",
        results = listOf(InstalledApp("com.example", "Example")),
    )

    private fun paintOver(background: ComposeColor, state: HomeUiState): Bitmap {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val viewModel = HomeViewModel(
            configRepository = FakeConfigRepository(),
            installedAppsSource = FakeInstalledAppsSource(),
            scrollStateStore = FakeScrollStateStore(),
            pauseSink = FakePauseSink(),
            clock = FakeClock(),
            localeProvider = FakeLocaleProvider(),
            modeStateStore = FakeModeStateStore(),
        )
        activity.setContent {
            Box(Modifier.fillMaxSize().background(background)) {
                HomeScreen(state, viewModel)
            }
        }
        shadowOf(Looper.getMainLooper()).idle()
        val composeView = (activity.findViewById<ViewGroup>(android.R.id.content)).getChildAt(0)
        composeView.measure(
            View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY),
        )
        composeView.layout(0, 0, 400, 800)
        val bitmap = Bitmap.createBitmap(400, 800, Bitmap.Config.ARGB_8888)
        composeView.draw(Canvas(bitmap))
        return bitmap
    }

    private fun darkerPixels(
        image: Bitmap,
        threshold: Int,
        top: Int = 0,
        bottom: Int = image.height,
    ): Int {
        var count = 0
        for (y in top until bottom) {
            for (x in 0 until image.width) {
                val pixel = image.getPixel(x, y)
                if (maxOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel)) < threshold) count++
            }
        }
        return count
    }

    private fun assertNear(actual: Int, expected: Int, what: String) {
        assertWithMessage(what).that(abs(actual - expected)).isAtMost(3)
    }
}
