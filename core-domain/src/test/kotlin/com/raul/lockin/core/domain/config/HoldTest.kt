package com.raul.lockin.core.domain.config

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.config.AppConfig
import com.raul.lockin.core.model.config.AppSettings
import com.raul.lockin.core.model.config.Preset
import com.raul.lockin.core.model.config.ScrollClosure
import com.raul.lockin.core.model.config.Strictness
import com.raul.lockin.core.model.config.ThemeMode
import com.raul.lockin.core.model.messages.MessageTone
import com.raul.lockin.core.model.rules.SurfaceType
import java.time.LocalDate
import org.junit.Test

class HoldTest {

    private val today = LocalDate.of(2026, 12, 27)

    @Test
    fun `bajar la intensidad espera y subirla vale ya`() {
        val from = AppSettings(preset = Preset.STRICT, strictness = Strictness.STRICT)

        assertThat(hold(from, from.copy(preset = Preset.BALANCED), today).preset).isEqualTo(Preset.STRICT)
        assertThat(hold(from.copy(preset = Preset.SOFT), from, today).preset).isEqualTo(Preset.STRICT)
        assertThat(hold(from, from.copy(preset = Preset.BALANCED), today).strictness).isEqualTo(Strictness.STRICT)
    }

    @Test
    fun `bajar la dureza espera y subirla vale ya`() {
        val from = AppSettings(strictness = Strictness.STRICT)

        assertThat(hold(from, from.copy(strictness = Strictness.SOFT), today).strictness)
            .isEqualTo(Strictness.STRICT)
        assertThat(hold(from.copy(strictness = Strictness.SOFT), from, today).strictness)
            .isEqualTo(Strictness.STRICT)
    }

    @Test
    fun `una pausa mas corta espera y una mas larga vale ya`() {
        val from = AppConfig("com.a", "A", pauseSeconds = 20)

        assertThat(hold(listOf(from), listOf(from.copy(pauseSeconds = 10))).single().pauseSeconds).isEqualTo(20)
        assertThat(hold(listOf(from.copy(pauseSeconds = 10)), listOf(from)).single().pauseSeconds).isEqualTo(20)
    }

    @Test
    fun `apagar una app espera y encenderla vale ya`() {
        val on = AppConfig("com.a", "A", enabled = true)
        val off = on.copy(enabled = false)

        assertThat(hold(listOf(on), listOf(off)).single().enabled).isTrue()
        assertThat(hold(listOf(off), listOf(on)).single().enabled).isTrue()
    }

    @Test
    fun `apagar la pausa espera y encenderla vale ya`() {
        val on = AppConfig("com.a", "A", pauseEnabled = true)
        val off = on.copy(pauseEnabled = false)

        assertThat(hold(listOf(on), listOf(off)).single().pauseEnabled).isTrue()
        assertThat(hold(listOf(off), listOf(on)).single().pauseEnabled).isTrue()
    }

    @Test
    fun `dejar de bloquear la app entera espera y volver a bloquearla vale ya`() {
        val on = AppConfig("com.a", "A", fallbackBlockWholeApp = true)
        val off = on.copy(fallbackBlockWholeApp = false)

        assertThat(hold(listOf(on), listOf(off)).single().fallbackBlockWholeApp).isTrue()
        assertThat(hold(listOf(off), listOf(on)).single().fallbackBlockWholeApp).isTrue()
    }

    @Test
    fun `subir o quitar el limite diario espera y bajarlo o ponerlo vale ya`() {
        val from = AppConfig("com.a", "A", dailyBudgetMinutes = 30)

        assertThat(hold(listOf(from), listOf(from.copy(dailyBudgetMinutes = 60))).single().dailyBudgetMinutes)
            .isEqualTo(30)
        assertThat(hold(listOf(from), listOf(from.copy(dailyBudgetMinutes = null))).single().dailyBudgetMinutes)
            .isEqualTo(30)
        assertThat(hold(listOf(from), listOf(from.copy(dailyBudgetMinutes = 15))).single().dailyBudgetMinutes)
            .isEqualTo(15)
        assertThat(
            hold(listOf(from.copy(dailyBudgetMinutes = null)), listOf(from)).single().dailyBudgetMinutes,
        ).isEqualTo(30)
    }

