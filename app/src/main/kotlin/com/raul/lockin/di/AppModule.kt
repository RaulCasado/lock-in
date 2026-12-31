package com.raul.lockin.di

import android.content.Context
import com.raul.lockin.core.domain.time.Clock
import com.raul.lockin.data.AndroidClock
import com.raul.lockin.quiet.AndroidQuietSync
import com.raul.lockin.quiet.QuietSync
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideClock(@ApplicationContext context: Context): Clock = AndroidClock(context)

    @Provides
    @Singleton
    fun provideQuietSync(impl: AndroidQuietSync): QuietSync = impl
}
