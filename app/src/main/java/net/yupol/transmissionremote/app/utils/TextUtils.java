package net.yupol.transmissionremote.app.utils;

import androidx.annotation.Nullable;
import androidx.core.text.HtmlCompat;

import com.google.common.base.Strings;
import com.vdurmont.emoji.EmojiManager;

import net.yupol.transmissionremote.app.R;
import net.yupol.transmissionremote.app.TransmissionRemote;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.text.DateFormat;
import java.text.DecimalFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

import static java.util.Calendar.DAY_OF_YEAR;
import static java.util.Calendar.YEAR;
import static java.util.concurrent.TimeUnit.SECONDS;

public class TextUtils {

    private static final DateFormat DATE_FORMAT = DateFormat.getDateInstance(DateFormat.MEDIUM);
    private static final DateFormat TIME_FORMAT = DateFormat.getTimeInstance(DateFormat.SHORT);

    private static final int MAX_MAGNET_LINK_DISPLAY_LENGTH = 150;

    public static String abbreviate(String text) {
        String[] words = text.split("\\s");

        StringBuilder builder = new StringBuilder();
        int i = 0;
        while (i < words.length && builder.length() < 2) {
            String word = words[i].trim();
            if (word.length() > 0) builder.append(firstSymbol(word).toUpperCase());
            i++;
        }

        return builder.toString();
    }

    private static boolean isRussian() {
        return "ru".equals(Locale.getDefault().getLanguage());
    }

    public static String displayableSize(long bytes) {
        double kbytes = bytes/1024.0;
        if (kbytes < 1000)
            return String.format("%.1f " + (isRussian() ? "КБ" : "KB"), kbytes);

        double mbytes = bytes/(1024.0*1024.0);
        if (mbytes < 1000)
            return String.format("%.1f " + (isRussian() ? "МБ" : "MB"), mbytes);

        double gbytes = bytes/(1024.0*1024.0*1024.0);
        return String.format("%.1f " + (isRussian() ? "ГБ" : "GB"), gbytes);
    }

    public static String displayableTime(final long timeInSeconds) {
        long days = SECONDS.toDays(timeInSeconds);
        long hours = SECONDS.toHours(timeInSeconds) % 24;
        long minutes = SECONDS.toMinutes(timeInSeconds) % 60;
        long seconds = timeInSeconds % 60;

        if (isRussian()) {
            if (days > 0) return days + " д " + hours + " ч";
            if (hours > 0) return hours + " ч " + minutes + " мин";
            return (minutes > 0 ? minutes + " мин " : "") + seconds + " с";
        }

        StringBuilder b = new StringBuilder();
        if (days > 0) {
            b.append(days).append("d ");
            b.append(hours).append('h');
        } else if (hours > 0) {
            b.append(hours).append("h ");
            b.append(minutes).append('m');
        } else {
            if (minutes > 0) b.append(minutes).append("m ");
            b.append(seconds).append('s');
        }

        return b.toString();
    }

    public static String displayableDate(long timestampSeconds) {
        long timestampMillis = timestampSeconds * 1000;
        Date date = new Date(timestampMillis);
        String formattedTime = TIME_FORMAT.format(date);

        Calendar timestamp = Calendar.getInstance();
        timestamp.setTimeInMillis(timestampMillis);
        int year = timestamp.get(YEAR);
        int day = timestamp.get(DAY_OF_YEAR);
        Calendar today = Calendar.getInstance();
        if (year == today.get(YEAR) && day == today.get(DAY_OF_YEAR)) {
            return TransmissionRemote.getInstance().getString(R.string.today_time, formattedTime);
        }

        Calendar yesterday = Calendar.getInstance();
        yesterday.add(Calendar.DATE, -1);
        if (year == yesterday.get(YEAR) && day == yesterday.get(DAY_OF_YEAR)) {
            return TransmissionRemote.getInstance().getString(R.string.yesterday_time, formattedTime);
        }

        return TransmissionRemote.getInstance().getString(R.string.date_time, DATE_FORMAT.format(date), formattedTime);
    }

    public static String speedText(long bytes) {
        return Strings.padStart(TextUtils.displayableSize(bytes), 5, ' ') + (isRussian() ? "/с" : "/s");
    }

    /**
     * Formats a speed limit the way the server counts it: Transmission uses 1000-based units,
     * so a limit set to 5000 KB/s is exactly 5 MB/s.
     */
    public static String speedLimitText(int kbPerSec) {
        String perSec = isRussian() ? "/с" : "/s";
        if (kbPerSec < 1000) return kbPerSec + (isRussian() ? " КБ" : " KB") + perSec;

        double mbPerSec = kbPerSec / 1000.0;
        if (mbPerSec < 1000) return compactNumber(mbPerSec) + (isRussian() ? " МБ" : " MB") + perSec;

        return compactNumber(mbPerSec / 1000.0) + (isRussian() ? " ГБ" : " GB") + perSec;
    }

    private static String compactNumber(double value) {
        return new DecimalFormat(value < 10 ? "0.##" : "0.#").format(value);
    }

    public static CharSequence linkifyMagnet(@Nullable String url) {
        if (url == null || url.isEmpty()) return "";

        String decodedUrl = decode(url);
        if (decodedUrl.length() > 1.2 * MAX_MAGNET_LINK_DISPLAY_LENGTH) {
            decodedUrl = decodedUrl.substring(0, MAX_MAGNET_LINK_DISPLAY_LENGTH) + "…";
        }
        return HtmlCompat.fromHtml("<a href=\"" + url + "\">" + decodedUrl + "</a>", HtmlCompat.FROM_HTML_MODE_LEGACY);
    }

    private static String decode(String url) {
        try {
            return URLDecoder.decode(url, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            return url;
        }
    }

    private static String firstSymbol(String str) {
        if (str.isEmpty()) return "";

        for (int i = str.length(); i >= 1; i--) {
            String chunk = str.substring(0, i);
            if (EmojiManager.isEmoji(chunk)) return chunk;
        }

        return new StringBuilder()
                .appendCodePoint(str.codePointAt(0))
                .toString();
    }
}
