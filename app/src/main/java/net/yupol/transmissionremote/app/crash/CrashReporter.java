package net.yupol.transmissionremote.app.crash;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.yupol.transmissionremote.app.BuildConfig;
import net.yupol.transmissionremote.app.R;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Saves the stack trace of an app crash to a private file, so it can be shown
 * (and copied) on the next start. Nothing is sent anywhere.
 */
public final class CrashReporter {

    private static final String FILE_NAME = "last_crash.txt";

    private CrashReporter() {}

    public static void install(@NonNull Context context) {
        final Context appContext = context.getApplicationContext();
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            try {
                save(appContext, thread, throwable);
            } catch (Throwable ignored) {
            }
            if (previous != null) previous.uncaughtException(thread, throwable);
        });
    }

    private static void save(Context context, Thread thread, Throwable throwable) throws Exception {
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        pw.println("Time: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()));
        pw.println("App: " + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")");
        pw.println("Android: " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + "), "
                + Build.MANUFACTURER + " " + Build.MODEL);
        pw.println("Thread: " + thread.getName());
        pw.println();
        throwable.printStackTrace(pw);
        pw.flush();
        try (FileOutputStream out = new FileOutputStream(new File(context.getFilesDir(), FILE_NAME))) {
            out.write(sw.toString().getBytes(StandardCharsets.UTF_8));
        }
    }

    @Nullable
    private static String takeReport(Context context) {
        File file = new File(context.getFilesDir(), FILE_NAME);
        if (!file.exists()) return null;
        try {
            return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        } finally {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    /** Shows the report of the previous crash, if there is one. */
    public static void showPendingReport(@NonNull Activity activity) {
        final String report = takeReport(activity);
        if (report == null || report.isEmpty()) return;
        new AlertDialog.Builder(activity)
                .setTitle(R.string.crash_report_title)
                .setMessage(report)
                .setPositiveButton(R.string.crash_report_copy, (dialog, which) -> {
                    ClipboardManager clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(ClipData.newPlainText("crash report", report));
                        Toast.makeText(activity, R.string.crash_report_copied, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}
