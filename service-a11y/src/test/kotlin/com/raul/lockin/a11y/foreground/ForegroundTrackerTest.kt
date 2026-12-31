package com.raul.lockin.a11y.foreground

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ForegroundTrackerTest {

    private val classifier = object : PackageClassifier {
        override fun classify(packageName: String): ForegroundFilter = when (packageName) {
            "com.raul.lockin", "com.android.systemui" -> ForegroundFilter.TRANSIENT
            "com.google.android.dialer" -> ForegroundFilter.NON_INTERRUPTIBLE
            else -> ForegroundFilter.ALLOWED
        }
    }
    private val tracker = ForegroundTracker(classifier)
    private val service: AccessibilityService = mockk(relaxed = true)

    @Test
    fun `configured app resolves from the active application window`() {
        windows(appWindow("com.example.social", active = true))
        tracker.attach(service)

        val resolution = tracker.resolve(signal(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, "com.example.social"))

        assertThat(resolution).isEqualTo(
            ForegroundResolution.App(ForegroundApp("com.example.social", "MainActivity")),
        )
    }

    @Test
    fun `volume panel events keep the app underneath in the foreground`() {
        // HyperOS: pressing volume raises window events from com.miui.misound while
        // TikTok stays the active application window.
        windows(
            appWindow("com.zhiliaoapp.musically", active = true),
            systemWindow(),
        )
        tracker.attach(service)

        listOf(
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOWS_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
        ).forEach { type ->
            assertThat(tracker.resolve(signal(type, "com.miui.misound"))).isEqualTo(
                ForegroundResolution.App(ForegroundApp("com.zhiliaoapp.musically", "MainActivity")),
            )
        }
    }

    @Test
    fun `own pause screen and system ui are ignored`() {
        windows(appWindow("com.raul.lockin", active = true))
        tracker.attach(service)

        assertThat(
            tracker.resolve(signal(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, "com.raul.lockin")),
        ).isEqualTo(ForegroundResolution.Ignored)
        assertThat(
            tracker.resolve(signal(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED, "com.android.systemui")),
        ).isEqualTo(ForegroundResolution.Ignored)
    }

    @Test
    fun `dialer clears the foreground`() {
        windows(appWindow("com.google.android.dialer", active = true))
        tracker.attach(service)

        assertThat(
            tracker.resolve(signal(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, "com.google.android.dialer")),
        ).isEqualTo(ForegroundResolution.Clear)
    }

    @Test
    fun `no application window leaves the state untouched`() {
        windows(systemWindow())
        tracker.attach(service)

        assertThat(
            tracker.resolve(signal(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, "com.example.social")),
        ).isEqualTo(ForegroundResolution.Ignored)
    }

    @Test
    fun `a window state change without a package keeps the app underneath`() {
        windows(appWindow("com.example.social", active = true))
        tracker.attach(service)

        assertThat(
            tracker.resolve(signal(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, null)),
        ).isEqualTo(ForegroundResolution.App(ForegroundApp("com.example.social", "MainActivity")))
    }

    @Test
    fun `an active pip window with home behind is ignored`() {
        windows(
            appWindow("com.google.android.youtube", active = true, pip = true),
            appWindow("com.android.launcher", active = false, focused = false),
        )
        tracker.attach(service)

        assertThat(
            tracker.resolve(signal(AccessibilityEvent.TYPE_WINDOWS_CHANGED, "com.google.android.youtube")),
        ).isEqualTo(ForegroundResolution.Ignored)
    }

    @Test
    fun `an active pip window does not hide the app focused in front`() {
        windows(
            appWindow("com.google.android.youtube", active = true, pip = true),
            appWindow("com.example.social", active = false, focused = true),
        )
        tracker.attach(service)

        assertThat(
            tracker.resolve(signal(AccessibilityEvent.TYPE_WINDOWS_CHANGED, "com.google.android.youtube")),
        ).isEqualTo(ForegroundResolution.App(ForegroundApp("com.example.social", "MainActivity")))
    }

    private fun windows(vararg list: AccessibilityWindowInfo) {
        every { service.windows } returns list.toList()
    }

    private fun appWindow(
        packageName: String,
        active: Boolean,
        focused: Boolean = active,
        pip: Boolean = false,
    ): AccessibilityWindowInfo {
        val root = mockk<AccessibilityNodeInfo>(relaxed = true)
        every { root.packageName } returns packageName
        every { root.className } returns "MainActivity"
        val window = mockk<AccessibilityWindowInfo>(relaxed = true)
        every { window.type } returns AccessibilityWindowInfo.TYPE_APPLICATION
        every { window.isActive } returns active
        every { window.isFocused } returns focused
        every { window.isInPictureInPictureMode } returns pip
        every { window.root } returns root
        return window
    }

    private fun systemWindow(): AccessibilityWindowInfo {
        val window = mockk<AccessibilityWindowInfo>(relaxed = true)
        every { window.type } returns AccessibilityWindowInfo.TYPE_SYSTEM
        every { window.isActive } returns false
        every { window.isFocused } returns false
        return window
    }

    private fun signal(type: Int, packageName: String?) = A11ySignal(
        eventType = type,
        packageName = packageName,
        className = "MainActivity",
        windowId = 1,
    )
}
