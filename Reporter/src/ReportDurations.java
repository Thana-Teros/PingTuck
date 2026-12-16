package ch.local.reporter;

import android.content.Context;
import android.content.SharedPreferences;

final class ReportDurations {
    enum Unit {
        SECONDS("Secondes", "s", 1),
        MINUTES("Minutes", "min", 60),
        HOURS("Heures", "h", 3600),
        DAYS("Jours", "j", 86400);

        final String label;
        final String shortLabel;
        final int seconds;

        Unit(String label, String shortLabel, int seconds) {
            this.label = label;
            this.shortLabel = shortLabel;
            this.seconds = seconds;
        }

        int maximumValue() {
            return (int) (ReportService.MAX_DELAY_MS / (1000L * seconds));
        }

        @Override public String toString() {
            return label;
        }
    }

    static final class Preset {
        final int value;
        final Unit unit;

        Preset(int value, Unit unit) {
            this.value = value;
            this.unit = unit;
        }

        long millis() {
            return value * unit.seconds * 1000L;
        }

        String label() {
            return value + " " + unit.shortLabel;
        }
    }

    private ReportDurations() {}

    static Preset[] defaults() {
        return new Preset[]{new Preset(15, Unit.MINUTES), new Preset(1, Unit.HOURS), new Preset(3, Unit.HOURS)};
    }

    static Preset[] read(Context context) {
        SharedPreferences prefs = context.getSharedPreferences("durations", Context.MODE_PRIVATE);
        Preset[] presets = defaults();
        for (int i = 0; i < presets.length; i++) {
            int minutes = prefs.getInt("preset_" + i, 0);
            if (minutes > Unit.MINUTES.maximumValue()) minutes = Unit.MINUTES.maximumValue();
            if (minutes > 0) {
                presets[i] = minutes % 1440 == 0 ? new Preset(minutes / 1440, Unit.DAYS)
                        : minutes % 60 == 0 ? new Preset(minutes / 60, Unit.HOURS)
                        : new Preset(minutes, Unit.MINUTES);
            }
            String storedUnit = prefs.getString("unit_" + i, "");
            int value = prefs.getInt("value_" + i, 0);
            for (Unit unit : Unit.values()) {
                if (unit.name().equals(storedUnit) && value >= 1) {
                    presets[i] = value > unit.maximumValue()
                            ? new Preset(Unit.MINUTES.maximumValue(), Unit.MINUTES)
                            : new Preset(value, unit);
                    break;
                }
            }
        }
        return presets;
    }

    static void save(Context context, Preset[] presets) {
        SharedPreferences.Editor editor = context.getSharedPreferences("durations", Context.MODE_PRIVATE).edit();
        for (int i = 0; i < presets.length; i++) {
            editor.putInt("value_" + i, presets[i].value).putString("unit_" + i, presets[i].unit.name());
        }
        editor.apply();
    }

    static Preset parse(String text, Unit unit) {
        try {
            int value = Integer.parseInt(text);
            return value >= 1 && value <= unit.maximumValue() ? new Preset(value, unit) : null;
        } catch (NumberFormatException invalid) {
            return null;
        }
    }

    static String label(int minutes) {
        int hours = minutes / 60;
        int remainder = minutes % 60;
        if (hours == 0) return remainder + " min";
        return remainder == 0 ? hours + " h" : hours + " h " + remainder;
    }
}
