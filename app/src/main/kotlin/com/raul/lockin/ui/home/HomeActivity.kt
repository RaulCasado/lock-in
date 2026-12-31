package com.raul.lockin.ui.home

import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.theme.LockInTheme
import com.raul.lockin.core.model.config.HomeApps
import dagger.hilt.android.AndroidEntryPoint
import kotlin.math.abs

@AndroidEntryPoint
class HomeActivity : ComponentActivity() {
    private val viewModel: HomeViewModel by viewModels()
    private val timeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            viewModel.refresh()
        }
    }
    private val timeFilter = IntentFilter(Intent.ACTION_TIME_TICK).apply {
        addAction(Intent.ACTION_TIME_CHANGED)
        addAction(Intent.ACTION_TIMEZONE_CHANGED)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(AndroidColor.TRANSPARENT), SystemBarStyle.dark(AndroidColor.TRANSPARENT))
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            HomeScreen(state, viewModel)
        }
    }

    override fun onResume() = super.onResume().also { viewModel.onResume() }

    override fun onPause() = super.onPause().also { viewModel.closeAllApps() }

    override fun onStart() = super.onStart().also { registerReceiver(timeReceiver, timeFilter, RECEIVER_NOT_EXPORTED) }

    override fun onStop() = super.onStop().also { unregisterReceiver(timeReceiver) }

    override fun onNewIntent(intent: Intent) = super.onNewIntent(intent).also { viewModel.closeAllApps() }
}

@Composable
internal fun HomeScreen(state: HomeUiState, viewModel: HomeViewModel) = LockInTheme(darkTheme = true) { HomeContent(state, viewModel) }

@Composable
internal fun HomeContent(state: HomeUiState, viewModel: HomeViewModel) {
    val context = LocalContext.current
    val type = MaterialTheme.typography
    val ink = MaterialTheme.colorScheme
    LaunchedEffect(state.openPackage) { state.openPackage?.let(context::openPackage) }
    BackHandler { if (state.allApps) viewModel.closeAllApps() }
    if (state.allApps) {
        val focus = remember { FocusRequester() }
        val keyboard = LocalSoftwareKeyboardController.current
        val searchLabel = stringResource(R.string.settings_apps_search)
        val noResults = stringResource(R.string.settings_apps_no_results)
        val scroll = rememberScrollState()
        LaunchedEffect(Unit) { focus.requestFocus().also { keyboard?.show() } }
        Column(
            Modifier.fillMaxSize().background(ink.surfaceContainerLowest.copy(alpha = 0xAA / 255f)).swipes(
                canSwipe = { it == Swipe.DOWN && !scroll.canScrollBackward },
                onSwipe = { viewModel.closeAllApps() },
            ).safeDrawingPadding().imePadding().padding(horizontal = 24.dp),
        ) {
            SubText(stringResource(R.string.home_back), viewModel::closeAllApps)
            HomeText(searchLabel, Modifier.padding(top = 8.dp), style = type.bodySmall, color = ink.onSurfaceVariant)
            BasicTextField(
                state.query,
                viewModel::setQuery,
                Modifier.fillMaxWidth().heightIn(min = 56.dp).focusRequester(focus).semantics { contentDescription = searchLabel },
                singleLine = true,
                textStyle = type.headlineMedium.copy(color = ink.onBackground, shadow = homeShadow()),
                cursorBrush = SolidColor(ink.onBackground),
                decorationBox = { inner -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) { inner() } },
            )
            HorizontalDivider(color = ink.outline)
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll).padding(top = 8.dp, bottom = 24.dp)) {
                val notice = state.scrollClosedUntil?.let { stringResource(R.string.home_scroll_closed, it) }
                    ?: if (state.scrollHint) stringResource(R.string.home_scroll_hint) else null
                if (notice != null) {
                    HomeText(
                        notice,
                        Modifier.padding(bottom = 8.dp),
                        style = type.bodyMedium,
                        color = ink.onSurfaceVariant,
                    )
                } else if (state.results.isEmpty() && state.query.isNotEmpty()) {
                    HomeText(noResults, Modifier.padding(vertical = 24.dp), style = type.bodyLarge, color = ink.onSurfaceVariant)
                }
                state.results.forEach { app ->
                    ResultText(app.label) { context.openPackage(app.packageName) }
                }
            }
        }
    } else {
        val scroll = rememberScrollState()
        Column(
            Modifier.fillMaxSize().background(scrim(0x4B)).swipes(
                canSwipe = { it == Swipe.LEFT || it == Swipe.RIGHT || (it == Swipe.UP && !scroll.canScrollForward) },
                onSwipe = { swipe ->
                    if (swipe == Swipe.LEFT) context.openSwipe(state.swipeLeft)
                    if (swipe == Swipe.RIGHT) context.openSwipe(state.swipeRight)
                    if (swipe == Swipe.UP) viewModel.openAllApps()
                },
            ).safeDrawingPadding().padding(start = 24.dp, top = 72.dp, end = 24.dp, bottom = 32.dp),
        ) {
            HomeText(state.time, style = type.displayLarge, color = ink.onBackground)
            HomeText(state.date, Modifier.padding(top = 8.dp), style = type.bodyLarge, color = ink.onSurfaceVariant)
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom),
            ) {
                state.homeApps.forEach { app ->
                    AppText(app.label) { context.openPackage(app.packageName) }
                }
                if (state.homeApps.isNotEmpty()) Box(Modifier.padding(top = 8.dp))
                SubText(stringResource(R.string.home_all_apps), viewModel::openAllApps)
            }
        }
    }
}

