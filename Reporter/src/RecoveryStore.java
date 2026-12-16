package ch.local.reporter;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.service.notification.StatusBarNotification;
import android.provider.Settings;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.HashSet;
import java.util.Set;

/** Private, temporary rescue snapshots. Android remains the owner of the original. */
final class RecoveryStore {
    private static final String PREFS = "reboot_recovery";
    private static final String CHANNEL = "reboot_recovery";
    private static final long RETRY = 60000L;
    private final Context context;
    private final SharedPreferences prefs;

    RecoveryStore(Context context) {
        this.context = context.getApplicationContext();
        prefs = this.context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    boolean save(StatusBarNotification item, long due) {
        if (Selection.isSummary(item)) return true;
        Notification n = item.getNotification();
        try {
            JSONObject value = new JSONObject();
            value.put("key", item.getKey());
            value.put("app", item.getPackageName());
            value.put("title", safe(n.extras.getCharSequence(Notification.EXTRA_TITLE)));
            CharSequence text = n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
            if (text == null || text.length() == 0) text = n.extras.getCharSequence(Notification.EXTRA_TEXT);
            value.put("text", safe(text));
            value.put("due", due);
            value.put("boot", bootCount());
            value.put("rebooted", false);
            boolean saved = prefs.edit().putString(item.getKey(), value.toString()).commit();
            if (saved) schedule();
            return saved;
        } catch (JSONException e) { return false; }
    }

    private static String safe(CharSequence value) {
        if (value == null) return "";
        String s = value.toString();
        return s.length() > 4000 ? s.substring(0, 4000) : s;
    }

    private int bootCount() {
        return Settings.Global.getInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
    }

    void remove(String key) { prefs.edit().remove(key).apply(); }

    void reschedule(Selection selection, long due) {
        SharedPreferences.Editor edit = prefs.edit();
        for (String key : selection.members.keySet()) {
            JSONObject item = get(key);
            if (item == null) continue;
            try { item.put("due", due); edit.putString(key, item.toString()); }
            catch (JSONException ignored) { }
        }
        edit.apply();
        schedule();
    }

    void afterReboot() {
        SharedPreferences.Editor edit = prefs.edit();
        for (String key : prefs.getAll().keySet()) {
            JSONObject item = get(key);
            if (item == null) continue;
            int before = item.optInt("boot", -1), now = bootCount();
            if (before >= 0 && now >= 0 && before == now) continue;
            try { item.put("rebooted", true); edit.putString(key, item.toString()); }
            catch (JSONException ignored) { }
        }
        edit.commit();
        schedule();
    }

    private JSONObject get(String key) {
        String raw = prefs.getString(key, null);
        if (raw == null) return null;
        try { return new JSONObject(raw); } catch (JSONException e) { return null; }
    }

    void check(ReportService listener) {
        if (listener == null || ReportService.connected != listener) { scheduleRetry(); return; }
        StatusBarNotification[] active, hidden;
        try { active = listener.getActiveNotifications(); hidden = listener.getSnoozedNotifications(); }
        catch (RuntimeException e) { scheduleRetry(); return; }
        if (active == null || hidden == null) { scheduleRetry(); return; }
        Set<String> activeKeys = new HashSet<>(), hiddenKeys = new HashSet<>();
        for (StatusBarNotification item : active) activeKeys.add(item.getKey());
        for (StatusBarNotification item : hidden) hiddenKeys.add(item.getKey());
        boolean retry = false;
        long now = System.currentTimeMillis();
        for (String key : new HashSet<>(prefs.getAll().keySet())) {
            JSONObject item = get(key);
            if (item == null) continue;
            int previousBoot = item.optInt("boot", -1), currentBoot = bootCount();
            if (!item.optBoolean("rebooted") && previousBoot >= 0 && currentBoot >= 0 && previousBoot != currentBoot) {
                try {
                    item.put("rebooted", true);
                    prefs.edit().putString(key, item.toString()).commit();
                } catch (JSONException ignored) { continue; }
            }
            if (!item.optBoolean("rebooted")) {
                // Retain until Android has had time to return an ordinary snooze.
                if (item.optLong("due") + 300000L <= now && !hiddenKeys.contains(key)) remove(key);
                else if (item.optLong("due") + 300000L <= now) retry = true;
                continue;
            }
            if (activeKeys.contains(key)) { remove(key); continue; }
            if (item.optLong("due") > now) continue;
            if (hiddenKeys.contains(key)) { retry = true; continue; }
            if (!post(item)) { retry = true; continue; }
            remove(key);
        }
        if (retry) scheduleRetry(); else schedule();
    }

    private boolean post(JSONObject item) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (!manager.areNotificationsEnabled()) return false;
        NotificationChannel channel = new NotificationChannel(CHANNEL, context.getString(R.string.recovery_channel), NotificationManager.IMPORTANCE_DEFAULT);
        channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        manager.createNotificationChannel(channel);
        NotificationChannel configured = manager.getNotificationChannel(CHANNEL);
        if (configured == null || configured.getImportance() == NotificationManager.IMPORTANCE_NONE) return false;
        String app = item.optString("app");
        String label = app;
        try { label = context.getPackageManager().getApplicationLabel(context.getPackageManager().getApplicationInfo(app, 0)).toString(); }
        catch (Exception ignored) { }
        String title = item.optString("title");
        String text = item.optString("text");
        int id = 0x20000000 | (item.optString("key").hashCode() & 0x0fffffff);
        Notification.Builder b = new Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_tile).setContentTitle(context.getString(R.string.recovery_title, label))
                .setContentText(title.isEmpty() ? text : title)
                .setStyle(new Notification.BigTextStyle().bigText(title + (title.isEmpty() || text.isEmpty() ? "" : "\n") + text))
                .setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true);
        Intent launch = context.getPackageManager().getLaunchIntentForPackage(app);
        if (launch != null) b.setContentIntent(PendingIntent.getActivity(context, id, launch, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        try { manager.notify(id, b.build()); return true; } catch (RuntimeException unavailable) { return false; }
    }

    void schedule() {
        long next = Long.MAX_VALUE;
        for (String key : prefs.getAll().keySet()) {
            JSONObject item = get(key);
            if (item != null) next = Math.min(next, item.optLong("due") + (item.optBoolean("rebooted") ? 0 : 300000L));
        }
        if (next != Long.MAX_VALUE) alarm(Math.max(System.currentTimeMillis() + 15000, next + 15000));
    }

    private void scheduleRetry() { alarm(System.currentTimeMillis() + RETRY); }
    private void alarm(long at) {
        Intent i = new Intent(context, RecoveryReceiver.class).setAction(RecoveryReceiver.CHECK);
        PendingIntent p = PendingIntent.getBroadcast(context, 17, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        context.getSystemService(AlarmManager.class).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p);
    }
}
