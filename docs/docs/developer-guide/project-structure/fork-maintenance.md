# Search, backups and fork releases

## Follow a query from the launcher to a plugin

1. Start at `PluginServiceImpl` in `services/plugins`. Discovery reconciles Android content
   providers with `PluginRepositoryImpl` in `data/plugins`. A package can expose multiple
   authorities. The user enables the package, grants the launcher access and selects individual
   search sources. Preserve those choices when the package is disabled.
2. In `core/base`, `ProviderQueries.kt` intersects the selected authorities with enabled
   providers of the requested type. Built-in providers use reserved IDs and their own permission
   checks. Calendar widgets have separate calendar exclusions. The article repository keeps
   Wikipedia independent of plugin changes.
3. Repositories use `flatMapLatest` to replace outstanding work when the provider set changes.
   `queryProviders` combines partial lists in provider order. An exception from one provider
   leaves other results usable. Always rethrow cancellation. Avoid collecting a long-lived
   child flow inside a sequential settings collector, which blocks later preference changes.
4. `QueryPluginApi` builds the content URI. Search and weather share `PluginApi`, which
   passes cancellation to Android, decodes the cursor before closing it, and distinguishes
   a failed read from a successful empty result. Keep queries and coordinates out of logs.
   The SDK's `QueryPluginProvider` checks caller permission, dispatches the request and
   serializes results to a cursor. Capture the Binder calling package before suspending.
   Check cancellation while scanning files or decompressing multiple entries.
5. `SearchVM` filters hidden keys before ranking, including articles and websites. Query
   normalization and learned ranks are shared within one emission. A new emission can see
   updated ranks. Locations use distance when a fix is available.

### Saved results

Use a stable ID that survives process death. A successful empty lookup means the item has gone
away and the launcher may remove the saved reference. A failed lookup, including unavailable
storage, must be reported as a failure so it can be retried. Test both outcomes through the
content provider. `StoreReference` resolves an ID with `get`. `StoreCopy` serializes the
item and uses `refresh` to distinguish unchanged, unavailable and updated copies.

- Markdown Notes uses document URIs and checks the selected tree before treating a missing
  note as deleted. Its one-minute index keeps metadata in memory. An explicit refresh rereads
  every note. The provider grants read access only for the top 50 results.
- Offline Dictionary binds a reference index to a dictionary UUID. The importer replaces the
  file and its single-bin cache together. Bins larger than 4 MiB stay local to a reader. A
  preview tries the first 8 KiB and falls back to the full article for anchors or short text.
- Calendar Feeds validates the component stack before publishing a download. Feed edits and
  deletion share a short lock with publication. HTTP requests run outside that lock.
  Downloads are limited to 20 MiB. Conditional requests can reuse a saved body. Match event text after recording all overrides
  and before expanding recurrence rules. Count only valid local times in recurring events.
- Weather uses WorkManager for periodic and immediate updates. Compare settings without
  worker-written timestamps and locations to avoid scheduling loops. A worker can start in a
  fresh process, so check provider availability again before sharing a location and before
  saving a forecast.

## Backups and migrations

Register a `Backupable` in Koin. Give each component stable, unique flat filenames. A failed
export discards that component's staging directory. Current metadata lists the expected files
and a partial flag. Legacy format 1.9 archives can have an empty components list without this
flag. The manager checks the archive, metadata and file inventory before invoking restorers.
A missing component leaves existing data alone. An explicit empty page can clear a collection.
Use a Room write transaction for replacement across pages and propagate failures to the manager.
A partial restore does not roll back other components that have already succeeded.

### Restore limits

Both preview and restore count expanded ZIP bytes, including entries before the metadata.
The archive may contain up to 16,384 flat entries, including a 2 MiB metadata file, and
512 MiB of expanded data in total. Export checks the same limits before opening the output.
A rejected archive never reaches the component restorers. A failed component during an
otherwise valid restore can still leave a partial result.

## Review a revision

The manual smoke workflow produces a CSV checklist of the checked-out commit. To include files
removed since an earlier release, run the same Python 3 script from the repository root.
Choose a local base commit or tag for the comparison.

```bash
python3 .github/scripts/source-checklist.py --base origin/main > ../source-checklist.csv
```

The script requires Python 3.11 or later and reads Git objects. Uncommitted edits, generated build output and machine settings stay
out of the report. Each row names the path, change, object ID and automated check. A row marked
`review` needs inspection. A checked row records what the script ran. Review code changes and
permissions separately, and keep the CSV outside the repository.

## Test and release this fork

Run commands from the repository root with Java 21 and the Android SDK from the
[setup guide](../setup). The test script discovers modules with a `src/test` directory.
Robolectric reads the Android framework JAR directly from Gradle's dependency cache.
The version catalog pins the JAR and `gradle/robolectric.gradle.kts` tracks it as a test
input. After the first run, use `.github/scripts/unit-tests.sh --offline` to work offline.

```bash
.github/scripts/unit-tests.sh
bash .github/scripts/test-plugin-apks.sh
(cd docs && npm ci --ignore-scripts && npm run docs:build)
```

The second command needs a connected device or emulator. The **Smoke tests (fork)** workflow
runs the source inventory and JVM tests. For a full check of a branch, enable both options
in the same dispatch. The four jobs can run in parallel.

| Job | When it runs | Work |
| --- | --- | --- |
| `test` | Always | Check tracked sources and run JVM tests. With `full_validation`, also build the SDK reference and user guides on the same runner. |
| `validate` | `full_validation` | Assemble the launcher and four release plugin APKs. |
| `lint` | `full_validation` | Check Android lint and export translation gaps. |
| `plugin-device-tests` | `plugin_device_tests` | Run all four providers on an Android 15 emulator. |

Download the source checklist and [translation report](../../contributor-guide/i18n) from
the run. The workflow does not publish APKs or deploy the documentation.

On a device, exercise a package
toggle during a query, a revoked folder grant, a broken feed followed by Retry, a replacement
dictionary and a failed backup page. Test an older backup before changing the format.

On Android 17.2 or later, set the fork as the default launcher. Use a disposable
personal app to try **App lock**. Cancel once, then confirm, leave the app,
lock the device and reopen the app. Check that Android asks for authentication.
Remove the lock and verify that the menu updates. Check that the action stays
hidden for work and private profiles, unsupported apps and older Android versions.

For alias recovery, pin an app that supports alternate launcher icons, put it in
a folder, then stop the launcher and switch the icon from inside the app. On
restart, check for one working pin and one folder entry with the new icon.

The release workflow assigns the same Android version code to the launcher and all four plugins. `plugins/build.gradle.kts`
holds common Android settings. Add new plugin modules to `.github/scripts/plugin-apks.sh`
to include them in the device tests, build and signing steps. Keep application IDs and file
suffixes stable across releases.

1. Merge the tested commit and confirm the merged tree matches the tested tree. Check the
   latest release and tags on the fork. Use a new `v1.41.0-fork.N` tag for this release line.
2. Run **Release APK (fork)** on `main` with tests enabled. The default version
   code uses the UTC hour (`yyyyMMddHH`). Set `version_code` higher than the last published
   code if that would repeat or decrease it. Pushing a matching tag also starts a release,
   so choose a single trigger.
3. Check that the tag and release notes name the merged commit. Download every published APK.
   Compare `sha256sum` with the GitHub asset digest, `apksigner verify --print-certs` with
   the preceding release and `aapt dump badging` with each previous package name and version
   code. Confirm the two offline plugins have no internet permission using `aapt dump permissions`.
