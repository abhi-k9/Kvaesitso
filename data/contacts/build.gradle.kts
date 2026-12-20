plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "de.mm20.launcher2.contacts"
}

dependencies {
    implementation(libs.bundles.kotlin)
    implementation(libs.androidx.core)
    implementation(libs.androidx.appcompat)

    implementation(libs.koin.android)
    implementation(libs.coil.core)

    implementation(project(":core:ktx"))
    implementation(project(":core:base"))
    implementation(project(":core:permissions"))
    implementation(project(":core:preferences"))

    testImplementation(libs.bundles.tests)
    testImplementation(libs.robolectric)
}

apply(from = rootProject.file("gradle/robolectric.gradle.kts"))
