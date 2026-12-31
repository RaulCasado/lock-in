package com.raul.lockin.a11y.foreground

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import com.raul.lockin.a11y.detection.isInPictureInPicture
import com.raul.lockin.core.platform.log.reportFailure
import javax.inject.Inject
import javax.inject.Singleton

sealed interface ForegroundResolution {
    data class App(val app: ForegroundApp) : ForegroundResolution

    /** Real foreground loss (launcher, dialer, unknown window): hide and clear. */
    data object Clear : ForegroundResolution

    /** Own overlay, SystemUI or IME event: leave the current state untouched. */
    data object Ignored : ForegroundResolution
}

interface ForegroundResolver {
    fun attach(service: AccessibilityService)
    fun resolve(signal: A11ySignal): ForegroundResolution
}

@Singleton
class ForegroundTracker @Inject constructor(private val classifier: PackageClassifier) : ForegroundResolver {

    private var service: AccessibilityService? = null

    override fun attach(service: AccessibilityService) {
        this.service = service
    }

    /**
     * Resolves the foreground from the active application window only.
     *
     * The event package is never trusted on its own: HyperOS raises window events for
     * the volume panel (com.miui.misound), floating windows and system plugins while the
     * app underneath stays active. Treating those packages as "the foreground" hid the
     * pause and showed it again with a fresh countdown on every volume key press.
     */
    override fun resolve(signal: A11ySignal): ForegroundResolution {
        val eventPackage = signal.packageName
        if (signal.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            eventPackage != null &&
            classifier.classify(eventPackage) == ForegroundFilter.TRANSIENT
        ) {
            // Cheap skip: content churn from our own UI, SystemUI or the keyboard.
            return ForegroundResolution.Ignored
        }
        if (signal.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            signal.eventType != AccessibilityEvent.TYPE_WINDOWS_CHANGED &&
            signal.eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) {
            return ForegroundResolution.Ignored
        }
        val current = service ?: return ForegroundResolution.Ignored
        val windows = try {
            current.windows
        } catch (expected: SecurityException) {
            reportFailure("ForegroundTracker", expected)
            return ForegroundResolution.Ignored
        } catch (expected: IllegalStateException) {
            reportFailure("ForegroundTracker", expected)
            return ForegroundResolution.Ignored
        } ?: return ForegroundResolution.Ignored
        val window = windows.firstOrNull {
            it.type == AccessibilityWindowInfo.TYPE_APPLICATION && !it.isInPictureInPicture() && it.isActive
        } ?: windows.firstOrNull {
            it.type == AccessibilityWindowInfo.TYPE_APPLICATION && !it.isInPictureInPicture() && it.isFocused
        } ?: return ForegroundResolution.Ignored
        val root = window.root ?: return ForegroundResolution.Ignored
        val packageName = root.packageName?.toString() ?: return ForegroundResolution.Ignored
        return classify(packageName, root.className?.toString())
    }

    private fun classify(packageName: String, className: String?): ForegroundResolution = when (classifier.classify(packageName)) {
        ForegroundFilter.TRANSIENT -> ForegroundResolution.Ignored
        ForegroundFilter.NON_INTERRUPTIBLE -> ForegroundResolution.Clear
        ForegroundFilter.ALLOWED -> ForegroundResolution.App(ForegroundApp(packageName, className))
    }
}
