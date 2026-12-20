plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "de.mm20.launcher2.currencies"
}

dependencies {
    testImplementation(libs.junit)
    implementation(libs.bundles.kotlin)
    implementation(libs.androidx.core)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.work)

    implementation(libs.bundles.ktor)

    implementation(project(":core:ktx"))
    implementation(project(":core:i18n"))
    implementation(project(":data:database"))
    implementation(project(":core:crashreporter"))
}
