plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.plugin.serialization)
}

android {
    buildTypes {
        create("nightly") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
        }
    }

    namespace = "de.mm20.launcher2.profiles"
}

dependencies {
    implementation(libs.bundles.kotlin)

    implementation(libs.androidx.core)
    implementation(libs.koin.android)

    implementation(project(":core:base"))
    implementation(project(":core:ktx"))
    implementation(project(":core:permissions"))
}
