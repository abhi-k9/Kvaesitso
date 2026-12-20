plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.plugin.serialization)
}

android {
    namespace = "de.mm20.launcher2.calendar"
}

dependencies {
    implementation(libs.bundles.kotlin)
    implementation(libs.androidx.core)
    implementation(libs.androidx.appcompat)

    implementation(libs.koin.android)

    implementation(project(":core:ktx"))
    implementation(project(":core:base"))
    implementation(project(":core:permissions"))
    implementation(project(":core:preferences"))
    implementation(project(":libs:material-color-utilities"))

    testImplementation(libs.bundles.tests)
    testImplementation(libs.robolectric)
}

apply(from = rootProject.file("gradle/robolectric.gradle.kts"))
