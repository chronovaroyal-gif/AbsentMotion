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
rootProject.name = "NexCut"
include(":app")
project(":app").projectDir = file("android")

// KinetiFrame production modules are embedded in this one Android application.
// Its separate :app module is intentionally not included.
val animationModules = listOf(
    "core", "engine", "data", "media", "actors", "studio", "presentation", "designsystem",
)
animationModules.forEach { module ->
    include(":$module")
    project(":$module").projectDir = file("third_party/KinetiFrame/modules/$module")
}
