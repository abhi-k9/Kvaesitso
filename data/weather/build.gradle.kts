plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.plugin.serialization)
}

android {
    defaultConfig {
        consumerProguardFiles("consumer-rules.pro")
    }

    namespace = "de.mm20.launcher2.weather"
}

dependencies {
    testImplementation(libs.bundles.tests)
    implementation(libs.bundles.kotlin)
    implementation(libs.androidx.core)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.work)
    implementation(libs.bundles.ktor)
    implementation(libs.suncalc)
    implementation(libs.koin.android)

    implementation(project(":data:database"))
    implementation(project(":core:base"))
    implementation(project(":core:ktx"))
    implementation(project(":core:crashreporter"))
    implementation(project(":core:preferences"))
    implementation(project(":core:permissions"))
    implementation(project(":core:i18n"))
    implementation(project(":core:devicepose"))
}
