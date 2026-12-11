package de.mm20.launcher2.plugins

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import de.mm20.launcher2.crashreporter.CrashReporter
import de.mm20.launcher2.plugin.Plugin
import de.mm20.launcher2.plugin.contracts.PluginContract
import de.mm20.launcher2.plugin.PluginType

internal data class PluginScan(
    val plugins: List<Plugin>,
    val unavailableOwners: Map<String, String>,
)

/**
 * Discovers content providers advertising the launcher plugin action. Each authority reports
 * its own type. Record unresponsive authorities so a rescan can retain their existing settings.
 */
internal class PluginScanner(
    private val context: Context,
) {
    fun findPlugins(): PluginScan {
        val contentResolvers = context.packageManager.queryIntentContentProviders(
            Intent("de.mm20.launcher2.action.PLUGIN"),
            PackageManager.GET_META_DATA,
        )
        val plugins = mutableListOf<Plugin>()

        val unavailableOwners = mutableMapOf<String, String>()
        for (cr in contentResolvers) {
            val providerInfo = cr.providerInfo ?: continue
            val authority = providerInfo.authority ?: continue
            try {
                val bundle = context.contentResolver.call(
                    Uri.Builder()
                        .scheme("content")
                        .authority(authority)
                        .build(),
                    PluginContract.Methods.GetType,
                    null,
                    null,
                )
                if (bundle == null) {
                    unavailableOwners[authority] = providerInfo.packageName
                    continue
                }
                val type = bundle.getString("type")
                    ?.let {
                        try {
                            PluginType.valueOf(it)
                        } catch (e: IllegalArgumentException) {
                            Log.e("MM20", "Invalid plugin type: $it")
                            null
                        }
                    } ?: continue
                plugins.add(
                    Plugin(
                        label = providerInfo.metaData?.getString("de.mm20.launcher2.plugin.label")
                            ?: cr.loadLabel(context.packageManager).toString(),
                        description = providerInfo.metaData?.getString("de.mm20.launcher2.plugin.description"),
                        packageName = providerInfo.packageName,
                        className = providerInfo.name,
                        type = type,
                        authority = authority,
                        enabled = false,
                    )
                )
            } catch (e: Exception) {
                CrashReporter.logException(e)
                unavailableOwners[authority] = providerInfo.packageName
            }
        }

        return PluginScan(plugins, unavailableOwners)
    }
}