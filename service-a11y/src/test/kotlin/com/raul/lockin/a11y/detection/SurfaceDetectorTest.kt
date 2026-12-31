package com.raul.lockin.a11y.detection

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.rules.AppSurfaceRules
import com.raul.lockin.core.model.rules.NodeSpec
import com.raul.lockin.core.model.rules.SurfaceRule
import com.raul.lockin.core.model.rules.SurfaceType
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SurfaceDetectorTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val service: AccessibilityService = mockk(relaxed = true)
    private val rules = AppSurfaceRules(
        packageName = "com.example",
        surfaces = listOf(
            SurfaceRule(
                type = SurfaceType.REELS,
                requires = listOf(NodeSpec("clips_viewer_view_pager", minHeightRatio = 0.6)),
            ),
        ),
    )
    private val detector = SurfaceDetector(
        rulesSource = object : com.raul.lockin.a11y.rules.SurfaceRulesSource {
            override suspend fun rulesFor(packageName: String) = rules
            override suspend fun all() = listOf(rules)
        },
        versionProvider = object : PackageVersionProvider {
            override fun longVersionCode(packageName: String): Long = 1
        },
    )

    @Test
    fun `pip and small windows are ignored`() = runTest {
        every { service.resources } returns context.resources
        every { service.windows } returns listOf(window(pip = true))

        assertThat(detector.snapshot(service, rules)).isNull()

        every { service.windows } returns listOf(window(width = 100, height = 100))

        assertThat(detector.snapshot(service, rules)).isNull()
    }

    @Test
    fun `full screen window finds surface ids`() = runTest {
        val node = node("com.example:id/clips_viewer_view_pager", visible = true, height = 1800)
        every { service.resources } returns context.resources
        every { service.windows } returns listOf(window(nodes = listOf(node)))

        val snapshot = detector.snapshot(service, rules)

        assertThat(snapshot).isNotNull()
        assertThat(snapshot!!.className).isEqualTo("MainActivity")
        assertThat(snapshot.nodes.single().viewId).contains("clips_viewer_view_pager")
    }

    private fun window(
        pip: Boolean = false,
        width: Int = 1080,
        height: Int = 2400,
        root: AccessibilityNodeInfo = node("", visible = true, height = height),
        nodes: List<AccessibilityNodeInfo> = emptyList(),
    ): AccessibilityWindowInfo {
        val window = mockk<AccessibilityWindowInfo>(relaxed = true)
        every { window.type } returns AccessibilityWindowInfo.TYPE_APPLICATION
        every { window.isActive } returns true
        every { window.isFocused } returns true
        every { window.isInPictureInPictureMode } returns pip
        every { window.getBoundsInScreen(any()) } answers {
            firstArg<Rect>().set(0, 0, width, height)
        }
        every { window.root } returns root
        every { root.packageName } returns "com.example"
        every { root.className } returns "MainActivity"
        every { root.findAccessibilityNodeInfosByViewId(any()) } returns nodes
        return window
    }

    private fun node(viewId: String, visible: Boolean, height: Int): AccessibilityNodeInfo {
        val node = mockk<AccessibilityNodeInfo>(relaxed = true)
        every { node.viewIdResourceName } returns viewId
        every { node.isVisibleToUser } returns visible
        every { node.isSelected } returns false
        every { node.className } returns "android.widget.FrameLayout"
        every { node.getBoundsInScreen(any()) } answers {
            firstArg<Rect>().set(0, 0, 1080, height)
        }
        every { node.childCount } returns 0
        return node
    }
}
