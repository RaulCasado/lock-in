package com.raul.lockin.a11y.overlay

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Looper
import android.view.View
import android.view.WindowManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.a11y.screen.PauseActivity
import com.raul.lockin.core.model.pause.PauseReason
import com.raul.lockin.core.platform.protection.ProtectionStateStore
import java.time.Duration
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ActivityPausePresenterTest {

    private val application: Application = ApplicationProvider.getApplicationContext()
    private val context: Context = application

    @Test
    fun `abrir la pausa no avisa a la app de que el usuario la abandona`() {
        val presenter = ActivityPausePresenter(
            application,
            OverlayController(FakeWindowFactory(), ProtectionStateStore(), FakeAudio()),
        )
        presenter.attach(context)

        presenter.show(request(), { _, _ -> })
        shadowOf(Looper.getMainLooper()).idle()

        val started = shadowOf(application).nextStartedActivity
        assertThat(started.component?.className).isEqualTo(PauseActivity::class.java.name)
        assertThat(started.flags)
            .isEqualTo(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION or
                    Intent.FLAG_ACTIVITY_NO_USER_ACTION,
            )
    }

    @Test
    fun `la pausa que pierde la ventana y vuelve conserva su cuenta`() {
        val presenter = ActivityPausePresenter(
            application,
            OverlayController(FakeWindowFactory(), ProtectionStateStore(), FakeAudio()),
        )
        presenter.attach(context)
        presenter.show(request(), { _, _ -> })
        val looper = shadowOf(Looper.getMainLooper())
        looper.idle()
        val first = presenter.screen.value!!

        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        assertThat(presenter.onActivityCreated(activity)).isTrue()
        presenter.onActivityStarted(activity)
        presenter.onActivityDestroyed(activity)
        looper.idleFor(Duration.ofSeconds(2))
        presenter.show(request(), { _, _ -> })
        looper.idle()

        val again = presenter.screen.value!!
        assertThat(again.startedAtMs).isEqualTo(first.startedAtMs)
        assertThat(again.token).isEqualTo(first.token)
    }

    private fun request() = OverlayRequest(
        packageName = "com.example",
        appLabel = "Example",
        surface = null,
        message = "Un momento.",
        durationSec = 10,
        allowContinue = true,
        reason = PauseReason.APP_OPEN,
    )

    private class FakeWindowFactory : OverlayWindowFactory {
        override fun create(context: Context): OverlayWindow = FakeWindow()
    }

    private class FakeAudio : OverlayAudio {
        override fun hold() = Unit

        override fun release() = Unit
    }

    private class FakeWindow : OverlayWindow {
        override fun addView(view: View, params: WindowManager.LayoutParams) = Unit

        override fun removeViewImmediate(view: View) = Unit
    }
}
