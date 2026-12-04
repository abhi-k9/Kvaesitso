---
sidebar_position: 3
---

# Modules

## Follow a launcher action

- **Typing a query.** Start at `SearchVM` in `:app:ui`. `SearchServiceImpl` in
  `:services:search` starts the enabled repositories and combines results with
  custom labels and tags. For local contacts, `AndroidContactProvider` in
  `:data:contacts` collects aggregate contact IDs from Android's name index,
  substring matches and organizations. It expands linked raw contacts before
  reading phone numbers and actions. One visible contact can span several accounts.
- **Opening the drawer.** `SearchFavoritesVM` passes the pinned, recent and
  frequent quotas to `FavoritesService`. Room orders candidates in `SearchableDao`.
  `SavableSearchableRepositoryImpl` resolves each stored key through its registered
  deserializer. Private Space lock changes also trigger resolution because
  Android can change what a stored app reveals while its database row stays the
  same. Pins take priority when the service removes duplicates.
- **Scrolling widgets.** `SharedLauncherActivity` builds the scaffold and maps
  gestures to components. Two gestures targeting the same widget page share
  its component within one window. A launcher on a second display gets its own
  scroll and edit state. The widget repository uses the target's stable ID to
  share the saved widget configuration across both windows.

## Gradle modules

- `:app`:
    - `:app`: Packages the launcher and registers its Koin modules in `LauncherApplication`.
    - `:ui`: Implements the launcher, settings and widgets in Jetpack Compose.
- `:services`: Higher level APIs for the app's business logic. Each module represents a specific
  functionality of the launcher
    - `:accounts`: Common APIs to manage different account types (Nextcloud, Owncloud)
    - `:backup`: Backup and restore functionality
    - `:badges`: Provide different types of badges that are displayed on app icons
    - `:favorites`: Handles pinned items and item visibility
    - `:feed`: Connects a launcher window to an installed feed provider.
    - `:global-actions`: Handles global system actions like turning the screen off, and opening the
      notification drawer
    - `:icons`: Used to retrieve icons for items. Handles icon packs, themed icons and also custom
      icons (on a higher level)
    - `:music`: Manage media sessions and extract metadata
    - `:plugins`: Lists, enables and disables installed plugins.
    - `:search`: Runs enabled search providers and aggregates their results
    - `:tags`: Edit, copy and delete tags
    - `:widgets`: High-level APIs to manage widgets
- `:data`: Lower level APIs. Usually, these modules implement interfaces from the `:core:base`
  module, so that `:services` don't need to depend on `:data` modules directly.
    - `:applications`: Implements APIs for app grid and app search
    - `:appshortcuts`: Implements app shortcuts (search and shortcuts)
    - `:calendar`: Implements calendar search
    - `:calculator`: Implements the calculator.
    - `:contacts`: Implements contact search
    - `:currencies`: APIs to fetch currency conversion rates, used by `:data:unitconverter`
    - `:customattrs`: common (low-level) APIs to store per-app customizations (custom labels, custom
      icons, tags)
    - `:database`: The launcher database, uses AndroidX Room
    - `:files`: Implements file search
    - `:i18n`: Locale-aware normalization used by search.
    - `:locations`: Implements location search
    - `:search-actions`: Stores search actions and classifies input for them.
    - `:themes`: Stores color, shape, typography and transparency schemes.
    - `:searchable`: Save and restore launcher items, usage history, pins and visibility
    - `:notifications`: APIs to read notifications. Contains the app's `NotificationListenerService`
    - `:plugins`: Low level plugin APIs.
    - `:unitconverter`: Implements unit and currency converter.
    - `:weather`: APIs to fetch weather data
    - `:websites`: Implements website search
    - `:widgets`: CRUD operations to store and retrieve widgets in/from the database
    - `:wikipedia`: Implements Wikipedia search
- `:core`
    - `:base`: Interface definitions for the most commonly used data types. Commonly used data
      classes, helper functions and utilities.
    - `:compat`: Compatibility helpers for old Android versions
    - `:crashreporter`: Crash reporter; based on https://github.com/MindorksOpenSource/CrashReporter
    - `:devicepose`: Location and positioning APIs.
    - `:i18n`: All resources that require localization. Mainly strings but can also be used for icon
      resources if they need localization.
    - `:ktx`: Commonly used Kotlin extension functions
    - `:permissions`: Request and observe permission status for this app
    - `:preferences`: Store user preferences; uses AndroidX Datastore
    - `:profiles`: Manage user profiles on the device
    - `:shared`: Contracts and data types used by the launcher and plugin SDK.
- `:libs`: Somewhat standalone modules and 3rd party libraries that do not depend on `:core:base`
    - `:address-formatter`: Fork of https://github.com/woheller69/AndroidAddressFormatter (because
      the upstream library is only available as a `-SNAPSHOT` version)
    - `:material-color-utilities`: This
      library: https://github.com/material-foundation/material-color-utilities (not available as
      Gradle package yet)
    - `:nextcloud`: Nextcloud APIs and Nextcloud sign-in; used by `:accounts` and `:files`
    - `:owncloud`: Owncloud APIs and Owncloud sign-in; used by `:accounts` and `:files`
    - `:webdav`: common APIs for WebDAV search, used by `:nextcloud` and `:owncloud`

- `:plugins`
    - `:sdk`: The developer API for plugin implementations.
    - `:calendarfeeds`: The installable calendar feed provider.
    - `:openmeteo`: The installable Open-Meteo weather provider.

Most of the modules have a `Module.kt` file in their root which contains Koin definitions to make
the APIs accessible to other modules.
