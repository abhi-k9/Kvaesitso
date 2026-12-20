plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "de.mm20.launcher2.calculator"
}

dependencies {
    implementation(libs.bundles.kotlin)
    implementation(libs.androidx.core)
    implementation(libs.androidx.appcompat)

    implementation(libs.bundles.androidx.lifecycle)

    implementation(libs.mathparser)

    implementation(libs.koin.android)

    implementation(project(":core:base"))
    implementation(project(":core:preferences"))

    testImplementation(libs.bundles.tests)
}
