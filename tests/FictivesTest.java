package ch.local.fictives;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.Intent;
import android.service.notification.StatusBarNotification;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36)
public class FictivesTest {
    private SourceActivity source;
    private NotificationManager manager;

    @Before public void start() {
        source = Robolectric.buildActivity(SourceActivity.class).setup().get();
        manager = source.getSystemService(NotificationManager.class);
        Shadows.shadowOf(manager).setNotificationsEnabled(true);
    }

    private Button button(View view, String prefix) {
        if (view instanceof Button && ((Button) view).getText().toString().startsWith(prefix)) return (Button) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                Button found = button(group.getChildAt(i), prefix);
                if (found != null) return found;
            }
        }
        return null;
    }

    @Test public void notificationOpensTheOriginalDetail() throws Exception {
        button(source.getWindow().getDecorView(), "Colis").performClick();
        StatusBarNotification[] active = manager.getActiveNotifications();
        assertEquals(1, active.length);
        Notification n = active[0].getNotification();
        assertEquals("normal", n.getChannelId());
        n.contentIntent.send();
        Intent intent = Shadows.shadowOf(source.getApplication()).getNextStartedActivity();
        assertEquals(DestinationActivity.class.getName(), intent.getComponent().getClassName());
        DestinationActivity detail = Robolectric.buildActivity(DestinationActivity.class, intent).setup().get();
        TextView text = (TextView) ((ViewGroup) detail.findViewById(android.R.id.content)).getChildAt(0);
        assertTrue(text.getText().toString().contains("Fiche 42"));
    }

    @Test public void sameIdReplacesTheFixtureAndSilentChannelHasNoSound() {
        Button book = button(source.getWindow().getDecorView(), "Livre");
        book.performClick();
        book.performClick();
        StatusBarNotification[] active = manager.getActiveNotifications();
        assertEquals(1, active.length);
        assertEquals(17, active[0].getId());
        assertNull(manager.getNotificationChannel(active[0].getNotification().getChannelId()).getSound());
    }

    @Test public void mixedGroupIncludesOneAlarmAndOneSummary() {
        button(source.getWindow().getDecorView(), "Groupe · une fiche").performClick();
        StatusBarNotification[] active = manager.getActiveNotifications();
        assertEquals(3, active.length);
        int alarms = 0;
        int summaries = 0;
        for (StatusBarNotification entry : active) {
            Notification n = entry.getNotification();
            assertEquals("groupe-60", n.getGroup());
            if (Notification.CATEGORY_ALARM.equals(n.category)) alarms++;
            if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) summaries++;
        }
        assertEquals(1, alarms);
        assertEquals(1, summaries);
    }
}
