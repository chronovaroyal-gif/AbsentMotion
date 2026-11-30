import org.gradle.api.tasks.Copy

buildscript {
    dependencies { classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21") }
}

plugins {
    id("com.android.application") apply false
    id("com.android.library") apply false
    id("org.jetbrains.kotlin.plugin.compose") apply false
}

// Replace the upstream animated bouncing-ball mark in the checked-out KinetiFrame
// source before its presentation module compiles. This avoids duplicate FQCNs and
// keeps the animation engine and editor implementation intact.
val replaceKinetiFrameBrandMark by tasks.registering(Copy::class) {
    from(layout.projectDirectory.file(
        "kinetiframe-app-resources/src/main/java/com/donnclab/kinetiframe/presentation/common/BrandMark.kt"
    ))
    into(layout.projectDirectory.dir(
        "third_party/KinetiFrame/modules/presentation/src/main/java/com/donnclab/kinetiframe/presentation/common"
    ))
    rename { "BrandMark.kt" }
}

project(":presentation") {
    tasks.configureEach {
        if (name.startsWith("compile") && name.endsWith("Kotlin")) {
            dependsOn(rootProject.tasks.named("replaceKinetiFrameBrandMark"))
        }
    }
}
