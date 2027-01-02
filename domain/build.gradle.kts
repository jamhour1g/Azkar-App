plugins {
    `java-library`
    id("azkar-common")
    alias(libs.plugins.org.jetbrains.kotlin.plugin.serialization)
}

java {
    // `azkar-common` turns module-path inference on for every module. This module used to ship a
    // `module-info.java` listing five exported packages; it no longer does, because the Kotlin
    // sources are the whole module and Kotlin has no way to keep the descriptor in step with
    // them. `:data` and `:app` already opt out, so the three modules now agree.
    modularity.inferModulePath = false
}

dependencies {
    implementation(libs.org.jetbrains.kotlinx.kotlinx.serialization.core)
    testImplementation(libs.io.mockk.mockk)
    testImplementation(libs.org.jetbrains.kotlinx.kotlinx.coroutines.test)
}
