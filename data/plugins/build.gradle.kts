plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "de.mm20.launcher2.data.plugins"
}

dependencies {
    testImplementation(libs.bundles.tests)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.sqlite)

    implementation(libs.bundles.kotlin)
    implementation(libs.androidx.core)
    implementation(libs.koin.android)

    implementation(project(":core:ktx"))
    implementation(project(":core:base"))
    implementation(project(":core:crashreporter"))
    implementation(project(":data:database"))
}

apply(from = rootProject.file("gradle/robolectric.gradle.kts"))
