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
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongConsumer;

public final class ReportService extends NotificationListenerService {
    static final long MAX_DELAY_MS = (71 * 60L + 30) * 60 * 1000;
    private static final long RETURN_SOON_MS = 1000L;
    // Activity and listener callbacks run on the main thread, in the same process.
    static ReportService connected;
    static Runnable refresh;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, Request> pending = new HashMap<>();
    private ReportDeadlines deadlines;
    private RecoveryStore recovery;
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
        final long deadline;
        final Set<String> waiting;
        final String app;
        final boolean grouped;
        final Set<String> summaries = new HashSet<>();
        boolean sound;
        boolean returned;

        Request(Selection selection, long duration, boolean sound) {
            app = selection.app;
            grouped = selection.grouped();
            waiting = new HashSet<>(selection.members.keySet());
            due = SystemClock.elapsedRealtime() + duration;
            deadline = started + duration;
            this.sound = sound;
        }
    }

    Selection applicationReport(String app, Map<StatusBarNotification, Selection> visible) {
        if (!new AppChoices(this).permits(app, true)) return null;
        List<Selection> targets = new ArrayList<>();
        Set<String> covered = new HashSet<>();
        for (Selection choice : visible.values()) {
            if (app.equals(choice.app) && choice.group != null) {
                targets.add(choice);
                covered.addAll(choice.members.keySet());
            }
        }
        // Reporting every child separately could implicitly report a protected or already
        // snoozed summary. Keep these children available as individual actions instead.
        Set<String> nativeSummaryGroups = new HashSet<>();
        StatusBarNotification[] active = getActiveNotifications();
        StatusBarNotification[] snoozed = getSnoozedNotifications();
        if (active == null || snoozed == null) return null;
        for (StatusBarNotification[] notifications : new StatusBarNotification[][]{active, snoozed}) {
            for (StatusBarNotification item : notifications) {
                if (app.equals(item.getPackageName()) && Selection.isSummary(item)
                        && !Selection.isAutomaticSummary(item)) nativeSummaryGroups.add(item.getGroupKey());
            }
        }
        for (Map.Entry<StatusBarNotification, Selection> entry : visible.entrySet()) {
            Selection choice = entry.getValue();
            if (app.equals(choice.app) && choice.group == null && !covered.contains(choice.key)
                    && !nativeSummaryGroups.contains(entry.getKey().getGroupKey())) {
                targets.add(choice);
            }
        }
        Selection application = new Selection(app, targets);
        return application.members.size() >= 2 ? application : null;
    }

    @Override public void onListenerConnected() {
        deadlines = new ReportDeadlines(this);
        recovery = new RecoveryStore(this);
        connected = this;
        recovery.check(this);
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
        Map<String, Integer> activeChildren = new HashMap<>();
        for (StatusBarNotification item : active) {
            if (getPackageName().equals(item.getPackageName())) continue;
            if (!rules.apps.contains(item.getPackageName())) continue;
            if (Selection.isAutomaticSummary(item)) continue;
            if (item.isGroup() && !Selection.isSummary(item)) {
                activeChildren.merge(item.getGroupKey(), 1, Integer::sum);
            }
            if (!Selection.eligible(item)) {
                if (Selection.isSummary(item)) protectedGroups.add(item.getGroupKey());
                continue;
            }
            if (!pending.containsKey(item.getKey())) result.add(item);
        }
        result.sort((a, b) -> Long.compare(b.getPostTime(), a.getPostTime()));
        for (StatusBarNotification item : result) {
            if (!Selection.isSummary(item) && protectedGroups.contains(item.getGroupKey())
                    && activeChildren.getOrDefault(item.getGroupKey(), 0) < 2) continue;
            Selection choice = Selection.isSummary(item)
                    ? Selection.forGroup(item, active, snoozed, rules.groups, pending.keySet())
                    : new Selection(item);
            if (choice != null) choices.put(item, choice);
        }
        return choices;
    }

    // A null choice means the original can be read, but its timer cannot safely be changed alone.
    Map<StatusBarNotification, Selection> snoozed() {
        AppChoices rules = new AppChoices(this);
        Map<StatusBarNotification, Selection> choices = new LinkedHashMap<>();
        StatusBarNotification[] hidden = getSnoozedNotifications();
        StatusBarNotification[] active = getActiveNotifications();
        if (hidden == null || active == null) throw new IllegalStateException();
        // A group snapshot can be observed between removal callbacks.
        if (pending.isEmpty()) deadlines.retain(hidden);

        Set<String> activeKeys = new HashSet<>();
        Set<String> activeGroups = new HashSet<>();
        Set<String> summaryGroups = new HashSet<>();
        for (StatusBarNotification item : active) {
            activeKeys.add(item.getKey());
            activeGroups.add(item.getGroupKey());
            if (Selection.isSummary(item)) summaryGroups.add(item.getGroupKey());
        }
        for (StatusBarNotification item : hidden) {
            if (Selection.isSummary(item)) summaryGroups.add(item.getGroupKey());
        }
        List<StatusBarNotification> items = new ArrayList<>();
        for (StatusBarNotification item : hidden) {
            if (!getPackageName().equals(item.getPackageName()) && rules.apps.contains(item.getPackageName())
                    && !activeKeys.contains(item.getKey()) && Selection.eligible(item)) items.add(item);
        }
        items.sort((a, b) -> Long.compare(b.getPostTime(), a.getPostTime()));
        for (StatusBarNotification item : items) {
            Selection choice = null;
            if (Selection.isSummary(item)) {
                if (activeGroups.contains(item.getGroupKey())) continue;
                choice = Selection.forGroup(item, hidden, new StatusBarNotification[0], rules.groups,
                        Collections.emptySet());
                if (choice == null) continue;
            } else if (!summaryGroups.contains(item.getGroupKey())) {
                choice = new Selection(item);
            } else {
                int children = 0;
                for (StatusBarNotification sibling : hidden) {
                    if (!Selection.isSummary(sibling) && item.getGroupKey().equals(sibling.getGroupKey())
                            && item.getPackageName().equals(sibling.getPackageName())) children++;
                }
                // Android can snooze a group's summary together with its remaining children.
                if (rules.groups.contains(item.getPackageName()) && children >= 2) {
                    choice = new Selection(item);
                }
            }
            choices.put(item, choice);
        }
        return choices;
    }

    boolean reschedule(Selection choice, long duration, boolean sound, LongConsumer onLimit) {
        return reschedule(choice, duration, sound, onLimit, getString(R.string.text_141));
    }

    boolean returnSoon(Selection choice) {
        return reschedule(choice, RETURN_SOON_MS, false, maximum -> {}, getString(R.string.text_142));
    }

    long requestedDeadline(StatusBarNotification item, Selection choice) {
        return choice != null && choice.grouped() ? deadlines.getGroup(choice) : deadlines.get(item);
    }

    boolean hasDifferentDeadlines(Selection choice) {
        return choice != null && choice.grouped() && deadlines.hasDifferentDeadlines(choice);
    }

    private boolean reschedule(Selection choice, long duration, boolean sound, LongConsumer onLimit, String message) {
        if (connected != this || duration <= 0
                || getSystemService(KeyguardManager.class).isKeyguardLocked()) return false;
        Selection current = snoozed().values().stream().filter(choice::unchanged).findFirst().orElse(null);
        long now = System.currentTimeMillis();
        if (current == null) {
            if (choice.maximumDelay(now) == 0) onLimit.accept(0);
            return false;
        }
        long maximum = current.maximumDelay(now);
        if (duration > maximum) {
            onLimit.accept(maximum);
            return false;
        }
        snoozeNotification(current.key, duration);
        deadlines.remember(current, now + duration);
        if (recovery != null) recovery.reschedule(current, now + duration);
        for (String member : current.members.keySet()) {
            Request old = pending.remove(member);
            // Disable the old sound for the whole request to avoid a reminder at the replaced time.
            if (old != null) {
                old.sound = false;
                old.waiting.remove(member);
                if (old.waiting.isEmpty()) forget(old);
            }
        }
        if (sound) {
            Request replacement = new Request(current, duration, true);
            // An already-snoozed original has no new removal callback.
            replacement.waiting.clear();
            if (current.group != null) replacement.summaries.add(current.key);
            for (String member : current.members.keySet()) pending.put(member, replacement);
            handler.postDelayed(() -> {
                if (forget(replacement)) changed();
            }, duration + 300000);
        }
        feedback(message);
        changed();
        return true;
    }

    boolean request(Selection choice, long duration, boolean sound) {
        return request(choice, duration, sound, maximum -> {});
    }

    boolean request(Selection choice, long duration, boolean sound, LongConsumer onLimit) {
        if (connected != this || duration <= 0
                || getSystemService(KeyguardManager.class).isKeyguardLocked()) return false;
        Map<StatusBarNotification, Selection> available = visible();
        Selection current = choice.targets.isEmpty()
                ? available.values().stream().filter(choice::unchanged).findFirst().orElse(null)
                : applicationReport(choice.app, available);
        long now = System.currentTimeMillis();
        if (!choice.unchanged(current)) {
            if (choice.maximumDelay(now) == 0) onLimit.accept(0);
            return false;
        }
        long maximum = current.maximumDelay(now);
        if (duration > maximum) {
            onLimit.accept(maximum);
            return false;
        }
        Request request = new Request(current, duration, sound);
        // Save the rescue copy before asking Android to dismiss the original.
        Set<String> saved = new HashSet<>();
        for (StatusBarNotification item : available.keySet()) {
            if (!current.members.containsKey(item.getKey()) || Selection.isSummary(item)) continue;
            if (!recovery.save(item, request.deadline)) {
                for (String key : saved) recovery.remove(key);
                return false;
            }
            saved.add(item.getKey());
        }
        if (!saved.containsAll(current.members.keySet())) {
            for (String key : saved) recovery.remove(key);
            return false;
        }
        List<Selection> targets = current.targets.isEmpty()
                ? Collections.singletonList(current) : current.targets;
        Set<String> submitted = new HashSet<>();
        for (Selection target : targets) {
            try {
                snoozeNotification(target.key, duration);
                submitted.addAll(target.members.keySet());
                if (target.group != null) request.summaries.add(target.key);
            } catch (RuntimeException error) {
                break;
            }
        }
        for (String key : saved) if (!submitted.contains(key)) recovery.remove(key);
        if (submitted.isEmpty()) return false;
        if (submitted.size() < request.waiting.size()) {
            feedback(getString(R.string.text_143));
        }
        request.waiting.retainAll(submitted);
        for (String member : submitted) pending.put(member, request);
        // The API has no success return value. Only REASON_SNOOZED confirms the request.
        handler.postDelayed(() -> {
            if (!request.waiting.isEmpty() && forget(request)) {
                for (String key : request.waiting) recovery.remove(key);
                feedback(getString(R.string.text_144));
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
            if (reason == REASON_SNOOZED && request.waiting.remove(key)) {
                deadlines.remember(item, request.deadline);
                if (request.waiting.isEmpty()) {
                    feedback(getString(R.string.text_145));
                    if (!request.sound) forget(request);
                }
            } else if (reason != REASON_SNOOZED) {
                if (!request.waiting.isEmpty()) feedback(getString(R.string.text_146));
                forget(request);
            }
        }
        if (reason != REASON_SNOOZED && recovery != null) recovery.remove(key);
        changed();
    }

    @Override public void onNotificationPosted(StatusBarNotification item, RankingMap map) {
        if (getPackageName().equals(item.getPackageName())) return;
        Request inFlight = pending.get(item.getKey());
        if (recovery != null && (inFlight == null || inFlight.waiting.isEmpty())) recovery.remove(item.getKey());
        if (deadlines != null) deadlines.forget(item);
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
        pending.values().removeIf(request -> !rules.permits(request.app, request.grouped));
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
                if (request.summaries.contains(key)) continue;
                StatusBarNotification item = activeItem(key);
                if (item == null || !Selection.eligible(item) || Selection.isSummary(item)
                        || !quiet(map, key, request.started)) return;
            }
            for (String key : request.summaries) {
                if (activeItem(key) != null && !quiet(map, key, request.started)) return;
            }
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
