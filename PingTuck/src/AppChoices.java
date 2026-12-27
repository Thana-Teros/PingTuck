package ch.local.reporter;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Process;
import android.service.notification.StatusBarNotification;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

final class AppChoices {
    private final SharedPreferences prefs;
    final Set<String> apps;
    final Set<String> groups;

    AppChoices(Context context) {
        prefs = context.getSharedPreferences("groups", Context.MODE_PRIVATE);
        apps = new HashSet<>(prefs.getStringSet("apps", Collections.emptySet()));
        groups = new HashSet<>(prefs.getStringSet("packages", Collections.emptySet()));
        groups.retainAll(apps);
    }

    void saveApps(Set<String> selected) {
        Set<String> retainedGroups = new HashSet<>(groups);
        retainedGroups.retainAll(selected);
        prefs.edit().putStringSet("apps", new HashSet<>(selected))
                .putStringSet("packages", retainedGroups).apply();
    }

    void saveGroups(Set<String> selected) {
        Set<String> permitted = new HashSet<>(selected);
        permitted.retainAll(apps);
        prefs.edit().putStringSet("packages", permitted).apply();
    }

    boolean permits(String app, boolean group) {
        return apps.contains(app) && (!group || groups.contains(app));
    }

    Set<String> candidates(Context context) {
        Set<String> result = new HashSet<>(apps);
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        PackageManager pm = context.getPackageManager();
        for (ResolveInfo entry : pm.queryIntentActivities(launcher, PackageManager.ResolveInfoFlags.of(0))) {
            result.add(entry.activityInfo.packageName);
        }
        ReportService service = ReportService.connected;
        if (service != null) {
            try {
                StatusBarNotification[] active = service.getActiveNotifications();
                if (active != null) {
                    for (StatusBarNotification item : active) {
                        if (item.getUser().equals(Process.myUserHandle())) result.add(item.getPackageName());
                    }
                }
            } catch (SecurityException disconnected) {
                // The permission can be revoked while opening the selector.
            }
        }
        result.remove(context.getPackageName());
        return result;
    }
}
