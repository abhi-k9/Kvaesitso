plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "de.mm20.launcher2.globalactions"
}

dependencies {
    implementation(libs.bundles.kotlin)
    implementation(libs.androidx.core)
    implementation(libs.koin.android)

    implementation(project(":core:preferences"))
    implementation(project(":core:base"))
    implementation(project(":core:i18n"))
    implementation(project(":core:permissions"))
}
