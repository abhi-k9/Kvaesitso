plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "de.mm20.launcher2.services.widgets"
}

dependencies {
    implementation(libs.bundles.kotlin)
    implementation(libs.androidx.core)
    implementation(libs.koin.android)

    implementation(project(":core:base"))
    implementation(project(":core:i18n"))
    implementation(project(":data:widgets"))
}