    @Test
    fun `subir o quitar el limite de ocio espera y bajarlo o ponerlo vale ya`() {
        val from = AppSettings(leisureBudgetMinutes = 180)

        assertThat(hold(from, from.copy(leisureBudgetMinutes = 240), today).leisureBudgetMinutes).isEqualTo(180)
        assertThat(hold(from, from.copy(leisureBudgetMinutes = null), today).leisureBudgetMinutes).isEqualTo(180)
        assertThat(hold(from, from.copy(leisureBudgetMinutes = 120), today).leisureBudgetMinutes).isEqualTo(120)
        assertThat(hold(from.copy(leisureBudgetMinutes = null), from, today).leisureBudgetMinutes).isEqualTo(180)
    }

    @Test
    fun `una parte nueva en disabledSurfaces espera y volver a bloquearla vale ya`() {
        val plain = AppConfig("com.instagram.android", "Instagram")
        val reelsDisabled = plain.copy(disabledSurfaces = listOf(SurfaceType.REELS))

        assertThat(hold(listOf(plain), listOf(reelsDisabled)).single().disabledSurfaces).isEmpty()
        assertThat(hold(listOf(reelsDisabled), listOf(plain)).single().disabledSurfaces).isEmpty()
        val mixed = hold(listOf(reelsDisabled), listOf(plain.copy(disabledSurfaces = listOf(SurfaceType.STORIES))))
        assertThat(mixed.single().disabledSurfaces).isEmpty()
    }

    @Test
    fun `quitar una app del ocio espera y anadirla vale ya`() {
        val from = AppSettings(leisurePackages = listOf("com.a", "com.b"))
        val removed = from.withLeisure("com.a", counts = false, today = today)

        val held = hold(from, removed, today)
        assertThat(held.leisurePackagesOn(today)).containsExactly("com.a", "com.b")

        val added = from.withLeisure("com.c", counts = true, today = today)
        val applied = hold(from, added, today)
        assertThat(applied.leisurePackagesOn(today)).containsExactly("com.a", "com.b", "com.c")
    }

    @Test
    fun `quitar una app de la lista espera y una app nueva entra tal cual`() {
        val a = AppConfig("com.a", "A")
        val b = AppConfig("com.b", "B")
        val removed = hold(listOf(a, b), listOf(a))
        assertThat(removed.map { it.packageName }).containsExactly("com.a", "com.b")

        val fresh = AppConfig("com.c", "C", enabled = false, pauseEnabled = false, dailyBudgetMinutes = null)
        val added = hold(listOf(a), listOf(a, fresh))
        assertThat(added.single { it.packageName == "com.c" }).isEqualTo(fresh)
    }

    @Test
    fun `un cambio mixto sostiene lo que afloja y aplica lo que endurece`() {
        val app = AppConfig("com.a", "A", pauseSeconds = 20, dailyBudgetMinutes = 30)
        val from = AppSettings(preset = Preset.STRICT, strictness = Strictness.STRICT)
        val toApp = app.copy(
            pauseSeconds = 10,
            dailyBudgetMinutes = 15,
            disabledSurfaces = listOf(SurfaceType.REELS),
        )
        val to = from.copy(preset = Preset.SOFT, strictness = Strictness.STRICT, themeMode = ThemeMode.DARK)

        val held = hold(from, to, today)
        val heldApps = hold(listOf(app), listOf(toApp))

        assertThat(held.preset).isEqualTo(Preset.STRICT)
        assertThat(held.themeMode).isEqualTo(ThemeMode.DARK)
        assertThat(heldApps.single().pauseSeconds).isEqualTo(20)
        assertThat(heldApps.single().dailyBudgetMinutes).isEqualTo(15)
        assertThat(heldApps.single().disabledSurfaces).isEmpty()
    }

    @Test
    fun `apagar el cierre del scroll espera y encenderlo vale ya`() {
        val on = AppSettings(scroll = ScrollClosure(enabled = true))
        val off = on.copy(scroll = on.scroll.copy(enabled = false))

        assertThat(hold(on, off, today).scroll.enabled).isTrue()
        assertThat(hold(off, on, today).scroll.enabled).isTrue()
        assertThat(hold(off, off.copy(scroll = ScrollClosure(enabled = false, minutes = 20)), today).scroll)
            .isEqualTo(ScrollClosure(enabled = false, minutes = 20))
    }

