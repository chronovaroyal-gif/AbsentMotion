import com.android.build.gradle.LibraryExtension

buildscript {
    dependencies { classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21") }
}

plugins {
    id("com.android.application") apply false
    id("com.android.library") apply false
    id("org.jetbrains.kotlin.plugin.compose") apply false
}

// Replace the upstream animation editor's visible bouncing-ball/wordmark brand
// with NexCut branding, while keeping its engine and editor implementation intact.
project(":presentation") {
    plugins.withId("com.android.library") {
        extensions.configure<LibraryExtension>("android") {
            sourceSets.getByName("main").kotlin.apply {
                directories += rootProject.file("kinetiframe-app-resources/src/main/java").absolutePath
                // Exclude only the upstream file; keep the NexCut replacement in the overlay directory.
                exclude { element ->
                    element.file.absolutePath.replace('\\\\', '/').endsWith(
                        "/third_party/KinetiFrame/modules/presentation/src/main/java/com/donnclab/kinetiframe/presentation/common/BrandMark.kt"
                    )
                }
            }
        }
    }
}
