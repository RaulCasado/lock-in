package com.raul.lockin.a11y.screen

import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.raul.lockin.a11y.overlay.ActivityPausePresenter
import com.raul.lockin.core.designsystem.theme.LockInTheme
import com.raul.lockin.core.model.pause.PauseAction
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Full-screen pause that covers the blocked app. All state lives in
 * [ActivityPausePresenter]; this activity only renders it and reports taps.
 */
@AndroidEntryPoint
class PauseActivity : ComponentActivity() {

    @Inject
    lateinit var presenter: ActivityPausePresenter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
        overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        if (!presenter.onActivityCreated(this)) {
            finish()
            return
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        onBackPressedDispatcher.addCallback(this) {
            // Back always works and always means "leave", never "open anyway".
            val model = presenter.screen.value
            if (model == null) finish() else presenter.dispatch(model.token, PauseAction.EXITED, 0)
        }
        val reduceMotion = Settings.Global.getFloat(
            contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
        setContent {
            val model by presenter.screen.collectAsStateWithLifecycle()
            // Keep drawing the last frame while finishing: never a blank frame.
            val shown = remember { LastNonNull<com.raul.lockin.a11y.overlay.PauseScreenModel>() }
            val current = shown.update(model) ?: return@setContent
            LockInTheme(darkTheme = true) {
                PauseScreen(
                    model = current,
                    reduceMotion = reduceMotion,
                    onAction = { action, value -> presenter.dispatch(current.token, action, value) },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        presenter.onActivityStarted(this)
    }

    override fun onStop() {
        presenter.onActivityStopped(this)
        super.onStop()
    }

    override fun onDestroy() {
        presenter.onActivityDestroyed(this)
        super.onDestroy()
    }
}

private class LastNonNull<T : Any> {
    private var last: T? = null

    fun update(value: T?): T? {
        if (value != null) last = value
        return last
    }
}
