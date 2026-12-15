package ch.local.reporter;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.service.notification.StatusBarNotification;

import java.util.HashSet;
import java.util.Set;

final class ShadeShortcut {
    static final String CHANNEL = "reporter_shortcut";
    static final int ID = 1;
    private final Context context;
    private Set<String> previous = new HashSet<>();

    ShadeShortcut(Context context) {
        this.context = context;
    }

    static boolean requested(Context context) {
        return context.getSharedPreferences("shortcut", Context.MODE_PRIVATE).getBoolean("enabled", false);
    }

    static void setRequested(Context context, boolean enabled) {
        context.getSharedPreferences("shortcut", Context.MODE_PRIVATE)
                .edit().putBoolean("enabled", enabled).apply();
        if (!enabled) context.getSystemService(NotificationManager.class).cancel(ID);
    }

    boolean enabled() {
        return requested(context) && context.getSystemService(NotificationManager.class).areNotificationsEnabled();
    }

    void clear() {
        context.getSystemService(NotificationManager.class).cancel(ID);
        previous.clear();
    }

    void update(Set<StatusBarNotification> eligible) {
        if (eligible.isEmpty()) {
            clear();
            return;
        }
        Set<String> current = new HashSet<>();
        for (StatusBarNotification item : eligible) current.add(item.getKey());
        boolean hasNew = !previous.containsAll(current);
        previous = current;
        // A swipe dismisses the shortcut until another eligible card appears.
        if (!hasNew) return;

        NotificationManager manager = context.getSystemService(NotificationManager.class);
        NotificationChannel channel = new NotificationChannel(CHANNEL, context.getString(R.string.shortcut_channel),
                NotificationManager.IMPORTANCE_LOW);
        channel.setSound(null, null);
        channel.enableVibration(false);
        channel.setShowBadge(false);
        manager.createNotificationChannel(channel);
        Intent open = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent action = PendingIntent.getActivity(context, ID, open, PendingIntent.FLAG_IMMUTABLE);
        manager.notify(ID, new Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_tile)
                .setContentTitle(context.getString(R.string.shortcut_title))
                .setContentText(context.getString(R.string.shortcut_open))
                .setContentIntent(action)
                .setVisibility(Notification.VISIBILITY_SECRET)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .build());
    }
}
