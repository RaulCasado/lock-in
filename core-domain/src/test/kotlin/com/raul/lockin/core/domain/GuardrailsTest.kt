package com.raul.lockin.core.domain

import com.google.common.truth.Truth.assertThat
import java.io.File
import org.junit.Test

class GuardrailsTest {

    private val allowedTimers = listOf(
        "core-data/src/main/kotlin/com/raul/lockin/core/data/datastore/ConfigDataStore.kt:WANTED_POLL_MS",
        "app/src/main/kotlin/com/raul/lockin/ui/protection/ProtectionViewModel.kt:BIND_CHECK_MS",
        "app/src/main/kotlin/com/raul/lockin/ui/today/TodayViewModel.kt:MIN_MIDNIGHT_WAIT_MS",
        "app/src/main/kotlin/com/raul/lockin/ui/today/TodayViewModel.kt:SECOND_MS",
        "app/src/main/kotlin/com/raul/lockin/ui/home/HomeViewModel.kt:SEARCH_OPEN_DELAY_MS",
        "core-platform/src/main/kotlin/com/raul/lockin/core/platform/protection/AccessibilityControl.kt:TOGGLE_GAP_MS",
        "service-a11y/src/main/kotlin/com/raul/lockin/a11y/pause/PauseCoordinator.kt:SURFACE_HYSTERESIS_MS",
        "service-a11y/src/main/kotlin/com/raul/lockin/a11y/pause/PauseCoordinator.kt:SCROLL_CHECK_MS",
        "service-a11y/src/main/kotlin/com/raul/lockin/a11y/pause/PauseCoordinator.kt:PIP_POLL_MS",
        "service-a11y/src/main/kotlin/com/raul/lockin/a11y/pause/ChosenSessions.kt:MILLIS_PER_MINUTE",
        "service-a11y/src/main/kotlin/com/raul/lockin/a11y/screen/PauseCountdown.kt:TICK_MS",
        "service-a11y/src/main/kotlin/com/raul/lockin/a11y/router/EventRouter.kt:CONTENT_THROTTLE_MS",
        "service-a11y/src/main/kotlin/com/raul/lockin/a11y/router/EventRouter.kt:CONTENT_DEBOUNCE_MS",
        "service-a11y/src/main/kotlin/com/raul/lockin/a11y/overlay/OverlayController.kt:TICK_MS",
        "service-a11y/src/main/kotlin/com/raul/lockin/a11y/overlay/ActivityPausePresenter.kt:LAUNCH_TIMEOUT_MS",
        "service-a11y/src/main/kotlin/com/raul/lockin/a11y/overlay/ActivityPausePresenter.kt:HIDE_GRACE_MS",
        "service-monitor/src/main/kotlin/com/raul/lockin/monitor/MonitorService.kt:STATUS_INTERVAL_MS",
    )

    private val allowedSuppressions = mapOf(
        "core-data/src/main/kotlin/com/raul/lockin/core/data/importer/UsageEventImporter.kt" to setOf("@Suppress(\"LongParameterList\")"),
        "core-data/src/test/kotlin/com/raul/lockin/core/data/importer/UsageEventImporterTest.kt" to
            setOf("@Suppress(\"TooManyFunctions\")"),
    )

    private val commentCaps = mapOf(
        "app" to 18,
        "core-data" to 16,
        "core-designsystem" to 0,
        "core-domain" to 4,
        "core-model" to 24,
        "core-platform" to 10,
        "service-a11y" to 71,
        "service-monitor" to 24,
    )

    @Test
    fun `timers only use named constants from the allowed list`() {
        val call = Regex("""\b(?:delay|postDelayed|postAtTime|Thread\.sleep)\s*\(""")
        val seen = mutableSetOf<String>()
        val offenders = Sources.mainKotlin.flatMap { source ->
            source.codeLines.mapIndexedNotNull { index, line ->
                val match = call.find(line) ?: return@mapIndexedNotNull null
                val tail = line.substring(match.range.last + 1)
                val entry = allowedTimers.firstOrNull {
                    it.substringBeforeLast(':') == source.relativePath &&
                        Regex("\\b${it.substringAfterLast(':')}\\b").containsMatchIn(tail)
                }
                if (entry != null) seen += entry
                if (entry != null) {
                    null
                } else {
                    "${source.relativePath}:${index + 1}: timer uses no allowed named constant; " +
                        "untracked waits caused the ADR-007 hide() race, so use a cancelable Job or an allowlisted constant"
                }
            }
        } + allowedTimers.filterNot { it in seen }.map {
            "${it.substringBeforeLast(':')}:1: allowed timer ${it.substringAfterLast(':')} is gone, so remove the " +
                "stale entry from the timer allowlist"
        }
        assertThat(offenders).isEmpty()
    }

    @Test
    fun `suppressions only shrink`() {
        val suppression = Regex("""@(?:file:)?Suppress\s*\([^)]*\)""")
        val remaining = allowedSuppressions.mapValues { it.value.toMutableSet() }.toMutableMap()
        val offenders = Sources.kotlinForSuppressions.flatMap { source ->
            source.codeLines.withIndex()
                .filter { (_, line) -> line.trimStart().startsWith("@") }
                .flatMap { (index, line) ->
                    suppression.findAll(line).mapNotNull { match ->
                        val annotation = match.value.replace(Regex("\\s+"), " ").trim()
                        if (remaining[source.relativePath]?.remove(annotation) == true) return@mapNotNull null
                        "${source.relativePath}:${index + 1}: new $annotation hides a static check; earlier " +
                            "suppressions hid detekt findings, so fix the cause or remove it"
                    }
                }
        } + remaining.flatMap { (path, list) ->
            list.map { "$path:1: allowed $it is no longer present, so remove it from the suppression allowlist" }
        }
        assertThat(offenders).isEmpty()
    }

