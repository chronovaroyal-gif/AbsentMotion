// MotionForge source pinned to 5cc08c8c6df0d4c3d288874cee7ca4486a496e2c.
plugins {
    id("kinetiframe.android.library")
    id("kinetiframe.android.compose")
}

android {
    namespace = "io.github.rustys90.motionforge"
    defaultConfig {
        minSdk = 29
    }
    sourceSets {
        getByName("main") {
            kotlin.directories += "../third_party/MotionForge/app/src/main/java"
            kotlin.directories += "src/main/java"
            kotlin.exclude("io/github/rustys90/motionforge/model/Models.kt")
            kotlin.exclude("io/github/rustys90/motionforge/state/EditorState.kt")
            kotlin.exclude("io/github/rustys90/motionforge/ui/EditorScreen.kt")
            kotlin.exclude("io/github/rustys90/motionforge/ui/Dialogs.kt")
            kotlin.exclude("io/github/rustys90/motionforge/ui/Panels.kt")
            kotlin.exclude("io/github/rustys90/motionforge/ui/Timeline.kt")
        }
    }
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material.icons.core)
    implementation("androidx.compose.foundation:foundation")
    implementation(libs.kotlinx.coroutines.android)
}
