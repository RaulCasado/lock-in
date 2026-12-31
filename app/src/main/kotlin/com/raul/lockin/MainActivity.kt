package com.raul.lockin

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import android.window.SplashScreenView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.raul.lockin.ui.LockInRoot
import com.raul.lockin.ui.RootViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: RootViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        splashScreen.setOnExitAnimationListener(::fadeOut)
        enableEdgeToEdge()
        setContent {
            LockInRoot(viewModel = viewModel)
        }
        window.decorView.holdDrawingUntil { viewModel.state.value.loaded }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onOpen()
    }
}

internal fun View.holdDrawingUntil(ready: () -> Boolean) {
    viewTreeObserver.addOnPreDrawListener(
        object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (!ready()) return false
                // Ask the view again: attaching the window kills the observer onCreate saw.
                viewTreeObserver.removeOnPreDrawListener(this)
                return true
            }
        },
    )
}

private fun fadeOut(splash: SplashScreenView) {
    splash.animate()
        .alpha(0f)
        .setDuration(SPLASH_FADE_MS)
        .setListener(
            object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) = splash.remove()
            },
        )
}

private const val SPLASH_FADE_MS = 200L
