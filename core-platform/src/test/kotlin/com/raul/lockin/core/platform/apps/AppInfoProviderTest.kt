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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppInfoProviderTest {

    private val context: Application = ApplicationProvider.getApplicationContext()
    private val provider = AndroidAppInfoProvider(context)

    /** Settings declares a fallback home with priority -1000: excluding it would hide its time. */
    @Test
    fun `every installed launcher is found but the Settings fallback home is not`() {
        installHome("org.unknown.launcher", priority = 0)
        installHome("org.factory.launcher", priority = 0)
        installHome("com.android.settings", priority = -1_000)

        val homes = provider.homePackages()

        assertThat(homes).containsAtLeast("org.unknown.launcher", "org.factory.launcher")
        assertThat(homes).doesNotContain("com.android.settings")
    }

    @Test
    fun `label is the system name and null for an app that is gone`() {
        shadowOf(context.packageManager).installPackage(
            PackageInfo().apply {
                packageName = "com.example"
                applicationInfo = ApplicationInfo().apply {
                    packageName = "com.example"
                    nonLocalizedLabel = "Example"
                }
            },
        )

        assertThat(provider.label("com.example")).isEqualTo("Example")
        assertThat(provider.label("com.gone")).isNull()
    }

    private fun installHome(packageName: String, priority: Int) {
        val component = ComponentName(packageName, "$packageName.Home")
        val packageManager = shadowOf(context.packageManager)
        packageManager.addOrUpdateActivity(
            ActivityInfo().apply {
                this.packageName = packageName
                name = component.className
                applicationInfo = ApplicationInfo().apply { this.packageName = packageName }
            },
        )
        packageManager.addIntentFilterForActivity(
            component,
            IntentFilter(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addCategory(Intent.CATEGORY_DEFAULT)
                this.priority = priority
            },
        )
    }
}
