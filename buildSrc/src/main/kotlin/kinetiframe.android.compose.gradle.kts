// SPDX-License-Identifier: Apache-2.0
import com.android.build.api.dsl.CommonExtension

plugins { id("org.jetbrains.kotlin.plugin.compose") }

extensions.configure<CommonExtension> {
    buildFeatures.compose = true
    testOptions.unitTests.isIncludeAndroidResources = true
}
dependencies {
    val bom = platform(libs.library("androidx-compose-bom"))
    add("implementation", bom)
    add("androidTestImplementation", bom)
    add("androidTestImplementation", libs.library("androidx-espresso-core"))
    add("implementation", libs.library("androidx-compose-ui-tooling-preview"))
    add("debugImplementation", libs.library("androidx-compose-ui-tooling"))
    add("debugImplementation", libs.library("androidx-compose-ui-test-manifest"))
}
