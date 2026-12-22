plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "de.mm20.launcher2.applications"
    testOptions {
        // Tests call into Android classes that only exist as stubs outside of a device
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(project(":core:preferences"))
    implementation(libs.bundles.kotlin)
    implementation(libs.androidx.core)
    implementation(libs.androidx.appcompat)

    implementation(libs.bundles.androidx.lifecycle)

    implementation(libs.koin.android)

    implementation(libs.commons.text)

    implementation(project(":core:base"))
    implementation(project(":core:ktx"))
    implementation(project(":core:compat"))
    implementation(project(":core:profiles"))

    testImplementation(libs.bundles.tests)
    testImplementation(libs.robolectric)
}

apply(from = rootProject.file("gradle/robolectric.gradle.kts"))
