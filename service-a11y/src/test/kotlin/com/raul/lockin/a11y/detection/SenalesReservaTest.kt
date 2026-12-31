package com.raul.lockin.a11y.detection

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.res.Resources
import android.graphics.Rect
import android.util.DisplayMetrics
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertWithMessage
import com.raul.lockin.a11y.pause.Pantalla
import com.raul.lockin.a11y.pause.pantalla
import com.raul.lockin.a11y.rules.AssetRuleRepository
import com.raul.lockin.core.model.rules.SurfaceDetection
import com.raul.lockin.core.model.rules.SurfaceRule
import com.raul.lockin.core.model.rules.SurfaceType
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SenalesReservaTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val rules = AssetRuleRepository(context)
    private val service: AccessibilityService = mockk(relaxed = true)
    private val detector = SurfaceDetector(
        rulesSource = rules,
        versionProvider = object : PackageVersionProvider {
            override fun longVersionCode(packageName: String): Long? = null
        },
    )

    @Test
    fun `cada senal de Reels sola en la copia detecta Reels`() = runTest {
        val signals = signals(rule(INSTAGRAM, SurfaceType.REELS))
        for (id in signals) {
            val screen = copy("instagram_reels.tsv", INSTAGRAM, off((signals - id)))
            val detection = detect(INSTAGRAM, screen)
            assertWithMessage("$id sola en instagram_reels.tsv: debería detectar Reels")
                .that(detection?.type).isEqualTo(SurfaceType.REELS)
        }
    }

    @Test
    fun `quitar una a una cada senal de Reels sigue detectando Reels`() = runTest {
        val signals = signals(rule(INSTAGRAM, SurfaceType.REELS))
        for (id in signals) {
            val screen = copy("instagram_reels.tsv", INSTAGRAM, off(listOf(id)))
            val detection = detect(INSTAGRAM, screen)
            assertWithMessage("sin $id en instagram_reels.tsv: debería seguir detectando Reels")
                .that(detection?.type).isEqualTo(SurfaceType.REELS)
        }
    }

    @Test
    fun `quitar una a una cada senal de Shorts sigue detectando Shorts`() = runTest {
        val signals = signals(rule(YOUTUBE, SurfaceType.SHORTS))
        for (id in signals) {
            val screen = copy("youtube_shorts.tsv", YOUTUBE, off(listOf(id)))
            val detection = detect(YOUTUBE, screen)
            assertWithMessage("sin $id en youtube_shorts.tsv: debería seguir detectando Shorts")
                .that(detection?.type).isEqualTo(SurfaceType.SHORTS)
        }
    }

    @Test
    fun `solo las piezas de video suelto de Reels no detectan Reels`() = runTest {
        val signals = signals(rule(INSTAGRAM, SurfaceType.REELS))
        val looseVideos = listOf("clips_single_media_component", "clips_media_component", "clips_video_container")
        for (id in looseVideos) {
            val renamed = off((signals - id) + (looseVideos - id))
            val screen = copy("instagram_reels.tsv", INSTAGRAM, renamed)
            val detection = detect(INSTAGRAM, screen)
            assertWithMessage("solo $id en instagram_reels.tsv: no debería detectar Reels")
                .that(detection).isNull()
        }
    }

    @Test
    fun `solo reel_recycler no detecta Shorts`() = runTest {
        val signals = signals(rule(YOUTUBE, SurfaceType.SHORTS))
        val screen = copy("youtube_shorts.tsv", YOUTUBE, off(signals.filter { it != "reel_recycler" }))
        val detection = detect(YOUTUBE, screen)
        assertWithMessage("solo reel_recycler en youtube_shorts.tsv: no debería detectar Shorts")
            .that(detection).isNull()
    }

    @Test
    fun `cada senal sola con menos del sesenta por ciento de alto no detecta`() = runTest {
        for ((name, pkg, type) in listOf(
            Triple("instagram_reels.tsv", INSTAGRAM, SurfaceType.REELS),
            Triple("youtube_shorts.tsv", YOUTUBE, SurfaceType.SHORTS),
        )) {
            val signals = signals(rule(pkg, type))
            for (id in signals) {
                val screen = thumbnail(name, pkg, id, signals)
                val detection = detect(pkg, screen)
                assertWithMessage("$id sola y con menos del 60 % de alto en $name: no debería detectar $type")
                    .that(detection).isNull()
            }
        }
    }

    @Test
    fun `inicio de Instagram no detecta Reels ni en pantalla completa ni en media pantalla`() = runTest {
        val full = pantalla("instagram_inicio.tsv", INSTAGRAM, 1080, 2400)
        assertWithMessage("instagram_inicio.tsv a pantalla completa: no debería detectar Reels")
            .that(detect(INSTAGRAM, full)).isNull()
        val half = pantalla("instagram_inicio.tsv", INSTAGRAM, 1080, 1200)
        assertWithMessage("instagram_inicio.tsv en media pantalla: no debería detectar Reels")
            .that(detect(INSTAGRAM, half, Rect(0, 0, 1080, 1200))).isNull()
    }

    @Test
    fun `las exclusiones de mensajes siguen anulando Reels`() = runTest {
        for (id in listOf("direct_inbox_action_bar", "message_thread_container", "direct_thread_container")) {
            val screen = withRootId("instagram_reels.tsv", INSTAGRAM, id)
            val detection = detect(INSTAGRAM, screen)
            assertWithMessage("exclusión $id en instagram_reels.tsv: no debería detectar Reels")
                .that(detection).isNull()
        }
    }

    private suspend fun rule(pkg: String, type: SurfaceType): SurfaceRule = rules.rulesFor(pkg)!!.surfaces.first { it.type == type }

    private fun signals(rule: SurfaceRule): List<String> = (rule.requires + rule.anyOf).map { it.id }.distinct()

    private fun off(ids: List<String>): Map<String, String> = ids.associateWith { "apagado_$it" }

    private fun copy(name: String, pkg: String, renamed: Map<String, String>): Pantalla {
        val text = text(name).lines().joinToString("\n") { line ->
            if (line.isBlank()) return@joinToString line
            val columns = line.split('\t').toMutableList()
            val raw = columns[4]
            val id = raw.removePrefix("app:id/")
            if (raw.startsWith("app:id/") && id in renamed) {
                columns[4] = "app:id/${renamed.getValue(id)}"
                columns.joinToString("\t")
            } else {
                line
            }
        }
        return Pantalla(text, pkg, 1080, 2400)
    }

    private fun thumbnail(
        name: String,
        pkg: String,
        id: String,
        signals: List<String>,
    ): Pantalla {
        val renamed = off(signals.filter { it != id })
        val lines = text(name).lines().map { line ->
            if (line.isBlank()) return@map line
            val columns = line.split('\t').toMutableList()
            val raw = columns[4]
            val current = raw.removePrefix("app:id/")
            when {
                raw.startsWith("app:id/") && current == id -> {
                    columns[2] = if (columns[2].contains('S')) "VS" else "V"
                    columns[3] = "0,0,1080,1439"
                    columns.joinToString("\t")
                }

                raw.startsWith("app:id/") && current in renamed -> {
                    columns[4] = "app:id/${renamed.getValue(current)}"
                    columns.joinToString("\t")
                }

                else -> line
            }
        }.joinToString("\n")
        return Pantalla(lines, pkg, 1080, 2400)
    }

    private fun withRootId(name: String, pkg: String, id: String): Pantalla {
        val lines = text(name).lines().toMutableList()
        val first = lines.indexOfFirst { it.isNotBlank() }
        val columns = lines[first].split('\t').toMutableList()
        columns[4] = "app:id/$id"
        lines[first] = columns.joinToString("\t")
        return Pantalla(lines.joinToString("\n"), pkg, 1080, 2400)
    }

    private fun text(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("/pantallas/$name")).bufferedReader().use { it.readText() }

    private suspend fun detect(pkg: String, screen: Pantalla, bounds: Rect = Rect(0, 0, 1080, 2400)): SurfaceDetection? {
        every { service.resources } returns resources()
        every { service.windows } returns listOf(window(screen.root, bounds))
        return detector.detect(service, pkg)
    }

    private fun window(root: AccessibilityNodeInfo, bounds: Rect): AccessibilityWindowInfo =
        mockk<AccessibilityWindowInfo>(relaxed = true).also { window ->
            every { window.type } returns AccessibilityWindowInfo.TYPE_APPLICATION
            every { window.isActive } returns true
            every { window.isFocused } returns true
            every { window.isInPictureInPictureMode } returns false
            every { window.getBoundsInScreen(any()) } answers { firstArg<Rect>().set(bounds) }
            every { window.root } returns root
        }

    private fun resources(): Resources = mockk<Resources>().also { resources ->
        val metrics = DisplayMetrics().apply { widthPixels = 1080 }
        metrics.heightPixels = 2400
        every { resources.displayMetrics } returns metrics
    }

    private companion object {
        const val INSTAGRAM = "com.instagram.android"
        const val YOUTUBE = "com.google.android.youtube"
    }
}
