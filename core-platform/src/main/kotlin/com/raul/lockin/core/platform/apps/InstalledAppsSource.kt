package com.raul.lockin.core.platform.apps

import android.content.Context
import android.content.Intent
import com.raul.lockin.core.model.config.IgnoredPackages
import com.raul.lockin.core.platform.coroutines.IoDispatcher
import com.raul.lockin.core.platform.locale.LocaleProvider
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.text.Collator
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

data class InstalledApp(val packageName: String, val label: String)

interface InstalledAppsSource {
    suspend fun all(): List<InstalledApp>

    suspend fun launchable(): List<InstalledApp>
}

@Singleton
class AndroidInstalledAppsSource @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val appInfoProvider: AppInfoProvider,
    private val localeProvider: LocaleProvider,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : InstalledAppsSource {

    override suspend fun launchable(): List<InstalledApp> = withContext(ioDispatcher) {
        val ignored = IgnoredPackages.defaults.toSet() + appInfoProvider.homePackages()
        all().filter { it.packageName !in ignored }
    }

    override suspend fun all(): List<InstalledApp> = withContext(ioDispatcher) {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val packageManager = context.packageManager
        val collator = Collator.getInstance(localeProvider.current())
        packageManager.queryIntentActivities(launcherIntent, 0)
            .map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }
            .distinctBy { (packageName, _) -> packageName }
            .sortedWith { first, second ->
                val byLabel = collator.compare(first.second, second.second)
                if (byLabel != 0) byLabel else first.first.compareTo(second.first)
            }
            .map { (packageName, label) -> InstalledApp(packageName, label) }
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class InstalledAppsModule {
    @Binds
    @Singleton
    abstract fun bindInstalledAppsSource(impl: AndroidInstalledAppsSource): InstalledAppsSource
}
