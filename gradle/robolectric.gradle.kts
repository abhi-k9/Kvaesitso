// Resolve Robolectric's Android runtime with the project repositories, including for offline tests.
val catalog = extensions.getByType<VersionCatalogsExtension>().named("libs")
val framework = configurations.create("robolectricAndroidAll")
dependencies.add(framework.name, catalog.findLibrary("robolectric-android-all").get())
val frameworkDir = layout.buildDirectory.dir("robolectric")
val copyFramework = tasks.register<Sync>("copyRobolectricAndroidAll") {
    from(framework)
    into(frameworkDir)
}
tasks.withType<Test>().configureEach {
    dependsOn(copyFramework)
    systemProperty("robolectric.offline", "true")
    systemProperty("robolectric.dependency.dir", frameworkDir.get().asFile.absolutePath)
}
