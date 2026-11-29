// SPDX-License-Identifier: Apache-2.0
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins { id("org.jetbrains.kotlin.jvm") }

java {
    sourceCompatibility = KinetiFrameBuild.JAVA
    targetCompatibility = KinetiFrameBuild.JAVA
}
kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }
useJUnit5()
