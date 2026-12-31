pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "LockIn"

include(":app")
include(":core-model")
include(":core-domain")
include(":core-data")
include(":core-platform")
include(":service-a11y")
include(":service-monitor")
include(":core-designsystem")
