package de.mm20.launcher2.applications

import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserManager
import de.mm20.launcher2.search.SearchableKeyMigrator
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppSerializationTest {
    private val owner = Process.myUserHandle()
    private val launcherApps = mockk<LauncherApps>()
    private val users = mockk<UserManager> {
        every { getSerialNumberForUser(owner) } returns 0L
    }
    private val context = mockk<Context> {
        every { getSystemService(LauncherApps::class.java) } returns launcherApps
        every { getSystemService(UserManager::class.java) } returns users
        every { getSystemService(Context.USER_SERVICE) } returns users
    }
    private val apps = mockk<AppRepository>()
    private val migrator = mockk<SearchableKeyMigrator>(relaxUnitFun = true)
    private val deserializer = LauncherAppDeserializer(context, migrator, apps)

    private fun app(name: String, target: String? = "Main"): LauncherApp {
        val info = mockk<LauncherActivityInfo> {
            every { componentName } returns ComponentName("example", name)
            every { user } returns owner
            every { label } returns "Example"
            every { applicationInfo } returns ApplicationInfo()
            every { activityInfo } returns ActivityInfo().apply { targetActivity = target }
        }
        return LauncherApp(info, "1", userSerialNumber = 0)
    }

    @Test
    fun disabledAliasMigratesToTheOnlyMatchingTargetWithoutResolvingTheOldIcon() = runBlocking {
        val saved = LauncherAppSerializer().serialize(app("Blue"))
        val current = app("Green")
        every { apps.getLoadedApps("example", owner) } returns listOf(app("Settings", null), current)

        assertNull(deserializer.deserialize(saved))
        coVerify(exactly = 1) { migrator.merge("app://example:Blue", current) }
        verify(exactly = 0) { launcherApps.resolveActivity(any(), any()) }
        assertEquals("app://example:Green", current.key)
        assertEquals("app://example:Green:12", appKey(current.componentName, 12))
    }

    @Test
    fun distinctAliasesStaySeparateAndAmbiguousOrUnrelatedTargetsNeverMerge() = runBlocking {
        val blue = app("Blue")
        val green = app("Green")
        val saved = LauncherAppSerializer().serialize(blue)
        every { apps.getLoadedApps("example", owner) } returnsMany listOf(
            listOf(green, blue), listOf(green, app("Red")), listOf(app("Settings", null))
        )
        assertSame(blue, deserializer.deserialize(saved))
        assertNull(deserializer.deserialize(saved))
        assertNull(deserializer.deserialize(saved))
        coVerify(exactly = 0) { migrator.merge(any(), any()) }
    }

    @Test
    fun olderRecordsUseTheExactComponentAndCanFollowItIntoAnAlias() = runBlocking {
        val saved = """{"package":"example","activity":"Main"}"""
        val main = app("Main", null)
        val alias = app("Green")
        every { apps.getLoadedApps("example", owner) } returnsMany listOf(listOf(main), listOf(alias))
        assertSame(main, deserializer.deserialize(saved))
        assertNull(deserializer.deserialize(saved))
        coVerify { migrator.merge(main.key, alias) }
    }
}
