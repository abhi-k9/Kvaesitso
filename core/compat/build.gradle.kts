plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "de.mm20.launcher2.compat"
}

dependencies {
    implementation(libs.androidx.core)
    implementation(libs.androidx.appcompat)
}
