package com.raul.lockin.a11y.pause

import com.raul.lockin.core.data.repository.ConfigRepository
import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.messages.Message

internal suspend fun ConfigRepository.updateAppConfigs(apps: List<AppConfig>) = updateAppConfigs { apps }

internal suspend fun ConfigRepository.updateMessages(messages: List<Message>) = updateMessages { messages }
