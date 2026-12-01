plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.typezero.resound"
    compileSdk = 37

    defaultConfig {
        minSdk = 26
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    buildConfigField("String", "UPDATE_MANIFEST_URL", "\"https://raw.githubusercontent.com/MikereDD/Resound/main/releases/update.json\"")
    buildConfigField("String", "UPDATE_DEV_MANIFEST_URL", "\"https://raw.githubusercontent.com/MikereDD/Resound/main/releases/development/release-manifest.json\"")
    buildConfigField("String", "UPDATE_RELEASE_CERT_SHA256", "\"3aaba0c794a652511c65272f7cf9210432a23069f5a27bd2d700c06891bed499\"")
    buildConfigField("String", "OUTPUT_SUBDIR", "\"NexCut Audio\"")
    buildConfigField("boolean", "IS_DEVTEST", "false")
    buildConfigField("String", "VERSION_NAME", "\"1.0-nexcut\"")

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets {
        getByName("main") {
            java.srcDir("../third_party/Resound/app/src/main/kotlin")
            java.exclude("**/MainActivity.kt", "**/ResoundApp.kt")
            res.srcDir("../third_party/Resound/app/src/main/res")
            manifest.srcFile("src/main/AndroidManifest.xml")
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("com.moizhassan.ffmpeg:ffmpeg-kit-16kb:6.1.1")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
