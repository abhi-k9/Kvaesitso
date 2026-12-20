plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "de.mm20.launcher2.music"
}

dependencies {
    implementation(libs.bundles.kotlin)
    implementation(libs.androidx.core)

    implementation(libs.koin.android)
    implementation(libs.coil.core)

    implementation(project(":core:ktx"))
    implementation(project(":core:preferences"))
    implementation(project(":data:notifications"))
    implementation(project(":core:crashreporter"))
}
