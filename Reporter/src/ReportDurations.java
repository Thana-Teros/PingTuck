package ch.local.reporter;

import android.content.Context;
import android.content.SharedPreferences;

final class ReportDurations {
    private static final int MAX_MINUTES = (int) (ReportService.MAX_DELAY_MS / 60000);

    private ReportDurations() {}

    static int[] defaults() {
        return new int[]{15, 60, 180};
    }

    static int[] read(Context context) {
        SharedPreferences prefs = context.getSharedPreferences("durations", Context.MODE_PRIVATE);
        int[] minutes = defaults();
        for (int i = 0; i < minutes.length; i++) {
            int stored = prefs.getInt("preset_" + i, minutes[i]);
            if (stored >= 1 && stored <= MAX_MINUTES) minutes[i] = stored;
        }
        return minutes;
    }

    static void save(Context context, int[] minutes) {
        SharedPreferences.Editor editor = context.getSharedPreferences("durations", Context.MODE_PRIVATE).edit();
        for (int i = 0; i < minutes.length; i++) editor.putInt("preset_" + i, minutes[i]);
        editor.apply();
    }

    static int parse(String value) {
        try {
            int minutes = Integer.parseInt(value);
            return minutes >= 1 && minutes <= MAX_MINUTES ? minutes : 0;
        } catch (NumberFormatException invalid) {
            return 0;
        }
    }

    static String label(int minutes) {
        int hours = minutes / 60;
        int remainder = minutes % 60;
        if (hours == 0) return remainder + " min";
        return remainder == 0 ? hours + " h" : hours + " h " + remainder;
    }
}
