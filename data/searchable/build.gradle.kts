plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "de.mm20.launcher2.favorites"
}

dependencies {
    implementation(libs.bundles.kotlin)
    implementation(libs.androidx.core)
    implementation(libs.androidx.appcompat)
    implementation(libs.bundles.androidx.lifecycle)

    implementation(libs.koin.android)

    implementation(project(":core:base"))
    implementation(project(":core:profiles"))
    implementation(project(":data:calendar"))
    implementation(project(":data:database"))
    implementation(project(":core:preferences"))
    implementation(project(":core:ktx"))
    implementation(project(":data:wikipedia"))
    implementation(project(":core:crashreporter"))

    testImplementation(libs.bundles.tests)
    testImplementation(libs.robolectric)
}

apply(from = rootProject.file("gradle/robolectric.gradle.kts"))

val migrationSchemaDirectory = layout.projectDirectory.dir("../database/schemas").asFile.absolutePath
tasks.withType<Test>().configureEach {
    systemProperty("kvaesitso.migration.schemas", migrationSchemaDirectory)
}
