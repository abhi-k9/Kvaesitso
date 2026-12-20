plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "de.mm20.launcher2.services.plugins"
}

dependencies {
    implementation(libs.bundles.kotlin)
    implementation(libs.androidx.core)
    implementation(libs.koin.android)

    implementation(project(":core:ktx"))
    implementation(project(":core:base"))
    implementation(project(":core:crashreporter"))
    implementation(project(":core:permissions"))
}
