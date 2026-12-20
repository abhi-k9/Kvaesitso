package com.balsikandar.crashreporter.utils;

public class CrashReporterExceptionHandler implements Thread.UncaughtExceptionHandler {

    private final Thread.UncaughtExceptionHandler exceptionHandler;

    public CrashReporterExceptionHandler() {
        this.exceptionHandler = Thread.getDefaultUncaughtExceptionHandler();
    }

    @Override
    public void uncaughtException(Thread thread, Throwable throwable) {

        try {
            CrashUtil.saveCrashReport(throwable);
        } finally {
            // Notification or storage failures must never replace Android's crash handling.
            if (exceptionHandler != null) exceptionHandler.uncaughtException(thread, throwable);
        }
    }
}
