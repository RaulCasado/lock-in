package com.raul.lockin.a11y.overlay

import android.content.Context
import android.content.res.Configuration
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.NumberPicker
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.a11y.R
import com.raul.lockin.core.model.pause.PauseAction
import com.raul.lockin.core.model.pause.PauseReason
import com.raul.lockin.core.platform.protection.ProtectionStateStore
import java.time.Duration
import java.time.LocalTime
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OverlayControllerTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `pause layout inflates with close and continue buttons`() {
        val view = LayoutInflater.from(context).inflate(R.layout.overlay_pause, null, false)

        assertThat(view.findViewById<View>(R.id.overlay_close)).isNotNull()
        assertThat(view.findViewById<View>(R.id.overlay_continue)).isNotNull()
        assertThat(view.findViewById<NumberPicker>(R.id.overlay_minutes)).isNotNull()
        assertThat(view.findViewById<View>(R.id.overlay_picker)).isNotNull()
    }

    @Test
    fun `picker request configures the minute wheel without crashing`() {
        val controller = OverlayController(FakeWindowFactory(FakeWindow()), ProtectionStateStore(), FakeAudio())
        controller.attach(context)

        controller.show(request(kind = OverlayKind.SESSION_PICKER), { _, _ -> })
        shadowOf(android.os.Looper.getMainLooper()).idle()

        assertThat(controller.isShowing).isTrue()
        val picker = controller.findViewByIdForTesting<NumberPicker>(R.id.overlay_minutes)!!
        assertThat(picker.minValue).isEqualTo(1)
        assertThat(picker.maxValue).isEqualTo(10)
        assertThat(picker.value).isEqualTo(1)
        assertThat(picker.displayedValues).hasLength(10)
    }

    @Test
    fun `picker hides the pause countdown`() {
        val controller = OverlayController(FakeWindowFactory(FakeWindow()), ProtectionStateStore(), FakeAudio())
        controller.attach(context)

        controller.show(request(kind = OverlayKind.SESSION_PICKER), { _, _ -> })
        shadowOf(android.os.Looper.getMainLooper()).idle()

        assertThat(controller.findViewByIdForTesting<View>(R.id.overlay_countdown)!!.visibility).isEqualTo(View.GONE)
        assertThat(controller.findViewByIdForTesting<View>(R.id.overlay_picker)!!.visibility).isEqualTo(View.VISIBLE)
    }

    @Test
    fun `picker enter action carries the selected minute`() {
        val controller = OverlayController(FakeWindowFactory(FakeWindow()), ProtectionStateStore(), FakeAudio())
        controller.attach(context)
        var action: PauseAction? = null
        var value = 0

        controller.show(request(kind = OverlayKind.SESSION_PICKER), { selected, minutes ->
            action = selected
            value = minutes
        })
        shadowOf(android.os.Looper.getMainLooper()).idle()
        controller.findViewByIdForTesting<NumberPicker>(R.id.overlay_minutes)!!.value = 4
        controller.findViewByIdForTesting<View>(R.id.overlay_close)!!.performClick()

        assertThat(action).isEqualTo(PauseAction.SESSION_STARTED)
        assertThat(value).isEqualTo(4)
    }

    @Test
    fun `close is the main button when a session expires and staying is the secondary one`() {
        assertThat(actionOf(OverlayKind.PAUSE, R.id.overlay_close, PauseReason.SESSION_EXPIRED))
            .isEqualTo(PauseAction.EXITED)
        assertThat(actionOf(OverlayKind.PAUSE, R.id.overlay_continue, PauseReason.SESSION_EXPIRED))
            .isEqualTo(PauseAction.CONTINUED)
    }

    @Test
    fun `expired session pause counts down and offers seguir un rato only at zero`() {
        val controller = OverlayController(FakeWindowFactory(FakeWindow()), ProtectionStateStore(), FakeAudio())
        controller.attach(context)
        var action: PauseAction? = null
        controller.show(
            request(durationSec = 10, reason = PauseReason.SESSION_EXPIRED),
            { selected, _ -> action = selected },
        )
        val looper = shadowOf(android.os.Looper.getMainLooper())
        looper.idle()
        val countdown = controller.findViewByIdForTesting<TextView>(R.id.overlay_countdown)!!
        val close = controller.findViewByIdForTesting<View>(R.id.overlay_close)!!
        val more = controller.findViewByIdForTesting<View>(R.id.overlay_continue)!!

        assertThat(close.visibility).isEqualTo(View.VISIBLE)
        assertThat(more.visibility).isEqualTo(View.INVISIBLE)
        assertThat((more as TextView).text.toString()).isEqualTo(context.getString(R.string.pause_confirm_more))
        assertThat(countdown.text.toString()).isEqualTo(context.getString(R.string.pause_remaining, 10))

        looper.idleFor(Duration.ofSeconds(4))
        assertThat(countdown.text.toString()).isEqualTo(context.getString(R.string.pause_remaining, 6))
        assertThat(more.visibility).isEqualTo(View.INVISIBLE)

        looper.idleFor(Duration.ofSeconds(6))
        assertThat(countdown.text.toString()).isEqualTo(context.getString(R.string.pause_remaining, 0))
        assertThat(more.visibility).isEqualTo(View.VISIBLE)
        more.performClick()
        assertThat(action).isEqualTo(PauseAction.CONTINUED)
    }

    @Test
    fun `picker secondary button closes the app`() {
        assertThat(actionOf(OverlayKind.SESSION_PICKER, R.id.overlay_continue)).isEqualTo(PauseAction.EXITED)
    }

    private fun actionOf(kind: OverlayKind, button: Int, reason: PauseReason = PauseReason.APP_OPEN): PauseAction? {
        val controller = OverlayController(FakeWindowFactory(FakeWindow()), ProtectionStateStore(), FakeAudio())
        controller.attach(context)
        var action: PauseAction? = null
        controller.show(request(kind = kind, reason = reason)) { selected, _ -> action = selected }
        controller.findViewByIdForTesting<View>(button)!!.performClick()
        return action
    }

    @Test
    fun `controls remain touch sized at two hundred percent font scale`() {
        val configuration = Configuration(context.resources.configuration).apply { fontScale = 2f }
        val scaled = context.createConfigurationContext(configuration)
        val view = LayoutInflater.from(scaled).inflate(R.layout.overlay_pause, null, false)
        view.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, 1080, 2400)

        val minimum = (48 * scaled.resources.displayMetrics.density).toInt()
        assertThat(view.findViewById<View>(R.id.overlay_close).measuredHeight).isAtLeast(minimum)
        assertThat(view.findViewById<View>(R.id.overlay_continue).measuredHeight).isAtLeast(minimum)
    }

    @Test
    fun `bad token keeps the view alive and the next show retries`() {
        val window = FakeWindow(mutableListOf(WindowManager.BadTokenException("boom")))
        val store = ProtectionStateStore()
        val controller = OverlayController(FakeWindowFactory(window), store, FakeAudio())
        controller.attach(context)

        controller.show(request(), { _, _ -> })
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertThat(controller.isShowing).isFalse()
        assertThat(store.overlayError.value).isEqualTo("bad_token")

        controller.show(request(), { _, _ -> })
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertThat(controller.isShowing).isTrue()
        assertThat(store.overlayError.value).isNull()
    }

    @Test
    fun `visible pause holds audio focus and hides release it`() {
        val audio = FakeAudio()
        val controller = OverlayController(FakeWindowFactory(FakeWindow()), ProtectionStateStore(), audio)
        controller.attach(context)

        controller.show(request(), { _, _ -> })
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertThat(audio.holds).isEqualTo(1)

        controller.hide()
        assertThat(audio.releases).isEqualTo(1)
    }

    @Test
    fun `strict hold requires a long press after the countdown`() {
        val controller = OverlayController(FakeWindowFactory(FakeWindow()), ProtectionStateStore(), FakeAudio())
        controller.attach(context)
        var action: PauseAction? = null
        controller.show(
            request(durationSec = 1, holdToContinue = true),
            { selected, _ -> action = selected },
        )
        shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))

        val button = controller.findViewByIdForTesting<View>(R.id.overlay_continue)!!
        assertThat(button.visibility).isEqualTo(View.VISIBLE)
        button.performClick()
        assertThat(action).isNull()

        button.performLongClick()
        assertThat(action).isEqualTo(PauseAction.CONTINUED)
    }

    @Test
    fun `continue stays hidden until the whole countdown has run`() {
        val controller = OverlayController(FakeWindowFactory(FakeWindow()), ProtectionStateStore(), FakeAudio())
        controller.attach(context)
        controller.show(request(durationSec = 20), { _, _ -> })
        val looper = shadowOf(android.os.Looper.getMainLooper())
        val button = controller.findViewByIdForTesting<View>(R.id.overlay_continue)!!

        looper.idleFor(Duration.ofSeconds(19))
        assertThat(button.visibility).isEqualTo(View.INVISIBLE)

        looper.idleFor(Duration.ofSeconds(1))
        assertThat(button.visibility).isEqualTo(View.VISIBLE)
    }

    @Test
    fun `strict hold stays hidden until the whole countdown has run`() {
        val controller = OverlayController(FakeWindowFactory(FakeWindow()), ProtectionStateStore(), FakeAudio())
        controller.attach(context)
        controller.show(request(durationSec = 20, holdToContinue = true), { _, _ -> })
        val looper = shadowOf(android.os.Looper.getMainLooper())
        val button = controller.findViewByIdForTesting<View>(R.id.overlay_continue)!!

        looper.idleFor(Duration.ofSeconds(12))
        assertThat(button.visibility).isEqualTo(View.INVISIBLE)

        looper.idleFor(Duration.ofSeconds(8))
        assertThat(button.visibility).isEqualTo(View.VISIBLE)
    }

    @Test
    fun `budget pause keeps close available and exits`() {
        val controller = OverlayController(FakeWindowFactory(FakeWindow()), ProtectionStateStore(), FakeAudio())
        controller.attach(context)
        var action: PauseAction? = null
        controller.show(request(allowContinue = false), { selected, _ -> action = selected })
        shadowOf(android.os.Looper.getMainLooper()).idle()

        val close = controller.findViewByIdForTesting<View>(R.id.overlay_close)!!
        assertThat(close.visibility).isEqualTo(View.VISIBLE)
        close.performClick()
        assertThat(action).isEqualTo(PauseAction.EXITED)
    }

    @Test
    fun `scroll closure hides countdown and continue and shows the opening time`() {
        val controller = OverlayController(FakeWindowFactory(FakeWindow()), ProtectionStateStore(), FakeAudio())
        controller.attach(context)

        controller.show(
            request(allowContinue = false).copy(reason = PauseReason.SCROLL, reopenAt = LocalTime.of(17, 32)),
            { _, _ -> },
        )
        shadowOf(android.os.Looper.getMainLooper()).idle()

        val title = controller.findViewByIdForTesting<TextView>(R.id.overlay_title)!!
        val message = controller.findViewByIdForTesting<TextView>(R.id.overlay_message)!!
        assertThat(title.text.toString()).isEqualTo(context.getString(R.string.scroll_closed_title))
        assertThat(message.text.toString())
            .isEqualTo(context.getString(R.string.scroll_closed_detail, "17:32"))
        assertThat(controller.findViewByIdForTesting<View>(R.id.overlay_countdown)!!.visibility).isEqualTo(View.GONE)
        assertThat(controller.findViewByIdForTesting<View>(R.id.overlay_continue)!!.visibility).isEqualTo(View.GONE)
        assertThat(controller.findViewByIdForTesting<View>(R.id.overlay_close)!!.visibility).isEqualTo(View.VISIBLE)
    }

    @Test
    fun `scroll closure without automatic time explains how to open it`() {
        val controller = OverlayController(FakeWindowFactory(FakeWindow()), ProtectionStateStore(), FakeAudio())
        controller.attach(context)

        controller.show(
            request(allowContinue = false).copy(reason = PauseReason.SCROLL),
            { _, _ -> },
        )
        shadowOf(android.os.Looper.getMainLooper()).idle()

        val message = controller.findViewByIdForTesting<TextView>(R.id.overlay_message)!!
        assertThat(message.text.toString()).isEqualTo(context.getString(R.string.scroll_closed_auto_time))
    }

    @Test
    fun `hide and detach are idempotent`() {
        val window = FakeWindow()
        val controller = OverlayController(FakeWindowFactory(window), ProtectionStateStore(), FakeAudio())
        controller.attach(context)

        controller.show(request(), { _, _ -> })
        controller.hide()
        controller.hide()
        controller.detach()

        assertThat(controller.isShowing).isFalse()
    }

    private fun request(
        kind: OverlayKind = OverlayKind.PAUSE,
        durationSec: Int = 10,
        holdToContinue: Boolean = false,
        allowContinue: Boolean = true,
        reason: PauseReason = PauseReason.APP_OPEN,
    ) = OverlayRequest(
        packageName = "com.example",
        appLabel = "Example",
        surface = null,
        message = "Un momento.",
        durationSec = durationSec,
        allowContinue = allowContinue,
        holdToContinue = holdToContinue,
        reason = reason,
        kind = kind,
    )

    private class FakeWindowFactory(private val window: FakeWindow) : OverlayWindowFactory {
        override fun create(context: Context): OverlayWindow = window
    }

    private class FakeAudio : OverlayAudio {
        var holds = 0
        var releases = 0

        override fun hold() {
            holds += 1
        }

        override fun release() {
            releases += 1
        }
    }

    private class FakeWindow(private val failures: MutableList<RuntimeException> = mutableListOf()) : OverlayWindow {
        var addCalls = 0
        var removeCalls = 0

        override fun addView(view: View, params: WindowManager.LayoutParams) {
            addCalls += 1
            failures.removeFirstOrNull()?.let { throw it }
        }

        override fun removeViewImmediate(view: View) {
            removeCalls += 1
        }
    }
}
