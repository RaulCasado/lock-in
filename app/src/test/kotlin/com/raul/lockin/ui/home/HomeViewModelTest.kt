package com.raul.lockin.ui.home

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.raul.lockin.core.data.model.LockInConfig
import com.raul.lockin.core.domain.scroll.ScrollState
import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.BlockMode
import com.raul.lockin.core.model.config.HomeApps
import com.raul.lockin.core.model.config.ScrollClosure
import com.raul.lockin.core.platform.apps.InstalledApp
import com.raul.lockin.testing.FakeClock
import com.raul.lockin.testing.FakeConfigRepository
import com.raul.lockin.testing.FakeInstalledAppsSource
import com.raul.lockin.testing.FakeLocaleProvider
import com.raul.lockin.testing.FakeModeStateStore
import com.raul.lockin.testing.FakePauseSink
import com.raul.lockin.testing.FakeScrollStateStore
import com.raul.lockin.testing.MainDispatcherRule
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @Test
    fun `home shows the chosen installed apps in order and at most six`() = runTest(dispatcher) {
        val packages = (1..7).map { "com.app$it" }
        val installed = packages.map { InstalledApp(it, "App $it") }
        val harness = harness(installed, packages)
        advanceUntilIdle()

        assertThat(harness.viewModel.state.value.homeApps.map { it.packageName })
            .containsExactlyElementsIn(packages.take(6)).inOrder()
    }

    @Test
    fun `a chosen app that is not installed is not shown`() = runTest(dispatcher) {
        val harness = harness(
            installed = listOf(InstalledApp("com.installed", "Instalada")),
            homePackages = listOf("com.missing", "com.installed"),
        )
        advanceUntilIdle()

        assertThat(harness.viewModel.state.value.homeApps.map { it.packageName }).containsExactly("com.installed")
    }

    @Test
    fun `no chosen apps leaves the home without app rows`() = runTest(dispatcher) {
        val harness = harness(emptyList(), emptyList())
        advanceUntilIdle()

        assertThat(harness.viewModel.state.value.homeApps).isEmpty()
    }

    @Test
    fun `whole scroll apps never appear on the home even if they are configured`() = runTest(dispatcher) {
        val harness = harness(
            installed = listOf(
                InstalledApp("com.zhiliaoapp.musically", "TikTok"),
                InstalledApp("com.twitter.android", "X"),
                InstalledApp("com.reddit.frontpage", "Reddit"),
                InstalledApp("com.example", "Example"),
            ),
            homePackages = listOf(
                "com.zhiliaoapp.musically",
                "com.twitter.android",
                "com.reddit.frontpage",
                "com.example",
            ),
        )
        advanceUntilIdle()

        assertThat(harness.viewModel.state.value.homeApps.map { it.packageName }).containsExactly("com.example")
    }

    @Test
    fun `all apps search hides scroll apps until their whole name is typed and hides them while closed`() = runTest(dispatcher) {
        val installed = listOf(
            InstalledApp("com.zhiliaoapp.musically", "TikTok"),
            InstalledApp("com.example", "Teléfono"),
            InstalledApp("com.android.settings", "Ajustes"),
        )
        val harness = harness(installed, emptyList())
        advanceUntilIdle()
        harness.viewModel.openAllApps()
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.results.map { it.label })
            .containsAtLeast("Teléfono", "Ajustes")
        assertThat(harness.viewModel.state.value.results.map { it.label }).doesNotContain("TikTok")

        harness.viewModel.setQuery("tik")
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.results.map { it.label }).doesNotContain("TikTok")

        harness.viewModel.setQuery("tiktok")
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.results.map { it.label }).contains("TikTok")

        harness.viewModel.setQuery(" TikTok ")
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.results.map { it.label }).contains("TikTok")

        harness.viewModel.setQuery("telefono")
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.results.map { it.label }).contains("Teléfono")

        harness.viewModel.setQuery("teléfono")
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.results.map { it.label }).contains("Teléfono")

        harness.viewModel.setQuery("")
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.results.map { it.label }).doesNotContain("TikTok")
    }

    @Test
    fun `closing the scroll hides it even when its whole name is already written`() = runTest(dispatcher) {
        val installed = listOf(InstalledApp("com.zhiliaoapp.musically", "TikTok"))
        val harness = harness(installed, emptyList())
        advanceUntilIdle()
        harness.viewModel.openAllApps()
        harness.viewModel.setQuery("tiktok")
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.results.map { it.label }).contains("TikTok")

        harness.scroll.state = closedScroll()
        harness.viewModel.refresh()
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.results.map { it.label }).doesNotContain("TikTok")

        harness.scroll.state = ScrollState()
        harness.viewModel.setQuery("tiktok")
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.results.map { it.label }).contains("TikTok")

        harness.scroll.state = closedScroll()
        harness.viewModel.setQuery("tiktok")
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.results.map { it.label }).doesNotContain("TikTok")
    }

    @Test
    fun `home reads both swipe targets and picks up changes on refresh`() = runTest(dispatcher) {
        val harness = harness(emptyList(), emptyList(), swipeLeft = HomeApps.CAMERA, swipeRight = "com.example")
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.swipeLeft).isEqualTo(HomeApps.CAMERA)
        assertThat(harness.viewModel.state.value.swipeRight).isEqualTo("com.example")

        harness.config.updateSettings { it.copy(swipeLeft = "com.other", swipeRight = null) }
        harness.viewModel.onResume()
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.swipeLeft).isEqualTo("com.other")
        assertThat(harness.viewModel.state.value.swipeRight).isNull()
    }

    @Test
    fun `returning to the home warns that the previous app is no longer in front`() = runTest(dispatcher) {
        val harness = harness(emptyList(), emptyList())
        advanceUntilIdle()

        harness.viewModel.onResume()
        advanceUntilIdle()

        assertThat(harness.pauseSink.foregroundLost).isEqualTo(1)
    }

    @Test
    fun `time and date come from the clock and refresh on a time tick`() = runTest(dispatcher) {
        val clock = FakeClock(zone = ZoneId.of("Europe/Madrid")).also {
            it.set(LocalDateTime.of(2026, 12, 27, 18, 5))
        }
        val harness = harness(emptyList(), emptyList(), clock = clock)
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.time).isEqualTo("18:05")
        assertThat(harness.viewModel.state.value.date).isEqualTo("domingo, 27 de diciembre")

        clock.set(LocalDateTime.of(2026, 12, 27, 18, 6))
        harness.viewModel.refresh()
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.time).isEqualTo("18:06")
    }

    @Test
    fun `leaving all apps clears the search`() = runTest(dispatcher) {
        val harness = harness(listOf(InstalledApp("com.example", "Example")), emptyList())
        advanceUntilIdle()
        harness.viewModel.openAllApps()
        harness.viewModel.setQuery("exa")
        advanceUntilIdle()

        harness.viewModel.closeAllApps()
        advanceUntilIdle()

        assertThat(harness.viewModel.state.value.allApps).isFalse()
        assertThat(harness.viewModel.state.value.query).isEmpty()
    }

    @Test
    fun `two letters never open and three open only once after 300 ms`() = runTest(dispatcher) {
        val harness = harness(listOf(InstalledApp("com.android.chrome", "Chrome")), emptyList())
        advanceUntilIdle()
        harness.viewModel.openAllApps()
        advanceUntilIdle()

        harness.viewModel.setQuery("ch")
        advance(1_000)
        assertThat(harness.viewModel.state.value.openPackage).isNull()

        harness.viewModel.setQuery("chr")
        advance(299)
        assertThat(harness.viewModel.state.value.openPackage).isNull()

        advance(1)
        assertThat(harness.viewModel.state.value.openPackage).isEqualTo("com.android.chrome")
    }

    @Test
    fun `exact name opens even with more results but duplicate names open none`() = runTest(dispatcher) {
        val exact = harness(
            listOf(InstalledApp("com.maps", "Maps"), InstalledApp("com.maps.go", "Maps Go")),
            emptyList(),
        )
        advanceUntilIdle()
        exact.viewModel.openAllApps()
        exact.viewModel.setQuery("Maps")
        advance(300)
        assertThat(exact.viewModel.state.value.results.map { it.label }).containsAtLeast("Maps", "Maps Go")
        assertThat(exact.viewModel.state.value.openPackage).isEqualTo("com.maps")

        val duplicate = harness(
            listOf(InstalledApp("com.a", "Doble"), InstalledApp("com.b", "Doble")),
            emptyList(),
        )
        advanceUntilIdle()
        duplicate.viewModel.openAllApps()
        duplicate.viewModel.setQuery("Doble")
        advance(300)
        assertThat(duplicate.viewModel.state.value.openPackage).isNull()
    }

    @Test
    fun `accents and capitals match for the exact name`() = runTest(dispatcher) {
        val harness = harness(
            listOf(InstalledApp("com.telefono", "Teléfono"), InstalledApp("com.telefono.movil", "Teléfono Móvil")),
            emptyList(),
        )
        advanceUntilIdle()
        harness.viewModel.openAllApps()
        harness.viewModel.setQuery("TELEFONO")
        advance(300)

        assertThat(harness.viewModel.state.value.openPackage).isEqualTo("com.telefono")
    }

    @Test
    fun `side spaces do not count for the three letters and exact name`() = runTest(dispatcher) {
        val padded = harness(listOf(InstalledApp("com.android.chrome", "Chrome")), emptyList())
        advanceUntilIdle()
        padded.viewModel.openAllApps()
        padded.viewModel.setQuery("  ch  ")
        advance(1_000)
        assertThat(padded.viewModel.state.value.openPackage).isNull()
        padded.viewModel.setQuery("  chr  ")
        advance(300)
        assertThat(padded.viewModel.state.value.openPackage).isEqualTo("com.android.chrome")

        val exact = harness(
            listOf(InstalledApp("com.maps", "Maps"), InstalledApp("com.maps.go", "Maps Go")),
            emptyList(),
        )
        advanceUntilIdle()
        exact.viewModel.openAllApps()
        exact.viewModel.setQuery("  Maps  ")
        advance(300)
        assertThat(exact.viewModel.state.value.openPackage).isEqualTo("com.maps")
    }

    @Test
    fun `an app with pause active never opens alone and opens when pause is off`() = runTest(dispatcher) {
        val installed = listOf(InstalledApp("com.example", "Example"))
        val active = AppConfig(
            packageName = "com.example",
            label = "Example",
            enabled = true,
            pauseEnabled = true,
            blockMode = BlockMode.WHOLE_APP,
        )
        val withPause = harness(installed, emptyList(), appConfigs = listOf(active))
        advanceUntilIdle()
        withPause.viewModel.openAllApps()
        withPause.viewModel.setQuery("example")
        advance(300)
        assertThat(withPause.viewModel.state.value.openPackage).isNull()

        val withoutPause = harness(installed, emptyList(), appConfigs = listOf(active.copy(pauseEnabled = false)))
        advanceUntilIdle()
        withoutPause.viewModel.openAllApps()
        withoutPause.viewModel.setQuery("example")
        advance(300)
        assertThat(withoutPause.viewModel.state.value.openPackage).isEqualTo("com.example")

        val blockOff = harness(installed, emptyList(), appConfigs = listOf(active.copy(blockMode = BlockMode.OFF)))
        advanceUntilIdle()
        blockOff.viewModel.openAllApps()
        blockOff.viewModel.setQuery("example")
        advance(300)
        assertThat(blockOff.viewModel.state.value.openPackage).isEqualTo("com.example")
    }

    @Test
    fun `deleting letters never opens even when one result remains`() = runTest(dispatcher) {
        val harness = harness(listOf(InstalledApp("com.android.chrome", "Chrome")), emptyList())
        advanceUntilIdle()
        harness.viewModel.openAllApps()
        harness.viewModel.setQuery("chro")
        advance(100)
        harness.viewModel.setQuery("chr")
        advance(500)

        assertThat(harness.viewModel.state.value.results.map { it.label }).containsExactly("Chrome")
        assertThat(harness.viewModel.state.value.openPackage).isNull()
    }

    @Test
    fun `typing another letter at 200 ms restarts the count`() = runTest(dispatcher) {
        val harness = harness(listOf(InstalledApp("com.android.chrome", "Chrome")), emptyList())
        advanceUntilIdle()
        harness.viewModel.openAllApps()
        harness.viewModel.setQuery("chr")
        advance(200)
        harness.viewModel.setQuery("chro")
        advance(100)
        assertThat(harness.viewModel.state.value.openPackage).isNull()
        advance(199)
        assertThat(harness.viewModel.state.value.openPackage).isNull()
        advance(1)

        assertThat(harness.viewModel.state.value.openPackage).isEqualTo("com.android.chrome")
    }

    @Test
    fun `setting the same text again does not open`() = runTest(dispatcher) {
        val harness = harness(listOf(InstalledApp("com.android.chrome", "Chrome")), emptyList())
        advanceUntilIdle()
        harness.viewModel.openAllApps()
        harness.viewModel.setQuery("chr")
        advance(200)
        harness.viewModel.setQuery("chr")
        advance(400)

        assertThat(harness.viewModel.state.value.openPackage).isNull()
    }

    @Test
    fun `searching outside all apps never opens`() = runTest(dispatcher) {
        val harness = harness(listOf(InstalledApp("com.android.chrome", "Chrome")), emptyList())
        advanceUntilIdle()
        harness.viewModel.setQuery("chr")
        advance(500)

        assertThat(harness.viewModel.state.value.openPackage).isNull()
    }

    @Test
    fun `an app only in the default catalogue opens when its default pause is off`() = runTest(dispatcher) {
        val harness = harness(listOf(InstalledApp("com.instagram.android", "Instagram")), emptyList())
        advanceUntilIdle()
        harness.viewModel.openAllApps()
        harness.viewModel.setQuery("instagram")
        advance(300)

        assertThat(harness.viewModel.state.value.openPackage).isEqualTo("com.instagram.android")
    }

    @Test
    fun `a scroll app hidden by the closure never opens alone`() = runTest(dispatcher) {
        val harness = harness(listOf(InstalledApp("com.zhiliaoapp.musically", "TikTok")), emptyList())
        harness.scroll.state = closedScroll()
        advanceUntilIdle()
        harness.viewModel.openAllApps()
        harness.viewModel.setQuery("tiktok")
        advance(300)

        assertThat(harness.viewModel.state.value.results).isEmpty()
        assertThat(harness.viewModel.state.value.openPackage).isNull()
    }

    @Test
    fun `leaving and reentering all apps before 300 ms does not open the old search`() = runTest(dispatcher) {
        val harness = harness(listOf(InstalledApp("com.android.chrome", "Chrome")), emptyList())
        advanceUntilIdle()
        harness.viewModel.openAllApps()
        harness.viewModel.setQuery("chr")
        advance(200)
        harness.viewModel.closeAllApps()
        advance(50)
        harness.viewModel.openAllApps()
        advance(50)
        assertThat(harness.viewModel.state.value.openPackage).isNull()
        advance(100)
        assertThat(harness.viewModel.state.value.openPackage).isNull()
    }

    @Test
    fun `leaving before 300 ms does not open and returning home does not open again`() = runTest(dispatcher) {
        val harness = harness(listOf(InstalledApp("com.android.chrome", "Chrome")), emptyList())
        advanceUntilIdle()
        harness.viewModel.openAllApps()
        harness.viewModel.setQuery("chr")
        advance(200)
        harness.viewModel.closeAllApps()
        advance(500)
        assertThat(harness.viewModel.state.value.openPackage).isNull()

        val returned = harness(listOf(InstalledApp("com.android.chrome", "Chrome")), emptyList())
        advanceUntilIdle()
        returned.viewModel.openAllApps()
        returned.viewModel.setQuery("chr")
        advance(300)
        assertThat(returned.viewModel.state.value.openPackage).isEqualTo("com.android.chrome")
        returned.viewModel.closeAllApps()
        returned.viewModel.onResume()
        advance(1_000)
        returned.viewModel.refresh()
        advance(1_000)

        assertThat(returned.viewModel.state.value.openPackage).isNull()
    }

    @Test
    fun `con el cierre apagado una app de scroll entera se abre por su nombre y no esta cerrada`() = runTest(dispatcher) {
        val harness = harness(
            listOf(InstalledApp("com.zhiliaoapp.musically", "TikTok")),
            emptyList(),
            scroll = ScrollClosure(enabled = false),
        )
        harness.scroll.state = closedScroll()
        advanceUntilIdle()
        harness.viewModel.openAllApps()
        harness.viewModel.setQuery("tiktok")
        advanceUntilIdle()

        assertThat(harness.viewModel.state.value.results.map { it.label }).contains("TikTok")
    }

    @Test
    fun `la pista de escribe el nombre entero sale con tres letras de una app entera instalada`() = runTest(dispatcher) {
        val harness = harness(
            listOf(
                InstalledApp("com.zhiliaoapp.musically", "TikTok"),
                InstalledApp("com.example", "Teléfono"),
            ),
            emptyList(),
        )
        advanceUntilIdle()
        harness.viewModel.openAllApps()

        harness.viewModel.setQuery("ti")
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.scrollHint).isFalse()
        harness.viewModel.setQuery("tik")
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.scrollHint).isTrue()
        assertThat(harness.viewModel.state.value.results.map { it.label }).doesNotContain("TikTok")
        harness.viewModel.setQuery("tiktok")
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.scrollHint).isFalse()
        assertThat(harness.viewModel.state.value.results.map { it.label }).contains("TikTok")
        harness.viewModel.setQuery("TIK")
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.scrollHint).isTrue()
        harness.viewModel.setQuery("tele")
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.scrollHint).isFalse()
    }

    @Test
    fun `la pista no sale cerrada ni sin app entera de scroll instalada`() = runTest(dispatcher) {
        val installed = listOf(
            InstalledApp("com.zhiliaoapp.musically", "TikTok"),
            InstalledApp("com.instagram.android", "Instagram"),
        )
        val open = harness(installed, emptyList())
        advanceUntilIdle()
        open.viewModel.openAllApps()
        advanceUntilIdle()
        open.viewModel.setQuery("tik")
        advanceUntilIdle()
        assertThat(open.viewModel.state.value.scrollHint).isTrue()
        open.viewModel.setQuery("inst")
        advanceUntilIdle()
        assertThat(open.viewModel.state.value.scrollHint).isFalse()

        open.scroll.state = closedScroll()
        open.viewModel.refresh()
        advanceUntilIdle()
        open.viewModel.setQuery("tik")
        advanceUntilIdle()
        assertThat(open.viewModel.state.value.scrollHint).isFalse()

        val missing = harness(listOf(InstalledApp("com.example", "Teléfono")), emptyList())
        advanceUntilIdle()
        missing.viewModel.openAllApps()
        advanceUntilIdle()
        missing.viewModel.setQuery("tik")
        advanceUntilIdle()
        assertThat(missing.viewModel.state.value.scrollHint).isFalse()
    }

    @Test
    fun `con el scroll cerrado buscar una app de scroll dice a que hora se abre`() = runTest(dispatcher) {
        val harness = harness(
            listOf(
                InstalledApp("com.zhiliaoapp.musically", "TikTok"),
                InstalledApp("com.twitter.android", "X"),
                InstalledApp("com.example", "Teléfono"),
            ),
            emptyList(),
        )
        harness.scroll.state = closedScroll()
        advanceUntilIdle()
        harness.viewModel.openAllApps()
        val expected = mapOf(
            "" to null,
            "ti" to null,
            "tik" to "13:00",
            " TikTok " to "13:00",
            "x" to "13:00",
            "tele" to null,
            "zzz" to null,
        )

        expected.forEach { (query, until) ->
            harness.viewModel.setQuery(query)
            advanceUntilIdle()
            assertWithMessage(query).that(harness.viewModel.state.value.scrollClosedUntil).isEqualTo(until)
        }
    }

    @Test
    fun `el aviso de scroll cerrado se va cuando se abre`() = runTest(dispatcher) {
        val harness = harness(listOf(InstalledApp("com.zhiliaoapp.musically", "TikTok")), emptyList())
        harness.scroll.state = closedScroll()
        advanceUntilIdle()
        harness.viewModel.openAllApps()
        harness.viewModel.setQuery("tiktok")
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.scrollClosedUntil).isEqualTo("13:00")

        harness.clock.set(Instant.parse("2026-11-14T12:00:00Z"))
        harness.viewModel.refresh()
        advanceUntilIdle()

        assertThat(harness.viewModel.state.value.scrollClosedUntil).isNull()
        assertThat(harness.viewModel.state.value.results.map { it.label }).containsExactly("TikTok")
    }

    private fun TestScope.advance(millis: Long) {
        advanceTimeBy(millis)
        runCurrent()
    }

    private fun closedScroll() = ScrollState(
        day = LocalDate.of(2026, 11, 14),
        closedUntil = Instant.parse("2026-11-14T12:00:00Z"),
    )

    private fun harness(
        installed: List<InstalledApp>,
        homePackages: List<String>,
        clock: FakeClock = FakeClock(),
        appConfigs: List<AppConfig> = emptyList(),
        swipeLeft: String? = null,
        swipeRight: String? = null,
        scroll: ScrollClosure = ScrollClosure(enabled = true),
    ): Harness {
        val config = FakeConfigRepository(
            LockInConfig(
                settings = AppSettings(
                    homePackages = homePackages,
                    swipeLeft = swipeLeft,
                    swipeRight = swipeRight,
                    scroll = scroll,
                ),
                appConfigs = appConfigs,
            ),
        )
        val scroll = FakeScrollStateStore()
        val pauseSink = FakePauseSink()
        val viewModel = HomeViewModel(
            configRepository = config,
            installedAppsSource = FakeInstalledAppsSource(apps = installed, allApps = installed),
            scrollStateStore = scroll,
            pauseSink = pauseSink,
            clock = clock,
            localeProvider = FakeLocaleProvider(Locale.forLanguageTag("es-ES")),
            modeStateStore = FakeModeStateStore(),
        )
        return Harness(clock, scroll, pauseSink, viewModel, config)
    }

    private data class Harness(
        val clock: FakeClock,
        val scroll: FakeScrollStateStore,
        val pauseSink: FakePauseSink,
        val viewModel: HomeViewModel,
        val config: FakeConfigRepository,
    )
}
