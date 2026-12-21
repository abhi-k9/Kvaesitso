import com.android.build.api.dsl.ApplicationExtension

// Each provider ships as its own APK. Keep the SDK level and upgrade code aligned with the launcher.
val versions = libs.versions
val common = libs.bundles
val androidJUnit = libs.androidx.junit
subprojects {
    pluginManager.withPlugin("com.android.application") {
        extensions.configure<ApplicationExtension> {
            compileSdk {
                version = release(versions.compileSdk.get().toInt()) {
                    minorApiLevel = versions.compileSdkMinor.get().toInt()
                }
            }
            sourceSets.getByName("main").res.srcDir(rootProject.file("plugins/common/res"))
            defaultConfig {
                testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
                minSdk = versions.minSdk.get().toInt()
                targetSdk = versions.targetSdk.get().toInt()
                versionCode = providers.environmentVariable("VERSION_CODE_OVERRIDE").orNull?.toInt() ?: 1
                versionName = "1.0"
                // The release workflow re-signs these APKs with the fork's key.
                signingConfig = signingConfigs.getByName("debug")
            }
            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_11
                targetCompatibility = JavaVersion.VERSION_11
            }
            lint.abortOnError = false
        }
        dependencies {
            add("implementation", project(":plugins:sdk"))
            add("implementation", common.kotlin)
            add("androidTestImplementation", androidJUnit)
            add("testImplementation", common.tests)
        }
    }
}
