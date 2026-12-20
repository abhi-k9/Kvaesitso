package de.mm20.launcher2.crashreporter

import android.content.Context
import android.os.Build
import android.util.Log
import com.balsikandar.crashreporter.CrashReporter
import com.balsikandar.crashreporter.utils.CrashUtil
import com.balsikandar.crashreporter.utils.ReportFiles
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

object CrashReporter {
    fun logException(e: Exception) {
        if (e is CancellationException) return
        CrashReporter.logException(e)
        // Exception messages can contain document URIs, account names or subscription links.
        Log.e("CrashReporter", e.javaClass.simpleName)
    }

    suspend fun getCrashReports(): List<CrashReport> = withContext(Dispatchers.IO) {
        val dir = File(CrashUtil.getDefaultPath())
        val now = System.currentTimeMillis()
        dir.listFiles().orEmpty().filter { ReportFiles.isCurrent(it, dir, now) }
            .sortedByDescending { it.lastModified() }
            .mapNotNull { readReport(it, false) }
    }

    suspend fun getCrashReport(filePath: String): CrashReport? = withContext(Dispatchers.IO) {
        if (isCrashReportFile(filePath)) readReport(File(filePath), true) else null
    }

    // A notification or a list entry can outlive the report it refers to.
    private suspend fun readReport(file: File, full: Boolean): CrashReport? = try {
        CrashReport.fromFile(file, full)
    } catch (_: IOException) {
        null
    }

    fun getDeviceInformation(context: Context): String {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val versionCode = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
        return "Kvaesitso ${info.versionName} ($versionCode)\nAndroid ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
    }

    fun isCrashReportFile(filePath: String): Boolean =
        ReportFiles.isCurrent(File(filePath), File(CrashUtil.getDefaultPath()), System.currentTimeMillis())
}
