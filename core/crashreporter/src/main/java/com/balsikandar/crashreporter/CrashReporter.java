package com.balsikandar.crashreporter;

import android.content.Context;

import com.balsikandar.crashreporter.utils.CrashReporterExceptionHandler;
import com.balsikandar.crashreporter.utils.CrashUtil;

public class CrashReporter {

    private static Context applicationContext;

    private CrashReporter() {}

    static void initialize(Context context) {
        applicationContext = context.getApplicationContext();
        if (applicationContext == null) applicationContext = context;
        if (!(Thread.getDefaultUncaughtExceptionHandler() instanceof CrashReporterExceptionHandler)) {
            Thread.setDefaultUncaughtExceptionHandler(new CrashReporterExceptionHandler());
        }
        CrashUtil.pruneReports(applicationContext);
    }

    public static Context getContext() {
        return applicationContext;
    }

    public static void logException(Exception exception) {
        // A content provider can fail before the diagnostic provider is initialized.
        if (applicationContext != null) CrashUtil.logException(exception);
    }
}
