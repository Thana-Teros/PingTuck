package ch.local.reporter;

import android.app.KeyguardManager;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.media.AudioManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.os.Process;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.ListView;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.Collections;
import java.util.Set;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowNotificationListenerService;
import org.robolectric.shadows.ShadowAlertDialog;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, shadows = ReporterTest.Listener.class)
public class ReporterTest {
    private static final String APP = "ch.local.fictives";
    private static final Set<String> ALLOWED = Collections.singleton(APP);
    private ReportService service;
    private Listener listener;
    private StatusBarNotification summary, first, second;

    // Simulate only the listener boundary. Android itself owns the actual snooze timer.
    @Implements(NotificationListenerService.class)
    public static class Listener extends ShadowNotificationListenerService {
        StatusBarNotification[] active = {};
        StatusBarNotification[] hidden = {};
        int count;
        int filter = NotificationManager.INTERRUPTION_FILTER_ALL;
        String key;
        long duration;

        @Implementation protected StatusBarNotification[] getActiveNotifications() { return active; }
        @Implementation protected StatusBarNotification[] getSnoozedNotifications() { return hidden; }
        @Implementation protected int getCurrentInterruptionFilter() { return filter; }
        @Implementation protected void snoozeNotification(String key, long duration) {
            this.key = key;
            this.duration = duration;
            count++;
        }
    }

    @Before public void setup() {
        service = Robolectric.setupService(ReportService.class);
        service.onListenerConnected();
        listener = Shadow.extract(service);
        summary = fixture(APP, 50, 100);
        first = fixture(APP, 51, 101);
        second = fixture(APP, 52, 102);
        listener.active = new StatusBarNotification[]{summary, first, second};
    }

    @After public void stop() {
        service.onListenerDisconnected();
    }

    private StatusBarNotification fixture(String app, int id, long posted) {
        Notification notification = new Notification.Builder(service, "test")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Fiche " + id).setGroup("lectures").setGroupSummary(id == 50).build();
        return new StatusBarNotification(app, app, id, null, 12345, 33, notification,
                Process.myUserHandle(), null, posted);
    }

    private void allowIndividuals() {
        new AppChoices(service).saveApps(ALLOWED);
    }

    @Test public void shadeShortcutUsesOneSilentCardAndRespectsDismissal() {
        allowIndividuals();
        NotificationManager manager = service.getSystemService(NotificationManager.class);
        Shadows.shadowOf(manager).setNotificationsEnabled(true);
        listener.active = new StatusBarNotification[]{first};
        service.onNotificationPosted(first, null);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(250));
        assertEquals(0, manager.getActiveNotifications().length);

