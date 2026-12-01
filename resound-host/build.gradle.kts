import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.api.file.DirectoryProperty

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
}

val resoundKotlinDir = rootProject.file("third_party/Resound/app/src/main/kotlin")
val resoundDebugKotlinDir = rootProject.file("third_party/Resound/app/src/debug/kotlin")

abstract class StageResoundSources : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sourceDir: DirectoryProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val debugSourceDir: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun stage() {
        val source = sourceDir.get().asFile
        val output = outputDir.get().asFile
        output.deleteRecursively()
        source.walkTopDown().filter { file ->
            file.isFile && file.name != "MainActivity.kt" && file.name != "ResoundApp.kt"
        }.forEach { file ->
            val target = File(output, file.relativeTo(source).path)
            target.parentFile.mkdirs()
            file.copyTo(target, overwrite = true)
        }
        // These two production-equivalent implementations live in upstream src/debug,
        // not src/main, and are required by the editor screens at compile time.
        listOf(
            "com/typezero/resound/core/audio/PlayerRuntimeProvider.kt",
            "com/typezero/resound/feature/timeline/TimelineDiagnostics.kt",
        ).forEach { relativePath ->
            val file = File(debugSourceDir.get().asFile, relativePath)
            check(file.isFile) { "Missing required Resound variant source: $relativePath" }
            val target = File(output, relativePath)
            target.parentFile.mkdirs()
            file.copyTo(target, overwrite = true)
        }
    }
}

val stageResoundSources = tasks.register<StageResoundSources>("stageResoundSources") {
    sourceDir.set(resoundKotlinDir)
    debugSourceDir.set(resoundDebugKotlinDir)
    outputDir.set(layout.buildDirectory.dir("generated/resoundSources"))
}

android {
    namespace = "com.typezero.resound"
    compileSdk = 37

    defaultConfig {
        minSdk = 26
        buildConfigField("String", "UPDATE_MANIFEST_URL", "\"https://raw.githubusercontent.com/MikereDD/Resound/main/releases/update.json\"")
        buildConfigField("String", "UPDATE_DEV_MANIFEST_URL", "\"https://raw.githubusercontent.com/MikereDD/Resound/main/releases/development/release-manifest.json\"")
        buildConfigField("String", "UPDATE_RELEASE_CERT_SHA256", "\"3aaba0c794a652511c65272f7cf9210432a23069f5a27bd2d700c06891bed499\"")
        buildConfigField("String", "OUTPUT_SUBDIR", "\"NexCut Audio\"")
        buildConfigField("boolean", "IS_DEVTEST", "false")
        buildConfigField("String", "VERSION_NAME", "\"1.0-nexcut\"")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    sourceSets {
        getByName("main") {
            res.srcDir("../third_party/Resound/app/src/main/res")
            manifest.srcFile("src/main/AndroidManifest.xml")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

androidComponents {
    onVariants { variant ->
        variant.sources.java?.addGeneratedSourceDirectory(
            stageResoundSources,
            StageResoundSources::outputDir,
        )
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
