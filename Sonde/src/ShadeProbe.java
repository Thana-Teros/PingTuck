package ch.local.sonde;

import android.accessibilityservice.AccessibilityService;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayDeque;
import java.util.Locale;

public final class ShadeProbe extends AccessibilityService {
    static ShadeProbe service;
    private long until;
    private boolean opened;
    private boolean inspected;
    private boolean found;
    private boolean clickable;

    @Override protected void onServiceConnected() {
        service = this;
    }

    void startProbe() {
        inspected = found = clickable = false;
        until = SystemClock.elapsedRealtime() + 30000;
        opened = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS);
        if (!opened) until = 0;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (SystemClock.elapsedRealtime() >= until) return;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null || !"com.android.systemui".contentEquals(String.valueOf(root.getPackageName()))) return;
        inspected = true;
        ArrayDeque<AccessibilityNodeInfo> queue = new ArrayDeque<>();
        queue.add(root);
        for (int count = 0; !queue.isEmpty() && count < 800; count++) {
            AccessibilityNodeInfo node = queue.remove();
            String id = node.getViewIdResourceName();
            if (node.isVisibleToUser() && id != null && id.toLowerCase(Locale.ROOT).contains("snooze")) {
                found = true;
                clickable |= node.isClickable();
            }
            for (int i = 0; i < node.getChildCount(); i++) {
                AccessibilityNodeInfo child = node.getChild(i);
                if (child != null) queue.add(child);
            }
        }
    }

    String result() {
        if (!opened) return "Service actif. Aucune ouverture confirmée.";
        if (!inspected) return "Ouverture demandée. Aucune fenêtre System UI observée.";
        if (!found) return "System UI observé. Aucun identifiant visible contenant « snooze ».";
        return clickable ? "Commande « snooze » cliquable détectée." : "Identifiant « snooze » visible, clic direct non indiqué.";
    }

    @Override public void onInterrupt() { until = 0; }
    @Override public void onDestroy() {
        service = null;
        super.onDestroy();
    }
}
