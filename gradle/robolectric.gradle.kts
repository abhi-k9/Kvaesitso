import org.gradle.process.CommandLineArgumentProvider

// Use Gradle's cached framework JAR directly. Robolectric resolves its exact filename offline.
abstract class RobolectricRuntime : CommandLineArgumentProvider {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val framework: ConfigurableFileCollection

    override fun asArguments() = listOf(
        "-Drobolectric.offline=true",
        "-Drobolectric.dependency.dir=${framework.singleFile.parent}",
    )
}

val catalog = extensions.getByType<VersionCatalogsExtension>().named("libs")
val framework = configurations.create("robolectricAndroidAll") {
    isCanBeConsumed = false
    isTransitive = false
}
dependencies.add(framework.name, catalog.findLibrary("robolectric-android-all").get())
val runtime = objects.newInstance<RobolectricRuntime>()
runtime.framework.from(framework)
tasks.withType<Test>().configureEach {
    jvmArgumentProviders.add(runtime)
}