private enum class Swipe(val dx: Int, val dy: Int) { LEFT(-1, 0), RIGHT(1, 0), UP(0, -1), DOWN(0, 1) }

private fun Modifier.swipes(canSwipe: (Swipe) -> Boolean, onSwipe: (Swipe) -> Unit): Modifier = pointerInput(Unit) {
    val threshold = 72.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val allowed = Swipe.entries.filter(canSwipe)
        var swipe: Swipe? = null
        var decided = false
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
            val total = change.position - down.position
            if (!decided && total.getDistance() > viewConfiguration.touchSlop) swipe = total.swipeDirection().also { decided = true }
            val ours = decided && swipe != null && swipe in allowed
            if (ours) change.consume()
            if (!change.pressed) {
                if (ours && total.x * swipe.dx + total.y * swipe.dy >= threshold) onSwipe(swipe)
                return@awaitEachGesture
            }
        }
    }
}

private fun Offset.swipeDirection() = when {
    abs(x) > abs(y) * 1.5f -> if (x < 0) Swipe.LEFT else Swipe.RIGHT
    abs(y) > abs(x) * 1.5f -> if (y < 0) Swipe.UP else Swipe.DOWN
    else -> null
}

@Composable private fun scrim(alpha: Int) = MaterialTheme.colorScheme.scrim.copy(alpha = alpha / 255f)

@Composable private fun homeShadow() = with(LocalDensity.current) { Shadow(scrim(0x99), Offset(0f, 1.dp.toPx()), 4.dp.toPx()) }

@Composable private fun HomeText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle,
    color: Color,
) = Text(text, modifier, style = style.copy(shadow = homeShadow()), color = color)

@Composable
private fun AppText(label: String, onClick: () -> Unit) =
    HomeText(label, Modifier.tap(onClick), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)

@Composable
private fun ResultText(label: String, onClick: () -> Unit) =
    HomeText(label, Modifier.tap(onClick), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)

@Composable
private fun SubText(label: String, onClick: () -> Unit) =
    HomeText(label, Modifier.tap(onClick), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

private fun Modifier.tap(onClick: () -> Unit) = fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick)
    .wrapContentHeight(Alignment.CenterVertically)

private fun Context.openSwipe(target: String?) = when (target) {
    null -> Unit
    HomeApps.CAMERA -> openCamera()
    else -> openPackage(target)
}

private fun Context.openPackage(packageName: String) =
    packageManager.getLaunchIntentForPackage(packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let(::launch)

private fun Context.openCamera() = launch(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

private fun Context.launch(intent: Intent) = try {
    startActivity(intent)
} catch (_: ActivityNotFoundException) {
} catch (_: SecurityException) {
}
