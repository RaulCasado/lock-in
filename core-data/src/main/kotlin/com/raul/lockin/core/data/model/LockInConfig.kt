package com.raul.lockin.core.data.model

import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.DefaultApps
import com.raul.lockin.core.model.messages.Message
import com.raul.lockin.core.model.review.WeeklyReview

data class LockInConfig(
    val settings: AppSettings = AppSettings(),
    val appConfigs: List<AppConfig> = emptyList(),
    val messages: List<Message> = emptyList(),
    val weeklyReviews: List<WeeklyReview> = emptyList(),
    val onboardingDone: Boolean = false,
)

fun appConfigFor(config: LockInConfig, packageName: String): AppConfig? =
    config.appConfigs.firstOrNull { it.packageName == packageName } ?: DefaultApps.forPackage(packageName)
