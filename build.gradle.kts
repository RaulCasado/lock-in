import com.diffplug.gradle.spotless.SpotlessExtension
import io.gitlab.arturbosch.detekt.Detekt
import io.gitlab.arturbosch.detekt.extensions.DetektExtension

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.spotless) apply false
    alias(libs.plugins.kover)
    alias(libs.plugins.pitest) apply false
}

// Static analysis and formatting are configured once for every module. The
// conventions are intentionally kept in the root build instead of a build-logic
// module: with four modules it removes duplication without another build.
subprojects {
    apply(plugin = "io.gitlab.arturbosch.detekt")
    apply(plugin = "com.diffplug.spotless")

    extensions.configure<DetektExtension> {
        buildUponDefaultConfig = true
        parallel = true
        config.setFrom(rootProject.files("detekt.yml"))
        baseline = null
    }

    // core-model/core-domain are pure Kotlin. Detekt must fail the build if an
    // Android import leaks into them.
    if (name == "core-model" || name == "core-domain") {
        tasks.withType<Detekt>().configureEach {
            config.from(rootProject.files("detekt-pure.yml"))
        }
    }

    extensions.configure<SpotlessExtension> {
        kotlin {
            target("src/**/*.kt")
            ktlint(libs.versions.ktlint.get())
            trimTrailingWhitespace()
            endWithNewline()
        }
        kotlinGradle {
            target("*.gradle.kts")
            ktlint(libs.versions.ktlint.get())
            trimTrailingWhitespace()
            endWithNewline()
        }
    }
}

dependencies {
    kover(project(":app"))
    kover(project(":core-model"))
    kover(project(":core-domain"))
    kover(project(":core-data"))
    kover(project(":service-a11y"))
    kover(project(":service-monitor"))
}

kover {
    reports {
        filters {
            excludes {
                // The aggregate report uses the same boundary as :app: Compose UI
                // and generated Hilt code are covered by instrumented tests or are
                // generated, so they are not part of the line gate.
                classes(
                    "com.raul.lockin.MainActivity",
                    "com.raul.lockin.LockInApplication",
                    "com.raul.lockin.data.AndroidClock",
                    "com.raul.lockin.ui.*Kt*",
                    "com.raul.lockin.ui.MainTab",
                    "com.raul.lockin.*_Factory",
                    "com.raul.lockin.*HiltModules*",
                    "com.raul.lockin.*LazyMapKey",
                    "com.raul.lockin.Hilt_*",
                    "com.raul.lockin.ComposableSingletons*",
                )
                packages(
                    "com.raul.lockin.di",
                    "com.raul.lockin.ui.onboarding",
                    "dagger.hilt.internal.aggregatedroot.codegen",
                    "hilt_aggregated_deps",
                )
            }
        }
        verify {
            rule("Global line coverage") {
                minBound(75)
            }
        }
    }
}
