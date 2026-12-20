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

## Run the launcher on a device

Connect an Android 8.0 or newer device with USB debugging enabled, or start an
emulator in Android Studio. Select the `:app:app` application module and the
`defaultDebug` variant, or install it from the repository root.

```sh
./gradlew :app:app:installDefaultDebug
adb shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p de.mm20.launcher2.debug
```

The debug application ID is `de.mm20.launcher2.debug`, so you can keep your daily
launcher installed. For features that depend on the Home role, such as system
shortcuts, select the debug launcher as your default Home app in Android settings.
You can switch back from the same settings screen.

## Make a first change

For a search ranking change, open `ResultScoreTest` in `:core:base`, find the
closest query example, and add the input and expected ordering for your case.
Run that one class while working on `ResultScore.kt`.

```sh
./gradlew :core:base:testDebugUnitTest --tests 'de.mm20.launcher2.search.ResultScoreTest'
```

Use `SearchServiceTest` in `:services:search` if the problem is which result
groups appear. Use `SearchVM` in `:app:ui` to trace how those results become
visible drawer rows. When the focused case passes, run the unit-test script
above to check the other modules.

## Check the complete build

Run `bash .github/scripts/test-plugin-apks.sh` with a connected test device or
emulator. The manual **Smoke tests (fork)** workflow includes an Android 15 job when
`plugin_device_tests` is enabled. It covers forecast localization, feed setup and retry,
document picker permissions, individual note grants and offline dictionary lookup.

For the documentation, use Node.js 24. Run `npm ci --ignore-scripts` and
`npm run docs:build` in `docs`. Generate the SDK reference separately with
`./gradlew :dokkaGenerateHtml` at the repository root and open `build/dokka/html/index.html`.
To check integrated SDK links locally, copy that HTML directory to `docs/public/reference`
before building the site. Pages performs that step and sets `DOCS_BASE` to the repository path.

The [maintenance guide](./project-structure/fork-maintenance.md) describes the release checks,
version codes and signing process. Manual publishing runs from `main`. Use build-only mode
to check a branch without the signing key.
