package com.raul.lockin

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class SplashThemeTest {

    @Test
    @Config(sdk = [35], qualifiers = "notnight")
    fun `light splash and first screen share background`() = assertSameBackground("LightBackground")

    @Test
    @Config(sdk = [35], qualifiers = "night")
    fun `dark splash and first screen share background`() = assertSameBackground("DarkBackground")

    private fun assertSameBackground(composeName: String) {
        val source = File("../core-designsystem/src/main/kotlin/com/raul/lockin/core/designsystem/theme/Color.kt").readText()
        val compose = Regex("""val $composeName = Color\(0x(\w{8})\)""").find(source)!!.groupValues[1]
        val splash = "%08X".format(ApplicationProvider.getApplicationContext<Application>().getColor(R.color.window_background))
        assertWithMessage("window_background y $composeName tienen que ser iguales o la app parpadea al abrirse")
            .that(splash).isEqualTo(compose)
    }
}
