package ch.local.sonde;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.*;

public final class ProbeActivity extends Activity {
    private TextView status;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout column = new LinearLayout(this);
        column.setPadding(40, 120, 40, 80);
        column.setOrientation(LinearLayout.VERTICAL);
        TextView info = new TextView(this);
        info.setTextSize(18);
        info.setText("Environnement de test uniquement. Préparez une notification fictive. Activez explicitement la sonde dans Accessibilité, puis lancez un essai. Dépliez la notification dans le volet et revenez ici. Désactivez la sonde après l’essai.");
        column.addView(info);
        Button settings = new Button(this);
        settings.setText("Réglages d’accessibilité");
        settings.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        column.addView(settings);
        Button run = new Button(this);
        run.setText("Ouvrir le volet et observer 30 s");
        run.setOnClickListener(v -> {
            if (ShadeProbe.service != null) ShadeProbe.service.startProbe();
            update();
        });
        column.addView(run);
        status = new TextView(this);
        status.setTextSize(17);
        column.addView(status);
        ScrollView page = new ScrollView(this);
        page.addView(column);
        setContentView(page);
    }

    @Override protected void onResume() {
        super.onResume();
        update();
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) update();
    }

    private void update() {
        ShadeProbe probe = ShadeProbe.service;
        status.setText(probe == null ? "Service désactivé ou indisponible" : probe.result());
    }
}
