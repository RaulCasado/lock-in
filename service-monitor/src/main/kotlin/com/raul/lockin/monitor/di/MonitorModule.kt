package com.raul.lockin.monitor.di

import com.raul.lockin.monitor.NotificationProtectionAlerts
import com.raul.lockin.monitor.ProtectionAlerts
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class MonitorModule {
    @Binds
    @Singleton
    abstract fun bindProtectionAlerts(impl: NotificationProtectionAlerts): ProtectionAlerts
}
