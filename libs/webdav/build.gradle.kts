plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "de.mm20.launcher2.webdav"
}

dependencies {
    implementation(libs.bundles.kotlin)
    implementation(libs.androidx.core)
    testImplementation(libs.junit)

    implementation(libs.bundles.ktor)

    implementation(project(":core:ktx"))
}
