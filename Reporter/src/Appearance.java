package ch.local.reporter;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;

final class Appearance {
    static final int DEFAULT_ACCENT = 0xff00695e;
    static final int PERSONAL_COLOR_COUNT = 4;

    enum Mode {
        SYSTEM("Suivre le système"), LIGHT("Clair"), DARK("Sombre");

        final String label;

        Mode(String label) {
            this.label = label;
        }
    }

    final Mode mode;
    final int accent;
    final boolean dark;
    final int background;
    final int surface;
    final int outline;
    final int text;
    final int muted;
    final int onAccent;
    final int accentText;
    final int subtle;

    Appearance(Mode mode, int accent, boolean systemDark) {
        this.mode = mode;
        this.accent = accent | 0xff000000;
        dark = mode == Mode.DARK || (mode == Mode.SYSTEM && systemDark);
        background = dark ? 0xff111918 : 0xffe5ece9;
        surface = dark ? 0xff24312f : Color.WHITE;
        outline = dark ? 0xff526460 : 0xffb7c8c2;
        text = dark ? 0xfff2f8f5 : 0xff142924;
        muted = dark ? 0xffc2d4ce : 0xff415b53;
        onAccent = contrast(Color.BLACK, this.accent) >= contrast(Color.WHITE, this.accent)
                ? Color.BLACK : Color.WHITE;
        subtle = blend(surface, this.accent, dark ? 0.22 : 0.13);
        accentText = readableAccent(this.accent, text, background, surface, subtle);
    }

    static Appearance read(Context context) {
        SharedPreferences prefs = preferences(context);
        Mode mode;
        try {
            mode = Mode.valueOf(prefs.getString("mode", Mode.SYSTEM.name()));
        } catch (IllegalArgumentException invalid) {
            mode = Mode.SYSTEM;
        }
        int uiMode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return new Appearance(mode, prefs.getInt("accent", DEFAULT_ACCENT), uiMode == Configuration.UI_MODE_NIGHT_YES);
    }

    static void save(Context context, Mode mode, int accent) {
        preferences(context).edit().putString("mode", mode.name()).putInt("accent", accent).apply();
    }

    static int[] personalColors(Context context) {
        SharedPreferences prefs = preferences(context);
        int[] colors = new int[PERSONAL_COLOR_COUNT];
        for (int i = 0; i < colors.length; i++) colors[i] = prefs.getInt("palette_" + i, 0);
        return colors;
    }

    static void savePersonalColor(Context context, int slot, int color) {
        preferences(context).edit().putInt("palette_" + slot, color).apply();
    }

    static void clearPersonalColors(Context context) {
        SharedPreferences.Editor editor = preferences(context).edit();
        for (int i = 0; i < PERSONAL_COLOR_COUNT; i++) editor.remove("palette_" + i);
        editor.apply();
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("appearance", Context.MODE_PRIVATE);
    }

    static double contrast(int a, int b) {
        float first = Color.luminance(a);
        float second = Color.luminance(b);
        return (Math.max(first, second) + 0.05) / (Math.min(first, second) + 0.05);
    }

    private static int readableAccent(int accent, int fallback, int... backgrounds) {
        for (int i = 0; i <= 20; i++) {
            int candidate = blend(accent, fallback, i / 20.0);
            boolean readable = true;
            for (int background : backgrounds) {
                if (contrast(candidate, background) < 4.5) readable = false;
            }
            if (readable) return candidate;
        }
        return fallback;
    }

    private static int blend(int base, int color, double fraction) {
        return Color.rgb(
                (int) Math.round(Color.red(base) * (1 - fraction) + Color.red(color) * fraction),
                (int) Math.round(Color.green(base) * (1 - fraction) + Color.green(color) * fraction),
                (int) Math.round(Color.blue(base) * (1 - fraction) + Color.blue(color) * fraction));
    }
}
