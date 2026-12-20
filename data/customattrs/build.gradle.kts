plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "de.mm20.launcher2.data.customattrs"
}

dependencies {
    implementation(libs.bundles.kotlin)
    implementation(libs.androidx.core)

    implementation(libs.koin.android)

    implementation(project(":data:database"))
    implementation(project(":core:base"))
    implementation(project(":core:ktx"))
    implementation(project(":core:crashreporter"))
    implementation(project(":core:preferences"))
    implementation(project(":data:searchable"))

    testImplementation(libs.bundles.tests)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.sqlite)
}

apply(from = rootProject.file("gradle/robolectric.gradle.kts"))
