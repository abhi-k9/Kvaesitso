package de.mm20.launcher2.applications

import android.Manifest
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Process
import android.os.UserHandle
import de.mm20.launcher2.search.Application
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AppLockTest {
    private val owner = mockk<UserHandle>()
    private val manager = mockk<PackageManager>()
    private val context = mockk<Context> {
        every { checkSelfPermission(Manifest.permission.LOCK_APPS) } returns PackageManager.PERMISSION_GRANTED
        every { packageManager } returns manager
    }
    private val app = mockk<Application> {
        every { user } returns owner
        every { isPrivate } returns false
        every { componentName } returns mockk<ComponentName> {
            every { packageName } returns "example"
        }
    }

    @Before
    fun setUp() {
        mockkStatic(::supportsAppLock)
        mockkStatic(Process::class, PackageManager.ApplicationInfoFlags::class)
        every { supportsAppLock() } returns true
        every { Process.myUserHandle() } returns owner
        every { PackageManager.ApplicationInfoFlags.of(PackageManager.GET_APP_LOCK_INFO) } returns mockk()
    }

    @After
    fun tearDown() {
        unmockkStatic(Process::class, PackageManager.ApplicationInfoFlags::class)
        unmockkStatic(::supportsAppLock)
    }

    @Test
    fun unsupportedSystemsOtherProfilesAndMissingPermissionNeverReachThePackageManager() {
        fun unavailable() {
            assertNull(app.appLockEnabled(context))
            assertFalse(app.requestAppLock(context, true))
        }
        every { supportsAppLock() } returns false
        unavailable()
        every { supportsAppLock() } returns true
        every { app.user } returns mockk()
        unavailable()
        every { app.user } returns owner
        every { app.isPrivate } returns true
        unavailable()
        every { app.isPrivate } returns false
        every { context.checkSelfPermission(Manifest.permission.LOCK_APPS) } returns PackageManager.PERMISSION_DENIED
        unavailable()
        verify(exactly = 0) { context.packageManager }
    }

    @Test
    fun readsCurrentStateAndHidesUnsupportedOrRemovedApps() {
        val info = ApplicationInfo()
        every { manager.getApplicationInfo("example", any<PackageManager.ApplicationInfoFlags>()) } returns info
        assertNull(app.appLockEnabled(context))
        info.isAppLockSupported = true
        assertEquals(false, app.appLockEnabled(context))
        info.isAppLockEnabled = true
        assertEquals(true, app.appLockEnabled(context))
        every { manager.getApplicationInfo("example", any<PackageManager.ApplicationInfoFlags>()) } throws
            PackageManager.NameNotFoundException()
        assertNull(app.appLockEnabled(context))
    }

    @Test
    fun delegatesToAndroidAndHandlesStaleRequestsAndRoleLoss() {
        val request = mockk<PendingIntent>(relaxUnitFun = true)
        every { manager.getEnableAppLockIntentForPackage("example", true) } returns request
        assertTrue(app.requestAppLock(context, true))
        verify(exactly = 1) { request.send(context, 0, null) }
        every { request.send(context, 0, null) } throws PendingIntent.CanceledException()
        assertFalse(app.requestAppLock(context, true))
        every { manager.getEnableAppLockIntentForPackage("example", false) } returns null
        assertFalse(app.requestAppLock(context, false))
        every { manager.getEnableAppLockIntentForPackage("example", false) } throws SecurityException()
        assertFalse(app.requestAppLock(context, false))
    }
}
