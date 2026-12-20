plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.plugin.serialization)
}

android {
    namespace = "de.mm20.launcher2.data.i18n"
}

dependencies {
    implementation(libs.bundles.kotlin)

    implementation(libs.koin.android)
    implementation(libs.commons.text)

    implementation(project(":core:ktx"))
    implementation(project(":core:base"))
    implementation(project(":core:crashreporter"))
    implementation(project(":core:preferences"))
}
