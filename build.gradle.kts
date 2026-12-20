import com.android.build.api.dsl.LibraryExtension

plugins {
    alias(libs.plugins.kotlin.plugin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.dokka) apply true
}

dependencies {
    dokka(project(":plugins:sdk"))
    dokka(project(":core:shared"))
}

// Libraries share platform and bytecode levels. AGP's built-in Kotlin compiler defaults to
// compileOptions.targetCompatibility. Keep namespaces, opt-ins and dependencies in each module.
val platform = libs.versions
subprojects {
    pluginManager.withPlugin("com.android.library") {
        extensions.configure<LibraryExtension> {
            compileSdk {
                version = release(platform.compileSdk.get().toInt()) {
                    minorApiLevel = platform.compileSdkMinor.get().toInt()
                }
            }
            defaultConfig {
                minSdk = platform.minSdk.get().toInt()
                testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
            }
            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_11
                targetCompatibility = JavaVersion.VERSION_11
            }
        }
    }
}
