plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "de.mm20.launcher2.backup"
}

dependencies {
    implementation(libs.bundles.kotlin)
    implementation(libs.androidx.core)

    implementation(libs.koin.android)

    implementation(project(":core:base"))
    implementation(project(":core:ktx"))

    testImplementation(libs.bundles.tests)
    testImplementation(libs.robolectric)
}

apply(from = rootProject.file("gradle/robolectric.gradle.kts"))
