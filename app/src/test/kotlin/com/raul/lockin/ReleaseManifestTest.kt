package com.raul.lockin

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReleaseManifestTest {

    @Test
    fun `app has no INTERNET and forbids backup`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        val application = checkNotNull(info.applicationInfo)
        val offenders = buildList {
            if ("android.permission.INTERNET" in info.requestedPermissions.orEmpty()) {
                add("INTERNET permission declared; a dependency merged it in and Lock In must stay offline, so remove it")
            }
            if (application.flags and ApplicationInfo.FLAG_ALLOW_BACKUP != 0) {
                add("android:allowBackup is enabled; local measurements could leave the phone, so set allowBackup=false")
            }
        }
        assertThat(offenders).isEmpty()
    }

    @Test
    fun `Lock In is offered as a home app`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val homes = context.packageManager.queryIntentActivities(home, 0)
        assertThat(homes.map { it.activityInfo.name }).contains("com.raul.lockin.ui.home.HomeActivity")
    }
}
