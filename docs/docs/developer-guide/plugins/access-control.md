# Plugin access control

The launcher reads the provider type during discovery. The SDK checks the calling package
before it returns configuration, state or query data. The plugin stores approved package
names in its own DataStore. A grant covers the plugin package’s providers.

When a user enables a plugin, the launcher starts its permission activity for a result.
The activity verifies the caller and checks the saved grant asynchronously. A previous
grant returns success immediately after that check. A new grant takes effect after the
user chooses **Allow** and the choice has been saved. A missing caller or a failed read
ends the request without granting access.

Turning off a plugin in the launcher pauses requests. The stored permission and the
plugin’s own data remain in place. Clearing the plugin’s storage removes both.
Malformed permission data resets to an empty allowlist. A temporary read failure leaves
saved grants intact.

If you provide a settings screen for managing grants, observe `hasPermission` on
<SdkReference href="/reference/plugins/sdk/de.mm20.launcher2.sdk.permissions/-plugin-permission-manager/index.html">`PluginPermissionManager`</SdkReference>.
Its public `grantPermission` and `revokePermission` methods block until the update completes.
Call them from a worker thread.

Plugin access is separate from Android permissions. Check access to the selected documents,
accounts and services again when handling a request. For example, a user can revoke a folder
grant while the plugin is enabled.
