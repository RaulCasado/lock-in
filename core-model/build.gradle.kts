import info.solidsoft.gradle.pitest.PitestTask

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kover)
    alias(libs.plugins.pitest)
}

kotlin {
    jvmToolchain(17)
}

pitest {
    targetClasses.set(listOf("com.raul.lockin.core.model.*"))
    targetTests.set(listOf("com.raul.lockin.core.model.*"))
    threads.set(2)
    jvmArgs.set(listOf("-Xmx1g"))
    outputFormats.set(listOf("XML", "HTML"))
    timestampedReports.set(false)
    excludedMethods.set(listOf("toString", "hashCode", "equals", "copy*", "component*"))
    avoidCallsTo.set(listOf("kotlin.jvm.internal.Intrinsics"))
    mutationThreshold.set(64)
}

tasks.named<PitestTask>("pitest") {
    setIgnoreExitValue(true)
    doLast {
        val exit = executionResult.orNull?.exitValue ?: 0
        if (exit != 0) {
            throw GradleException(
                "Mutation score below threshold (PIT exit $exit). Informe: core-model/build/reports/pitest/index.html",
            )
        }
    }
}

dependencies {
    testImplementation(libs.junit4)
    testImplementation(libs.truth)
}
