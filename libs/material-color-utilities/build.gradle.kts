plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "de.mm20.launcher2.lib.materialcolorutilities"
}

dependencies {
    implementation(libs.bundles.kotlin)
    implementation(libs.androidx.core)

    implementation(libs.koin.android)
}
