package ch.local.reporter;

import android.app.KeyguardManager;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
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
import android.widget.EditText;
import java.time.Duration;
import java.time.LocalDate;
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
@Config(sdk = 36, qualifiers = "fr", shadows = ReporterTest.Listener.class)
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
        final java.util.List<String> requestedKeys = new java.util.ArrayList<>();

        @Implementation protected StatusBarNotification[] getActiveNotifications() { return active; }
        @Implementation protected StatusBarNotification[] getSnoozedNotifications() { return hidden; }
        @Implementation protected int getCurrentInterruptionFilter() { return filter; }
        @Implementation protected void snoozeNotification(String key, long duration) {
            this.key = key;
            this.duration = duration;
            requestedKeys.add(key);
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

    @Test @Config(qualifiers = "en-w320dp-h640dp")
    public void englishScreenAndSnoozeConfirmationAreLocalized() {
        allowIndividuals();
        listener.active = new StatusBarNotification[]{first};
        View root = launch().getWindow().getDecorView();
        assertNotNull(find(root, "Settings"));
        assertNotNull(find(root, "In the shade"));
        assertNotNull(find(root, "Choose date and time"));
        find(root, "1 h").performClick();
        AlertDialog confirm = ShadowAlertDialog.getLatestAlertDialog();
        assertEquals("Snooze", confirm.getButton(DialogInterface.BUTTON_POSITIVE).getText().toString());
    }

    private void verifyLocalizedScreen(String settings, String action) {
        allowIndividuals();
        listener.active = new StatusBarNotification[]{first};
        android.content.res.Resources resources = service.getResources();
        android.content.res.Configuration enlarged = new android.content.res.Configuration(resources.getConfiguration());
        enlarged.fontScale = 1.3f;
        resources.updateConfiguration(enlarged, resources.getDisplayMetrics());
        View root = launch().getWindow().getDecorView();
        assertNotNull(find(root, settings));
        View duration = find(root, "1 h");
        assertNotNull(duration);
        assertEquals(android.widget.LinearLayout.VERTICAL, ((android.widget.LinearLayout) duration.getParent()).getOrientation());
        duration.performClick();
        AlertDialog confirm = ShadowAlertDialog.getLatestAlertDialog();
        assertEquals(action, confirm.getButton(DialogInterface.BUTTON_POSITIVE).getText().toString());
        if (action.equals("Posponer")) assertNotNull(find(confirm.getWindow().getDecorView(), "¿Posponer esta notificación?"));
        if (action.equals("Zurückstellen")) assertNotNull(find(confirm.getWindow().getDecorView(), "Diese Benachrichtigung zurückstellen?"));
        assertEquals(8, service.getResources().getStringArray(R.array.languages).length);
        String pattern = resources.getString(R.string.return_time_pattern);
        assertFalse(java.time.format.DateTimeFormatter.ofPattern(pattern).format(ZonedDateTime.now()).isEmpty());
        assertTrue(resources.getString(R.string.maximum_delay, "42").contains("42"));
    }

    @Test @Config(qualifiers = "es-w320dp-h640dp") public void spanishScreenIsLocalized() { verifyLocalizedScreen("Ajustes", "Posponer"); }
    @Test @Config(qualifiers = "de-w320dp-h640dp") public void germanScreenIsLocalized() { verifyLocalizedScreen("Einstellungen", "Zurückstellen"); }
    @Test @Config(qualifiers = "it-w320dp-h640dp") public void italianScreenIsLocalized() { verifyLocalizedScreen("Impostazioni", "Posticipa"); }
    @Test @Config(qualifiers = "pt-w320dp-h640dp") public void portugueseScreenIsLocalized() { verifyLocalizedScreen("Configurações", "Adiar"); }
    @Test @Config(qualifiers = "b+pt+PT-w320dp-h640dp") public void europeanPortugueseScreenIsLocalized() { verifyLocalizedScreen("Definições", "Adiar"); }

    @Test @Config(qualifiers = "nl-w320dp-h640dp") public void unsupportedLanguageFallsBackToEnglish() {
        assertEquals("Settings", service.getResources().getString(R.string.text_001));
        assertEquals("Snooze", service.getResources().getString(R.string.action_snooze));
    }

    @Test @Config(qualifiers = "fr-w320dp-h640dp") public void frenchRemainsAvailable() {
        assertEquals("Paramètres", service.getResources().getString(R.string.text_001));
        assertEquals("Reporter", service.getResources().getString(R.string.action_snooze));
    }

    @Test public void portugueseLanguageSelectionDistinguishesRegions() {
        String[] tags = service.getResources().getStringArray(R.array.language_tags);
        assertEquals(6, MainActivity.languageSelection(tags, android.os.LocaleList.forLanguageTags("pt-BR")));
        assertEquals(7, MainActivity.languageSelection(tags, android.os.LocaleList.forLanguageTags("pt-PT")));
        assertEquals(6, MainActivity.languageSelection(tags, android.os.LocaleList.forLanguageTags("pt")));
        assertEquals(0, MainActivity.languageSelection(tags, android.os.LocaleList.getEmptyLocaleList()));
    }

    @After public void stop() {
        service.onListenerDisconnected();
    }

    private StatusBarNotification fixture(String app, int id, long posted) {
        return fixture(app, id, posted, "lectures");
    }

    private StatusBarNotification fixture(String app, int id, long posted, String group) {
        Notification notification = new Notification.Builder(service, "test")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Fiche " + id).setGroup(group).setGroupSummary(id == 50).build();
        return new StatusBarNotification(app, app, id, null, 12345, 33, notification,
                Process.myUserHandle(), null, posted);
    }

    private void allowIndividuals() {
        new AppChoices(service).saveApps(ALLOWED);
    }

    @Test public void snoozedListOnlyIncludesAllowedOriginalsAndReschedulesTheSameKey() {
        StatusBarNotification other = fixture("other", 53, 103, null);
        StatusBarNotification standalone = fixture(APP, 54, 104, null);
        listener.active = new StatusBarNotification[]{first};
        listener.hidden = new StatusBarNotification[]{first, other, standalone};
        assertTrue(service.snoozed().isEmpty());
        allowIndividuals();

        assertEquals(Set.of(standalone), service.snoozed().keySet());
        Selection choice = service.snoozed().get(standalone);
        long[] maximum = {-1};
        assertFalse(service.reschedule(choice, ReportService.MAX_DELAY_MS + 1, false, value -> maximum[0] = value));
        assertEquals(ReportService.MAX_DELAY_MS, maximum[0]);
        assertEquals(0, listener.count);
        assertTrue(service.reschedule(choice, 60000, false, value -> fail()));
        assertEquals(standalone.getKey(), listener.key);
        assertEquals(60000, listener.duration);

        listener.hidden = new StatusBarNotification[0];
        listener.active = new StatusBarNotification[]{standalone};
        assertFalse(service.reschedule(choice, 60000, false, value -> fail()));
        assertEquals(1, listener.count);
    }

    @Test public void snoozedGroupRequiresExplicitPermissionAndNoActiveSiblings() {
        allowIndividuals();
        listener.active = new StatusBarNotification[0];
        listener.hidden = new StatusBarNotification[]{summary, first, second};
        assertEquals(Set.of(first, second), service.snoozed().keySet());
        assertNotNull(service.snoozed().get(first));
        assertNotNull(service.snoozed().get(second));

        new AppChoices(service).saveGroups(ALLOWED);
        Selection group = service.snoozed().get(summary);
        assertNotNull(group);
        assertTrue(service.reschedule(group, 60000, false, value -> fail()));
        assertEquals(summary.getKey(), listener.key);

        listener.active = new StatusBarNotification[]{second};
        listener.hidden = new StatusBarNotification[]{summary, first};
        assertFalse(service.reschedule(group, 60000, false, value -> fail()));
        assertNull(service.snoozed().get(first));
        assertEquals(1, listener.count);
        listener.active = new StatusBarNotification[0];
        assertNull(service.snoozed().get(first));
    }

    @Test public void groupDeadlineDistinguishesMissingMatchingAndDifferentTimes() {
        Selection group = Selection.forGroup(summary, new StatusBarNotification[]{summary, first, second},
                new StatusBarNotification[0], ALLOWED, Collections.emptySet());
        assertNotNull(group);
        ReportDeadlines deadlines = new ReportDeadlines(service);
        deadlines.remember(first, 1000L);
        assertEquals(0, deadlines.getGroup(group));
        assertFalse(deadlines.hasDifferentDeadlines(group));
        deadlines.remember(second, 1000L);
        assertEquals(1000L, deadlines.getGroup(group));
        assertFalse(deadlines.hasDifferentDeadlines(group));
        deadlines.remember(second, 2000L);
        assertEquals(0, deadlines.getGroup(group));
        assertTrue(deadlines.hasDifferentDeadlines(group));
    }

    @Test public void snoozedScreenShowsOriginalAndOpensDatePickerWithoutRescheduling() {
        allowIndividuals();
        listener.active = new StatusBarNotification[0];
        listener.hidden = new StatusBarNotification[]{first};
        View root = launch().getWindow().getDecorView();
        assertNull(find(root, "Fiche 51"));
        find(root, "Notifications reportées").performClick();
        assertNotNull(find(root, "Fiche 51"));
        find(root, "Modifier le report").performClick();
        AlertDialog picker = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(find(picker.getWindow().getDecorView(), "Choisir la date du retour"));
        picker.dismiss();
        assertEquals(0, listener.count);
        find(root, "Retour aux notifications").performClick();
        assertNull(find(root, "Fiche 51"));
    }

    @Test public void earlyReturnUsesOriginalKeyAndRequestedDeadlineIsClearedOnReturn() {
        allowIndividuals();
        listener.active = new StatusBarNotification[]{first};
        assertTrue(service.request(service.visible().get(first), 60000, false));
        assertEquals(0, service.requestedDeadline(first, null));
        listener.active = new StatusBarNotification[0];
        listener.hidden = new StatusBarNotification[]{first};
        service.onNotificationRemoved(first, null, NotificationListenerService.REASON_SNOOZED);
        long deadline = service.requestedDeadline(first, null);
        assertTrue(deadline > System.currentTimeMillis());
        assertEquals(deadline, new ReportDeadlines(service).get(first));

        View root = launch().getWindow().getDecorView();
        find(root, "Notifications reportées").performClick();
        find(root, "Faire revenir maintenant").performClick();
        assertEquals(1, listener.count);
        ShadowAlertDialog.getLatestAlertDialog().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(2, listener.count);
        assertEquals(first.getKey(), listener.key);
        assertEquals(1000, listener.duration);
        assertTrue(service.requestedDeadline(first, null) < deadline);
        assertFalse(service.hasSound());

        listener.hidden = new StatusBarNotification[0];
        listener.active = new StatusBarNotification[]{first};
        service.onNotificationPosted(first, null);
        assertEquals(0, new ReportDeadlines(service).get(first));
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
        first.getNotification().setTimeoutAfter(ReportService.MAX_DELAY_MS);
        listener.active = new StatusBarNotification[]{first};
        Selection choice = service.visible().get(first);
        assertNotNull(choice);
        assertFalse(service.request(choice, ReportService.MAX_DELAY_MS + 1, false));
        assertTrue(choice.maximumDelay(System.currentTimeMillis()) < ReportService.MAX_DELAY_MS);
        java.util.concurrent.atomic.AtomicLong limit = new java.util.concurrent.atomic.AtomicLong(-1);
        assertFalse(service.request(choice, ReportService.MAX_DELAY_MS, false, limit::set));
        assertTrue(limit.get() > 71 * 3600000L && limit.get() < ReportService.MAX_DELAY_MS);
        first.getNotification().setTimeoutAfter(300000);
        assertFalse(service.request(choice, 900000, false, limit::set));
        assertTrue(limit.get() > 0 && limit.get() < 300000);
        assertEquals(0, listener.count);
        first.getNotification().setTimeoutAfter(96 * 3600000L);
        assertFalse(service.request(choice, ReportService.MAX_DELAY_MS + 1, false, limit::set));
        assertEquals(ReportService.MAX_DELAY_MS, limit.get());
        assertTrue(service.request(choice, (71 * 60L + 30) * 60000L, false));
        assertEquals((71 * 60L + 30) * 60000L, listener.duration);
        assertEquals(1, listener.count);
    }

    @Test public void ordinaryAndDstDeadlines() {
        ZonedDateTime friday = ZonedDateTime.parse("2026-12-18T17:00:00+01:00[Europe/Zurich]");
        Schedule.Window window = new Schedule.Window(friday, ReportService.MAX_DELAY_MS);
        LocalDate monday = friday.toLocalDate().plusDays(3);
        assertEquals(4, window.days().size());
        assertEquals(monday, window.days().get(3));
        assertEquals(friday.plusHours(64), window.times(monday, 9, 0).get(0));
        assertEquals(friday.plusHours(71).plusMinutes(30), window.times(monday, 16, 30).get(0));
        assertTrue(window.times(monday, 16, 31).isEmpty());
        assertTrue(window.times(friday.toLocalDate(), 17, 0).isEmpty());
        assertEquals(2, new Schedule.Window(friday, 18 * 3600000L).days().size());
        assertTrue(new Schedule.Window(friday, 59000).days().isEmpty());
        assertEquals(4290, ReportDurations.parse("4290", ReportDurations.Unit.MINUTES).value);
        assertNull(ReportDurations.parse("4291", ReportDurations.Unit.MINUTES));
        assertEquals(48 * 3600000L, ReportDurations.parse("2", ReportDurations.Unit.DAYS).millis());
        assertNull(ReportDurations.parse("3", ReportDurations.Unit.DAYS));
        assertEquals(36000000L, ReportDurations.parse("10", ReportDurations.Unit.HOURS).millis());
        assertNull(ReportDurations.parse("72", ReportDurations.Unit.HOURS));
        ZonedDateTime spring = ZonedDateTime.parse("2026-03-29T01:50+01:00[Europe/Zurich]");
        Schedule.Window springWindow = new Schedule.Window(spring, ReportService.MAX_DELAY_MS);
        assertTrue(springWindow.times(spring.toLocalDate(), 2, 15).isEmpty());
        assertEquals(30, springWindow.times(spring.toLocalDate().plusDays(1), 2, 15).get(0).getDayOfMonth());
        ZonedDateTime fall = ZonedDateTime.parse("2026-10-25T02:45+02:00[Europe/Zurich]");
        Schedule.Window fallWindow = new Schedule.Window(fall, ReportService.MAX_DELAY_MS);
        assertEquals("2026-10-25T02:15+01:00[Europe/Zurich]",
                fallWindow.times(fall.toLocalDate(), 2, 15).get(0).toString());
        assertEquals(2, fallWindow.times(fall.toLocalDate(), 2, 55).size());
    }

    @Test public void previousThreeDayPresetIsLimitedToSeventyOneHoursThirty() {
        service.getSharedPreferences("durations", 0).edit()
                .putString("unit_0", "DAYS").putInt("value_0", 3).apply();
        ReportDurations.Preset preset = ReportDurations.read(service)[0];
        assertEquals(4290, preset.value);
        assertEquals(ReportDurations.Unit.MINUTES, preset.unit);
        assertEquals(ReportService.MAX_DELAY_MS, preset.millis());
    }

    @Test public void threeDayShortcutShowsActualDurationAndHelpExplainsIt() {
        allowIndividuals();
        listener.active = new StatusBarNotification[]{first};
        service.getSharedPreferences("durations", 0).edit()
                .putString("unit_0", "DAYS").putInt("value_0", 3).apply();
        View root = launch().getWindow().getDecorView();
        assertNotNull(find(root, "3 j"));
        find(root, "3 j").performClick();
        AlertDialog confirmation = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(find(confirmation.getWindow().getDecorView(), "Retour dans 71 h 30"));
        confirmation.dismiss();
        find(root, "Paramètres").performClick();
        View help = find(root, "Pourquoi 3 jours correspondent à 71 h 30 ?");
        assertNotNull(help);
        help.performClick();
        AlertDialog explanation = ShadowAlertDialog.getLatestAlertDialog();
        assertTrue(explanation.isShowing());
        assertNotNull(find(explanation.getWindow().getDecorView(), service.getString(R.string.help_snooze_limit_message)));
    }

    @Test public void notificationSetupHelpExplainsAccessAndAppSelection() {
        View root = launch().getWindow().getDecorView();
        find(root, "Paramètres").performClick();
        View help = find(root, "Afficher les notifications dans Reporter");
        assertNotNull(help);
        help.performClick();
        AlertDialog explanation = ShadowAlertDialog.getLatestAlertDialog();
        String message = service.getString(R.string.help_notifications_message);
        assertTrue(message.contains("accès aux notifications"));
        assertTrue(message.contains("Applications autorisées"));
        assertTrue(message.contains("Aucun report ne se fait automatiquement"));
        assertNotNull(find(explanation.getWindow().getDecorView(), message));
    }

    @Test public void useAndGroupsHelpOpen() {
        View root = launch().getWindow().getDecorView();
        find(root, "Paramètres").performClick();
        for (String title : new String[]{"Reporter et retrouver une notification", "Groupes et notifications individuelles"}) {
            View button = find(root, title);
            assertNotNull(button);
            button.performClick();
            AlertDialog explanation = ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(explanation.isShowing());
            explanation.dismiss();
        }
    }

    @Test @Config(qualifiers = "fr-w320dp-h640dp") public void homeHelpIsAccessibleOnNarrowScreen() {
        View root = launch().getWindow().getDecorView();
        View help = find(root, "?");
        assertNotNull(help);
        assertEquals("Aide", help.getContentDescription());
        assertTrue(help.getMinimumWidth() >= 48 * service.getResources().getDisplayMetrics().density);
        android.widget.ImageButton settings = (android.widget.ImageButton) find(root, "Paramètres");
        assertNotNull(settings);
        assertNotNull(settings.getDrawable());
        assertTrue(settings.getMinimumWidth() >= 48 * service.getResources().getDisplayMetrics().density);
        help.performClick();
        AlertDialog menu = ShadowAlertDialog.getLatestAlertDialog();
        assertTrue(menu.isShowing());
        assertEquals(4, menu.getListView().getAdapter().getCount());
    }

    @Test @Config(qualifiers = "fr-w320dp-h640dp") public void helpExplainsRecoveryLimitations() {
        View root = launch().getWindow().getDecorView();
        find(root, "?").performClick();
        AlertDialog menu = ShadowAlertDialog.getLatestAlertDialog();
        ListView list = menu.getListView();
        list.performItemClick(list.getAdapter().getView(1, null, list), 1, list.getAdapter().getItemId(1));
        AlertDialog explanation = ShadowAlertDialog.getLatestAlertDialog();
        String message = service.getString(R.string.help_use_message);
        assertTrue(message.contains("peut arriver en retard"));
        assertTrue(message.contains("Un doublon est possible"));
        assertFalse(message.contains("avant l’installation de cette fonction"));
        assertNotNull(find(explanation.getWindow().getDecorView(), message));
        assertNotNull(explanation.getButton(DialogInterface.BUTTON_POSITIVE));
    }

    private MainActivity launch() {
        NotificationManager manager = service.getSystemService(NotificationManager.class);
        Shadows.shadowOf(manager).setNotificationListenerAccessGranted(
                new ComponentName(service, ReportService.class), true);
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    @Test public void activityShowsTheGroupOnlyWhenEnabled() {
        allowGroups();
        StatusBarNotification otherGroup = fixture(APP, 53, 103, "autre groupe");
        listener.active = new StatusBarNotification[]{summary, first, second, otherGroup};
        MainActivity activity = launch();
        View root = activity.getWindow().getDecorView();
        String label = APP + " · 3 notifications  ›";
        assertNotNull(find(root, label));
        assertNull(find(root, "Fiche 51"));
        assertNull(find(root, "Fiche 52"));
        assertNotNull(find(root, "Choisir une date et une heure"));
        find(root, label).performClick();
        assertNotNull(find(root, APP));
        assertNotNull(find(root, "Fiche 51"));
        assertNotNull(find(root, "Fiche 52"));
        assertNotNull(find(root, "Fiche 53"));
        assertNull(find(root, label));
        find(root, "15 min").performClick();
        ShadowAlertDialog.getLatestAlertDialog().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(1, listener.count);
        assertEquals(otherGroup.getKey(), listener.key);
        find(root, "Retour aux notifications").performClick();
        assertNotNull(find(root, APP + " · 2 notifications  ›"));
    }

    @Test public void groupNavigationRestoresTheHomeScrollPosition() {
        allowGroups();
        new AppChoices(service).saveApps(new java.util.HashSet<>(java.util.Arrays.asList(APP, "other")));
        StatusBarNotification[] many = new StatusBarNotification[20];
        many[0] = summary;
        many[1] = first;
        many[2] = second;
        for (int i = 3; i < many.length; i++) many[i] = fixture("other", i, 200 + i, null);
        listener.active = many;
        MainActivity activity = launch();
        View root = activity.getWindow().getDecorView();
        android.widget.ScrollView page = (android.widget.ScrollView) ((ViewGroup)
                activity.findViewById(android.R.id.content)).getChildAt(0);
        measurePage(page);
        page.scrollTo(0, 240);
        assertEquals(240, page.getScrollY());
        find(root, APP + " · 2 notifications  ›").performClick();
        measurePage(page);
        assertEquals(0, page.getScrollY());
        find(root, "Retour aux notifications").performClick();
        measurePage(page);
        assertEquals(240, page.getScrollY());
    }

    private void measurePage(View page) {
        page.measure(View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY));
        page.layout(0, 0, 800, 1000);
        page.getViewTreeObserver().dispatchOnGlobalLayout();
    }

    @Test public void customAccentRemainsReadableAcrossThemesAndIsSaved() {
        for (int accent : new int[]{0xff000000, 0xffffffff, 0xffffff00, 0xff777777, Appearance.DEFAULT_ACCENT}) {
            for (boolean dark : new boolean[]{false, true}) {
                Appearance palette = new Appearance(Appearance.Mode.SYSTEM, accent, dark);
                assertEquals(dark, palette.dark);
                assertTrue(Appearance.contrast(palette.accent, palette.onAccent) >= 4.5);
                assertTrue(Appearance.contrast(palette.accentText, palette.background) >= 4.5);
                assertTrue(Appearance.contrast(palette.accentText, palette.surface) >= 4.5);
                assertTrue(Appearance.contrast(palette.accentText, palette.subtle) >= 4.5);
            }
        }
        Appearance.save(service, Appearance.Mode.DARK, 0xfffa5510);
        Appearance restored = Appearance.read(service);
        assertTrue(restored.dark);
        assertEquals(Appearance.Mode.DARK, restored.mode);
        assertEquals(0xfffa5510, restored.accent);
        assertFalse(new Appearance(Appearance.Mode.LIGHT, restored.accent, true).dark);
    }

    @Test public void accentPresetUpdatesSlidersAndCanBeAdjustedBeforeSaving() {
        View root = launch().getWindow().getDecorView();
        find(root, "Paramètres").performClick();
        find(root, "Couleur d’accentuation").performClick();
        AlertDialog picker = ShadowAlertDialog.getLatestAlertDialog();
        View form = picker.getWindow().getDecorView();
        java.util.ArrayList<View> indigoOptions = new java.util.ArrayList<>();
        form.findViewsWithText(indigoOptions, "Indigo", View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        assertEquals(1, indigoOptions.size());
        View indigo = indigoOptions.get(0);
        indigo.performClick();
        assertTrue(indigo.isSelected());
        assertNotNull(find(form, "#4D46B3"));
        assertEquals(Appearance.DEFAULT_ACCENT, Appearance.read(service).accent);

        java.util.ArrayList<View> blueOptions = new java.util.ArrayList<>();
        form.findViewsWithText(blueOptions, "Bleu", View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        android.widget.SeekBar blue = (android.widget.SeekBar) blueOptions.stream()
                .filter(android.widget.SeekBar.class::isInstance).findFirst().orElseThrow();
        assertEquals(0xb3, blue.getProgress());
        blue.setProgress(0xa0);
        assertFalse(indigo.isSelected());
        assertNotNull(find(form, "#4D46A0"));
        find(form, "Enregistrer").performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(0xff4d46a0, Appearance.read(service).accent);
    }

    @Test public void hexAccentCanBePastedCopiedAndValidatedBeforeSaving() {
        View root = launch().getWindow().getDecorView();
        find(root, "Paramètres").performClick();
        find(root, "Couleur d’accentuation").performClick();
        AlertDialog picker = ShadowAlertDialog.getLatestAlertDialog();
        View form = picker.getWindow().getDecorView();
        EditText hex = (EditText) find(form, "#00695E");
        android.content.ClipboardManager clipboard = service.getSystemService(android.content.ClipboardManager.class);
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Test", "66aaff"));
        hex.requestFocus();
        hex.selectAll();
        assertTrue(hex.onTextContextMenuItem(android.R.id.paste));
        assertNotNull(find(form, "Bleu · 255"));
        find(form, "Copier").performClick();
        assertEquals("#66AAFF", clipboard.getPrimaryClip().getItemAt(0).getText().toString());

        hex.setText("#66AZFF");
        find(form, "Enregistrer").performClick();
        assertTrue(picker.isShowing());
        assertNotNull(hex.getError());
        assertEquals(Appearance.DEFAULT_ACCENT, Appearance.read(service).accent);

        hex.setText(" #66aaff ");
        find(form, "Enregistrer").performClick();
        assertEquals(0xff66aaff, Appearance.read(service).accent);
    }

    @Test public void accentActionsStayOutsideTheScrollableColorForm() {
        View root = launch().getWindow().getDecorView();
        find(root, "Paramètres").performClick();
        find(root, "Couleur d’accentuation").performClick();
        View form = ShadowAlertDialog.getLatestAlertDialog().getWindow().getDecorView();
        View save = find(form, "Enregistrer");
        View cancel = find(form, "Annuler");
        View reset = find(form, "Réinitialiser");
        assertNotNull(save);
        assertSame(save.getParent(), cancel.getParent());
        assertSame(save.getParent(), reset.getParent());
        android.widget.LinearLayout actions = (android.widget.LinearLayout) save.getParent();
        android.content.res.Configuration config = actions.getResources().getConfiguration();
        int expectedOrientation = config.fontScale > 1.15f || config.screenWidthDp < 360
                ? android.widget.LinearLayout.VERTICAL : android.widget.LinearLayout.HORIZONTAL;
        assertEquals(expectedOrientation, actions.getOrientation());
        android.view.ViewGroup panel = (android.view.ViewGroup) actions.getParent();
        assertTrue(panel.getChildAt(0) instanceof android.widget.ScrollView);
        assertSame(actions, panel.getChildAt(1));
        android.widget.LinearLayout.LayoutParams saveParams = (android.widget.LinearLayout.LayoutParams) save.getLayoutParams();
        assertTrue(expectedOrientation == android.widget.LinearLayout.VERTICAL
                ? saveParams.topMargin > 0 : saveParams.getMarginStart() > 0);
        reset.performClick();
        cancel.performClick();
        assertEquals(Appearance.DEFAULT_ACCENT, Appearance.read(service).accent);
    }

    @Test public void personalColorsCanBeSavedReusedReplacedAndClearedAfterConfirmation() {
        View root = launch().getWindow().getDecorView();
        find(root, "Paramètres").performClick();
        find(root, "Couleur d’accentuation").performClick();
        AlertDialog picker = ShadowAlertDialog.getLatestAlertDialog();
        View form = picker.getWindow().getDecorView();
        EditText hex = (EditText) find(form, "#00695E");
        java.util.ArrayList<View> slots = new java.util.ArrayList<>();
        form.findViewsWithText(slots, "Couleur personnelle 1", View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        View firstSlot = slots.get(0);
        hex.setText("#66AAFF");
        firstSlot.performClick();
        assertEquals(0xff66aaff, Appearance.personalColors(service)[0]);
        hex.setText("#111111");
        firstSlot.performClick();
        assertEquals("#66AAFF", hex.getText().toString());

        hex.setText("#000000");
        find(form, "Enregistrer dans la palette").performClick();
        android.widget.PopupMenu menu = org.robolectric.shadows.ShadowPopupMenu.getLatestPopupMenu();
        org.robolectric.shadows.ShadowPopupMenu popup = Shadow.extract(menu);
        android.view.MenuItem replacement = menu.getMenu().findItem(0);
        assertTrue(replacement.getTitle().toString().contains("Remplacer"));
        popup.getOnMenuItemClickListener().onMenuItemClick(replacement);
        menu.dismiss();
        AlertDialog overwrite = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(find(overwrite.getWindow().getDecorView(),
                "La case 1 contient #66AAFF. La couleur enregistrée sera remplacée par #000000."));
        overwrite.getButton(DialogInterface.BUTTON_NEGATIVE).performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(0xff66aaff, Appearance.personalColors(service)[0]);

        find(form, "Enregistrer dans la palette").performClick();
        menu = org.robolectric.shadows.ShadowPopupMenu.getLatestPopupMenu();
        popup = Shadow.extract(menu);
        popup.getOnMenuItemClickListener().onMenuItemClick(menu.getMenu().findItem(0));
        menu.dismiss();
        ShadowAlertDialog.getLatestAlertDialog().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(0xff000000, Appearance.personalColors(service)[0]);

        find(form, "Rétablir la palette par défaut").performClick();
        AlertDialog reset = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(find(reset.getWindow().getDecorView(),
                "Toutes les couleurs que vous avez enregistrées dans cette palette seront effacées."));
        reset.getButton(DialogInterface.BUTTON_NEGATIVE).performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(0xff000000, Appearance.personalColors(service)[0]);
        find(form, "Rétablir la palette par défaut").performClick();
        ShadowAlertDialog.getLatestAlertDialog().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertArrayEquals(new int[Appearance.PERSONAL_COLOR_COUNT], Appearance.personalColors(service));
        assertEquals(Appearance.DEFAULT_ACCENT, Appearance.read(service).accent);
    }

    @Test public void settingsSeparateActionsAndExplainTheQuickSettingsTile() {
        View root = launch().getWindow().getDecorView();
        find(root, "Paramètres").performClick();
        for (String label : new String[]{"Applications autorisées · 0", "Report groupé · 0",
                "Gérer l’accès aux notifications", "Thème · Suivre le système", "Couleur d’accentuation"}) {
            View action = find(root, label);
            assertNotNull(label, action);
            assertTrue(label, ((android.widget.LinearLayout.LayoutParams) action.getLayoutParams()).topMargin > 0);
        }
        View tile = find(root, "Ajouter le bouton Reporter");
        View explanation = find(root, "Ajoute un raccourci aux réglages rapides d’Android. "
                + "Touchez-le pour ouvrir la liste de Reporter après déverrouillage.");
        assertNotNull(tile);
        assertNotNull(explanation);
        assertSame(tile.getParent(), explanation.getParent());

        find(root, "Couleur d’accentuation").performClick();
        View form = ShadowAlertDialog.getLatestAlertDialog().getWindow().getDecorView();
        View heading = find(form, "Couleurs prédéfinies");
        ViewGroup palette = (ViewGroup) heading.getParent();
        int firstRow = palette.indexOfChild(heading) + 1;
        int nextSection = palette.indexOfChild(find(form, "Mes couleurs"));
        assertEquals(2, nextSection - firstRow);
        for (int i = firstRow; i < nextSection; i++) {
            assertEquals(4, ((ViewGroup) palette.getChildAt(i)).getChildCount());
        }
    }

    @Test public void datePickerCanReportOnTheThirdDay() {
        allowIndividuals();
        listener.active = new StatusBarNotification[]{first};
        View root = launch().getWindow().getDecorView();
        find(root, "Choisir une date et une heure").performClick();
        ListView dates = ShadowAlertDialog.getLatestAlertDialog().getListView();
        assertEquals(4, dates.getCount());
        int last = dates.getCount() - 1;
        dates.performItemClick(dates.getAdapter().getView(last, null, dates), last, dates.getItemIdAtPosition(last));
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        AlertDialog clock = ShadowAlertDialog.getLatestAlertDialog();
        assertTrue(clock instanceof TimePickerDialog);
        clock.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(0, listener.count);
        ShadowAlertDialog.getLatestAlertDialog().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(1, listener.count);
        assertTrue(listener.duration > 71 * 3600000L && listener.duration <= ReportService.MAX_DELAY_MS);
    }

    @Test public void applicationReportSpansNativeGroupsButNeverAnotherApp() {
        allowGroups();
        StatusBarNotification loose = fixture(APP, 53, 103, "autre groupe");
        StatusBarNotification otherApp = fixture("other", 53, 104, "autre groupe");
        new AppChoices(service).saveApps(new java.util.HashSet<>(java.util.Arrays.asList(APP, "other")));
        listener.active = new StatusBarNotification[]{summary, first, second, loose, otherApp};
        Selection batch = service.applicationReport(APP, service.visible());
        assertEquals(3, batch.members.size());
        assertFalse(batch.members.containsKey(otherApp.getKey()));
        listener.active = new StatusBarNotification[]{summary, first, second, otherApp};
        assertFalse(service.request(batch, 900000, false));
        assertEquals(0, listener.count);
        listener.active = new StatusBarNotification[]{summary, first, second, loose, otherApp};
        assertTrue(service.request(batch, 900000, false));
        assertEquals(java.util.Arrays.asList(summary.getKey(), loose.getKey()), listener.requestedKeys);
    }

    @Test public void applicationReportLeavesProtectedNativeGroupForIndividualActions() {
        allowGroups();
        second.getNotification().category = Notification.CATEGORY_ALARM;
        StatusBarNotification loose = fixture(APP, 53, 103, null);
        StatusBarNotification third = fixture(APP, 54, 104, null);
        listener.active = new StatusBarNotification[]{summary, first, second, loose, third};
        Selection batch = service.applicationReport(APP, service.visible());
        assertNotNull(batch);
        assertEquals(2, batch.members.size());
        assertFalse(batch.members.containsKey(first.getKey()));
        assertTrue(service.visible().containsKey(first));
    }

    @Test public void bothSearchDialogsAcceptKeyboardInput() {
        allowIndividuals();
        View root = launch().getWindow().getDecorView();
        find(root, "Paramètres").performClick();
        for (String label : new String[]{"Applications autorisées · 1", "Report groupé · 0"}) {
            find(root, label).performClick();
            AlertDialog picker = ShadowAlertDialog.getLatestAlertDialog();
            int flags = picker.getWindow().getAttributes().flags;
            assertEquals(0, flags & android.view.WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
            EditText search = findField(picker.getWindow().getDecorView(), "Rechercher une application");
            assertNotNull(search);
            search.performClick();
            assertTrue(search.hasFocus());
            picker.dismiss();
        }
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
        assertNull(find(root, "Applications autorisées · 0"));
        find(root, "Paramètres").performClick();
        assertFalse(find(root, "Report groupé · 0").isEnabled());
        bulk(root, "Applications autorisées · 0", "Tout sélectionner", DialogInterface.BUTTON_NEGATIVE);
        assertTrue(new AppChoices(service).apps.isEmpty());
        bulk(root, "Applications autorisées · 0", "Tout sélectionner", DialogInterface.BUTTON_POSITIVE);
        assertTrue(service.visible().containsKey(first));
        assertFalse(service.visible().containsKey(summary));
        bulk(root, "Report groupé · 0", "Tout sélectionner", DialogInterface.BUTTON_POSITIVE);
        assertTrue(service.visible().containsKey(summary));
        assertTrue(service.visible().containsKey(first));
        int count = new AppChoices(service).apps.size();
        bulk(root, "Report groupé · " + count, "Tout désélectionner", DialogInterface.BUTTON_POSITIVE);
        assertFalse(service.visible().containsKey(summary));
        assertTrue(service.visible().containsKey(first));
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
        find(root, "Paramètres").performClick();
        find(root, "Applications autorisées · 0").performClick();
        AlertDialog picker = ShadowAlertDialog.getLatestAlertDialog();
        ListView list = picker.getListView();
        EditText search = findField(picker.getWindow().getDecorView(), "Rechercher une application");
        assertNotNull(search);
        search.setText("FICTIVES");
        assertEquals(1, list.getCount());
        for (int i = 0; i < list.getCount(); i++) {
            if (list.getItemAtPosition(i).toString().endsWith(APP)) {
                list.performItemClick(list.getAdapter().getView(i, null, list), i, list.getItemIdAtPosition(i));
            }
        }
        search.setText("other");
        assertEquals(1, list.getCount());
        assertFalse(list.isItemChecked(0));
        search.setText("fictives");
        assertTrue(list.isItemChecked(0));
        picker.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(ALLOWED, new AppChoices(service).apps);
        find(root, "Retour aux notifications").performClick();
        assertNotNull(find(root, "Fiche 51"));
        assertNull(find(root, "Fiche 41"));
        assertEquals(0, listener.count);
    }

    @Test public void systemOverflowIsHiddenAndIndividualItemsRemainReportable() {
        String system = "com.android.systemui";
        Set<String> apps = new java.util.HashSet<>(java.util.Arrays.asList(APP, system));
        new AppChoices(service).saveApps(apps);
        StatusBarNotification overflow = fixture(system, 61, 103);
        overflow.getNotification().extras.putCharSequence(Notification.EXTRA_TITLE, "2 autres notifications");
        StatusBarNotification systemItem = fixture(system, 62, 104);
        listener.active = new StatusBarNotification[]{summary, first, second, overflow, systemItem};
        assertFalse(service.visible().containsKey(overflow));
        assertTrue(service.visible().containsKey(systemItem));
        assertTrue(service.visible().containsKey(first));
        new AppChoices(service).saveGroups(apps);
        assertFalse(service.visible().containsKey(overflow));
        assertEquals(2, service.visible().get(summary).members.size());
        assertEquals(1, service.visible().get(first).members.size());
        assertTrue(service.request(service.visible().get(first), 900000, false));
        assertEquals(first.getKey(), listener.key);
    }

    @Test public void customDurationsAreValidatedSavedAndUsed() {
        allowIndividuals();
        service.getSharedPreferences("durations", android.content.Context.MODE_PRIVATE)
                .edit().putInt("preset_0", 90).apply();
        View root = launch().getWindow().getDecorView();
        assertNotNull(find(root, "90 min"));
        find(root, "Paramètres").performClick();
        find(root, "Personnaliser les trois durées").performClick();
        AlertDialog picker = ShadowAlertDialog.getLatestAlertDialog();
        EditText field = findField(picker.getWindow().getDecorView(), null);
        android.widget.Spinner unit = (android.widget.Spinner) ((ViewGroup) field.getParent()).getChildAt(1);
        assertEquals(ReportDurations.Unit.MINUTES.ordinal(), unit.getSelectedItemPosition());
        unit.setSelection(ReportDurations.Unit.DAYS.ordinal());
        field.setText("4");
        picker.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        assertNotNull(field.getError());
        unit.setSelection(ReportDurations.Unit.SECONDS.ordinal());
        field.setText("25");
        picker.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        find(root, "Retour aux notifications").performClick();
        find(root, "25 s").performClick();
        ShadowAlertDialog.getLatestAlertDialog().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(25000, listener.duration);
        assertEquals(ReportDurations.Unit.SECONDS, ReportDurations.read(service)[0].unit);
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
        assertTrue(service.getSharedPreferences("reboot_recovery", 0).getAll().isEmpty());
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

    @Test public void rescueAppearsOnlyAfterRebootWhenOriginalIsMissing() {
        RecoveryStore rescue = new RecoveryStore(service);
        assertTrue(rescue.save(first, System.currentTimeMillis() - 1000));
        listener.active = new StatusBarNotification[0];
        listener.hidden = new StatusBarNotification[0];
        rescue.check(service);
        NotificationManager nm = service.getSystemService(NotificationManager.class);
        assertEquals(0, Shadows.shadowOf(nm).getAllNotifications().size());
        rescue.afterReboot();
        rescue.check(service);
        assertEquals(1, Shadows.shadowOf(nm).getAllNotifications().size());
        Notification copy = Shadows.shadowOf(nm).getAllNotifications().get(0);
        assertTrue(copy.extras.getString(Notification.EXTRA_TITLE).startsWith("Copie de secours"));
        assertEquals(Notification.VISIBILITY_PRIVATE, copy.visibility);
        assertTrue(service.getSharedPreferences("reboot_recovery", 0).getAll().isEmpty());
    }

    @Test public void rescueWaitsForHiddenOriginalAndIsDeletedWhenOriginalReturns() {
        RecoveryStore rescue = new RecoveryStore(service);
        assertTrue(rescue.save(first, System.currentTimeMillis() - 1000));
        rescue.afterReboot();
        listener.active = new StatusBarNotification[0];
        listener.hidden = new StatusBarNotification[]{first};
        rescue.check(service);
        assertFalse(service.getSharedPreferences("reboot_recovery", 0).getAll().isEmpty());
        assertEquals(0, Shadows.shadowOf(service.getSystemService(NotificationManager.class)).getAllNotifications().size());
        listener.hidden = new StatusBarNotification[0];
        listener.active = new StatusBarNotification[]{first};
        rescue.check(service);
        assertTrue(service.getSharedPreferences("reboot_recovery", 0).getAll().isEmpty());
        assertEquals(0, Shadows.shadowOf(service.getSystemService(NotificationManager.class)).getAllNotifications().size());
    }

    @Test public void rescueSnapshotIsCreatedForManualReportAndRemovedWhenOriginalReturns() {
        allowIndividuals();
        listener.active = new StatusBarNotification[]{first};
        assertTrue(service.request(service.visible().get(first), 60000, false));
        assertTrue(service.getSharedPreferences("reboot_recovery", 0).contains(first.getKey()));
        listener.active = new StatusBarNotification[0];
        listener.hidden = new StatusBarNotification[]{first};
        service.onNotificationRemoved(first, null, NotificationListenerService.REASON_SNOOZED);
        listener.hidden = new StatusBarNotification[0];
        listener.active = new StatusBarNotification[]{first};
        service.onNotificationPosted(first, null);
        assertFalse(service.getSharedPreferences("reboot_recovery", 0).contains(first.getKey()));
    }

    private View find(View view, String label) {
        if (view instanceof TextView && label.contentEquals(((TextView) view).getText())) return view;
        if (view.getContentDescription() != null && label.contentEquals(view.getContentDescription())) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View match = find(group.getChildAt(i), label);
                if (match != null) return match;
            }
        }
        return null;
    }

    private EditText findField(View view, String hint) {
        if (view instanceof EditText && (hint == null || hint.contentEquals(((EditText) view).getHint()))) {
            return (EditText) view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                EditText match = findField(group.getChildAt(i), hint);
                if (match != null) return match;
            }
        }
        return null;
    }
}
