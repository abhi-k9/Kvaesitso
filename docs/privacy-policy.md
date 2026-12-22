# Privacy Policy

This policy explains what data we collect, how we use it, and the measures we take to protect it.

## 1. Data Collection

Kvaesitso collects and processes data to deliver essential features and improve your experience.
The launcher keeps its working data in private app storage. Enabled integrations, plugins,
Android backup settings and actions such as sharing or exporting can move data outside the app.

#### **Data Collected by Kvaesitso**

- **Installed apps:** App names and launcher activities help identify apps and restore pins.
  When you open an app’s actions, Kvaesitso can check whether Android supports App lock
  for that app and whether it is enabled. Android handles authentication. The launcher
  does not save your credentials or the lock state.
- **App usage:** Frequency of app launches.
- **Location:** Your current location for weather forecasts (only if you enable automatic location
  and grant location permissions).
- **Searchable data:**
    - **Apps and shortcuts**: Data for indexing installed apps and shortcuts.
    - **Calendar events**: Title, time, location, attendees, and description.
    - **Contacts**: Name, phone numbers, email addresses, and photos.
    - **Local files:** File names, paths, sizes, types, metadata (e.g., EXIF, ID3 tags), and
      thumbnails.
    - **Linked notes** keep a local copy and can write edits to the file you choose. The document
      provider may synchronize the file with its own service.
    - **Cloud files:** Metadata for supported cloud services (e.g., file name, size, owner).
- **Media playback metadata:** Details about currently playing media.
- **Crash and error reports:** Debugging information to identify and resolve issues.
- **Connected accounts:** Credentials for authorized third-party integrations (e.g., Nextcloud,
  Owncloud).

## 2. How We Use Your Data

- **Local Data Use:** Local processing supports search, ranking and cached forecasts.
- **Crash Reporting:** Crash data is used to debug and improve the app. Reports are stored locally
  and shared only if you choose to do so.
- **Search Functionality:** Search results are generated locally. For third-party services, search
  queries may be sent to their servers (e.g., weather providers, Wikipedia).

## 3. Data Protection

We take measures to ensure your data is secure:

- **Local Storage:** The launcher stores settings and cached results in app-private directories.
- **Your Control:** You can delete all app data at any time by uninstalling the app or clearing its
  storage.

## 4. Built-In Integrations

Kvaesitso includes built-in integrations that may connect to external services. These are optional
and can be enabled or disabled in the app settings.

### Weather Providers

Kvaesitso integrates with several weather providers:

- **OpenWeatherMap, MET Norway, HERE, Bright Sky (Deutscher Wetterdienst):** Location data (current
  or manually set) is transmitted periodically to these services to provide accurate weather
  forecasts.
- Each provider’s privacy policy applies.

### Wikipedia

When enabled, search queries are sent to Wikipedia servers to display search results. Wikipedia’s
privacy policy applies.

## 5. Plugins

Kvaesitso supports plugins that extend the app's functionality. These plugins can be first-party (
developed by Kvaesitso developers) or third-party (developed by external developers). Plugins are
optional and can be enabled or disabled in the app settings.

### Data Shared with Plugins

When you enable a plugin, the following data may be shared with it, depending on the plugin’s
functionality:

- **Search Queries:** The search queries you enter into the app’s search bar may be shared with
  plugins
  to generate results.
- **Location Data:** If a plugin requires location information (such as a weather or places search
  plugin), your current location may be shared with that plugin (only if you have granted location
  permissions).

### Data Stored by Kvaesitso

Kvaesitso may store copies of the data it receives from plugins locally in its own local storage
directory. This data is used to enhance performance and provide offline access.

### Plugin Policies

For more detailed information on how data is handled by specific first-party plugins, please refer
to **Appendix A: Plugin Policies**.

For third-party plugins, please consult the respective plugin's privacy policy for additional
details on data usage and protection.

## 6. Crash Reports

Reports stay in private storage excluded from Android Auto Backup. The launcher cleans up
reports older than seven days on startup. Reports can contain stack traces, exception messages,
the app version and Android version. Exception text can contain private information.

The issue button opens GitHub without putting the report in the URL. Review and redact any
content before copying, pasting or sharing it. Public issues are subject to GitHub’s privacy policy.

The debug log viewer keeps up to 2,000 lines from the launcher process in memory.
Sharing exports that snapshot. A heap dump can include the contents of app memory.
Only share diagnostics with someone you trust. Generated files use individual read
grants. On subsequent exports the launcher removes copies older than a day from its cache.

## 7. Your Rights and Control

Clearing storage or uninstalling the launcher removes its private data. Manage exported
backups, data shared with other apps, plugin storage and remote accounts separately.
You can disable optional integrations and plugins in settings.

## Appendix A: Plugin Policies

### Optional plugins distributed with this fork

Each plugin is a separate Android app. The launcher needs permission from the plugin to query it.
The package switch stops new search and weather requests. It does not erase the plugin’s storage,
previously cached launcher results or Android folder permissions. Clear the relevant app’s storage
or uninstall it to remove its private data.

| Plugin | Data used and where it goes | What stays on the device |
| --- | --- | --- |
| Open-Meteo | Forecast requests send coordinates to Open-Meteo. Place searches send the place name and language to its geocoding service. The system geocoder may handle fallback lookups. | The launcher stores the chosen location and cached forecasts. Change the location or clear the weather cache in weather settings. |
| Calendar Feeds | The plugin contacts the subscription host and may follow redirects. A subscription URL can include a private token. Use HTTPS because plain HTTP is unencrypted. Search terms are matched locally. Calendar sync can run when online search is off. | The plugin keeps feed URLs, names, colors, downloaded calendars and refresh status in private storage. Deleting a feed removes its copy. Saved event copies in the launcher are separate. |
| Markdown Notes | Android grants read access to the selected folder and subfolders. Search runs locally. A viewer gets read access to the selected note. A cloud document provider may sync it independently. | The plugin persists the folder selection and read grant. The search index is held in memory. Disconnect the folder to release access. Saved references include document identifiers. |
| Offline Dictionary | The plugin copies the selected SLOB file into its own storage. It searches entries and opens definitions locally. | The imported file remains until replaced or removed. Decoded text and a recently used data block may be held in memory. Saved references identify a dictionary and entry. |

All four plugin apps opt out of Android cloud backup and device transfer.
Markdown Notes and Offline Dictionary have no internet permission. Other apps you choose to open a
result with have their own permissions and privacy policies.
