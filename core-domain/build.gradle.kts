import info.solidsoft.gradle.pitest.PitestTask
import kotlinx.kover.gradle.plugin.dsl.CoverageUnit

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kover)
    alias(libs.plugins.pitest)
}

kotlin {
    jvmToolchain(17)
}

kover {
    reports {
        verify {
            rule("Domain line coverage") {
                minBound(90, CoverageUnit.LINE)
            }
            rule("Domain branch coverage") {
                minBound(85, CoverageUnit.BRANCH)
            }
        }
    }
}

pitest {
    targetClasses.set(listOf("com.raul.lockin.core.domain.*"))
    targetTests.set(listOf("com.raul.lockin.core.domain.*"))
    threads.set(2)
    jvmArgs.set(listOf("-Xmx1g"))
    outputFormats.set(listOf("XML", "HTML"))
    timestampedReports.set(false)
    excludedMethods.set(listOf("toString", "hashCode", "equals", "copy*", "component*"))
    avoidCallsTo.set(listOf("kotlin.jvm.internal.Intrinsics"))
    mutationThreshold.set(93)
}

tasks.named<PitestTask>("pitest") {
    setIgnoreExitValue(true)
    doLast {
        val exit = executionResult.orNull?.exitValue ?: 0
        if (exit != 0) {
            throw GradleException(
                "Mutation score below threshold (PIT exit $exit). Informe: core-domain/build/reports/pitest/index.html",
            )
        }
    }
}

tasks.named("test") {
    inputs.files(
        rootProject.fileTree(rootDir) {
            include("*/src/main/kotlin/**", "*/src/test/kotlin/**", "*/src/androidTest/kotlin/**", "*/src/main/res/layout/**", "detekt.yml")
        },
    ).withPathSensitivity(PathSensitivity.RELATIVE)
}

dependencies {
    implementation(project(":core-model"))
    testImplementation(libs.junit4)
    testImplementation(libs.truth)
}
