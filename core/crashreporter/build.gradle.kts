plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "de.mm20.launcher2.crashreporter"
}

dependencies {
    implementation(libs.bundles.kotlin)
    implementation(libs.androidx.core)

    testImplementation(libs.bundles.tests)
}
