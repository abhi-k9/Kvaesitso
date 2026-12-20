# Build a launcher plugin

## Match the launcher and SDK

Plugins are separate Android apps. The launcher discovers their content providers through
the manifest. The fork builds `:plugins:sdk` and its public dependency `:core:shared` from
the same checkout. Both use `pluginSdk` in `gradle/libs.versions.toml` (currently
`2.4.0-fork.1`). The upstream Maven artifact can differ, particularly for article search.

For an in-tree plugin, follow `plugins/markdownnotes` and add the SDK in the plugin module.

```kotlin
dependencies {
    implementation(project(":plugins:sdk"))
}
```

When migrating a query provider, use `QueryPluginConfig`. Implement `search` with
`SearchParams` and `get` with `GetParams`. Respect the network policy on each call.
See [access control](./access-control.md) before exporting a provider.

## Register a provider

Choose the base class for the provider type below and replace `MyFirstPlugin` with
your implementation. Give each provider a unique authority that remains stable across updates.

```xml
<provider android:name=".MyFirstPlugin" android:authorities="your.package.name.authority"
    android:exported="true">
    <intent-filter>
        <action android:name="de.mm20.launcher2.action.PLUGIN" />
        <category android:name="android.intent.category.DEFAULT" />
    </intent-filter>
</provider>
```

- `android:name` is the class name of your plugin class.
- `android:authorities` must be a globally unique name. It is a good practice to prefix it with your
  app's package name and add a unique suffix.
  > [!WARNING]
  > You must not change this later or things will break.
- The `<intent-filter />` lets Kvaesitso know that this content provider is a plugin.

## Next steps

Your next steps depend on the type of plugin that you want to develop:

- Weather provider
  plugin: [Weather Provider](/docs/developer-guide/plugins/plugin-types/weather.html)
- File search
  plugin: [File Search Provider](/docs/developer-guide/plugins/plugin-types/file-search.html)
- Places search
  plugin: [Places Search Provider](/docs/developer-guide/plugins/plugin-types/places-search.html)
- Contact search
  plugin: [Contact Search Provider](/docs/developer-guide/plugins/plugin-types/contact-search.html)
- [Article search provider](./plugin-types/article-search.md) for offline dictionaries and other reference material.
- Calendar provider
  plugin: [Calendar Provider](/docs/developer-guide/plugins/plugin-types/calendar.html)
