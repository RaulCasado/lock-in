package com.raul.lockin.di

import com.raul.lockin.work.ReminderScheduler
import com.raul.lockin.work.WorkManagerReminderScheduler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class WorkModule {

    @Binds
    @Singleton
    abstract fun bindReminderScheduler(implementation: WorkManagerReminderScheduler): ReminderScheduler
}
