package com.balsikandar.crashreporter.utils;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;

import com.balsikandar.crashreporter.CrashReporter;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import de.mm20.launcher2.crashreporter.R;

import static android.content.Context.NOTIFICATION_SERVICE;
import static com.balsikandar.crashreporter.utils.Constants.CHANNEL_NOTIFICATION_ID;

public class CrashUtil {

    private static final String TAG = CrashUtil.class.getSimpleName();

    // Record handled failures serially. A failing provider must not start an unbounded
    // number of threads or hold an unbounded queue of exception objects.
    private static final ThreadPoolExecutor writer = new ThreadPoolExecutor(
            0, 1, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(32),
            new ThreadPoolExecutor.DiscardOldestPolicy());

    private CrashUtil() {}

    private static String getCrashLogTime() {
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd-HHmmss-SSS", Locale.ROOT);
        return dateFormat.format(new Date());
    }

    public static void saveCrashReport(final Throwable throwable) {

        String filename = getCrashLogTime() + Constants.CRASH_SUFFIX + Constants.FILE_EXTENSION;
        if (writeToFile(filename, throwable)) showNotification(filename);
    }

    public static void logException(final Exception exception) {
        writer.execute(() -> {
            String filename = getCrashLogTime() + Constants.EXCEPTION_SUFFIX + Constants.FILE_EXTENSION;
            writeToFile(filename, exception);
        });
    }

    private static boolean writeToFile(String filename, Throwable error) {
        File report = new File(getDefaultPath(), filename);
        try (PrintWriter out = new PrintWriter(new BufferedWriter(new FileWriter(report)))) {
            error.printStackTrace(out);
            return !out.checkError();
        } catch (Exception e) {
            Log.w(TAG, "Could not save diagnostics");
            return false;
        }
    }

    private static void showNotification(String fileName) {
        Context context = CrashReporter.getContext();
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        NotificationManager notificationManager = (NotificationManager) context.
                getSystemService(NOTIFICATION_SERVICE);
        createNotificationChannel(notificationManager, context);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_NOTIFICATION_ID);
        builder.setSmallIcon(R.drawable.ic_warning_black_24dp);

        String filePath = new File(getDefaultPath(), fileName).getAbsolutePath();

        Intent intent = new Intent();
        intent.setComponent(new ComponentName(context.getPackageName(), "de.mm20.launcher2.ui.settings.SettingsActivity"));
        intent.putExtra("de.mm20.launcher2.settings.ROUTE", "settings/debug/crashreport");
        intent.putExtra("crash_report_path", filePath);
        intent.setAction(Long.toString(System.currentTimeMillis()));

        PendingIntent pendingIntent = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE);
        builder.setContentIntent(pendingIntent);

        builder.setContentTitle(context.getString(R.string.view_crash_report));

        // Lock-screen notifications must never include exception messages.
        builder.setContentText(context.getString(R.string.check_your_message_here));
        builder.setAutoCancel(true);
        builder.setColor(ContextCompat.getColor(context, R.color.colorAccent_CrashReporter));

        notificationManager.notify(Constants.NOTIFICATION_ID, builder.build());
    }

    private static void createNotificationChannel(NotificationManager notificationManager, Context context) {
        CharSequence name = context.getString(R.string.notification_crash_report_title);
        String description = "";
        NotificationChannel channel = new NotificationChannel(CHANNEL_NOTIFICATION_ID, name, NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription(description);
        notificationManager.createNotificationChannel(channel);
    }

    public static String getDefaultPath() {
        File dir = new File(CrashReporter.getContext().getNoBackupFilesDir(), Constants.CRASH_REPORT_DIR);
        dir.mkdirs();
        return dir.getAbsolutePath();
    }

    public static void pruneReports(Context context) {
        writer.execute(() -> {
            File directory = new File(getDefaultPath());
            long now = System.currentTimeMillis();
            ReportFiles.prune(directory, directory, now);
            for (File parent : new File[]{context.getFilesDir(), context.getExternalFilesDir(null)}) {
                if (parent != null) {
                    ReportFiles.prune(new File(parent, Constants.CRASH_REPORT_DIR), directory, now);
                }
            }
        });
    }
}