    @Test
    fun `mas minutos menos cierre mas veces u otro horario aflojan y esperan`() {
        val from = AppSettings(
            scroll = ScrollClosure(enabled = true, minutes = 10, closedMinutes = 60, timesPerDay = 3, opensHour = 9, closesHour = 21),
        )
        val looser = from.copy(
            scroll = ScrollClosure(enabled = true, minutes = 20, closedMinutes = 30, timesPerDay = null, opensHour = 8, closesHour = 22),
        )
        val held = hold(from, looser, today).scroll

        assertThat(held).isEqualTo(from.scroll)
        val looserEach = listOf(
            from.scroll.copy(minutes = 20),
            from.scroll.copy(closedMinutes = 30),
            from.scroll.copy(timesPerDay = 5),
            from.scroll.copy(timesPerDay = null),
            from.scroll.copy(opensHour = 8),
            from.scroll.copy(closesHour = 22),
        )
        looserEach.forEach { next ->
            assertThat(hold(from, from.copy(scroll = next), today).scroll).isEqualTo(from.scroll)
        }
    }

    @Test
    fun `menos minutos mas cierre menos veces y horario mas estrecho valen ya`() {
        val from = AppSettings(
            scroll = ScrollClosure(enabled = true, minutes = 10, closedMinutes = 60, timesPerDay = 3, opensHour = 9, closesHour = 21),
        )
        val tighter = listOf(
            from.scroll.copy(minutes = 5),
            from.scroll.copy(closedMinutes = 120),
            from.scroll.copy(timesPerDay = 1),
            from.scroll.copy(opensHour = 10),
            from.scroll.copy(closesHour = 20),
            from.scroll.copy(opensHour = 10, closesHour = 20),
        )
        tighter.forEach { next ->
            assertThat(hold(from, from.copy(scroll = next), today).scroll).isEqualTo(next)
        }
        val unlimited = from.copy(scroll = from.scroll.copy(timesPerDay = null))
        val capped = unlimited.copy(scroll = unlimited.scroll.copy(timesPerDay = 2))
        assertThat(hold(unlimited, capped, today).scroll.timesPerDay).isEqualTo(2)
    }

    @Test
    fun `dos horarios que no se tocan mantienen el anterior hasta que venza`() {
        val from = AppSettings(scroll = ScrollClosure(enabled = true, opensHour = 9, closesHour = 12))
        val moved = from.copy(scroll = from.scroll.copy(opensHour = 14, closesHour = 18))

        assertThat(hold(from, moved, today).scroll.opensHour).isEqualTo(9)
        assertThat(hold(from, moved, today).scroll.closesHour).isEqualTo(12)
        val overlaps = from.copy(scroll = from.scroll.copy(opensHour = 11, closesHour = 18))
        assertThat(hold(from, overlaps, today).scroll.opensHour).isEqualTo(11)
        assertThat(hold(from, overlaps, today).scroll.closesHour).isEqualTo(12)
    }

    @Test
    fun `lo que no cuenta vale ya aunque haya algo que afloja`() {
        val from = AppSettings(
            preset = Preset.STRICT,
            themeMode = ThemeMode.LIGHT,
            messageTone = MessageTone.NEUTRAL,
            notificationsEnabled = true,
        )
        val to = from.copy(
            preset = Preset.SOFT,
            themeMode = ThemeMode.DARK,
            messageTone = MessageTone.HARD,
            notificationsEnabled = false,
        )
        val app = AppConfig("com.a", "A", pauseSeconds = 20)
        val toApp = app.copy(pauseSeconds = 10, label = "Nueva", messageIds = listOf("m1"))

        val held = hold(from, to, today)
        val heldApps = hold(listOf(app), listOf(toApp))

        assertThat(held.preset).isEqualTo(Preset.STRICT)
        assertThat(held.themeMode).isEqualTo(ThemeMode.DARK)
        assertThat(held.messageTone).isEqualTo(MessageTone.HARD)
        assertThat(held.notificationsEnabled).isFalse()
        assertThat(heldApps.single().pauseSeconds).isEqualTo(20)
        assertThat(heldApps.single().label).isEqualTo("Nueva")
        assertThat(heldApps.single().messageIds).containsExactly("m1")
    }
}
