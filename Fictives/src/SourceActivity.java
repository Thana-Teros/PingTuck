package ch.local.fictives;

import android.Manifest;
import android.app.*;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.*;

public class SourceActivity extends Activity {
    private NotificationManager manager;
    private LinearLayout column;
    private TextView status;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel("normal", "Son par défaut",
                NotificationManager.IMPORTANCE_DEFAULT));
        NotificationChannel silent = new NotificationChannel("silent", "Sans son", NotificationManager.IMPORTANCE_LOW);
        silent.setSound(null, null);
        manager.createNotificationChannel(silent);

        ScrollView page = new ScrollView(this);
        page.setFitsSystemWindows(true);
        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(36, 72, 36, 60);
        page.addView(column);
        setContentView(page);
        status = new TextView(this);
        status.setTextSize(19);
        column.addView(status);
        button("Colis 42 · son normal", 42, null);
        button("Livre 17 · silencieuse", 17, null);
        button("Appel fictif", 31, Notification.CATEGORY_CALL);
        button("Alarme fictive", 32, Notification.CATEGORY_ALARM);
        button("En cours · persistante", 33, null);
        Button group = new Button(this);
        group.setText("Groupe · deux fiches");
        group.setOnClickListener(v -> sendGroup(false));
        column.addView(group);
        Button mixed = new Button(this);
        mixed.setText("Groupe · une fiche et une alarme fictive");
        mixed.setOnClickListener(v -> sendGroup(true));
        column.addView(mixed);
        Button finishTest = new Button(this);
        finishTest.setText("Terminer la tâche persistante");
        finishTest.setOnClickListener(v -> manager.cancel(33));
        column.addView(finishTest);
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    private void sendGroup(boolean mixed) {
        if (!manager.areNotificationsEnabled()) return;
        int base = mixed ? 60 : 50;
        String label = mixed ? "Groupe mixte" : "Groupe lecture";
        for (int part : new int[]{1, 2, 0}) {
            int id = base + part;
            PendingIntent open = PendingIntent.getActivity(this, id,
                    new Intent(this, DestinationActivity.class).putExtra("id", id), PendingIntent.FLAG_IMMUTABLE);
            boolean alarm = mixed && part == 2;
            Notification n = new Notification.Builder(this, "silent")
                    .setSmallIcon(R.drawable.ic_test).setContentIntent(open).setAutoCancel(true)
                    .setGroup("groupe-" + base).setGroupSummary(part == 0)
                    .setCategory(alarm ? Notification.CATEGORY_ALARM : Notification.CATEGORY_MESSAGE)
                    .setContentTitle(part == 0 ? label : (alarm ? "Alarme fictive" : "Fiche " + id))
                    .setContentText(part == 0 ? "Deux éléments fictifs" : label)
                    .setVisibility(Notification.VISIBILITY_PUBLIC).build();
            manager.notify(id, n);
        }
        status.setText("Envoi demandé · " + label);
    }

    @Override protected void onResume() {
        super.onResume();
        status.setText(manager.areNotificationsEnabled() ? "Choisir une notification fictive"
                : "Autorisez les notifications de Fictives pour le test.");
    }

    private void button(String label, int id, String category) {
        Button button = new Button(this);
        button.setText(label);
        button.setOnClickListener(v -> {
            if (!manager.areNotificationsEnabled()) return;
            Intent intent = new Intent(this, DestinationActivity.class).putExtra("id", id);
            PendingIntent open = PendingIntent.getActivity(this, id, intent, PendingIntent.FLAG_IMMUTABLE);
            Notification n = new Notification.Builder(this, id == 42 ? "normal" : "silent")
                    .setSmallIcon(R.drawable.ic_test).setCategory(category)
                    .setContentTitle(label).setContentText("Test local · toucher pour ouvrir la fiche " + id)
                    .setContentIntent(open).setAutoCancel(id != 33).setOngoing(id == 33)
                    .setVisibility(Notification.VISIBILITY_PUBLIC).build();
            manager.notify(id, n);
            status.setText("Envoi demandé · fiche " + id);
        });
        column.addView(button);
    }
}
