

plugins {
    id("kinetiframe.android.library")
    id("kinetiframe.android.compose")
}

android {
    namespace = "io.github.rustys90.motionforge"
    defaultConfig {
        minSdk = 29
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
