package com.raul.lockin.a11y.rules

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.raul.lockin.a11y.R
import com.raul.lockin.core.model.rules.SurfaceType
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SurfaceRulesAssetTest {

    @Test
    fun `el archivo real ya no trae X y sigue trayendo Instagram y YouTube`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val rules = AssetRuleRepository(context).all()
        val packages = rules.map { it.packageName }

        assertThat(packages).containsAtLeast("com.instagram.android", "com.google.android.youtube")
        assertThat(packages).doesNotContain("com.twitter.android")
    }

    @Test
    @Config(qualifiers = "es")
    fun `cada superficie nombrada en es tiene regla real`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertNamedSurfacesHaveRules(context, context.getString(R.string.a11y_description))
    }

    @Test
    @Config(qualifiers = "en")
    fun `every named surface in en has a real rule`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertNamedSurfacesHaveRules(context, context.getString(R.string.a11y_description))
    }

    private suspend fun assertNamedSurfacesHaveRules(context: Context, description: String) {
        val typesWithRules = AssetRuleRepository(context).all().flatMap { it.surfaces }.map { it.type }.toSet()
        val labels = SurfaceType.entries.associateWith { type ->
            val id = context.resources.getIdentifier("surface_${type.name.lowercase()}", "string", context.packageName)
            context.getString(id)
        }
        val entering = Regex("(?:al entrar en|when entering) (.+?)(?:\\. |\\.$)").find(description)!!.groupValues[1]
        val names = entering.split(Regex(", | o | or ")).map { it.trim() }

        names.forEach { name ->
            assertThat(labels.values).contains(name)
            val type = labels.entries.single { it.value == name }.key
            assertThat(typesWithRules).contains(type)
        }
    }
}
