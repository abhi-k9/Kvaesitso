plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.plugin.serialization)
    alias(libs.plugins.dokka)
    `maven-publish`
    signing
}

android {
    defaultConfig {
        consumerProguardFiles("consumer-rules.pro")
    }

    buildFeatures {
        viewBinding = true
    }

    buildTypes {
        create("nightly") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
        }
    }

    namespace = "de.mm20.launcher2.sdk"
    
    publishing {
        singleVariant("release") {
            withSourcesJar()
        }
    }
}

dependencies {
    testImplementation(libs.bundles.tests)
    testImplementation(libs.robolectric)

    api(project(":core:shared"))
    implementation(libs.androidx.datastore)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.bundles.kotlin)
}

dokka {
    dokkaPublications.html {
        outputDirectory.set(layout.buildDirectory.dir("dokka"))
    }
}

val javadocJar = tasks.register<Jar>("javadocJar") {
    archiveClassifier.set("javadoc")
    from(tasks.dokkaGeneratePublicationHtml)
}

publishing {
    publications {
        register<MavenPublication>("release") {
            groupId = "de.mm20.launcher2"
            artifactId = "plugin-sdk"
            version = libs.versions.pluginSdk.get()

            artifact(javadocJar)

            pom {
                name = "Kvaesitso SDK"
                description = "Plugin SDK for the Kvaesitso launcher"
                url = "https://github.com/abhi-k9/Kvaesitso"
            }
            afterEvaluate {
                from(components["release"])
            }
        }
    }
}

apply(from = rootProject.file("gradle/sdk-publishing.gradle.kts"))
apply(from = rootProject.file("gradle/robolectric.gradle.kts"))
