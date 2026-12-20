plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "de.mm20.launcher2.notifications"
}

dependencies {
    implementation(libs.bundles.kotlin)
    implementation(libs.androidx.core)

    implementation(libs.bundles.androidx.lifecycle)

    implementation(libs.koin.android)

    implementation(project(":core:permissions"))
}
