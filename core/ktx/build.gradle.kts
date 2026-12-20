plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "de.mm20.launcher2.ktx"
}

dependencies {
    implementation(libs.bundles.kotlin)

    implementation(libs.androidx.core)
    implementation(libs.androidx.appcompat)
    implementation(libs.bundles.androidx.lifecycle)
    implementation(libs.commons.text)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.bundles.tests)
}
