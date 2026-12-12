import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Offline file-search provider for a user-selected folder of Markdown notes.
// It's a separate app, built and released together with the fork's launcher.
plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "io.github.abhik9.kvaesitso.plugin.markdownnotes"

    kotlin {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
    }
}

dependencies {
    androidTestImplementation(libs.androidx.uiautomator)
    testImplementation(libs.robolectric)
}

apply(from = rootProject.file("gradle/robolectric.gradle.kts"))
