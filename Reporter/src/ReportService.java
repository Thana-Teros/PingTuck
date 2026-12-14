package ch.local.reporter;

import android.app.KeyguardManager;
import android.app.NotificationManager;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ReportService extends NotificationListenerService {
    static final long MAX_DELAY_MS = 24 * 60 * 60 * 1000L;
    // Activity and listener callbacks run on the main thread, in the same process.
    static ReportService connected;
    static Runnable refresh;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, Request> pending = new HashMap<>();
    private final ShadeShortcut shortcut = new ShadeShortcut(this);
    private final Runnable refreshShortcut = () -> {
        if (connected != this || !shortcut.enabled()) {
            shortcut.clear();
            return;
        }
        try {
            shortcut.update(visible().keySet());
        } catch (RuntimeException unavailable) {
            shortcut.clear();
        }
    };
    private Ringtone playing;

    private static final class Request {
        final long due;
        final long started = System.currentTimeMillis();
        final Set<String> waiting;
        final String app;
        final String summaryKey;
        boolean sound;
        boolean returned;

        Request(Selection selection, long duration, boolean sound) {
            app = selection.app;
            summaryKey = selection.group == null ? null : selection.key;
            waiting = new HashSet<>(selection.members.keySet());
            due = SystemClock.elapsedRealtime() + duration;
            this.sound = sound;
        }
    }

    @Override public void onListenerConnected() {
        connected = this;
        changed();
    }

    @Override public void onListenerDisconnected() {
        disconnect();
    }

    @Override public void onDestroy() {
        disconnect();
        super.onDestroy();
    }

    private void disconnect() {
        if (connected == this) {
            connected = null;
            shortcut.clear();
        }
        handler.removeCallbacksAndMessages(null);
        pending.clear();
        stopSound();
        changed();
    }

    private void changed() {
        if (refresh != null) refresh.run();
        shortcutChanged();
    }

    void shortcutChanged() {
        handler.removeCallbacks(refreshShortcut);
        handler.postDelayed(refreshShortcut, 200);
    }

    Map<StatusBarNotification, Selection> visible() {
        AppChoices rules = new AppChoices(this);
        Map<StatusBarNotification, Selection> choices = new LinkedHashMap<>();
        if (rules.apps.isEmpty()) return choices;
        List<StatusBarNotification> result = new ArrayList<>();
        StatusBarNotification[] active = getActiveNotifications();
        if (active == null) throw new IllegalStateException();
        StatusBarNotification[] snoozed = rules.groups.isEmpty() ? null : getSnoozedNotifications();
        // Android can snooze the summary together with the last remaining child.
        Set<String> protectedGroups = new HashSet<>();
        for (StatusBarNotification item : active) {
            if (getPackageName().equals(item.getPackageName())) continue;
            if (!rules.apps.contains(item.getPackageName())) continue;
            if (!Selection.eligible(item)) {
                if (Selection.isSummary(item)) protectedGroups.add(item.getGroupKey());
                continue;
            }
            if (!pending.containsKey(item.getKey())) result.add(item);
        }
        result.sort((a, b) -> Long.compare(b.getPostTime(), a.getPostTime()));
        for (StatusBarNotification item : result) {
            if (protectedGroups.contains(item.getGroupKey())) continue;
            Selection choice = Selection.isSummary(item)
                    ? Selection.forGroup(item, active, snoozed, rules.groups, pending.keySet())
                    : new Selection(item);
            if (choice != null) choices.put(item, choice);
        }
        return choices;
    }

    boolean request(Selection choice, long duration, boolean sound) {
        if (connected != this || duration <= 0 || duration > MAX_DELAY_MS
                || getSystemService(KeyguardManager.class).isKeyguardLocked()) return false;
        long now = System.currentTimeMillis();
        if (visible().values().stream().noneMatch(current -> choice.unchanged(current)
                && current.canReturnAfter(now, duration))) return false;
        Request request = new Request(choice, duration, sound);
        for (String member : request.waiting) pending.put(member, request);
        try {
            snoozeNotification(choice.key, duration);
        } catch (RuntimeException error) {
            forget(request);
            return false;
        }
        // The API has no success return value. Only REASON_SNOOZED confirms the request.
        handler.postDelayed(() -> {
            if (!request.waiting.isEmpty() && forget(request)) {
                feedback("Report incomplet ou non confirmé. Vérifiez le volet.");
                changed();
            }
        }, 5000);
        if (sound) handler.postDelayed(() -> {
            if (forget(request)) changed();
        }, duration + 300000);
        changed();
        return true;
    }

    private boolean forget(Request request) {
        return pending.values().removeIf(value -> value == request);
    }

    private StatusBarNotification activeItem(String key) {
        StatusBarNotification[] items = getActiveNotifications(new String[]{key});
        if (items == null) return null;
        for (StatusBarNotification item : items) {
            if (key.equals(item.getKey())) return item;
        }
        return null;
    }

    private void feedback(String message) {
        if (refresh != null) android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_SHORT).show();
    }

    @Override public void onNotificationRemoved(StatusBarNotification item, RankingMap map, int reason) {
        if (getPackageName().equals(item.getPackageName())) return;
        if (!new AppChoices(this).apps.contains(item.getPackageName())) return;
        String key = item.getKey();
        Request request = pending.get(key);
        if (request != null) {
            if (reason == REASON_SNOOZED && request.waiting.remove(key) && request.waiting.isEmpty()) {
                feedback("Report confirmé par Android");
                if (!request.sound) forget(request);
            } else if (reason != REASON_SNOOZED) {
                if (!request.waiting.isEmpty()) feedback("Notification modifiée. Vérifiez le volet.");
                forget(request);
            }
        }
        changed();
    }

    @Override public void onNotificationPosted(StatusBarNotification item, RankingMap map) {
        if (getPackageName().equals(item.getPackageName())) return;
        if (!new AppChoices(this).apps.contains(item.getPackageName())) return;
        String key = item.getKey();
        Request request = pending.get(key);
        if (request != null && request.waiting.isEmpty() && !request.returned) {
            request.returned = true;
            long delay = SystemClock.elapsedRealtime() - request.due;
            if (request.sound && delay >= -1000 && delay < 300000 && Selection.eligible(item)) {
                handler.postDelayed(() -> soundIfSilent(request), 1500);
            } else {
                forget(request);
            }
        }
        changed();
    }

    boolean hasSound() {
        for (Request request : pending.values()) if (request.sound) return true;
        return playing != null;
    }

    void disableSounds() {
        pending.entrySet().removeIf(entry -> {
            entry.getValue().sound = false;
            return entry.getValue().waiting.isEmpty();
        });
        stopSound();
        changed();
    }

    void permissionsChanged() {
        AppChoices rules = new AppChoices(this);
        pending.values().removeIf(request -> !rules.permits(request.app, request.summaryKey != null));
    }

    boolean soundAllowed() {
        AudioManager audio = getSystemService(AudioManager.class);
        return getCurrentInterruptionFilter() == NotificationManager.INTERRUPTION_FILTER_ALL
                && audio.getRingerMode() == AudioManager.RINGER_MODE_NORMAL
                && audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION) > 0
                && !audio.isStreamMute(AudioManager.STREAM_NOTIFICATION);
    }

    private boolean quiet(RankingMap map, String key, long start) {
        Ranking ranking = new Ranking();
        return map.getRanking(key, ranking) && ranking.matchesInterruptionFilter()
                && ranking.getLastAudiblyAlertedMillis() < start;
    }

    private void soundIfSilent(Request request) {
        if (!request.sound || connected != this || !pending.containsValue(request)) return;
        try {
            RankingMap map = getCurrentRanking();
            if (map == null) return;
            for (Map.Entry<String, Request> entry : pending.entrySet()) {
                if (entry.getValue() != request) continue;
                String key = entry.getKey();
                StatusBarNotification item = activeItem(key);
                if (item == null || !Selection.eligible(item) || Selection.isSummary(item)
                        || !quiet(map, key, request.started)) return;
            }
            if (request.summaryKey != null && activeItem(request.summaryKey) != null
                    && !quiet(map, request.summaryKey, request.started)) return;
            if (!soundAllowed() || playing != null) return;
            if (RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_NOTIFICATION) == null) return;
            Ringtone tone = RingtoneManager.getRingtone(this,
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION));
            if (tone == null) return;
            tone.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            tone.setLooping(false);
            playing = tone;
            tone.play();
            handler.postDelayed(() -> {
                if (playing == tone) stopSound();
                changed();
            }, 2500);
        } catch (RuntimeException unavailable) {
            stopSound();
        } finally {
            forget(request);
            changed();
        }
    }

    @Override public void onInterruptionFilterChanged(int filter) {
        if (filter != NotificationManager.INTERRUPTION_FILTER_ALL) stopSound();
    }

    private void stopSound() {
        if (playing != null) playing.stop();
        playing = null;
    }
}
