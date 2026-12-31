package com.raul.lockin.core.designsystem.motion

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntOffset

object Motion {
    private const val FADE_MS = 160
    private const val CHANGE_MS = 240
    private const val DETAIL_MS = 280
    private const val BAR_MS = 400
    private const val SLIDE_DIVISOR = 8

    private val EnterEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    private val ExitEasing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    fun <T> fade(): TweenSpec<T> = tween(FADE_MS, easing = EnterEasing)
    fun <T> change(): TweenSpec<T> = tween(CHANGE_MS, easing = EnterEasing)
    internal fun <T> bar(): TweenSpec<T> = tween(BAR_MS, easing = EnterEasing)

    fun enterFade(): EnterTransition = fadeIn(fade())
    fun exitFade(): ExitTransition = fadeOut(fade())
    fun fadeTransform(): ContentTransform = enterFade() togetherWith exitFade()

    fun detailTransform(forward: Boolean): ContentTransform {
        val direction = if (forward) 1 else -1
        val enter = tween<IntOffset>(DETAIL_MS, easing = EnterEasing)
        val exit = tween<IntOffset>(DETAIL_MS, easing = ExitEasing)
        return (slideInHorizontally(enter) { direction * it / SLIDE_DIVISOR } + enterFade()) togetherWith
            (slideOutHorizontally(exit) { -direction * it / SLIDE_DIVISOR } + exitFade())
    }
}

@Composable
fun rememberBarReveal(hasData: Boolean): State<Float> {
    var revealed by rememberSaveable { mutableStateOf(false) }
    val progress = remember { Animatable(if (revealed) 1f else 0f) }
    LaunchedEffect(hasData) {
        if (hasData && !revealed) {
            revealed = true
            progress.animateTo(1f, Motion.bar())
        }
    }
    return progress.asState()
}
