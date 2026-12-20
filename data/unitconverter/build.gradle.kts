plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "de.mm20.launcher2.unitconverter"
}

dependencies {
    implementation(libs.bundles.kotlin)

    implementation(libs.androidx.core)

    implementation(libs.bundles.androidx.lifecycle)

    implementation(libs.koin.android)

    implementation(project(":core:preferences"))
    implementation(project(":data:currencies"))
    implementation(project(":core:base"))
    implementation(project(":core:i18n"))

    testImplementation(libs.bundles.tests)
}
