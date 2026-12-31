package com.raul.lockin.core.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.raul.lockin.core.data.datastore.ConfigDataStore
import com.raul.lockin.core.data.datastore.StoreHealth
import com.raul.lockin.core.data.db.ALL_MIGRATIONS
import com.raul.lockin.core.data.db.LockInDatabase
import com.raul.lockin.core.data.db.dao.CheckInDao
import com.raul.lockin.core.data.db.dao.DailyMetricsDao
import com.raul.lockin.core.data.db.dao.PauseEventDao
import com.raul.lockin.core.data.db.dao.UsageEventDao
import com.raul.lockin.core.data.db.dao.UsageSessionDao
import com.raul.lockin.core.data.importer.UsageEventImporter
import com.raul.lockin.core.data.importer.UsageImporter
import com.raul.lockin.core.data.repository.CheckInRepository
import com.raul.lockin.core.data.repository.ConfigRepository
import com.raul.lockin.core.data.repository.DataMaintenanceRepository
import com.raul.lockin.core.data.repository.DataStoreGrayscaleStateStore
import com.raul.lockin.core.data.repository.ExportRepository
import com.raul.lockin.core.data.repository.ExportRepositoryImpl
import com.raul.lockin.core.data.repository.ImportStateStore
import com.raul.lockin.core.data.repository.MetricsRepository
import com.raul.lockin.core.data.repository.ModeStateStore
import com.raul.lockin.core.data.repository.PauseEventRepository
import com.raul.lockin.core.data.repository.RoomCheckInRepository
import com.raul.lockin.core.data.repository.RoomDataMaintenanceRepository
import com.raul.lockin.core.data.repository.RoomMetricsRepository
import com.raul.lockin.core.data.repository.RoomPauseEventRepository
import com.raul.lockin.core.data.repository.ScrollStateDataStore
import com.raul.lockin.core.data.repository.ScrollStateStore
import com.raul.lockin.core.domain.checkin.CheckInValidator
import com.raul.lockin.core.domain.metrics.MetricsCalculator
import com.raul.lockin.core.domain.usage.UsageSessionizer
import com.raul.lockin.core.platform.coroutines.ApplicationScope
import com.raul.lockin.core.platform.grayscale.GrayscaleStateStore
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Named
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): LockInDatabase {
        val builder = Room.databaseBuilder(context, LockInDatabase::class.java, DATABASE_NAME)
        ALL_MIGRATIONS.forEach { migration -> builder.addMigrations(migration) }
        return builder.build()
    }

    @Provides
    fun provideUsageEventDao(database: LockInDatabase): UsageEventDao = database.usageEventDao()

    @Provides
    fun provideUsageSessionDao(database: LockInDatabase): UsageSessionDao = database.usageSessionDao()

    @Provides
    fun provideDailyMetricsDao(database: LockInDatabase): DailyMetricsDao = database.dailyMetricsDao()

    @Provides
    fun provideCheckInDao(database: LockInDatabase): CheckInDao = database.checkInDao()

    @Provides
    fun providePauseEventDao(database: LockInDatabase): PauseEventDao = database.pauseEventDao()

    @Provides
    @Singleton
    fun provideDataStore(
        @ApplicationContext context: Context,
        @ApplicationScope scope: CoroutineScope,
        storeHealth: StoreHealth,
    ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler {
            storeHealth.reportCorruption()
            emptyPreferences()
        },
        migrations = listOf(SharedPreferencesMigration(context.applicationContext, LEGACY_PREFERENCES)),
        scope = scope,
        produceFile = { context.preferencesDataStoreFile(DATASTORE_NAME) },
    )

    @Provides @Singleton
    @Named("scroll_state")
    fun provideScrollStateDataStore(@ApplicationContext context: Context, @ApplicationScope scope: CoroutineScope) =
        PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
            scope = scope,
            produceFile = { context.preferencesDataStoreFile("scroll_state") },
        )

    private const val DATABASE_NAME = "lockin.db"
    private const val DATASTORE_NAME = "lockin_config"
    private const val LEGACY_PREFERENCES = "lockin_onboarding"
}

@Module
@InstallIn(SingletonComponent::class)
object DomainModule {
    @Provides
    @Singleton
    fun provideUsageSessionizer(): UsageSessionizer = UsageSessionizer()

    @Provides
    @Singleton
    fun provideMetricsCalculator(sessionizer: UsageSessionizer): MetricsCalculator = MetricsCalculator(sessionizer)

    @Provides
    @Singleton
    fun provideCheckInValidator(): CheckInValidator = CheckInValidator()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class DataBindings {

    @Binds
    @Singleton
    abstract fun bindConfigRepository(impl: ConfigDataStore): ConfigRepository

    @Binds
    @Singleton
    abstract fun bindImportStateStore(impl: ConfigDataStore): ImportStateStore

    @Binds
    @Singleton
    abstract fun bindGrayscaleStateStore(impl: DataStoreGrayscaleStateStore): GrayscaleStateStore

    @Binds @Singleton
    abstract fun bindScrollStateStore(impl: ScrollStateDataStore): ScrollStateStore

    @Binds @Singleton
    abstract fun bindModeStateStore(impl: ScrollStateDataStore): ModeStateStore

    @Binds
    @Singleton
    abstract fun bindMetricsRepository(impl: RoomMetricsRepository): MetricsRepository

    @Binds
    @Singleton
    abstract fun bindCheckInRepository(impl: RoomCheckInRepository): CheckInRepository

    @Binds
    @Singleton
    abstract fun bindPauseEventRepository(impl: RoomPauseEventRepository): PauseEventRepository

    @Binds
    @Singleton
    abstract fun bindExportRepository(impl: ExportRepositoryImpl): ExportRepository

    @Binds
    @Singleton
    abstract fun bindDataMaintenanceRepository(impl: RoomDataMaintenanceRepository): DataMaintenanceRepository

    @Binds
    @Singleton
    abstract fun bindUsageImporter(impl: UsageEventImporter): UsageImporter
}
