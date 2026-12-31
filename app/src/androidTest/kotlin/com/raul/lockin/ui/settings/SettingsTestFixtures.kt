package com.raul.lockin.ui.settings

import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.BlockMode
import com.raul.lockin.core.model.config.Preset
import com.raul.lockin.core.model.config.ThemeMode
import com.raul.lockin.core.model.messages.Message
import com.raul.lockin.core.model.messages.MessageTone
import com.raul.lockin.core.model.plan.DailyGoals
import com.raul.lockin.core.model.protection.AccessibilityState
import com.raul.lockin.core.platform.setup.SetupSnapshot
import com.raul.lockin.core.platform.setup.UsageAccessStatus

internal fun grantedSetup(writeSecureSettingsGranted: Boolean = true) = SetupSnapshot(
    usageAccess = UsageAccessStatus.GRANTED,
    hasRecentUsageData = true,
    notificationsGranted = true,
    accessibility = AccessibilityState.RUNNING,
    batteryUnrestricted = true,
    writeSecureSettingsGranted = writeSecureSettingsGranted,
)

internal fun settingsState(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    setup: SetupSnapshot = grantedSetup(),
    leisureBudgetMinutes: Int? = null,
    preset: Preset = Preset.BALANCED,
    goals: DailyGoals = DailyGoals(),
) = SettingsUiState(
    themeMode = themeMode,
    setup = setup,
    lastImportLabel = "14 nov 09:05",
    corruption = false,
    exportFileName = "lockin-export-2026-11-14",
    leisureBudgetMinutes = leisureBudgetMinutes,
    preset = preset,
    goals = goals,
)

internal fun appConfig(
    packageName: String,
    label: String,
    enabled: Boolean = true,
    blockMode: BlockMode = BlockMode.WHOLE_APP,
    dailyBudgetMinutes: Int? = null,
    fallbackBlockWholeApp: Boolean = false,
    disabledSurfaces: List<com.raul.lockin.core.model.rules.SurfaceType> = emptyList(),
) = AppConfig(
    packageName = packageName,
    label = label,
    enabled = enabled,
    pauseEnabled = true,
    pauseSeconds = 10,
    dailyBudgetMinutes = dailyBudgetMinutes,
    blockMode = blockMode,
    fallbackBlockWholeApp = fallbackBlockWholeApp,
    disabledSurfaces = disabledSurfaces,
)

internal fun testMessage(
    id: String,
    text: String,
    tone: MessageTone = MessageTone.DIRECT,
    enabled: Boolean = true,
    isDefault: Boolean = true,
) = Message(id = id, tone = tone, text = text, enabled = enabled, isDefault = isDefault)
