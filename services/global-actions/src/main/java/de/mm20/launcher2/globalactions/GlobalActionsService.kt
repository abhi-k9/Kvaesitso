package de.mm20.launcher2.globalactions

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.Build

/**
 * Routes launcher gestures to Android system actions. Panel gestures first try the status bar
 * service. The connected accessibility service supplies the fallback and actions such as
 * screen lock.
 */
class GlobalActionsService(private val context: Context) {
    fun openNotificationDrawer() {
        try {
            expandPanel("expandNotificationsPanel")
        } catch (e: Exception) {
            LauncherAccessibilityService.getInstance()?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
        }
    }

    fun lockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            LauncherAccessibilityService.getInstance()?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
        }
    }

    fun openQuickSettings() {
        try {
            expandPanel("expandSettingsPanel")
        } catch (e: Exception) {
            LauncherAccessibilityService.getInstance()?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)
        }
    }

    fun openPowerDialog() {
        LauncherAccessibilityService.getInstance()?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_POWER_DIALOG)
    }

    fun openRecents() {
        LauncherAccessibilityService.getInstance()?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)
    }

    private fun expandPanel(method: String) {
        val statusBarService = context.getSystemService("statusbar")
        Class.forName("android.app.StatusBarManager").getMethod(method).invoke(statusBarService)
    }
}
