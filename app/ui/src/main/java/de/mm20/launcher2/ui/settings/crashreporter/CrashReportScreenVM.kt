package de.mm20.launcher2.ui.settings.crashreporter

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import android.os.PersistableBundle
import androidx.core.content.getSystemService
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.mm20.launcher2.crashreporter.CrashReport
import de.mm20.launcher2.crashreporter.CrashReportType
import de.mm20.launcher2.crashreporter.CrashReporter
import de.mm20.launcher2.ktx.shareGeneratedFile
import de.mm20.launcher2.ktx.tryStartActivity
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

class CrashReportScreenVM : ViewModel() {
    fun getCrashReport(fileName: String) = flow<CrashReport?> {
        emit(CrashReporter.getCrashReport(fileName))
    }

    fun getDeviceInformation(context: Context): String {
        return CrashReporter.getDeviceInformation(context)
    }

    // Browser URLs appear in history, logs and network requests before the user submits a
    // report. Only send a static issue link. Copying or sharing diagnostics is a separate action.
    fun createIssue(context: Context) {
        val uri = "https://github.com/abhi-k9/Kvaesitso/issues/new?labels=crash+report".toUri()
        context.tryStartActivity(Intent(Intent.ACTION_VIEW, uri))
    }

    /**
     * The full report (stack trace and device information) as plain text
     */
    private fun getReportText(context: Context, crashReport: CrashReport): String {
        return "${crashReport.stacktrace ?: crashReport.summary}\n\n${getDeviceInformation(context)}"
    }

    fun copyCrashReport(context: Context, crashReport: CrashReport) {
        val clip = ClipData.newPlainText("Kvaesitso crash report", getReportText(context, crashReport))
        // Android 13+ can hide sensitive content in the clipboard preview.
        clip.description.extras = PersistableBundle().apply {
            putBoolean("android.content.extra.IS_SENSITIVE", true)
        }
        context.getSystemService<ClipboardManager>()?.setPrimaryClip(clip)
    }

    fun shareCrashReport(context: Context, crashReport: CrashReport) {
        viewModelScope.launch {
            val time = SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.ROOT).format(crashReport.time)
            val type = if (crashReport.type == CrashReportType.Crash) "crash" else "exception"
            context.shareGeneratedFile("kvaesitso-$type-$time.txt", "text/plain") {
                it.writeText(getReportText(context, crashReport))
            }
        }
    }
}
