package com.raul.lockin.core.model

import com.google.common.truth.Truth.assertThat
import java.io.File
import org.junit.Test

/**
 * The pure modules must stay usable from a plain JVM test. Detekt enforces the same
 * rule statically in `detekt-pure.yml`; this test makes it visible to every
 * `./gradlew test` run.
 */
class ArchitectureTest {

    @Test
    fun `core model has no android imports`() {
        val offenders = findForbiddenImports()

        assertThat(offenders).isEmpty()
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
