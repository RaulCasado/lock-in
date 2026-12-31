package com.raul.lockin.core.model.config

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DefaultAppsTest {

    private val xPackage = "com.twitter.android"

    @Test
    fun `el catalogo de fabrica no incluye apps de una persona`() {
        val expected = listOf(
            "com.zhiliaoapp.musically",
            "com.zhiliaoapp.musically.go",
            "com.instagram.android",
            "com.google.android.youtube",
            "com.twitter.android",
            "com.reddit.frontpage",
            "com.instagram.barcelona",
        )

        assertThat(DefaultApps.all.map { it.packageName }).containsExactlyElementsIn(expected).inOrder()
        assertThat(LeisureApps.defaultPackages)
            .containsExactlyElementsIn(expected - "com.google.android.youtube" + "com.ss.android.ugc.trill")
        assertThat(DefaultApps.withCatalogue(emptyList()).map { it.packageName })
            .containsExactlyElementsIn(expected).inOrder()
    }

    @Test
    fun `X nueva viene en WHOLE_APP`() {
        val x = DefaultApps.withCatalogue(emptyList()).single { it.packageName == xPackage }

        assertThat(x.blockMode).isEqualTo(BlockMode.WHOLE_APP)
        assertThat(x.fallbackBlockWholeApp).isTrue()
    }

    @Test
    fun `X guardada en SURFACE pasa a WHOLE_APP y conserva lo demas`() {
        listOf(true, false).forEach { enabled ->
            val stored = AppConfig(
                packageName = xPackage,
                label = "X",
                enabled = enabled,
                pauseEnabled = false,
                pauseSeconds = 23,
                dailyBudgetMinutes = 17,
                blockMode = BlockMode.SURFACE,
                fallbackBlockWholeApp = false,
                messageIds = listOf("direct_1"),
            )

            val migrated = DefaultApps.withCatalogue(listOf(stored)).single { it.packageName == xPackage }

            assertThat(migrated).isEqualTo(
                stored.copy(blockMode = BlockMode.WHOLE_APP, fallbackBlockWholeApp = true),
            )
        }
    }

    @Test
    fun `X en OFF Instagram YouTube y una app ajena no cambian`() {
        val unchanged = listOf(
            AppConfig(packageName = xPackage, label = "X", blockMode = BlockMode.OFF, fallbackBlockWholeApp = false),
            AppConfig(
                packageName = "com.instagram.android",
                label = "Instagram",
                blockMode = BlockMode.SURFACE,
                fallbackBlockWholeApp = false,
            ),
            AppConfig(
                packageName = "com.google.android.youtube",
                label = "YouTube",
                blockMode = BlockMode.SURFACE,
                fallbackBlockWholeApp = false,
            ),
            AppConfig(
                packageName = "com.example.ajena",
                label = "Ajena",
                blockMode = BlockMode.SURFACE,
                fallbackBlockWholeApp = false,
            ),
        )

        val migrated = DefaultApps.withCatalogue(unchanged)

        unchanged.forEach { stored ->
            assertThat(migrated.single { it.packageName == stored.packageName }).isEqualTo(stored)
        }
    }
}
