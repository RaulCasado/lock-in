package com.raul.lockin.core.domain

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.config.DefaultApps
import com.raul.lockin.core.model.config.LeisureApps
import java.io.File
import org.junit.Test

class ArchitectureTest {

    @Test
    fun `core domain has no android imports`() {
        val offenders = findForbiddenImports()

        assertThat(offenders).isEmpty()
    }

    @Test
    fun `production code reads time only through the injected clock`() {
        val wallClock = Regex(
            """\b(?:LocalTime|LocalDate|LocalDateTime|ZonedDateTime|OffsetDateTime|Instant)\.now\s*\(""" +
                """|\bSystem\.currentTimeMillis\s*\(|\bZoneId\.systemDefault\b|\bTimeZone\.getDefault\s*\(""",
        )
        val allowed = setOf("AndroidClock.kt")

        val offenders = productionLines(allowed) { wallClock.containsMatchIn(it) }
            .map {
                "$it -> wall clock read; bug 7c87e8e ignored the injected Clock so grayscale and reminders " +
                    "followed the device clock; use the injected Clock (clock.now(), clock.localTime(), clock.today())"
            }

        assertThat(offenders).isEmpty()
    }

    @Test
    fun `only AccessibilityControl reads the accessibility settings list`() {
        val allowed = setOf("AccessibilityControl.kt")

        val offenders = productionLines(allowed) {
            "ENABLED_ACCESSIBILITY_SERVICES" in it || "enabled_accessibility_services" in it
        }.map {
            "$it -> accessibility settings list read outside AccessibilityControl; the HyperOS bug kept a killed " +
                "service listed so protection looked active while nothing paused; use AccessibilityProbe.state()"
        }

        assertThat(offenders).isEmpty()
    }

    @Test
    fun `production code has no app specific catalogue names`() {
        val allowed = setOf("DefaultApps.kt", "AppCatalog.kt")
        val packages = buildSet<String> {
            addAll(DefaultApps.all.map { it.packageName })
            addAll(LeisureApps.defaultPackages)
        }
        // Single-letter labels like "X" would match unrelated code, so only watch longer labels.
        val labels = (DefaultApps.all.map { it.label } + packages.mapNotNull { LeisureApps.labelFor(it) })
            .filter { it.length > 1 }
            .toSet()
        val quotedLabels = labels.map { "\"$it\"" }

        assertThat(packages).isNotEmpty()
        assertThat(labels).isNotEmpty()

        val offenders = productionLines(allowed) { line ->
            packages.any { it in line } || quotedLabels.any { it in line }
        }.map {
            "$it -> app-specific name outside the catalogue; bug 80a93e0 showed fixes must work for every app, " +
                "so keep app-specific logic generic"
        }

        assertThat(offenders).isEmpty()
    }

    private fun productionLines(allowedFiles: Set<String>, matches: (String) -> Boolean): List<String> {
        val modules = Sources.root.listFiles().orEmpty().filter { File(it, "src/main/kotlin").isDirectory }
        // Guards against scanning nothing and passing vacuously.
        assertThat(modules.map { it.name }).containsAtLeast("app", "service-monitor", "core-platform", "service-a11y")
        return Sources.mainKotlin
            .filter { it.file.name !in allowedFiles }
            .flatMap { source ->
                source.codeLines.mapIndexedNotNull { index, line ->
                    if (matches(line)) "${source.relativePath}:${index + 1}: ${line.trim()}" else null
                }
            }
    }

    private fun findForbiddenImports(): List<String> {
        val sourceRoot = File("src/main/kotlin")
        assertThat(sourceRoot.isDirectory).isTrue()

        return sourceRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { file ->
                file.readLines()
                    .withIndex()
                    .filter { (_, line) ->
                        val trimmed = line.trimStart()
                        trimmed.startsWith("import android.") ||
                            trimmed.startsWith("import androidx.")
                    }
                    .map { (lineNumber, line) -> "${file.path}:${lineNumber + 1}: $line" }
                    .asSequence()
            }
            .toList()
    }
}
