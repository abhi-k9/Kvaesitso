plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.plugin.serialization)
}

android {
    namespace = "de.mm20.launcher2.widgets"
}

dependencies {
    implementation(libs.bundles.kotlin)
    implementation(libs.androidx.core)
    implementation(libs.androidx.appcompat)

    implementation(libs.bundles.androidx.lifecycle)

    implementation(libs.kotlinx.serialization.json)

    implementation(libs.koin.android)

    implementation(project(":data:weather"))
    implementation(project(":data:calendar"))
    implementation(project(":services:music"))
    implementation(project(":core:ktx"))
    implementation(project(":core:base"))
    implementation(project(":core:preferences"))
    implementation(project(":data:database"))
    implementation(project(":core:crashreporter"))

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.sqlite)
}

apply(from = rootProject.file("gradle/robolectric.gradle.kts"))
