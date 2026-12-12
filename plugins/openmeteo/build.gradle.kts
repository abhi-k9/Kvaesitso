import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Weather plugin for Kvaesitso that gets its forecasts from Open-Meteo (https://open-meteo.com).
// It's a separate app, built and released together with the fork's launcher.
plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "io.github.abhik9.kvaesitso.plugin.openmeteo"

    kotlin {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
    }
}
