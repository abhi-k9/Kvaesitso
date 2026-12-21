# Plugins

The launcher supports six provider types. Weather providers supply forecasts. File, place, article and
contact providers add search results. Calendar providers supply events to search and the calendar widget.

## Install and activate a plugin

1. Download the plugin APK from the [same fork release](https://github.com/abhi-k9/Kvaesitso/releases/latest)
   as your launcher. Install it as a separate Android app.
2. Open **Settings > Plugins** in the launcher. Select the plugin and turn it on. If Android
   opens the provider’s permission screen, grant access only if you trust the provider.
3. Open the plugin’s settings to choose its data source. Follow any setup prompt on the page.
4. Turn on the search sources you want on the plugin page. For weather, choose the provider
   under **Settings > Integrations > Weather**. Calendar widgets have their own calendar selection.

<img src="/img/plugin-configuration.png" width="300" alt="Plugin setup prompt"/>

## Pausing a plugin

Turn off the plugin in **Settings > Plugins** to stop new searches and weather requests.
The launcher remembers which sources you selected. Turning off just a search source leaves
other uses available, such as showing subscribed calendars in a widget. Previously saved
results and forecasts can remain visible. To remove local data, use the plugin's own settings
or clear its storage in Android.

## Available plugins

The fork packages four optional plugins with the launcher. Install the APK for the feature you
want, open **Settings > Plugins**, select the plugin and grant access.

- **Open-Meteo** supplies hourly forecasts and daily highs and lows without an API key. Open the
  plugin's weather integration settings, select Open-Meteo and choose a location.
- **Calendar Feeds** shows events from ICS subscriptions. Open the plugin settings and add an HTTPS
  or webcal address. After saving, check the upcoming event preview. Enable the provider for calendar
  search or select its calendars in the widget settings. If a refresh fails, the feed row shows the
  error and a **Retry** button. The previous complete download remains available offline.

  The plugin checks a feed when you use it and the saved copy is over six hours old. A
  calendar widget can trigger this check even with online search off. A failed automatic check
  delays the next attempt by five minutes, doubling up to six hours. **Retry** and **Update now**
  bypass this wait. Search shows up to 300 results across feeds. For a subscription with a private
  link, use HTTPS and keep the URL private.
- **Markdown Notes** searches a local folder and its subfolders. Choose the folder in the plugin
  settings, then enable its file-search switch on the plugin page. Results match filenames, the
  first level-one heading or front-matter title, headings, and inline or front-matter tags. Search
  for `#work` to match a tag. A result opens in a compatible viewer or editor with read access to
  that note. The plugin checks for edits on the next search after one minute and reuses metadata
  for unchanged notes. **Refresh index** forces a full scan. Up to 50 matches are shown.

  **Disconnect folder** releases the folder permission. If the folder becomes unavailable, choose
  the same folder again and refresh the index. A saved reference can work again when the original
  document ID becomes available. Moving a file to another provider can change its ID.

- **Offline Dictionary** searches one imported SLOB dictionary by headword or prefix. In the
  plugin settings, tap **Choose a SLOB dictionary** and select a single-file `.slob` dictionary.
  Turn on **Dictionary entries** under **Articles** on the launcher’s plugin page. Type a word
  with network search off and tap a result to read the entry. The dictionary APK needs no
  internet permission. The plugin keeps a private copy, so allow enough space for the file.
  Import another dictionary to switch, or tap **Remove imported copy** to free the space.

  The reader supports uncompressed, zlib, bzip2 and raw LZMA2 dictionaries. It displays text
  and HTML definitions as readable text. Embedded media and split-volume dictionaries are
  unsupported. The reader accepts bins up to 16 MiB and text entries up to 2 MiB.

[Download the fork's launcher and plugin APKs](https://github.com/abhi-k9/Kvaesitso/releases/latest)

### Other providers

These projects are distributed separately. Check their own release and compatibility notes.

- **OneDrive plugin**: adds OneDrive file
  search [[GitHub]](https://github.com/Kvaesitso/Plugin-OneDrive) [[Download]](https://fdroid.mm20.de/app/de.mm20.launcher2.plugin.onedrive)
- **OpenWeatherMap plugin**: adds OpenWeatherMap weather
  provider [[GitHub]](https://github.com/Kvaesitso/Plugin-OpenWeatherMap) [[Download]](https://fdroid.mm20.de/app/de.mm20.launcher2.plugin.openweathermap)
- **HERE plugin**: weather data, places, and departure times from
  HERE [[GitHub]](https://github.com/Kvaesitso/Plugin-HERE) [[Download]](https://fdroid.mm20.de/app/de.mm20.launcher2.plugin.here)
- **Foursquare plugin** searches for places on
  Foursquare [[GitHub]](https://github.com/Kvaesitso/Plugin-Foursquare) [[Download]](https://fdroid.mm20.de/app/de.mm20.launcher2.plugin.foursquare)
- **Public Transport** adds nearby stops and departures to places search. Select a regional
  provider in the plugin settings and enable location search in the launcher.
  [GitHub](https://github.com/shtrophic/KvaesitsoPublicTransport) · [Download](https://github.com/shtrophic/KvaesitsoPublicTransport/releases)
- **Meteo.lt**: weather data from [meteo.lt](https://meteo.lt), for Lithuania [[GitHub]](https://github.com/leekleak/KvaesitsoMeteoLT) [[Download]](https://github.com/leekleak/KvaesitsoMeteoLT/releases)

### Built-in integrations

Kvaesitso integrates with Breezy Weather and Tasks.org directly. Choose Breezy Weather in the
launcher’s weather settings. For Tasks.org, grant task access and select the task lists you want
in search or the calendar widget. Both integrations work without a separate plugin APK.

## Plugin development

If you are a developer and you are interested in developing your own plugin for the launcher,
you can find more information in the [developer guide](/docs/developer-guide/plugins/get-started).
