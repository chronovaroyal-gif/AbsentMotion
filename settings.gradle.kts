pluginManagement {
    repositories {
        google()
        maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2/") }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}
rootProject.name = "NexCut"
include(":app")
project(":app").projectDir = file("android")
include(":kinetiframeHost")
project(":kinetiframeHost").projectDir = file("kinetiframe-app-resources")
include(":motionforgeHost")
project(":motionforgeHost").projectDir = file("motionforge-app-resources")

// KinetiFrame production modules are embedded in this one Android application.
// Its separate :app module is intentionally not included.
val animationModules = listOf(
    "core", "engine", "data", "media", "actors", "studio", "presentation", "designsystem",
)
animationModules.forEach { module ->
    include(":$module")
    project(":$module").projectDir = file("third_party/KinetiFrame/modules/$module")
}

// CapCraft is embedded as a library module; its Kotlin UI and Rust engine run inside NexCut.
include(":capcraftHost")
project(":capcraftHost").projectDir = file("capcraft-host")

// Dedicated NexCut Audio feature built from the pinned Resound sources.
include(":resoundHost")
project(":resoundHost").projectDir = file("resound-host")
