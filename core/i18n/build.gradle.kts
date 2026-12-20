plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "de.mm20.launcher2.i18n"
}

dependencies {
    implementation(libs.kotlin.stdlib)
    implementation(libs.androidx.core)
    implementation(libs.androidx.appcompat)
}
