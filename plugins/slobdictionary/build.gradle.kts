import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Offline article search in an imported SLOB dictionary.
// It's a separate app, built and released together with the fork's launcher.
plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "io.github.abhik9.kvaesitso.plugin.slobdictionary"

    kotlin {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
    }
}

dependencies {
    implementation(libs.jsoup)
    implementation(libs.xz)
    implementation(libs.commons.compress)
    androidTestImplementation(libs.androidx.uiautomator)
}

// Unit and device tests read the same dictionary fixtures.
tasks.withType<Test>().configureEach {
    inputs.dir("src/androidTest/assets").withPathSensitivity(PathSensitivity.RELATIVE)
}
