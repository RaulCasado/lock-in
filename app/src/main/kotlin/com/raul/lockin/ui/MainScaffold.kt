package com.raul.lockin.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.raul.lockin.core.designsystem.motion.Motion
import com.raul.lockin.ui.progress.ProgressScreen
import com.raul.lockin.ui.protection.ProtectionBanner
import com.raul.lockin.ui.settings.SettingsScreen
import com.raul.lockin.ui.today.TodayScreen

@Composable
fun MainScaffold() {
    var selectedIndex by rememberSaveable { mutableIntStateOf(0) }
    val selectedTab = MainTab.entries.getOrElse(selectedIndex) { MainTab.TODAY }

    MainScaffoldContent(
        selectedTab = selectedTab,
        onTabSelected = { selectedIndex = it.ordinal },
        banner = { ProtectionBanner() },
        content = { tab, modifier ->
            when (tab) {
                MainTab.TODAY -> TodayScreen(modifier = modifier)
                MainTab.PROGRESS -> ProgressScreen(modifier = modifier)
                MainTab.SETTINGS -> SettingsScreen(modifier = modifier)
            }
        },
    )
}

@Composable
internal fun MainScaffoldContent(
    selectedTab: MainTab,
    onTabSelected: (MainTab) -> Unit,
    banner: @Composable () -> Unit = {},
    content: @Composable (MainTab, Modifier) -> Unit,
) {
    BackHandler(enabled = selectedTab != MainTab.TODAY) {
        onTabSelected(MainTab.TODAY)
    }

    val tabStates = rememberSaveableStateHolder()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // Pauses not working is shown on every tab, not only in Settings.
        topBar = banner,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                MainTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { onTabSelected(tab) },
                        icon = {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = null,
                            )
                        },
                        label = { Text(stringResource(tab.labelRes)) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
            }
        },
    ) { innerPadding ->
        AnimatedContent(
            targetState = selectedTab,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = { Motion.fadeTransform() },
            label = "tab",
        ) { tab ->
            tabStates.SaveableStateProvider(tab.name) {
                content(tab, Modifier.padding(innerPadding))
            }
        }
    }
}
