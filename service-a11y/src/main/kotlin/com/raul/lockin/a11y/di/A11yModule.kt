package com.raul.lockin.a11y.di

import com.raul.lockin.a11y.detection.AndroidPackageVersionProvider
import com.raul.lockin.a11y.detection.PackageVersionProvider
import com.raul.lockin.a11y.detection.SurfaceDetectionSource
import com.raul.lockin.a11y.detection.SurfaceDetector
import com.raul.lockin.a11y.foreground.ForegroundResolver
import com.raul.lockin.a11y.foreground.ForegroundTracker
import com.raul.lockin.a11y.foreground.PackageClassifier
import com.raul.lockin.a11y.foreground.Prefilters
import com.raul.lockin.a11y.overlay.ActivityPausePresenter
import com.raul.lockin.a11y.overlay.AndroidOverlayAudio
import com.raul.lockin.a11y.overlay.AndroidOverlayWindowFactory
import com.raul.lockin.a11y.overlay.OverlayAudio
import com.raul.lockin.a11y.overlay.OverlayPresenter
import com.raul.lockin.a11y.overlay.OverlayWindowFactory
import com.raul.lockin.a11y.pause.AndroidHomeNavigator
import com.raul.lockin.a11y.pause.AndroidScrollNotice
import com.raul.lockin.a11y.pause.HomeNavigator
import com.raul.lockin.a11y.pause.PauseCoordinator
import com.raul.lockin.a11y.pause.PauseSink
import com.raul.lockin.a11y.pause.ScrollNotice
import com.raul.lockin.a11y.rules.AssetRuleRepository
import com.raul.lockin.a11y.rules.SurfaceRulesSource
import com.raul.lockin.core.domain.pause.BudgetTracker
import com.raul.lockin.core.domain.pause.PausePolicy
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class A11yBindings {
    @Binds
    @Singleton
    abstract fun bindOverlay(impl: ActivityPausePresenter): OverlayPresenter

    @Binds
    @Singleton
    abstract fun bindOverlayWindowFactory(impl: AndroidOverlayWindowFactory): OverlayWindowFactory

    @Binds
    @Singleton
    abstract fun bindOverlayAudio(impl: AndroidOverlayAudio): OverlayAudio

    @Binds
    @Singleton
    abstract fun bindRules(impl: AssetRuleRepository): SurfaceRulesSource

    @Binds
    @Singleton
    abstract fun bindSurfaceDetector(impl: SurfaceDetector): SurfaceDetectionSource

    @Binds
    @Singleton
    abstract fun bindPackageVersions(impl: AndroidPackageVersionProvider): PackageVersionProvider

    @Binds
    @Singleton
    abstract fun bindForegroundResolver(impl: ForegroundTracker): ForegroundResolver

    @Binds
    @Singleton
    abstract fun bindPackageClassifier(impl: Prefilters): PackageClassifier

    @Binds
    @Singleton
    abstract fun bindPauseSink(impl: PauseCoordinator): PauseSink

    @Binds
    @Singleton
    abstract fun bindHomeNavigator(impl: AndroidHomeNavigator): HomeNavigator

    @Binds
    @Singleton
    abstract fun bindScrollNotice(impl: AndroidScrollNotice): ScrollNotice
}

@Module
@InstallIn(SingletonComponent::class)
object A11yModule {
    @Provides
    @Singleton
    fun provideBudgetTracker(): BudgetTracker = BudgetTracker()

    @Provides
    @Singleton
    fun providePausePolicy(): PausePolicy = PausePolicy()
}
