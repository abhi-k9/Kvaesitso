# Upstream review for fork.46

Reviewed the 21 upstream commits after the November review at `831a591cf`
through `025352697`. The fork started at `2fbc17e97` (fork.45). The issue
window starts after the October issue review at #2056 and ends at #2088.
It contains 26 issues, including closed reports.

## Upstream changes

| Upstream commit | Decision |
| --- | --- |
| `ee76fff78`, `1306715f7` | Integrated scrollable popup groups and invalid battery percentage handling. The fork also skips battery observation when the part is hidden. |
| `c4805f3f1`, `8462c8cae` | Integrated the customize icon change and ignore rule for generated build output. |
| `3faf4d01c`, `1a14e9b96` | Integrated Ukrainian and Traditional Chinese resources with matching features in the fork. |
| `40a8969ef`, `3527fe319`, `6289b379b` | Deferred the Android 17.2 app-lock feature and the SDK and library upgrades. The library update moves Compose, Material and Navigation onto alpha versions. The app-lock UI and permissions need testing on 17.2. |
| `1d476b0e1`, `b63239be3`, `149217091` | Deferred the scaffold haptics and hold-to-dismiss interaction. They change how the drawer closes and need gesture testing with the fork's horizontal favorites and widget stacks. |
| `f071f4afe` | Deferred the new Material color implementation pending visual comparison with existing fork themes. |
| `bb88c62bc` | The upstream installation note concerns its signing identity. This fork distributes APKs signed with a different key. |
| Other translation updates | The new strings refer to app lock, hold-to-close or the deferred file-metadata date. Revisit alongside their default resources. |

## Recent upstream issues

| Reports in MM2-0/Kvaesitso | Result in the fork |
| --- | --- |
| #2057 | Favorites now re-resolve on Private Space transitions. Locked automatic suggestions drop out and eligible apps can fill the available slots. Explicit pins retain their masked representation. |
| #2058, #2062 | Hardware type-to-search requires the launcher's window to have focus. Widget scroll and edit state belong to each launcher activity, including secondary displays. |
| #2059 | Integrated upstream's full valid-capacity range check. |
| #2061, #2064, #2081, #2082 | Both shortcut query paths named by the reports already handle loss of shortcut-host permission. |
| #2063 | The Vanadium incognito pin still needs reproduction with that browser and device. During review we corrected a separate error where shortcut removal supplied IDs from other packages to Android. |
| #2066, #2067 | The calendar date menu keeps its corner shape during selection and dismissal. Unlabelled app and folder rows now reserve enough height for the configured icon. |
| #2077 | Android's diacritic-aware name index now gets priority before the 16-result limit. Linked raw contacts are loaded together, including when only a personal name matched. |
| #2073, #2075, #2083 | The general high-refresh report, white search bar and missing Pixel Thermometer app still need device traces. The charging animation now reuses particles and drops obsolete current readings. Its role in the reported redraw is unconfirmed. |
| #2087 | Upstream marked this a duplicate. The fork already excludes cloud credential files from Android backups and retries unreadable encrypted preferences after deleting them through Android's API. |
| #2074, #2065, #2080 | The fork offers manually ordered pins, recent apps in the drawer, and new-app sorting. A standalone history widget and install highlighting would be additional features. |
| #2060, #2072 | Upstream identified a system API limitation for notification shade dragging. #2072 has no description. |
| #2078, #2084–#2086, #2088 | Configuration import, Google Drive, new plugin interfaces and a dock filtering option are feature requests. |

[Upstream commits](https://github.com/MM2-0/Kvaesitso/compare/831a591cf...025352697) · [Upstream issue tracker](https://github.com/MM2-0/Kvaesitso/issues)
