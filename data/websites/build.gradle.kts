plugins {
    alias(libs.plugins.android.library)
}

android {
    defaultConfig {
        consumerProguardFiles("consumer-rules.pro")
    }

    namespace = "de.mm20.launcher2.websites"
}

dependencies {
    implementation(libs.bundles.kotlin)
    implementation(libs.androidx.core)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.browser)
    implementation(libs.androidx.palette)

    implementation(libs.bundles.androidx.lifecycle)

    implementation(libs.bundles.ktor)
    implementation(libs.jsoup)

    implementation(libs.koin.android)

    implementation(libs.coil.core)

    implementation(project(":core:base"))
    implementation(project(":core:preferences"))
    implementation(project(":core:ktx"))

    testImplementation(libs.bundles.tests)
}
