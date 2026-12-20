plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "de.mm20.launcher2.services.tags"
}

dependencies {
    implementation(libs.bundles.kotlin)
    implementation(libs.androidx.core)
    implementation(libs.androidx.appcompat)

    implementation(libs.bundles.androidx.lifecycle)

    implementation(libs.koin.android)

    implementation(project(":core:preferences"))
    implementation(project(":core:base"))
    implementation(project(":core:ktx"))
    implementation(project(":core:crashreporter"))
    implementation(project(":data:customattrs"))
    implementation(project(":data:searchable"))
}
