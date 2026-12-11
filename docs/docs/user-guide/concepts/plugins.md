# Plugins

Plugins are a way to extend the launcher's functionality. Plugins act as data providers for several
launcher components.

The launcher supports five provider types. Weather providers supply forecasts. File, place and
contact providers add search results. Calendar providers supply events to search and the calendar widget.

## Usage

### Installation

Plugins are installed the same way as any other app. You can either download them from an app store,
or install them manually as APK files.

### Activation

After the plugin has been installed, it needs to be activated in the launcher settings. To do this,
go to settings > plugins, tap on the plugin you want to activate, and enable it. The plugin will
show a permission dialog. Tap on "Allow" to give the launcher the necessary permission to access
the plugin's data.

Next, you may or may not need to perform steps to configure the plugin. For example, a plugin might
require you to sign in with an account in order to use it. A banner is shown when additional
configuration steps are needed:

<img src="/img/plugin-configuration.png" width="300"/>

Last but not least, you need to enable the plugin functionalities that you want to use.

For weather plugins, you need to change the weather integration settings to use the plugin as
weather provider.

For search plugins, you need to enable the search provider in search settings. Shortcuts to these
settings are available on the plugin's settings page.

## Available plugins

The fork publishes three optional plugins with the launcher. Install the APK for the feature you
want, open **Settings > Plugins**, select the plugin and grant access.

- **Open-Meteo** supplies hourly forecasts and daily highs and lows without an API key. Open the
  plugin's weather integration settings, select Open-Meteo and choose a location.
- **Calendar Feeds** shows events from ICS subscriptions. Open the plugin settings and add an HTTPS
  or webcal address. After saving, check the upcoming event preview. Enable the provider for calendar
  search or select its calendars in the widget settings. If a refresh fails, the feed row shows the
  error and a Retry button. The previous download remains available offline.
- **Markdown Notes** searches a local folder and its subfolders. Choose the folder in the plugin
  settings, then enable its file-search switch on the plugin page. Results match filenames, the
  first level-one heading or front-matter title, headings, and inline or front-matter tags. Search
  for `#work` to match a tag. A result opens in a compatible viewer or editor with read access to
  that note. Use **Refresh index** after editing to see changes immediately. **Disconnect folder**
  removes access.

[Download the fork's launcher and plugin APKs](https://github.com/abhi-k9/Kvaesitso/releases/latest)

Other providers include the following plugins.

- **OneDrive plugin**: adds OneDrive file
  search [[GitHub]](https://github.com/Kvaesitso/Plugin-OneDrive) [[Download]](https://fdroid.mm20.de/app/de.mm20.launcher2.plugin.onedrive)
- **OpenWeatherMap plugin**: adds OpenWeatherMap weather
  provider [[GitHub]](https://github.com/Kvaesitso/Plugin-OpenWeatherMap) [[Download]](https://fdroid.mm20.de/app/de.mm20.launcher2.plugin.openweathermap)
- **Breezy Weather plugin**: forwards weather data from Breezy Weather to
  Kvaesitso [[GitHub]](https://github.com/Kvaesitso/Plugin-BreezyWeather) [[Download]](https://fdroid.mm20.de/app/de.mm20.launcher2.plugin.breezyweather)
- **HERE plugin**: weather data, places, and departure times from
  HERE [[GitHub]](https://github.com/Kvaesitso/Plugin-HERE) [[Download]](https://fdroid.mm20.de/app/de.mm20.launcher2.plugin.here)
- **Foursquare plugin**: weather data, places, and departure times from
  Foursquare [[GitHub]](https://github.com/Kvaesitso/Plugin-Foursquare) [[Download]](https://fdroid.mm20.de/app/de.mm20.launcher2.plugin.foursquare)
- **Tasks.org plugin**: tasks from the Tasks.org app [[GitHub]](https://github.com/Kvaesitso/Plugin-TasksOrg) [[Download]](https://fdroid.mm20.de/app/de.mm20.launcher2.plugin.tasks)
- **Public transport plugin**: public transport data from several sources, based on
  [schildbach/public-transport-enabler](https://github.com/schildbach/public-transport-enabler) [[GitHub]](https://github.com/shtrophic/KvaesitsoPlugin-PublicTransport) [[Download]](https://github.com/shtrophic/KvaesitsoPlugin-PublicTransport/releases)
- **Meteo.lt**: weather data from [meteo.lt](https://meteo.lt), for Lithuania [[GitHub]](https://github.com/leekleak/KvaesitsoMeteoLT) [[Download]](https://github.com/leekleak/KvaesitsoMeteoLT/releases)

## Plugin development

If you are a developer and you are interested in developing your own plugin for the launcher,
you can find more information in the [developer guide](/docs/developer-guide/plugins/get-started).
