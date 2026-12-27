package ch.local.reporter;

import android.content.Context;
import android.content.SharedPreferences;
import android.service.notification.StatusBarNotification;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

final class ReportDeadlines {
    private final SharedPreferences prefs;

    ReportDeadlines(Context context) {
        prefs = context.getSharedPreferences("report_deadlines", Context.MODE_PRIVATE);
    }

    long get(StatusBarNotification item) {
        return prefs.getLong(id(item), 0);
    }

    long getGroup(Selection choice) {
        long common = 0;
        for (Map.Entry<String, Long> member : choice.members.entrySet()) {
            long deadline = prefs.getLong(id(member.getKey(), member.getValue()), 0);
            if (deadline == 0 || (common != 0 && displayMinute(common) != displayMinute(deadline))) return 0;
            common = deadline;
        }
        return common;
    }

    boolean hasDifferentDeadlines(Selection choice) {
        long firstMinute = 0;
        boolean different = false;
        for (Map.Entry<String, Long> member : choice.members.entrySet()) {
            long deadline = prefs.getLong(id(member.getKey(), member.getValue()), 0);
            if (deadline == 0) return false;
            long minute = displayMinute(deadline);
            if (firstMinute == 0) firstMinute = minute;
            else if (firstMinute != minute) different = true;
        }
        return different;
    }

    void remember(StatusBarNotification item, long deadline) {
        prefs.edit().putLong(id(item), deadline).apply();
    }

    void remember(Selection choice, long deadline) {
        SharedPreferences.Editor edit = prefs.edit();
        for (Map.Entry<String, Long> member : choice.members.entrySet()) {
            edit.putLong(id(member.getKey(), member.getValue()), deadline);
        }
        edit.putLong(id(choice.key, choice.posted), deadline).apply();
    }

    void forget(StatusBarNotification item) {
        String key = id(item);
        if (prefs.contains(key)) prefs.edit().remove(key).apply();
    }

    void retain(StatusBarNotification[] snoozed) {
        Set<String> obsolete = new HashSet<>(prefs.getAll().keySet());
        if (obsolete.isEmpty()) return;
        for (StatusBarNotification item : snoozed) obsolete.remove(id(item));
        if (obsolete.isEmpty()) return;
        SharedPreferences.Editor edit = prefs.edit();
        for (String key : obsolete) edit.remove(key);
        edit.apply();
    }

    // The UI displays return times to the minute, so sub-minute scheduling jitter is not a visible difference.
    private static long displayMinute(long deadline) {
        return deadline / 60000L;
    }

    private static String id(StatusBarNotification item) {
        return id(item.getKey(), item.getPostTime());
    }

    private static String id(String key, long posted) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest((posted + "\n" + key).getBytes(StandardCharsets.UTF_8));
            return android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP);
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException(unavailable);
        }
    }
}
