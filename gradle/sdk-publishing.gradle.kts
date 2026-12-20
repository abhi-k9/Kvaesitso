// Both SDK artifacts carry the same license, authors and signing policy. Keep publishing
// credentials optional for local development and scope them to this fork's package registry.
configure<PublishingExtension> {
    publications.withType<MavenPublication>().configureEach {
        pom {
            licenses {
                license {
                    name = "The Apache License, Version 2.0"
                    url = "https://www.apache.org/licenses/LICENSE-2.0.txt"
                }
            }
            developers {
                developer {
                    id = "MM2-0"
                    name = "MM2-0"
                    url = "https://github.com/MM2-0"
                }
            }
            scm {
                connection = "scm:git:https://github.com/abhi-k9/Kvaesitso.git"
                developerConnection = "scm:git:ssh://git@github.com/abhi-k9/Kvaesitso.git"
                url = "https://github.com/abhi-k9/Kvaesitso/tree/main/" +
                    project.path.removePrefix(":").replace(':', '/')
            }
        }
    }
    repositories {
        mavenLocal()
        val user = providers.gradleProperty("gpr.user").orElse(providers.environmentVariable("GITHUB_ACTOR"))
        val token = providers.gradleProperty("gpr.key").orElse(providers.environmentVariable("GITHUB_TOKEN"))
        if (user.isPresent && token.isPresent) {
            maven {
                name = "GitHubPackages"
                url = uri("https://maven.pkg.github.com/abhi-k9/Kvaesitso")
                credentials {
                    username = user.get()
                    password = token.get()
                }
            }
        }
    }
}

configure<SigningExtension> {
    useGpgCmd()
    sign(project.extensions.getByType<PublishingExtension>().publications["release"])
}