    @Test
    fun `comments in main stay within per module caps and name rules not dates`() {
        val comment = Regex("""^\s*(//|/\*|\*)""")
        val forbidden = Regex("""\b20\d{2}-\d{2}-\d{2}\b|\b(?:Etapa|etapa|dossier|Dossier|ticket|Ticket)\b""")
        val byModule = Sources.mainKotlin.groupBy { it.relativePath.substringBefore('/') }
        assertThat(byModule.keys).containsAtLeastElementsIn(commentCaps.keys)
        val offenders = byModule.flatMap { (module, sources) ->
            val lines = sources.flatMap { source ->
                source.rawLines.mapIndexedNotNull { index, line ->
                    if (comment.containsMatchIn(line)) Triple(source.relativePath, index + 1, line) else null
                }
            }
            val named = lines.filter { forbidden.containsMatchIn(it.third) }.map { (path, line, _) ->
                "$path:$line: comment names a date or stage; dated notes expire and lie, so state the Android oddity"
            }
            val cap = commentCaps[module]
            val over = if (cap != null && lines.size > cap) {
                listOf("${lines.last().first}:${lines.last().second}: $module has ${lines.size} comments over cap $cap; delete one")
            } else {
                emptyList()
            }
            named + over
        }
        assertThat(offenders).isEmpty()
    }

    @Test
    fun `screens use theme tokens and string resources`() {
        val raw = Regex("""\bColor\s*\(\s*0x|\bColor\s*\.\s*(?:White|Black)\b|\b0xFF[0-9A-Fa-f]{6}\b|\.sp\b|\bCOMPLEX_UNIT_SP\b""")
        val text = Regex(
            "(?:\\bText\\s*\\(\\s*(?:text\\s*=\\s*)?|(?:\\.|\\b)text\\s*=\\s*)\"((?:[^\"\\\\]|\\\\.)*)\"",
        )
        val numeric = Regex("""^\$\{[^}]+\}$""")
        val xmlRaw = Regex("""#[0-9A-Fa-f]{6,8}\b|\b\d+sp\b""")
        val xmlText = Regex("android:text\\s*=\\s*\"([^\"]*)\"")
        val screens = listOf(
            "app/src/main/kotlin/com/raul/lockin/ui",
            "service-a11y/src/main/kotlin/com/raul/lockin/a11y/screen",
            "service-a11y/src/main/kotlin/com/raul/lockin/a11y/overlay",
        ).flatMap(Sources::kotlinUnder)
        val offenders = screens.flatMap { source ->
            source.codeLines.mapIndexedNotNull { index, line ->
                when {
                    raw.containsMatchIn(line) -> screenOffender(source.relativePath, index + 1, "raw color or sp")

                    else -> text.findAll(line).mapNotNull { match ->
                        val literal = match.groupValues[1]
                        val allowed = literal.isEmpty() || literal.matches(Regex("""\d+""")) || numeric.matches(literal)
                        if (allowed) null else screenOffender(source.relativePath, index + 1, "fixed text \"$literal\"")
                    }.firstOrNull()
                }
            }
        }
        val layouts = Sources.root.listFiles().orEmpty()
            .map { File(it, "src/main/res/layout") }.filter { it.isDirectory }
            .flatMap { it.listFiles().orEmpty().filter { file -> file.isFile && file.extension == "xml" } }
        val layoutOffenders = layouts.flatMap { file ->
            val relative = Sources.relativePath(file)
            file.readLines().mapIndexedNotNull { index, line ->
                when {
                    line.trimStart().startsWith("<!--") -> null

                    xmlRaw.containsMatchIn(line) -> screenOffender(relative, index + 1, "hex color or sp in layout")

                    else -> xmlText.find(line)?.groupValues?.get(1)?.takeIf {
                        it.isNotBlank() && !it.startsWith("@") && !it.matches(Regex("""\d+"""))
                    }?.let { screenOffender(relative, index + 1, "fixed android:text=\"$it\"") }
                }
            }
        }
        assertThat(offenders + layoutOffenders).isEmpty()
    }

    @Test
    fun `detekt only exempts boundary catches and underscore swallows`() {
        val config = File(Sources.root, "detekt.yml").readText()
        val generic = Regex("""TooGenericExceptionCaught:[\s\S]*?(?=\n\S|\z)""").find(config)?.value.orEmpty()
        val swallowed = Regex("""SwallowedException:[\s\S]*?(?=\n\S|\z)""").find(config)?.value.orEmpty()
        val offenders = buildList {
            if ("allowedExceptionNameRegex: 'boundary'" !in generic) {
                add("detekt.yml:1: TooGenericExceptionCaught must set allowedExceptionNameRegex boundary; bugs a91d534/f0115d6 hid catches")
            }
            if ("allowedExceptionNameRegex: '_'" !in swallowed) {
                add("detekt.yml:1: SwallowedException must use allowedExceptionNameRegex _; bugs a91d534/f0115d6 hid swallowed failures")
            }
        }
        assertThat(offenders).isEmpty()
    }

    private fun screenOffender(path: String, line: Int, what: String): String =
        "$path:$line: $what on a screen; bugs 4a745ec and 5a669bd hardcoded values, so use theme tokens and stringResource"
}
