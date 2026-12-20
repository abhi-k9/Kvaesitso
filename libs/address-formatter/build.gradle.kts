plugins {
    alias(libs.plugins.android.library)
}

android {
    defaultConfig {
        consumerProguardFiles("consumer-rules.pro")
    }

    namespace = "de.mm20.launcher2.addressformatter"
}

dependencies {
    implementation(libs.bundles.kotlin)
    implementation(libs.jackson.core)
    implementation(libs.jackson.dataformat.yaml)
    implementation(libs.mustache.compiler)
}
