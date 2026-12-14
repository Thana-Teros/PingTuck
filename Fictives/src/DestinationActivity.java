package ch.local.fictives;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

public class DestinationActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        TextView text = new TextView(this);
        text.setPadding(48, 160, 48, 48);
        text.setTextSize(24);
        text.setText("Fictives\nFiche " + getIntent().getIntExtra("id", 0) + " ouverte depuis la notification");
        setContentView(text);
    }
}
