package com.raul.lockin.core.platform.di

import com.raul.lockin.core.platform.apps.AndroidAppInfoProvider
import com.raul.lockin.core.platform.apps.AppInfoProvider
import com.raul.lockin.core.platform.coroutines.ApplicationScope
import com.raul.lockin.core.platform.coroutines.DefaultDispatcher
import com.raul.lockin.core.platform.coroutines.IoDispatcher
import com.raul.lockin.core.platform.export.AndroidFileExporter
import com.raul.lockin.core.platform.export.FileExporter
import com.raul.lockin.core.platform.grayscale.AndroidGrayscaleController
import com.raul.lockin.core.platform.grayscale.AndroidSecureSettings
import com.raul.lockin.core.platform.grayscale.GrayscaleController
import com.raul.lockin.core.platform.grayscale.SecureSettings
import com.raul.lockin.core.platform.locale.LocaleProvider
import com.raul.lockin.core.platform.locale.SystemLocaleProvider
import com.raul.lockin.core.platform.protection.AccessibilityProbe
import com.raul.lockin.core.platform.protection.AccessibilityRestarter
import com.raul.lockin.core.platform.protection.AndroidAccessibilityControl
import com.raul.lockin.core.platform.protection.AndroidProcessExitReader
import com.raul.lockin.core.platform.protection.AndroidProtectionStatusProvider
import com.raul.lockin.core.platform.protection.ProcessExitReader
import com.raul.lockin.core.platform.protection.ProtectionStatusProvider
import com.raul.lockin.core.platform.setup.AndroidSetupChecker
import com.raul.lockin.core.platform.setup.SetupChecker
import com.raul.lockin.core.platform.usage.AndroidUsageEventReader
import com.raul.lockin.core.platform.usage.UsageEventReader
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

@Module
@InstallIn(SingletonComponent::class)
abstract class PlatformBindings {
    @Binds
    @Singleton
    abstract fun bindUsageEventReader(impl: AndroidUsageEventReader): UsageEventReader

    @Binds
    @Singleton
    abstract fun bindSetupChecker(impl: AndroidSetupChecker): SetupChecker

    @Binds
    @Singleton
    abstract fun bindFileExporter(impl: AndroidFileExporter): FileExporter

    @Binds
    @Singleton
    abstract fun bindLocaleProvider(impl: SystemLocaleProvider): LocaleProvider

    @Binds
    @Singleton
    abstract fun bindAppInfoProvider(impl: AndroidAppInfoProvider): AppInfoProvider

    @Binds
    @Singleton
    abstract fun bindSecureSettings(impl: AndroidSecureSettings): SecureSettings

    @Binds
    @Singleton
    abstract fun bindGrayscaleController(impl: AndroidGrayscaleController): GrayscaleController

    @Binds
    @Singleton
    abstract fun bindProtectionStatusProvider(impl: AndroidProtectionStatusProvider): ProtectionStatusProvider

    @Binds
    @Singleton
    abstract fun bindAccessibilityProbe(impl: AndroidAccessibilityControl): AccessibilityProbe

    @Binds
    @Singleton
    abstract fun bindAccessibilityRestarter(impl: AndroidAccessibilityControl): AccessibilityRestarter

    @Binds
    @Singleton
    abstract fun bindProcessExitReader(impl: AndroidProcessExitReader): ProcessExitReader
}

@Module
@InstallIn(SingletonComponent::class)
object PlatformModule {

    @Provides
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @DefaultDispatcher
    fun provideDefaultDispatcher(): CoroutineDispatcher = Dispatchers.Default

    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(@DefaultDispatcher dispatcher: CoroutineDispatcher): CoroutineScope =
        CoroutineScope(SupervisorJob() + dispatcher)
}
