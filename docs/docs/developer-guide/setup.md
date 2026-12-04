---
sidebar_position: 1
---

# Build and test the fork

Clone the fork and open the repository root in Android Studio. Use JDK 21 and the
Android SDK platform specified by `compileSdk` and `compileSdkMinor` in
`gradle/libs.versions.toml`. Set `ANDROID_HOME` to the SDK directory or set
`sdk.dir` in a local `local.properties` file. The Gradle wrapper selects the
project's Gradle version.

```sh
git clone https://github.com/abhi-k9/Kvaesitso.git
cd Kvaesitso
./gradlew :app:app:assembleDefaultDebug
.github/scripts/unit-tests.sh
```

The debug APK is written under `app/app/build/outputs/apk/default/debug/`.
The test script discovers modules with a `src/test` directory and runs their JVM
tests, including SQLite and Compose tests under Robolectric. To iterate on the
contact provider, for example, run `./gradlew :data:contacts:testDebugUnitTest`.
For the paths from a search query or a launcher gesture to the relevant module,
see [Modules](./project-structure/modules.md).

## Publish a fork release

The `Release APK (fork)` GitHub Actions workflow tests the source, builds the
launcher and optional plugins, signs all three APKs with the repository's release
key and verifies their signatures. Dispatch it on the commit to release using the
next `v1.41.0-fork.N` tag and release notes. Use the current upstream version
prefix if it has changed. The workflow also accepts an existing release tag
through a tag push. Open the resulting GitHub release and check that all three
downloads are present.
