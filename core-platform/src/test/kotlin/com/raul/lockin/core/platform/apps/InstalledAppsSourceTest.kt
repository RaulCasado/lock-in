package com.raul.lockin.core.platform.apps

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.platform.locale.LocaleProvider
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class InstalledAppsSourceTest {

    private val context: Application = ApplicationProvider.getApplicationContext()
    private val spanish = object : LocaleProvider {
        override fun current(): Locale = Locale.forLanguageTag("es-ES")
    }

    @Test
    fun `launchable lists unique apps sorted by spanish label`() = runTest {
        installLauncher("com.zeta", "Zeta")
        installLauncher("com.cafe", "Café")
        installLauncher("com.abaco", "Ábaco")
        installLauncher("com.cafe", "Café", activity = "SecondActivity")
        val source = source(StandardTestDispatcher(testScheduler))

        val apps = source.launchable()

        assertThat(apps.map { it.label }).containsExactly("Ábaco", "Café", "Zeta").inOrder()
        assertThat(apps.map { it.packageName }).containsExactly("com.abaco", "com.cafe", "com.zeta").inOrder()
    }

    @Test
    fun `launchable excludes ignored packages and launchers`() = runTest {
        installLauncher("com.example", "Example")
        installLauncher("com.android.settings", "Ajustes")
        installLauncher("org.home", "Inicio")
        installHome("org.home")
        val source = source(StandardTestDispatcher(testScheduler))

        val apps = source.launchable()

        assertThat(apps.map { it.packageName }).containsExactly("com.example")
        assertThat(apps.single().label).isEqualTo("Example")
    }

    @Test
    fun `all returns Settings and Lock In while launchable still filters them out`() = runTest {
        installLauncher("com.android.settings", "Ajustes")
        installLauncher("com.raul.lockin", "Lock In")
        installLauncher("com.example", "Example")
        val source = source(StandardTestDispatcher(testScheduler))

        val all = source.all()
        val launchable = source.launchable()

        assertThat(all.map { it.packageName }).containsAtLeast("com.android.settings", "com.raul.lockin", "com.example")
        assertThat(launchable.map { it.packageName }).containsExactly("com.example")
    }

    private fun source(ioDispatcher: CoroutineDispatcher): InstalledAppsSource = AndroidInstalledAppsSource(
        context = context,
        appInfoProvider = AndroidAppInfoProvider(context),
        localeProvider = spanish,
        ioDispatcher = ioDispatcher,
    )

    private fun installLauncher(packageName: String, label: String, activity: String = "MainActivity") {
        val info = ApplicationInfo().apply {
            this.packageName = packageName
            nonLocalizedLabel = label
        }
        shadowOf(context.packageManager).installPackage(
            PackageInfo().apply {
                this.packageName = packageName
                this.applicationInfo = info
            },
        )
        val component = ComponentName(packageName, "$packageName.$activity")
        shadowOf(context.packageManager).addOrUpdateActivity(
            ActivityInfo().apply {
                this.packageName = packageName
                name = component.className
                this.applicationInfo = info
            },
        )
        shadowOf(context.packageManager).addIntentFilterForActivity(
            component,
            IntentFilter(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                addCategory(Intent.CATEGORY_DEFAULT)
            },
        )
    }

    private fun installHome(packageName: String) {
        val component = ComponentName(packageName, "$packageName.Home")
        shadowOf(context.packageManager).addOrUpdateActivity(
            ActivityInfo().apply {
                this.packageName = packageName
                name = component.className
                applicationInfo = ApplicationInfo().apply { this.packageName = packageName }
            },
        )
        shadowOf(context.packageManager).addIntentFilterForActivity(
            component,
            IntentFilter(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addCategory(Intent.CATEGORY_DEFAULT)
                priority = 0
            },
        )
    }
}