        ShadeShortcut.setRequested(service, true);
        service.shortcutChanged();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(250));
        StatusBarNotification[] cards = manager.getActiveNotifications();
        assertEquals(1, cards.length);
        Notification shortcut = cards[0].getNotification();
        assertEquals(Notification.VISIBILITY_SECRET, shortcut.visibility);
        assertEquals("Notifications à reporter", shortcut.extras.getString(Notification.EXTRA_TITLE));
        assertEquals(MainActivity.class.getName(),
                Shadows.shadowOf(shortcut.contentIntent).getSavedIntent().getComponent().getClassName());
        assertNull(manager.getNotificationChannel(ShadeShortcut.CHANNEL).getSound());

        manager.cancel(ShadeShortcut.ID);
        service.onNotificationPosted(first, null);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(250));
        assertEquals(0, manager.getActiveNotifications().length);
        listener.active = new StatusBarNotification[]{first, second};
        service.onNotificationPosted(second, null);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(250));
        assertEquals(1, manager.getActiveNotifications().length);
        assertEquals(0, listener.count);

        listener.active = new StatusBarNotification[]{fixture("other", 41, 100)};
        service.onNotificationRemoved(first, null, NotificationListenerService.REASON_CANCEL);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(250));
        assertEquals(0, manager.getActiveNotifications().length);
    }

    private void allowGroups() {
        allowIndividuals();
        new AppChoices(service).saveGroups(ALLOWED);
    }

    @Test public void initialStateIsDenyAllAndSelectingAppsKeepsGroupsOff() {
        assertTrue(new AppChoices(service).apps.isEmpty());
        assertTrue(new AppChoices(service).groups.isEmpty());
        assertTrue(service.visible().isEmpty());
        assertFalse(service.request(new Selection(first), 900000, false));
        new AppChoices(service).saveGroups(ALLOWED);
        assertTrue(new AppChoices(service).groups.isEmpty());
        allowIndividuals();
        assertEquals(2, service.visible().size());
        assertNull(service.visible().get(summary));
        assertEquals(0, listener.count);
        assertTrue(service.request(service.visible().get(first), 900000, false));
        assertEquals(first.getKey(), listener.key);
        assertEquals(900000, listener.duration);
        assertEquals(1, listener.count);
    }

    @Test public void groupUsesOneSystemRequestAndTwoConfirmations() {
        allowGroups();
        Selection group = service.visible().get(summary);
        assertEquals(2, group.members.size());
        assertEquals(0, listener.count);
        assertTrue(service.request(group, 10800000, true));
        assertEquals(summary.getKey(), listener.key);
        assertEquals(10800000, listener.duration);
        assertFalse(service.request(group, 10800000, true));
        assertEquals(1, listener.count);
        service.onNotificationRemoved(first, null, NotificationListenerService.REASON_SNOOZED);
        service.onNotificationRemoved(second, null, NotificationListenerService.REASON_SNOOZED);
        assertTrue(service.hasSound());
        service.disableSounds();
        assertFalse(service.hasSound());
    }

    @Test public void allowlistCanBeRevokedAndDoesNotSpanPackages() {
        allowIndividuals();
        new AppChoices(service).saveGroups(Collections.singleton("other"));
        assertNull(service.visible().get(summary));
        allowGroups();
        Selection selected = service.visible().get(summary);
        new AppChoices(service).saveGroups(Collections.emptySet());
        assertFalse(service.request(selected, 3600000, false));
        assertEquals(0, listener.count);
    }

    @Test public void mixedGroupIsBlocked() {
        allowGroups();
        for (String category : new String[]{Notification.CATEGORY_ALARM, Notification.CATEGORY_CALL,
                Notification.CATEGORY_MISSED_CALL}) {
            second.getNotification().category = category;
            assertEquals(1, service.visible().size());
            assertTrue(service.visible().containsKey(first));
        }
        second.getNotification().category = null;
        for (int flag : new int[]{Notification.FLAG_ONGOING_EVENT, Notification.FLAG_NO_CLEAR,
                Notification.FLAG_FOREGROUND_SERVICE, Notification.FLAG_PROMOTED_ONGOING}) {
            second.getNotification().flags = flag;
            assertEquals(1, service.visible().size());
        }
    }

    @Test public void changedOrAlreadySnoozedGroupIsRejected() {
        allowGroups();
        Selection selected = service.visible().get(summary);
        listener.hidden = new StatusBarNotification[]{fixture(APP, 55, 12)};
        assertFalse(service.request(selected, 3600000, false));
        listener.hidden = new StatusBarNotification[]{fixture("other", 55, 12)};
        assertNotNull(service.visible().get(summary));
        listener.active = new StatusBarNotification[]{summary, first, fixture(APP, 52, 800)};
        assertFalse(service.request(selected, 3600000, false));
        listener.active = new StatusBarNotification[]{summary, first};
        assertNull(service.visible().get(summary));
        assertEquals(0, listener.count);
    }

    @Test public void lockedOrDisconnectedCannotStartASnooze() {
        allowIndividuals();
        Selection one = service.visible().get(first);
        KeyguardManager keyguard = service.getSystemService(KeyguardManager.class);
        Shadows.shadowOf(keyguard).setKeyguardLocked(true);
        assertFalse(service.request(one, 900000, false));
        Shadows.shadowOf(keyguard).setKeyguardLocked(false);
        service.onListenerDisconnected();
        assertFalse(service.request(one, 900000, false));
        assertEquals(0, listener.count);
    }

    @Test public void expiredOrUpdatedIndividualDoesNotSnooze() {
        allowIndividuals();
        Selection one = service.visible().get(first);
        assertFalse(service.request(one, 0, false));
        listener.active = new StatusBarNotification[]{fixture(APP, 51, 1000)};
        assertFalse(service.request(one, 3600000, false));
        assertEquals(0, listener.count);
    }

    @Test public void finiteSystemTimeoutAllowsOnlyReportsBeforeExpiry() {
        allowIndividuals();
        first = fixture(APP, 51, System.currentTimeMillis());
        first.getNotification().setTimeoutAfter(259200000);
        listener.active = new StatusBarNotification[]{first};
        Selection choice = service.visible().get(first);
        assertNotNull(choice);
        assertFalse(service.request(choice, ReportService.MAX_DELAY_MS + 1, false));
        assertTrue(choice.canReturnAfter(System.currentTimeMillis(), ReportService.MAX_DELAY_MS));
        first.getNotification().setTimeoutAfter(300000);
        assertFalse(service.request(choice, 900000, false));
        first.getNotification().setTimeoutAfter(259200000);
        assertTrue(service.request(choice, 10800000, false));
        assertEquals(1, listener.count);
    }

    @Test public void ordinaryAndDstDeadlines() {
        ZonedDateTime now = ZonedDateTime.parse("2026-12-14T22:58:10+01:00[Europe/Zurich]");
        assertEquals(15, Schedule.next(now, 7, 30).getDayOfMonth());
        assertEquals(14, Schedule.next(now, 23, 0).getDayOfMonth());
        assertEquals(15, Schedule.next(now, 22, 58).getDayOfMonth());
        ZonedDateTime spring = ZonedDateTime.parse("2026-03-29T01:50+01:00[Europe/Zurich]");
        assertEquals(30, Schedule.next(spring, 2, 15).getDayOfMonth());
        ZonedDateTime fall = ZonedDateTime.parse("2026-10-25T02:45+02:00[Europe/Zurich]");
        assertEquals("2026-10-25T02:15+01:00[Europe/Zurich]", Schedule.next(fall, 2, 15).toString());
    }

    private MainActivity launch() {
        NotificationManager manager = service.getSystemService(NotificationManager.class);
        Shadows.shadowOf(manager).setNotificationListenerAccessGranted(
                new ComponentName(service, ReportService.class), true);
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    @Test public void activityShowsTheGroupOnlyWhenEnabled() {
        allowGroups();
        MainActivity activity = launch();
        View root = activity.getWindow().getDecorView();
        assertNotNull(find(root, "Groupe · 2 notifications"));
        assertNotNull(find(root, "Fiche 51"));
        assertNotNull(find(root, "Choisir une heure"));
        assertEquals(0, listener.count);
    }

    private void bulk(View root, String selector, String action, int button) {
        find(root, selector).performClick();
        AlertDialog picker = ShadowAlertDialog.getLatestAlertDialog();
        find(picker.getWindow().getDecorView(), action).performClick();
        picker.getButton(button).performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    }

    @Test public void bulkControlsAndCancellationThroughActivity() {
        MainActivity activity = launch();
        View root = activity.getWindow().getDecorView();
        assertNull(find(root, "Fiche 51"));
        assertFalse(find(root, "Report groupé · 0").isEnabled());
        bulk(root, "Applications autorisées · 0", "Tout sélectionner", DialogInterface.BUTTON_NEGATIVE);
        assertTrue(new AppChoices(service).apps.isEmpty());
        bulk(root, "Applications autorisées · 0", "Tout sélectionner", DialogInterface.BUTTON_POSITIVE);
        assertNotNull(find(root, "Fiche 51"));
        assertNull(find(root, "Groupe · 2 notifications"));
        bulk(root, "Report groupé · 0", "Tout sélectionner", DialogInterface.BUTTON_POSITIVE);
        assertNotNull(find(root, "Groupe · 2 notifications"));
        int count = new AppChoices(service).apps.size();
        bulk(root, "Report groupé · " + count, "Tout désélectionner", DialogInterface.BUTTON_POSITIVE);
        assertNull(find(root, "Groupe · 2 notifications"));
        assertNotNull(find(root, "Fiche 51"));
        bulk(root, "Report groupé · 0", "Tout sélectionner", DialogInterface.BUTTON_POSITIVE);
        bulk(root, "Applications autorisées · " + count, "Tout désélectionner", DialogInterface.BUTTON_POSITIVE);
        assertTrue(new AppChoices(service).groups.isEmpty());
        assertTrue(new AppChoices(service).apps.isEmpty());
        assertNull(find(root, "Fiche 51"));
        assertEquals(0, listener.count);
    }

    @Test public void addingNewAppDoesNotOptItInAndRevokingCancelsPendingSound() {
        allowGroups();
        listener.active = new StatusBarNotification[]{first, fixture("other", 41, 100)};
        assertEquals(1, service.visible().size());
        Selection one = service.visible().get(first);
        assertTrue(service.request(one, 3600000, true));
        service.onNotificationRemoved(first, null, NotificationListenerService.REASON_SNOOZED);
        assertTrue(service.hasSound());
        new AppChoices(service).saveApps(Collections.emptySet());
        service.permissionsChanged();
        assertFalse(service.hasSound());
        assertFalse(service.request(one, 3600000, false));
        assertEquals(1, listener.count);
        allowIndividuals();
        assertTrue(new AppChoices(service).groups.isEmpty());
    }

    @Test public void silentVibrateAndDoNotDisturbBlockReminder() {
        AudioManager audio = service.getSystemService(AudioManager.class);
        audio.setRingerMode(AudioManager.RINGER_MODE_NORMAL);
        audio.setStreamVolume(AudioManager.STREAM_NOTIFICATION, 3, 0);
        assertTrue(service.soundAllowed());
        for (int mode : new int[]{AudioManager.RINGER_MODE_SILENT, AudioManager.RINGER_MODE_VIBRATE}) {
            audio.setRingerMode(mode);
            assertFalse(service.soundAllowed());
        }
        audio.setRingerMode(AudioManager.RINGER_MODE_NORMAL);
        for (int filter : new int[]{NotificationManager.INTERRUPTION_FILTER_PRIORITY,
                NotificationManager.INTERRUPTION_FILTER_ALARMS, NotificationManager.INTERRUPTION_FILTER_NONE,
                NotificationManager.INTERRUPTION_FILTER_UNKNOWN}) {
            listener.filter = filter;
            assertFalse(service.soundAllowed());
        }
        listener.filter = NotificationManager.INTERRUPTION_FILTER_ALL;
        audio.setStreamVolume(AudioManager.STREAM_NOTIFICATION, 0, 0);
        assertFalse(service.soundAllowed());
    }

    @Test public void selectingOneAppInTheDialogExcludesTheOther() {
        listener.active = new StatusBarNotification[]{first, fixture("other", 41, 100)};
        View root = launch().getWindow().getDecorView();
        find(root, "Applications autorisées · 0").performClick();
        AlertDialog picker = ShadowAlertDialog.getLatestAlertDialog();
        ListView list = picker.getListView();
        for (int i = 0; i < list.getCount(); i++) {
            if (list.getItemAtPosition(i).toString().endsWith(APP)) {
                list.performItemClick(list.getAdapter().getView(i, null, list), i, list.getItemIdAtPosition(i));
            }
        }
        picker.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(ALLOWED, new AppChoices(service).apps);
        assertNotNull(find(root, "Fiche 51"));
        assertNull(find(root, "Fiche 41"));
        assertEquals(0, listener.count);
    }

    @Test public void manualConfirmationAndSimulatedReturn() {
        allowIndividuals();
        listener.active = new StatusBarNotification[]{first};
        View root = launch().getWindow().getDecorView();
        find(root, "1 h").performClick();
        AlertDialog confirm = ShadowAlertDialog.getLatestAlertDialog();
        assertEquals(0, listener.count);
        confirm.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(1, listener.count);
        assertEquals(3600000, listener.duration);
        assertEquals(first.getKey(), listener.key);
        assertFalse(service.hasSound());
        listener.active = new StatusBarNotification[]{};
        service.onNotificationRemoved(first, null, NotificationListenerService.REASON_SNOOZED);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(200));
        assertNull(find(root, "Fiche 51"));
        listener.active = new StatusBarNotification[]{first};
        service.onNotificationPosted(first, null);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(200));
        assertNotNull(find(root, "Fiche 51"));
        assertEquals(1, service.visible().size());
        assertEquals(1, listener.count);
        assertEquals(0, service.getSystemService(NotificationManager.class).getActiveNotifications().length);
    }

    @Test public void missingConfirmationRestoresTheChoiceAndDoesNotRetry() {
        allowIndividuals();
        assertTrue(service.request(service.visible().get(first), 900000, true));
        assertFalse(service.visible().containsKey(first));
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(6));
        assertTrue(service.visible().containsKey(first));
        assertFalse(service.hasSound());
        assertEquals(1, listener.count);
    }

    @Test public void persistentSummaryProtectsLastChild() {
        allowIndividuals();
        listener.active = new StatusBarNotification[]{summary, first};
        summary.getNotification().flags |= Notification.FLAG_ONGOING_EVENT;
        assertTrue(service.visible().isEmpty());
    }

    private View find(View view, String label) {
        if (view instanceof TextView && label.contentEquals(((TextView) view).getText())) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View match = find(group.getChildAt(i), label);
                if (match != null) return match;
            }
        }
        return null;
    }
}
