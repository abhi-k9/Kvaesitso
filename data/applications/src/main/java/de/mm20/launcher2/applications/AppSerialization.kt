package de.mm20.launcher2.applications

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserManager
import androidx.core.content.getSystemService
import de.mm20.launcher2.ktx.getSerialNumber
import de.mm20.launcher2.ktx.isAtLeastApiLevel
import de.mm20.launcher2.search.Application
import de.mm20.launcher2.search.SavableSearchable
import de.mm20.launcher2.search.SearchableDeserializer
import de.mm20.launcher2.search.SearchableKeyMigrator
import de.mm20.launcher2.search.SearchableSerializer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

// Main-profile keys have always omitted the user serial. Keep the alias in the key so
// distinct launcher entries for the same target retain separate icons and customizations.
internal fun appKey(component: ComponentName, profileSerial: Long?): String {
    val base = "${Application.Domain}://${component.packageName}:${component.className}"
    return if (profileSerial == null) base else "$base:$profileSerial"
}

private fun serializeApp(component: ComponentName, serial: Long, target: String?): String =
    JSONObject()
        .put("package", component.packageName)
        .put("activity", component.className)
        .put("user", serial)
        .putOpt("targetActivity", target)
        .toString()

internal class LockedPrivateProfileAppSerializer : SearchableSerializer {
    override fun serialize(searchable: SavableSearchable): String {
        searchable as LockedPrivateProfileApp
        return serializeApp(searchable.componentName, searchable.userSerialNumber, searchable.targetActivity)
    }

    override val typePrefix: String
        get() = Application.Domain
}

class LauncherAppSerializer : SearchableSerializer {
    override fun serialize(searchable: SavableSearchable): String {
        searchable as LauncherApp
        return serializeApp(searchable.componentName, searchable.userSerialNumber, searchable.targetActivity)
    }

    override val typePrefix: String
        get() = Application.Domain
}

class LauncherAppDeserializer(
    val context: Context,
    private val keyMigrator: SearchableKeyMigrator,
    private val appRepository: AppRepository,
) : SearchableDeserializer {
    override suspend fun deserialize(serialized: String): SavableSearchable? {
        val json = JSONObject(serialized)
        val launcherApps = context.getSystemService<LauncherApps>()!!
        val userManager = context.getSystemService<UserManager>()!!
        val userSerial = json.optLong("user", -1L)
        // The serial number of the launcher's own user is cached, so most apps don't need to
        // ask Android for their user
        val myUser = Process.myUserHandle()
        val user = when (userSerial) {
            -1L, myUser.getSerialNumber(context) -> myUser
            else -> userManager.getUserForSerialNumber(userSerial) ?: return null
        }

        val pkg = json.getString("package")
        val activity = json.getString("activity")

        val componentName = ComponentName(pkg, activity)
        val target = (json.opt("targetActivity") as? String)?.takeIf { it.isNotBlank() }

        // The launcher's own user is never a private space
        if (isAtLeastApiLevel(35) && user != myUser) {
            val launcherUser = launcherApps.getLauncherUserInfo(user) ?: return null
            if (launcherUser.userType == UserManager.USER_TYPE_PROFILE_PRIVATE && userManager.isQuietModeEnabled(
                    user
                )
            ) {
                return LockedPrivateProfileApp(
                    label = context.getString(R.string.app_label_locked_profile),
                    componentName = componentName,
                    user = user,
                    userSerialNumber = userSerial,
                    targetActivity = target,
                )
            }
        }

        val activities = appRepository.getLoadedApps(pkg, user)?.filterIsInstance<LauncherApp>()
            ?: withContext(Dispatchers.IO) {
                launcherApps.getActivityList(pkg, user).map { LauncherApp(context, it) }
            }
        activities.firstOrNull { it.componentName == componentName }?.let { return it }

        // A disabled alias may no longer resolve. Never guess between multiple entries for
        // the same target. Older records may only have a resolvable, renamed activity.
        fun resolve() = launcherApps.resolveActivity(Intent().setComponent(componentName), user)
        if (activities.isEmpty()) return resolve()?.let { LauncherApp(context, it) }

        val replacement = when {
            target != null -> activities.singleOrNull {
                (it.targetActivity ?: it.componentName.className) == target
            }
            else -> activities.singleOrNull { it.targetActivity == activity }
                ?: activities.singleOrNull()?.takeIf { resolve() != null }
        }
        if (replacement != null) {
            val oldKey = appKey(componentName, userSerial.takeIf { user != myUser })
            keyMigrator.merge(oldKey, replacement)
        }
        // The merged row is emitted by Room under the replacement key.
        return null
    }
}
