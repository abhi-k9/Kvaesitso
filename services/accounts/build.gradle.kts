plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "de.mm20.launcher2.accounts"
}

dependencies {
    implementation(libs.bundles.kotlin)
    implementation(libs.androidx.core)

    implementation(libs.koin.android)

    implementation(project(":libs:owncloud"))
    implementation(project(":libs:nextcloud"))
}
