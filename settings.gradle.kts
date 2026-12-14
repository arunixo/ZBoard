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

rootProject.name = "ZenithBoard"

// Pure Kotlin building blocks sit in :core; every other module depends on it and never on
// another feature module sideways (see docs/architecture.md for the full dependency graph).
include(":core")
include(":settings")
include(":engine")
include(":voice")
include(":ui")
include(":packs")
include(":app")
