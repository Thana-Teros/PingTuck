package ch.local.reporter;

import android.app.Notification;
import android.os.Process;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

final class Selection {
    // Android marks summaries it creates for automatic groups with this system flag.
    private static final int ANDROID_AUTOGROUP_SUMMARY = 0x400;
    private static final Pattern ONE_UI_OVERFLOW = Pattern.compile(
            "(?iu)\\d+\\s+(?:autres? notifications?|(?:other|more) notifications?)");
    final String key;
    final String app;
    final String group;
    final long posted;
    final Map<String, Long> members = new HashMap<>();
    final List<Selection> targets;
    private long earliestExpiration;

    Selection(StatusBarNotification item) {
        key = item.getKey();
        app = item.getPackageName();
        group = isSummary(item) ? item.getGroupKey() : null;
        posted = item.getPostTime();
        earliestExpiration = expiresAt(item);
        targets = Collections.emptyList();
        if (group == null) members.put(key, posted);
    }

    Selection(String app, List<Selection> targets) {
        this.key = app;
        this.app = app;
        this.group = null;
        this.posted = 0;
        this.targets = Collections.unmodifiableList(new ArrayList<>(targets));
        earliestExpiration = Long.MAX_VALUE;
        for (Selection target : targets) {
            members.putAll(target.members);
            earliestExpiration = Math.min(earliestExpiration, target.earliestExpiration);
        }
    }

    boolean grouped() {
        return group != null || !targets.isEmpty();
    }

    static boolean isSummary(StatusBarNotification item) {
        return (item.getNotification().flags & Notification.FLAG_GROUP_SUMMARY) != 0;
    }

    static boolean isAutomaticSummary(StatusBarNotification item) {
        Notification notification = item.getNotification();
        if ((notification.flags & ANDROID_AUTOGROUP_SUMMARY) != 0) return true;
        if (!"com.android.systemui".equals(item.getPackageName())) return false;
        // One UI can expose its collapsed overflow row as a standalone System UI notification.
        CharSequence title = notification.extras.getCharSequence(Notification.EXTRA_TITLE);
        return title != null && ONE_UI_OVERFLOW.matcher(title.toString().trim()).matches();
    }

    static boolean eligible(StatusBarNotification item) {
        Notification n = item.getNotification();
        int rejected = Notification.FLAG_ONGOING_EVENT | Notification.FLAG_NO_CLEAR
                | Notification.FLAG_FOREGROUND_SERVICE | Notification.FLAG_INSISTENT
                | Notification.FLAG_PROMOTED_ONGOING;
        String category = n.category;
        return !isAutomaticSummary(item) && item.getUser().equals(Process.myUserHandle()) && item.isClearable()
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

    long maximumDelay(long now) {
        if (earliestExpiration == Long.MAX_VALUE) return ReportService.MAX_DELAY_MS;
        return Math.max(0, Math.min(ReportService.MAX_DELAY_MS, earliestExpiration - now - 1));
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
                && members.equals(current.members) && targets.size() == current.targets.size()
                && targets.stream().allMatch(target -> current.targets.stream().anyMatch(target::unchanged));
    }
}
