package ch.local.reporter;

import android.app.Notification;
import android.os.Process;
import android.service.notification.StatusBarNotification;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

final class Selection {
    final String key;
    final String app;
    final String group;
    final long posted;
    final Map<String, Long> members = new HashMap<>();
    private long earliestExpiration;

    Selection(StatusBarNotification item) {
        key = item.getKey();
        app = item.getPackageName();
        group = isSummary(item) ? item.getGroupKey() : null;
        posted = item.getPostTime();
        earliestExpiration = expiresAt(item);
        if (group == null) members.put(key, posted);
    }

    static boolean isSummary(StatusBarNotification item) {
        return (item.getNotification().flags & Notification.FLAG_GROUP_SUMMARY) != 0;
    }

    static boolean eligible(StatusBarNotification item) {
        Notification n = item.getNotification();
        int rejected = Notification.FLAG_ONGOING_EVENT | Notification.FLAG_NO_CLEAR
                | Notification.FLAG_FOREGROUND_SERVICE | Notification.FLAG_INSISTENT
                | Notification.FLAG_PROMOTED_ONGOING;
        String category = n.category;
        return item.getUser().equals(Process.myUserHandle()) && item.isClearable()
                && !item.isOngoing() && (n.flags & rejected) == 0
                && !Notification.CATEGORY_CALL.equals(category)
                && !Notification.CATEGORY_MISSED_CALL.equals(category)
                && !Notification.CATEGORY_ALARM.equals(category)
                && !Notification.CallStyle.class.getName().equals(n.extras.getString(Notification.EXTRA_TEMPLATE))
                && n.fullScreenIntent == null && expiresAt(item) > System.currentTimeMillis();
    }

    private static long expiresAt(StatusBarNotification item) {
        long timeout = item.getNotification().getTimeoutAfter();
        long posted = item.getPostTime();
        return timeout <= 0 || posted > Long.MAX_VALUE - timeout ? Long.MAX_VALUE : posted + timeout;
    }

    boolean canReturnAfter(long now, long duration) {
        return duration < earliestExpiration - now;
    }

    private boolean belongs(StatusBarNotification item) {
        return item.getUser().equals(Process.myUserHandle()) && app.equals(item.getPackageName())
                && group.equals(item.getGroupKey());
    }

    // Android can apply a summary snooze to previously snoozed children as well.
    static Selection forGroup(StatusBarNotification summary, StatusBarNotification[] active,
                              StatusBarNotification[] snoozed, Set<String> allowed, Set<String> pending) {
        if (!isSummary(summary) || !summary.isGroup() || !eligible(summary)
                || !allowed.contains(summary.getPackageName()) || snoozed == null) return null;
        Selection result = new Selection(summary);
        for (StatusBarNotification item : snoozed) {
            if (result.belongs(item)) return null;
        }
        for (StatusBarNotification item : active) {
            if (!result.belongs(item)) continue;
            if (pending.contains(item.getKey()) || !eligible(item)) return null;
            if (isSummary(item)) {
                if (!result.key.equals(item.getKey())) return null;
            } else {
                result.members.put(item.getKey(), item.getPostTime());
                result.earliestExpiration = Math.min(result.earliestExpiration, expiresAt(item));
            }
        }
        return result.members.size() >= 2 ? result : null;
    }

    boolean unchanged(Selection current) {
        return current != null && key.equals(current.key) && posted == current.posted
                && app.equals(current.app) && java.util.Objects.equals(group, current.group)
                && members.equals(current.members);
    }
}
