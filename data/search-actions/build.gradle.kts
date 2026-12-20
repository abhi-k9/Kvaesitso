plugins {
    alias(libs.plugins.android.library)
}

android {
    defaultConfig {
        consumerProguardFiles("consumer-rules.pro")
    }

    namespace = "de.mm20.launcher2.searchactions"
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(libs.bundles.kotlin)
    implementation(libs.androidx.core)

    implementation(libs.koin.android)
    implementation(libs.jsoup)
    implementation(libs.bundles.ktor)
    implementation(libs.coil.core)

    implementation(project(":core:base"))
    implementation(project(":core:profiles"))
    implementation(project(":data:database"))
    implementation(project(":core:ktx"))
    implementation(project(":core:preferences"))
    implementation(project(":core:crashreporter"))

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}

apply(from = rootProject.file("gradle/robolectric.gradle.kts"))
