package com.raul.lockin.core.data.datastore

import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.messages.Message

internal suspend fun ConfigDataStore.updateAppConfigs(apps: List<AppConfig>) = updateAppConfigs { apps }

internal suspend fun ConfigDataStore.updateMessages(messages: List<Message>) = updateMessages { messages }
