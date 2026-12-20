plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.plugin.serialization)
}

android {
    namespace = "de.mm20.launcher2.openstreetmaps"

    defaultConfig {
        consumerProguardFiles("consumer-rules.pro")
    }
}

dependencies {
    implementation(libs.bundles.kotlin)
    implementation(libs.androidx.core)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.browser)

    implementation(libs.bundles.androidx.lifecycle)

    implementation(libs.bundles.ktor)

    implementation(libs.koin.android)

    implementation(libs.osmopeninghours)

    implementation(project(":core:preferences"))
    implementation(project(":core:base"))
    implementation(project(":core:ktx"))
    implementation(project(":core:permissions"))
    implementation(project(":core:crashreporter"))
    implementation(project(":core:devicepose"))
    implementation(project(":libs:address-formatter"))
    testImplementation(libs.junit)
}
