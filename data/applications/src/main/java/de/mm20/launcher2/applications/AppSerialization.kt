package de.mm20.launcher2.applications

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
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

        fun resolve() = launcherApps.resolveActivity(Intent().setComponent(componentName), user)
        if (activities.isEmpty()) return resolve()?.let { LauncherApp(context, it) }

        // Before the target was saved, the old component could itself have been the target.
        // PackageManager only sees the current user, never use it to infer another profile's alias.
        val oldTarget = when {
            target != null -> target
            activities.any { it.targetActivity == activity } -> activity
            user == myUser && isAtLeastApiLevel(31) -> disabledAliasTarget(componentName)
            else -> null
        }
        val replacement = if (oldTarget != null) {
            activities.singleOrNull { (it.targetActivity ?: it.componentName.className) == oldTarget }
        } else {
            // Preserve the existing fallback for renamed, still resolvable activities.
            activities.singleOrNull()?.takeIf { resolve() != null }
        }
        if (replacement != null) {
            val oldKey = appKey(componentName, userSerial.takeIf { user != myUser })
            keyMigrator.merge(oldKey, replacement)
        }
        // The merged row is emitted by Room under the replacement key.
        return null
    }

    private suspend fun disabledAliasTarget(component: ComponentName): String? =
        withContext(Dispatchers.IO) {
            try {
                context.packageManager.getActivityInfo(
                    component, PackageManager.MATCH_DISABLED_COMPONENTS
                ).targetActivity
            } catch (_: PackageManager.NameNotFoundException) {
                null
            }
        }
}
