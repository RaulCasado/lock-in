package com.raul.lockin.ui.settings

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.a11y.rules.SurfaceRulesSource
import com.raul.lockin.core.data.model.LockInConfig
import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.BlockMode
import com.raul.lockin.core.model.config.DefaultApps
import com.raul.lockin.core.model.config.HomeApps
import com.raul.lockin.core.model.config.Preset
import com.raul.lockin.core.model.messages.DefaultMessages
import com.raul.lockin.core.model.rules.AppSurfaceRules
import com.raul.lockin.core.model.rules.SurfaceRule
import com.raul.lockin.core.model.rules.SurfaceType
import com.raul.lockin.core.platform.apps.InstalledApp
import com.raul.lockin.testing.FakeClock
import com.raul.lockin.testing.FakeConfigRepository
import com.raul.lockin.testing.FakeInstalledAppsSource
import com.raul.lockin.testing.MainDispatcherRule
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppPickerViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @Test
    fun `el buscador de apps ignora mayusculas y tildes en activas y disponibles`() = runTest(dispatcher) {
        val config = FakeConfigRepository(
            LockInConfig(
                messages = DefaultMessages.all,
                appConfigs = listOf(AppConfig("com.cafe", "Café", enabled = true)),
            ),
        )
        val harness = harness(
            installed = listOf(
                InstalledApp("com.cafe", "Café"),
                InstalledApp("com.cafeteria", "Cafetería"),
                InstalledApp("com.otro", "Otro"),
            ),
            config = config,
        )

        harness.viewModel.refresh()
        advanceUntilIdle()
        harness.viewModel.setAppPickerQuery("CAFE")
        advanceUntilIdle()

        val picker = harness.viewModel.state.value
        assertThat(picker.active.map { it.label }).containsExactly("Café")
        assertThat(picker.available.map { it.label }).containsExactly("Cafetería")
    }

    @Test
    fun `el buscador filtra la lista pero no cambia el total de activas`() = runTest(dispatcher) {
        val config = FakeConfigRepository(
            LockInConfig(
                messages = DefaultMessages.all,
                appConfigs = listOf(
                    AppConfig("com.cafe", "Café", enabled = true),
                    AppConfig("com.otro", "Otro", enabled = true),
                ),
            ),
        )
        val harness = harness(
            installed = listOf(InstalledApp("com.cafe", "Café"), InstalledApp("com.otro", "Otro")),
            config = config,
        )

        harness.viewModel.refresh()
        advanceUntilIdle()
        harness.viewModel.setAppPickerQuery("cafe")
        advanceUntilIdle()

        val picker = harness.viewModel.state.value
        assertThat(picker.active.map { it.label }).containsExactly("Café")
        assertThat(picker.activeCount).isEqualTo(2)
    }

    @Test
    fun `una app del catalogo sin instalar ni activar no aparece y una activada desinstalada si`() = runTest(dispatcher) {
        val apps = DefaultApps.all.map { app ->
            if (app.packageName == "com.instagram.android") app.copy(enabled = true) else app
        }
        val config = FakeConfigRepository(LockInConfig(messages = DefaultMessages.all, appConfigs = apps))
        val harness = harness(installed = listOf(InstalledApp("com.example", "Example")), config = config)

        harness.viewModel.refresh()
        advanceUntilIdle()

        val picker = harness.viewModel.state.value
        assertThat(picker.active.map { it.packageName }).containsExactly("com.instagram.android")
        assertThat(picker.available.map { it.packageName }).containsExactly("com.example")
        assertThat(picker.active.map { it.packageName } + picker.available.map { it.packageName })
            .doesNotContain("com.zhiliaoapp.musically")
    }

    @Test
    fun `activar una app nueva la guarda con etiqueta real y los ajustes de la intensidad elegida`() = runTest(dispatcher) {
        val harness = harness(installed = listOf(InstalledApp("com.example", "Example App")))
        harness.config.setPreset(Preset.STRICT)

        harness.viewModel.refresh()
        advanceUntilIdle()
        harness.viewModel.setAppEnabled("com.example", true)
        advanceUntilIdle()

        val saved = harness.config.current.appConfigs.single { it.packageName == "com.example" }
        assertThat(saved.label).isEqualTo("Example App")
        assertThat(saved.enabled).isTrue()
        assertThat(saved.blockMode).isEqualTo(BlockMode.WHOLE_APP)
        assertThat(saved.fallbackBlockWholeApp).isTrue()
        assertThat(saved.pauseEnabled).isTrue()
        assertThat(saved.pauseSeconds).isEqualTo(20)
        assertThat(saved.dailyBudgetMinutes).isEqualTo(30)
        assertThat(saved.messageIds).isEmpty()
        assertThat(saved.disabledSurfaces).isEmpty()
        assertThat(harness.config.current.settings.leisurePackages).doesNotContain("com.example")
    }

    @Test
    fun `activar dos veces no duplica y desactivar conserva los ajustes`() = runTest(dispatcher) {
        val harness = harness(installed = listOf(InstalledApp("com.example", "Example App")))

        harness.viewModel.refresh()
        advanceUntilIdle()
        harness.viewModel.setAppEnabled("com.example", true)
        advanceUntilIdle()
        harness.viewModel.setAppEnabled("com.example", true)
        advanceUntilIdle()
        assertThat(harness.config.current.appConfigs.count { it.packageName == "com.example" }).isEqualTo(1)

        harness.viewModel.setAppPause("com.example", false)
        harness.viewModel.setAppBudget("com.example", 30)
        harness.viewModel.setAppFallback("com.example", false)
        advanceUntilIdle()
        harness.viewModel.setAppEnabled("com.example", false)
        advanceUntilIdle()

        val apps = harness.config.current.appConfigs.filter { it.packageName == "com.example" }
        assertThat(apps).hasSize(1)
        val saved = apps.single()
        assertThat(saved.enabled).isFalse()
        assertThat(saved.pauseEnabled).isFalse()
        assertThat(saved.dailyBudgetMinutes).isEqualTo(30)
        assertThat(saved.fallbackBlockWholeApp).isFalse()
        assertThat(saved.label).isEqualTo("Example App")
        assertThat(saved.blockMode).isEqualTo(BlockMode.WHOLE_APP)
    }

    @Test
    fun `contar como ocio vale para apps nuevas y del catalogo y se puede deshacer`() = runTest(dispatcher) {
        val harness = harness(installed = listOf(InstalledApp("com.example", "Example App")))
        harness.viewModel.refresh()
        harness.viewModel.setAppEnabled("com.example", true)
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.leisure).doesNotContain("com.example")
        assertThat(harness.viewModel.state.value.leisure).contains("com.instagram.android")

        harness.viewModel.setAppLeisure("com.example", true)
        harness.viewModel.setAppLeisure("com.instagram.android", false)
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.leisure).contains("com.example")
        assertThat(harness.viewModel.state.value.leisure).doesNotContain("com.instagram.android")

        harness.viewModel.setAppLeisure("com.example", false)
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.leisure).doesNotContain("com.example")
    }

    @Test
    fun `desactivar una superficie la guarda y volver a tocarla la activa`() = runTest(dispatcher) {
        val harness = harness()
        harness.viewModel.refresh()
        advanceUntilIdle()

        harness.viewModel.toggleSurface("com.instagram.android", com.raul.lockin.core.model.rules.SurfaceType.REELS)
        advanceUntilIdle()
        val disabled = harness.config.current.appConfigs
            .first { it.packageName == "com.instagram.android" }
            .disabledSurfaces
        assertThat(disabled).containsExactly(com.raul.lockin.core.model.rules.SurfaceType.REELS)

        harness.viewModel.toggleSurface("com.instagram.android", com.raul.lockin.core.model.rules.SurfaceType.REELS)
        advanceUntilIdle()
        val restored = harness.config.current.appConfigs
            .first { it.packageName == "com.instagram.android" }
            .disabledSurfaces
        assertThat(restored).isEmpty()
    }

    @Test
    fun `una app activa que ya no esta instalada sigue disponible al apagarla y se puede volver a encender`() = runTest(dispatcher) {
        val config = FakeConfigRepository(
            LockInConfig(
                messages = DefaultMessages.all,
                appConfigs = listOf(AppConfig("com.instagram.android", "Instagram", enabled = true)),
            ),
        )
        val harness = harness(installed = listOf(InstalledApp("com.example", "Example")), config = config)
        harness.viewModel.refresh()
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.active.map { it.packageName })
            .containsExactly("com.instagram.android")

        harness.viewModel.setAppEnabled("com.instagram.android", false)
        advanceUntilIdle()
        val disabled = harness.viewModel.state.value
        assertThat(disabled.active).isEmpty()
        assertThat(disabled.available.map { it.packageName }).contains("com.instagram.android")

        harness.viewModel.setAppEnabled("com.instagram.android", true)
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.active.map { it.packageName })
            .containsExactly("com.instagram.android")
    }

    @Test
    fun `las superficies de las apps salen de las reglas`() = runTest(dispatcher) {
        val harness = harness(
            rules = mapOf("com.instagram.android" to listOf(SurfaceType.REELS, SurfaceType.STORIES)),
        )
        harness.viewModel.refresh()
        advanceUntilIdle()

        assertThat(harness.viewModel.state.value.surfaces["com.instagram.android"])
            .containsExactly(SurfaceType.REELS, SurfaceType.STORIES)
    }

    @Test
    fun `las apps pendientes muestran el aviso de cuando llegan`() = runTest(dispatcher) {
        val active = LockInConfig(
            messages = DefaultMessages.all,
            settings = AppSettings(),
            appConfigs = listOf(AppConfig("com.a", "A", enabled = true, dailyBudgetMinutes = 30)),
        )
        val desired = active.copy(
            appConfigs = listOf(AppConfig("com.a", "A", enabled = true, dailyBudgetMinutes = 60)),
        )
        val config = FakeConfigRepository(active)
        val harness = harness(installed = listOf(InstalledApp("com.a", "A")), config = config)
        config.setWanted(desired, Instant.parse("2026-11-15T09:00:00Z"))

        harness.viewModel.refresh()
        advanceUntilIdle()

        val picker = harness.viewModel.state.value
        assertThat(picker.pending).isEqualTo(PendingTiming(PendingWhen.TOMORROW, "10:00"))
        assertThat(picker.details.getValue("com.a").dailyBudgetMinutes).isEqualTo(60)

        config.clearWanted()
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.pending).isNull()
    }

    @Test
    fun `las apps del inicio mantienen el orden elegido y no pasan de seis`() = runTest(dispatcher) {
        val installed = (1..7).map { InstalledApp("com.app$it", "App $it") }
        val config = FakeConfigRepository(
            LockInConfig(messages = DefaultMessages.all, settings = AppSettings(homePackages = emptyList())),
        )
        val harness = harness(installed = installed, config = config)
        harness.viewModel.refresh()
        advanceUntilIdle()

        installed.take(6).reversed().forEach { app ->
            harness.viewModel.setHomeApp(app.packageName, true)
            advanceUntilIdle()
        }
        harness.viewModel.setHomeApp("com.app7", true)
        advanceUntilIdle()

        val expected = installed.take(6).reversed().map { it.packageName }
        assertThat(harness.viewModel.state.value.homeSelected).containsExactlyElementsIn(expected).inOrder()
        assertThat(config.current.settings.homePackages).containsExactlyElementsIn(expected).inOrder()
    }

    @Test
    fun `las apps de scroll no salen ni se pueden elegir como apps del inicio`() = runTest(dispatcher) {
        val installed = listOf(
            InstalledApp("com.zhiliaoapp.musically", "TikTok"),
            InstalledApp("com.twitter.android", "X"),
            InstalledApp("com.reddit.frontpage", "Reddit"),
            InstalledApp("com.instagram.barcelona", "Threads"),
            InstalledApp("com.example", "Example"),
        )
        val config = FakeConfigRepository(
            LockInConfig(messages = DefaultMessages.all, settings = AppSettings(homePackages = emptyList())),
        )
        val harness = harness(installed = installed, config = config)
        harness.viewModel.refresh()
        advanceUntilIdle()

        assertThat(harness.viewModel.state.value.homeApps.map { it.packageName }).containsExactly("com.example")
        harness.viewModel.setHomeApp("com.zhiliaoapp.musically", true)
        advanceUntilIdle()
        assertThat(config.current.settings.homePackages).isEmpty()
    }

    @Test
    fun `el buscador de apps del inicio ignora tildes y no cambia lo elegido`() = runTest(dispatcher) {
        val installed = listOf(
            InstalledApp("com.cafe", "Café"),
            InstalledApp("com.cafeteria", "Cafetería"),
            InstalledApp("com.otro", "Otro"),
        )
        val config = FakeConfigRepository(
            LockInConfig(
                messages = DefaultMessages.all,
                settings = AppSettings(homePackages = listOf("com.otro", "com.cafe")),
            ),
        )
        val harness = harness(installed = installed, config = config)
        harness.viewModel.refresh()
        advanceUntilIdle()

        harness.viewModel.setAppPickerQuery("CAFE")
        advanceUntilIdle()

        val state = harness.viewModel.state.value
        assertThat(state.homeApps.map { it.label }).containsExactly("Café", "Cafetería").inOrder()
        assertThat(state.homeSelected).containsExactly("com.otro", "com.cafe").inOrder()
    }

    @Test
    fun `con seis marcadas filtrar no deja marcar una septima y desmarcar una visible conserva las ocultas`() = runTest(dispatcher) {
        val installed = (1..7).map { InstalledApp("com.app$it", "App $it") }
        val marked = installed.take(6).map { it.packageName }
        val config = FakeConfigRepository(
            LockInConfig(
                messages = DefaultMessages.all,
                settings = AppSettings(homePackages = marked),
            ),
        )
        val harness = harness(installed = installed, config = config)
        harness.viewModel.refresh()
        advanceUntilIdle()

        harness.viewModel.setAppPickerQuery("App 7")
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.homeApps.map { it.packageName }).containsExactly("com.app7")
        harness.viewModel.setHomeApp("com.app7", true)
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.homeSelected).doesNotContain("com.app7")
        assertThat(config.current.settings.homePackages).containsExactlyElementsIn(marked).inOrder()

        harness.viewModel.setAppPickerQuery("App 1")
        advanceUntilIdle()
        assertThat(harness.viewModel.state.value.homeApps.map { it.packageName }).containsExactly("com.app1")
        harness.viewModel.setHomeApp("com.app1", false)
        advanceUntilIdle()
        val hidden = marked.drop(1)
        assertThat(harness.viewModel.state.value.homeSelected).containsExactlyElementsIn(hidden).inOrder()
        assertThat(config.current.settings.homePackages).containsExactlyElementsIn(hidden).inOrder()
    }

    @Test
    fun `las apps con pausa no salen en los gestos y guardarlas se rechaza`() = runTest(dispatcher) {
        val paused = AppConfig(
            packageName = "com.pausada",
            label = "Pausada",
            enabled = true,
            pauseEnabled = true,
            blockMode = BlockMode.WHOLE_APP,
        )
        val installed = listOf(
            InstalledApp("com.pausada", "Pausada"),
            InstalledApp("com.libre", "Libre"),
            InstalledApp("com.twitter.android", "X"),
        )
        val config = FakeConfigRepository(LockInConfig(messages = DefaultMessages.all, appConfigs = listOf(paused)))
        val harness = harness(installed = installed, config = config)
        harness.viewModel.refresh()
        advanceUntilIdle()

        assertThat(harness.viewModel.state.value.gestureApps.map { it.packageName }).containsExactly("com.libre")
        harness.viewModel.setSwipe(HomeSwipe.LEFT, "com.pausada")
        advanceUntilIdle()
        assertThat(config.current.settings.swipeLeft).isNull()
        harness.viewModel.setSwipe(HomeSwipe.RIGHT, "com.twitter.android")
        advanceUntilIdle()
        assertThat(config.current.settings.swipeRight).isNull()
        harness.viewModel.setSwipe(HomeSwipe.LEFT, "com.libre")
        advanceUntilIdle()
        assertThat(config.current.settings.swipeLeft).isEqualTo("com.libre")
    }

    @Test
    fun `una app a la que se le esta quitando la pausa no sale en los gestos hasta que se cumple la espera`() = runTest(dispatcher) {
        val paused = AppConfig("com.pausada", "Pausada", enabled = true, pauseEnabled = true, blockMode = BlockMode.WHOLE_APP)
        val config = FakeConfigRepository(LockInConfig(messages = DefaultMessages.all, appConfigs = listOf(paused)))
        val harness = harness(installed = listOf(InstalledApp("com.pausada", "Pausada")), config = config)
        config.setWanted(config.current.copy(appConfigs = listOf(paused.copy(pauseEnabled = false))), Instant.parse("2026-01-02T10:00:00Z"))
        harness.viewModel.refresh()
        advanceUntilIdle()

        assertThat(harness.viewModel.state.value.gestureApps).isEmpty()
    }

    @Test
    fun `elegir camara app o nada en cada lado es independiente`() = runTest(dispatcher) {
        val installed = listOf(InstalledApp("com.cafe", "Café"))
        val config = FakeConfigRepository(
            LockInConfig(messages = DefaultMessages.all, settings = AppSettings()),
        )
        val harness = harness(installed = installed, config = config)
        harness.viewModel.refresh()
        advanceUntilIdle()

        harness.viewModel.setSwipe(HomeSwipe.LEFT, HomeApps.CAMERA)
        harness.viewModel.setSwipe(HomeSwipe.RIGHT, "com.cafe")
        advanceUntilIdle()
        val state = harness.viewModel.state.value
        assertThat(state.swipeLeft).isEqualTo(HomeApps.CAMERA)
        assertThat(state.swipeRight).isEqualTo("com.cafe")
        assertThat(state.swipeApps.map { it.label }).containsExactly("Café")
        assertThat(config.current.settings.swipeLeft).isEqualTo(HomeApps.CAMERA)
        assertThat(config.current.settings.swipeRight).isEqualTo("com.cafe")

        harness.viewModel.setSwipe(HomeSwipe.LEFT, null)
        advanceUntilIdle()
        assertThat(config.current.settings.swipeLeft).isNull()
        assertThat(config.current.settings.swipeRight).isEqualTo("com.cafe")
    }

    @Test
    fun `el buscador de gestos ignora tildes y una app desinstalada no tiene etiqueta`() = runTest(dispatcher) {
        val installed = listOf(
            InstalledApp("com.cafe", "Café"),
            InstalledApp("com.otro", "Otro"),
        )
        val config = FakeConfigRepository(
            LockInConfig(
                messages = DefaultMessages.all,
                settings = AppSettings(swipeLeft = "com.missing", swipeRight = HomeApps.CAMERA),
            ),
        )
        val harness = harness(installed = installed, config = config)
        harness.viewModel.refresh()
        advanceUntilIdle()
        harness.viewModel.setAppPickerQuery("CAFE")
        advanceUntilIdle()

        val state = harness.viewModel.state.value
        assertThat(state.gestureApps.map { it.label }).containsExactly("Café")
        assertThat(state.swipeApps).isEmpty()
        assertThat(state.swipeRight).isEqualTo(HomeApps.CAMERA)
    }

    private fun harness(
        installed: List<InstalledApp> = emptyList(),
        config: FakeConfigRepository = FakeConfigRepository(),
        rules: Map<String, List<SurfaceType>> = emptyMap(),
    ): Harness {
        val installedApps = FakeInstalledAppsSource(installed)
        val viewModel = AppPickerViewModel(
            configRepository = config,
            installedAppsSource = installedApps,
            surfaceRulesSource = FakeRulesSource(rules),
            clock = FakeClock(),
        )
        return Harness(config, installedApps, viewModel)
    }

    private class FakeRulesSource(private val rules: Map<String, List<SurfaceType>>) : SurfaceRulesSource {
        override suspend fun rulesFor(packageName: String): AppSurfaceRules? = all().firstOrNull { it.packageName == packageName }

        override suspend fun all(): List<AppSurfaceRules> = rules.map { (packageName, types) ->
            AppSurfaceRules(
                packageName = packageName,
                surfaces = types.map { type -> SurfaceRule(type = type, requires = emptyList()) },
            )
        }
    }

    private data class Harness(
        val config: FakeConfigRepository,
        val installed: FakeInstalledAppsSource,
        val viewModel: AppPickerViewModel,
    )
}
