package com.raul.lockin.ui

import android.app.UiModeManager
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.raul.lockin.core.designsystem.theme.LockInTheme
import com.raul.lockin.ui.onboarding.OnboardingScreen

@Composable
fun LockInRoot(viewModel: RootViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val uiModeManager = remember(context) { context.getSystemService(UiModeManager::class.java) }

    LaunchedEffect(state.loaded, state.themeMode) {
        if (state.loaded) uiModeManager.setApplicationNightMode(state.themeMode.toNightMode())
    }

    LockInTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            when {
                !state.loaded -> Unit
                state.onboardingDone -> MainScaffold()
                else -> OnboardingScreen(onDone = { preset, apps, scroll -> viewModel.completeOnboarding(preset, apps, scroll) })
            }
        }
    }
}
