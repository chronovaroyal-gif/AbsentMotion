// SPDX-License-Identifier: Apache-2.0
plugins { id("com.android.library") }

android {
    compileSdk = KinetiFrameBuild.COMPILE_SDK
    defaultConfig { minSdk = KinetiFrameBuild.MIN_SDK }
    compileOptions {
        sourceCompatibility = KinetiFrameBuild.JAVA
        targetCompatibility = KinetiFrameBuild.JAVA
    }
    lint {
        baseline = file("lint-baseline.xml")
        disable += setOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable")
    }
}
useJUnit5()
