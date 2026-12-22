package de.mm20.launcher2.applications

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.RequiresApi
import de.mm20.launcher2.ktx.sendWithBackgroundPermission
import de.mm20.launcher2.search.Application

@ChecksSdkIntAtLeast(api = Build.VERSION_CODES_FULL.CINNAMON_BUN_2)
fun supportsAppLock(): Boolean =
    Build.VERSION.SDK_INT >= 37 &&
        Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.CINNAMON_BUN_2

/** Only the current launcher user can manage locks through this package manager. */
@RequiresApi(Build.VERSION_CODES_FULL.CINNAMON_BUN_2)
private fun Application.canManageAppLock(context: Context): Boolean =
    !isPrivate && user == Process.myUserHandle() &&
        context.checkSelfPermission(Manifest.permission.LOCK_APPS) == PackageManager.PERMISSION_GRANTED

/** Null means that no lock action should be displayed for this app. */
fun Application.appLockEnabled(context: Context): Boolean? {
    if (!supportsAppLock() || !canManageAppLock(context)) return null
    return try {
        val info = context.packageManager.getApplicationInfo(
            componentName.packageName,
            PackageManager.ApplicationInfoFlags.of(PackageManager.GET_APP_LOCK_INFO)
        )
        if (info.isAppLockSupported) info.isAppLockEnabled else null
    } catch (_: PackageManager.NameNotFoundException) {
        null
    } catch (_: SecurityException) {
        null
    } catch (_: UnsupportedOperationException) {
        null
    }
}

/** Returns whether Android opened the confirmation flow. The user can still cancel it. */
fun Application.requestAppLock(context: Context, enabled: Boolean): Boolean {
    if (!supportsAppLock() || !canManageAppLock(context)) return false
    return try {
        val request = context.packageManager.getEnableAppLockIntentForPackage(
            componentName.packageName, enabled
        ) ?: return false
        request.sendWithBackgroundPermission(context)
        true
    } catch (_: PendingIntent.CanceledException) {
        false
    } catch (_: SecurityException) {
        false
    } catch (_: UnsupportedOperationException) {
        false
    }
}
