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
    private static final int MAX_CLIPBOARD_LENGTH = 100_000;

    private CrashReporter() {}

    public static void install(@NonNull Context context) {
        final Context appContext = context.getApplicationContext();
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            try {
                String report = createReport(thread, throwable);
                save(appContext, report);
                copyToClipboard(appContext, report);
            } catch (Throwable ignored) {
            }
            if (previous != null) previous.uncaughtException(thread, throwable);
        });
    }

    private static String createReport(Thread thread, Throwable throwable) {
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
        return sw.toString();
    }

    private static void save(Context context, String report) throws Exception {
        try (FileOutputStream out = new FileOutputStream(new File(context.getFilesDir(), FILE_NAME))) {
            out.write(report.getBytes(StandardCharsets.UTF_8));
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

    /** @return whether the report has been copied */
    private static boolean copyToClipboard(Context context, String report) {
        try {
            ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard == null) return false;
            // The clipboard can't accept very long texts
            String text = report.length() > MAX_CLIPBOARD_LENGTH ? report.substring(0, MAX_CLIPBOARD_LENGTH) : report;
            clipboard.setPrimaryClip(ClipData.newPlainText("crash report", text));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Copies the report of the previous crash to the clipboard and shows it, if there is one. */
    public static void showPendingReport(@NonNull Activity activity) {
        final String report = takeReport(activity);
        if (report == null || report.isEmpty()) return;
        boolean isCopied = copyToClipboard(activity, report);
        String message = isCopied ? activity.getString(R.string.crash_report_auto_copied) + "\n\n" + report : report;
        new AlertDialog.Builder(activity)
                .setTitle(R.string.crash_report_title)
                .setMessage(message)
                .setPositiveButton(R.string.crash_report_copy, (dialog, which) -> {
                    if (copyToClipboard(activity, report)) {
                        Toast.makeText(activity, R.string.crash_report_copied, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}
