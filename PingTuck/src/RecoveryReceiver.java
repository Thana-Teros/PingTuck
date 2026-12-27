package ch.local.reporter;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.service.notification.NotificationListenerService;

public final class RecoveryReceiver extends BroadcastReceiver {
    static final String CHECK = "ch.local.reporter.RECOVERY_CHECK";
    @Override public void onReceive(Context context, Intent intent) {
        RecoveryStore store = new RecoveryStore(context);
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) store.afterReboot();
        else if (CHECK.equals(intent.getAction())) {
            if (ReportService.connected == null) {
                try { NotificationListenerService.requestRebind(new ComponentName(context, ReportService.class)); }
                catch (RuntimeException ignored) { /* Retry when Android reconnects the listener. */ }
            }
            store.check(ReportService.connected);
        }
    }
}
