Some plugins need to be configured before they can be used. For example, users might need to connect an account, or provide an API key.

If your plugin has such requirements, you can override

```kt
suspend fun getPluginState(): PluginState
```

This method can either return <SdkReference href="/reference/plugins/sdk/de.mm20.launcher2.sdk/-plugin-state/-ready/index.html">`PluginState.Ready`</SdkReference>, or <SdkReference href="/reference/plugins/sdk/de.mm20.launcher2.sdk/-plugin-state/-setup-required/index.html">`PluginState.SetupRequired`</SdkReference>.

- `PluginState.Ready` can have a status `text` to describe what the plugin does in its current configuration. For example _"Search {username}'s files on {service}_". This overrides the plugin's [description](/docs/developer-guide/plugins/metadata#description-1).
- `PluginState.SetupRequired` needs to have a `setupActivity` Intent that starts the setup. You can also provide a `message` to describe what kind of setup needs to be performed. For example _"Sign in with {service} to search files on {service}"_

> [!IMPORTANT]
> The launcher uses this state to display setup instructions. Check permissions, account
> availability and other prerequisites in each operation too. They can change after discovery.
