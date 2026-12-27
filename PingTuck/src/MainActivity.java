package ch.local.reporter;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.StatusBarManager;
import android.app.TimePickerDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.text.Collator;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final int SHORTCUT_PERMISSION = 20;
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
    private DateTimeFormatter returnDay() {
        return DateTimeFormatter.ofPattern("EEEE d MMMM", getResources().getConfiguration().getLocales().get(0));
    }
    private DateTimeFormatter returnTime() {
        return DateTimeFormatter.ofPattern(getString(R.string.return_time_pattern), getResources().getConfiguration().getLocales().get(0));
    }
    private DateTimeFormatter snoozedTime() {
        return DateTimeFormatter.ofPattern(getString(R.string.snoozed_time_pattern), getResources().getConfiguration().getLocales().get(0));
    }
    private static final int[] ACCENT_PRESETS = {
            Appearance.DEFAULT_ACCENT, 0xff338045, 0xff0288a0, 0xff4d46b3,
            0xff8b51c4, 0xffdf741c, 0xffd5a717, 0xff546473
    };
    private String[] accentPresetNames() { return new String[] {
            getString(R.string.text_133), getString(R.string.text_134), getString(R.string.text_135), getString(R.string.text_136),
            getString(R.string.text_137), getString(R.string.text_138), getString(R.string.text_139), getString(R.string.text_140)
    }; }
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable render = this::render;
    private LinearLayout body;
    private ScrollView scroll;
    private Appearance appearance;
    private AlertDialog dialog;
    private AlertDialog paletteConfirmation;
    private ComponentName listener;
    private boolean askedRebind;
    private boolean showingSettings;
    private boolean showingSnoozed;
    private String openApp;
    private int homeScroll;
    private Integer pendingScroll;
    private final String[] appQueries = {"", ""};
    private final android.view.ViewTreeObserver.OnGlobalLayoutListener restoreScroll = this::restoreScrollPosition;

    private void restoreScrollPosition() {
        scroll.getViewTreeObserver().removeOnGlobalLayoutListener(restoreScroll);
        if (pendingScroll != null) {
            int position = pendingScroll;
            pendingScroll = null;
            scroll.scrollTo(0, position);
        }
    }
    private final android.window.OnBackInvokedCallback homeBack = () -> navigate(false, null);

    @Override protected void onCreate(Bundle state) {
        appearance = Appearance.read(this);
        if (appearance.dark) setTheme(R.style.ThemeDark);
        super.onCreate(state);
        listener = new ComponentName(this, ReportService.class);
        setRecentsScreenshotEnabled(false);
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(appearance.background);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        body = column(16);
        body.setSaveEnabled(false);
        body.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        body.setImportantForContentCapture(View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS);
        scroll.addView(body);
        setContentView(scroll);
        WindowInsetsController systemBars = getWindow().getInsetsController();
        int lightBars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        if (systemBars != null) systemBars.setSystemBarsAppearance(appearance.dark ? 0 : lightBars, lightBars);
        if (state != null) {
            homeScroll = state.getInt("homeScroll");
            String[] queries = state.getStringArray("appQueries");
            if (queries != null && queries.length == appQueries.length) {
                System.arraycopy(queries, 0, appQueries, 0, appQueries.length);
            }
            navigate(state.getBoolean("settings"), state.getString("openApp"), state.getBoolean("snoozed"));
            pendingScroll = state.getInt("scroll");
        }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putBoolean("settings", showingSettings);
        state.putBoolean("snoozed", showingSnoozed);
        state.putString("openApp", openApp);
        state.putInt("homeScroll", homeScroll);
        state.putStringArray("appQueries", appQueries);
        state.putInt("scroll", pendingScroll == null ? scroll.getScrollY() : pendingScroll);
        super.onSaveInstanceState(state);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        showSettings(false);
    }

    private void showSettings(boolean show) {
        navigate(show, null);
    }

    private void navigate(boolean settings, String app) {
        navigate(settings, app, false);
    }

    private void navigate(boolean settings, String app, boolean snoozed) {
        boolean wasOnSubpage = showingSettings || openApp != null || showingSnoozed;
        boolean onSubpage = settings || app != null || snoozed;
        if (onSubpage && !wasOnSubpage) {
            homeScroll = pendingScroll == null ? scroll.getScrollY() : pendingScroll;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, homeBack);
        } else if (!onSubpage && wasOnSubpage) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(homeBack);
        }
        showingSettings = settings;
        showingSnoozed = snoozed;
        openApp = app;
        pendingScroll = onSubpage ? 0 : wasOnSubpage ? homeScroll : scroll.getScrollY();
        render();
    }

    @Override protected void onResume() {
        super.onResume();
        ReportService.refresh = () -> {
            handler.removeCallbacks(render);
            handler.postDelayed(render, 100);
        };
        if (ReportService.connected != null) ReportService.connected.shortcutChanged();
        render();
    }

    @Override protected void onPause() {
        ReportService.refresh = null;
        handler.removeCallbacksAndMessages(null);
        if (paletteConfirmation != null) paletteConfirmation.dismiss();
        if (dialog != null) dialog.dismiss();
        dialog = null;
        if (pendingScroll == null) pendingScroll = scroll.getScrollY();
        scroll.getViewTreeObserver().removeOnGlobalLayoutListener(restoreScroll);
        body.removeAllViews();
        super.onPause();
    }

    private void render() {
        if (pendingScroll == null) pendingScroll = scroll.getScrollY();
        renderContent();
        scroll.getViewTreeObserver().removeOnGlobalLayoutListener(restoreScroll);
        scroll.getViewTreeObserver().addOnGlobalLayoutListener(restoreScroll);
    }

    private void renderContent() {
        body.removeAllViews();
        if (getSystemService(KeyguardManager.class).isKeyguardLocked()) {
            text(body, getString(R.string.text_000), 20, appearance.text, true);
            handler.postDelayed(render, 500);
            return;
        }
        if (showingSettings) {
            renderSettings();
            return;
        }
        if (showingSnoozed && openApp != null) {
            renderSnoozedGroup();
            return;
        }
        if (showingSnoozed) {
            renderSnoozed();
            return;
        }
        if (openApp != null) {
            renderGroupDetails();
            return;
        }
        LinearLayout top = row();
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_tile);
        icon.setColorFilter(appearance.onAccent);
        icon.setBackground(shape(appearance.accent, 32));
        icon.setPadding(dp(6), dp(6), dp(6), dp(6));
        top.addView(icon, dp(32), dp(32));
        TextView title = text(top, getString(R.string.app_name), 25, appearance.text, true);
        title.setPadding(0, 0, 0, 0);
        LinearLayout.LayoutParams titleSize = new LinearLayout.LayoutParams(0, -2, 1);
        titleSize.setMarginStart(dp(10));
        title.setLayoutParams(titleSize);
        boolean compactHeader = getResources().getConfiguration().fontScale > 1.15f
                || getResources().getConfiguration().screenWidthDp < 360;
        LinearLayout actions = compactHeader ? row() : top;
        Button helpAction = quietButton("?", v -> showHelpMenu());
        helpAction.setTextSize(32);
        helpAction.setTypeface(Typeface.DEFAULT_BOLD);
        helpAction.setGravity(Gravity.CENTER);
        helpAction.setMinWidth(dp(48));
        helpAction.setContentDescription(getString(R.string.help_title));
        actions.addView(helpAction, new LinearLayout.LayoutParams(dp(48), dp(48)));
        ImageButton settingsAction = new ImageButton(this);
        settingsAction.setMinimumWidth(dp(48));
        settingsAction.setMinimumHeight(dp(48));
        settingsAction.setContentDescription(getString(R.string.text_001));
        settingsAction.setImageResource(R.drawable.ic_settings);
        settingsAction.setImageTintList(ColorStateList.valueOf(appearance.accentText));
        settingsAction.setScaleType(ImageView.ScaleType.CENTER);
        // The question-mark glyph sits below its view centre; align the visible shapes.
        settingsAction.setPadding(0, dp(8), 0, 0);
        settingsAction.setBackground(quietButton("", v -> {}).getBackground());
        settingsAction.setOnClickListener(v -> showSettings(true));
        actions.addView(settingsAction, new LinearLayout.LayoutParams(dp(48), dp(48)));
        body.addView(top);
        if (compactHeader) body.addView(actions);
        AppChoices rules = new AppChoices(this);
        boolean granted = getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(listener);
        if (!granted) {
            askedRebind = false;
            LinearLayout intro = panel();
            text(intro, getString(R.string.text_002), 22, appearance.text, true);
            text(intro, getString(R.string.text_003), 16, appearance.muted, false);
            text(intro, getString(R.string.text_004), 15, appearance.muted, false);
            intro.addView(button(getString(R.string.text_005), true, v -> showSettings(true)));
            return;
        }
        body.addView(quietButton(getString(R.string.text_006), v -> navigate(false, null, true)));
        ReportService service = ReportService.connected;
        if (service == null) {
            if (!askedRebind) {
                askedRebind = true;
                try { ReportService.requestRebind(listener); } catch (RuntimeException ignored) {}
            }
            text(body, getString(R.string.text_007), 17, appearance.text, false);
            body.addView(button(getString(R.string.text_008), true, v -> { askedRebind = false; render(); }));
        } else if (rules.apps.isEmpty()) {
            text(body, getString(R.string.text_009), 16, appearance.muted, false);
        } else {
            askedRebind = false;
            try {
                Map<StatusBarNotification, Selection> items = service.visible();
                text(body, items.isEmpty() ? getString(R.string.text_010) : getString(R.string.text_011), 18, appearance.text, true);
                ReportDurations.Preset[] presets = ReportDurations.read(this);
                Map<String, Integer> appCounts = new HashMap<>();
                for (Selection choice : items.values()) {
                    if (choice.group == null) appCounts.merge(choice.app, 1, Integer::sum);
                }
                Set<String> shown = new HashSet<>();
                items.forEach((item, choice) -> {
                    if (choice.group != null) return;
                    int count = appCounts.get(choice.app);
                    if (rules.groups.contains(choice.app) && count > 1) {
                        if (shown.add(choice.app)) applicationCard(
                                choice.app, count, service.applicationReport(choice.app, items), presets);
                    } else {
                        notificationCard(item, choice, presets);
                    }
                });
                if (items.isEmpty()) {
                    text(body, getString(R.string.text_012), 15, appearance.muted, false);
                }
            } catch (RuntimeException unavailable) {
                text(body, getString(R.string.text_013), 16, appearance.text, false);
                body.addView(button(getString(R.string.text_014), false, v -> render()));
            }
        }
    }

    private void renderSnoozed() {
        body.addView(quietButton(getString(R.string.text_015), v -> navigate(false, null)));
        text(body, getString(R.string.text_006), 24, appearance.text, true);
        ReportService service = ReportService.connected;
        if (service == null) {
            text(body, getString(R.string.text_007), 16, appearance.muted, false);
            return;
        }
        try {
            Map<StatusBarNotification, Selection> items = service.snoozed();
            if (items.isEmpty()) {
                text(body, getString(R.string.text_016),
                        16, appearance.muted, false);
                return;
            }
            Set<String> displayedGroups = new HashSet<>();
            for (Map.Entry<StatusBarNotification, Selection> entry : items.entrySet()) {
                if (entry.getValue() != null && entry.getValue().group != null) {
                    displayedGroups.add(entry.getKey().getGroupKey());
                }
            }
            items.forEach((item, choice) -> {
                if (!Selection.isSummary(item) && displayedGroups.contains(item.getGroupKey())) return;
                snoozedCard(item, choice, true);
            });
        } catch (RuntimeException unavailable) {
            text(body, getString(R.string.text_013), 16, appearance.text, false);
            body.addView(button(getString(R.string.text_014), false, v -> render()));
        }
    }

    private void snoozedCard(StatusBarNotification item, Selection choice, boolean allowGroupDetails) {
                LinearLayout card = panel();
                ReportService service = ReportService.connected;
                if (service == null) return;
                long deadline = service.requestedDeadline(item, choice);
                String when = deadline == 0 ? getString(choice != null && service.hasDifferentDeadlines(choice)
                        ? R.string.different_deadlines : R.string.text_017) : getString(R.string.text_018) +
                        snoozedTime().format(Instant.ofEpochMilli(deadline).atZone(ZoneId.systemDefault()));
                text(card, nameOf(item.getPackageName()) + "  ·  " + when, 14, appearance.accentText, true);
                if (choice != null && choice.grouped()) {
                    String label = getString(R.string.text_019) + notificationCount(choice.members.size());
                    if (allowGroupDetails && choice.group != null) {
                        card.addView(quietButton(label + "  ›", v -> navigate(false, choice.group, true)));
                    } else text(card, label, 14, appearance.muted, true);
                }
                Notification n = item.getNotification();
                String title = preview(n, Notification.EXTRA_TITLE);
                CharSequence message = n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
                if (message == null || message.length() == 0) {
                    message = n.extras.getCharSequence(Notification.EXTRA_TEXT);
                }
                if (!title.isEmpty()) text(card, title, 18, appearance.text, true);
                if (message != null && message.length() > 0) {
                    text(card, message.toString(), 15, appearance.muted, false);
                } else if (title.isEmpty()) {
                    text(card, getString(R.string.text_020), 15, appearance.muted, false);
                }
                if (choice != null) {
                    String action = choice.grouped() ? getString(R.string.text_021) : getString(R.string.text_022);
                    card.addView(button(action, true, v -> pickDay(choice, true)));
                    String returnAction = choice.grouped() ? getString(R.string.text_023) : getString(R.string.text_024);
                    card.addView(quietButton(returnAction, v -> confirmEarlyReturn(choice)));
                } else {
                    text(card, getString(R.string.text_025),
                            14, appearance.muted, false);
                }
    }

    private void renderSnoozedGroup() {
        body.addView(quietButton(getString(R.string.text_006), v -> navigate(false, null, true)));
        ReportService service = ReportService.connected;
        if (service == null) {
            text(body, getString(R.string.text_007), 16, appearance.muted, false);
            return;
        }
        try {
            Map<StatusBarNotification, Selection> items = service.snoozed();
            String app = items.keySet().stream()
                    .filter(item -> openApp.equals(item.getGroupKey()))
                    .map(StatusBarNotification::getPackageName)
                    .findFirst().orElse(null);
            if (app != null) text(body, getString(R.string.text_019) + nameOf(app),
                    24, appearance.text, true);
            int count = 0;
            for (Map.Entry<StatusBarNotification, Selection> entry : items.entrySet()) {
                StatusBarNotification item = entry.getKey();
                if (openApp.equals(item.getGroupKey()) && !Selection.isSummary(item)) {
                    snoozedCard(item, entry.getValue(), false);
                    count++;
                }
            }
            if (count == 0) text(body, getString(R.string.text_034), 16, appearance.muted, false);
        } catch (RuntimeException unavailable) {
            text(body, getString(R.string.text_013), 16, appearance.text, false);
            body.addView(button(getString(R.string.text_014), false, v -> render()));
        }
    }

    private void confirmEarlyReturn(Selection choice) {
        dialog = new AlertDialog.Builder(this).setTitle(getString(R.string.text_026))
                .setMessage(getString(R.string.text_027)
                        + (choice.grouped() ? getString(R.string.text_028) : getString(R.string.text_029)) + getString(R.string.text_030))
                .setNegativeButton(getString(R.string.text_031), null)
                .setPositiveButton(getString(R.string.text_032), (d, which) -> {
                    ReportService service = ReportService.connected;
                    try {
                        if (service != null && service.returnSoon(choice)) return;
                    } catch (RuntimeException unavailable) {
                        // The selection or the listener can disappear before confirmation.
                    }
                    toast(getString(R.string.text_033));
                    render();
                }).create();
        showDialog(dialog);
    }

    private void renderGroupDetails() {
        body.addView(quietButton(getString(R.string.text_015), v -> navigate(false, null)));
        text(body, nameOf(openApp), 24, appearance.text, true);
        ReportService service = ReportService.connected;
        if (service == null) {
            text(body, getString(R.string.text_007), 16, appearance.muted, false);
            return;
        }
        try {
            ReportDurations.Preset[] presets = ReportDurations.read(this);
            Map<StatusBarNotification, Selection> available = service.visible();
            long count = available.values().stream()
                    .filter(choice -> choice.group == null && openApp.equals(choice.app)).count();
            if (count > 0) text(body, notificationCount(count), 15, appearance.muted, false);
            for (Map.Entry<StatusBarNotification, Selection> entry : available.entrySet()) {
                StatusBarNotification item = entry.getKey();
                Selection choice = entry.getValue();
                if (choice.group == null && openApp.equals(choice.app)) {
                    notificationCard(item, choice, presets);
                }
            }
            if (count == 0) text(body, getString(R.string.text_034), 16, appearance.muted, false);
        } catch (RuntimeException unavailable) {
            text(body, getString(R.string.text_013), 16, appearance.text, false);
            body.addView(button(getString(R.string.text_014), false, v -> render()));
        }
    }

    private void renderSettings() {
        body.addView(quietButton(getString(R.string.text_015), v -> showSettings(false)));
        text(body, getString(R.string.text_001), 26, appearance.text, true);
        AppChoices rules = new AppChoices(this);
        LinearLayout apps = panel();
        text(apps, getString(R.string.text_035), 19, appearance.text, true);
        addSettingButton(apps, button(getString(R.string.text_036) + rules.apps.size(), false, v -> chooseApps(false)));
        Button groups = button(getString(R.string.text_037) + rules.groups.size(), false, v -> chooseApps(true));
        groups.setEnabled(!rules.apps.isEmpty());
        addSettingButton(apps, groups);
        addSettingButton(apps, button(getString(R.string.text_038), false, v -> settings()));

        LinearLayout timing = panel();
        text(timing, getString(R.string.text_039), 19, appearance.text, true);
        addSettingButton(timing, button(getString(R.string.text_040), false, v -> chooseDurations()));
        ReportService service = ReportService.connected;
        if (service != null && service.hasSound()) {
            LinearLayout sound = panel();
            text(sound, getString(R.string.text_041), 19, appearance.text, true);
            addSettingButton(sound, button(getString(R.string.text_042), false, v -> service.disableSounds()));
        }
        LinearLayout shortcuts = panel();
        text(shortcuts, getString(R.string.text_043), 18, appearance.text, true);
        Switch shadeShortcut = new Switch(this);
        shadeShortcut.setText(getString(R.string.text_044));
        shadeShortcut.setMinHeight(dp(48));
        shadeShortcut.setThumbTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[0]},
                new int[]{appearance.accentText, appearance.outline}));
        shadeShortcut.setChecked(ShadeShortcut.requested(this));
        shadeShortcut.setOnCheckedChangeListener((view, enabled) -> {
            if (enabled && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, SHORTCUT_PERMISSION);
            } else {
                setShadeShortcut(enabled);
            }
        });
        shortcuts.addView(shadeShortcut);
        text(shortcuts, getString(R.string.text_045), 15, appearance.muted, false);
        if (ShadeShortcut.requested(this)
                && !getSystemService(NotificationManager.class).areNotificationsEnabled()) {
            addSettingButton(shortcuts, button(getString(R.string.text_046), false, v ->
                    startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()))));
        }
        addSettingButton(shortcuts, button(getString(R.string.text_047), false, v -> addTile()));
        text(shortcuts, getString(R.string.text_048),
                15, appearance.muted, false);

        LinearLayout style = panel();
        text(style, getString(R.string.text_049), 19, appearance.text, true);
        addSettingButton(style, button(getString(R.string.language), false, v -> chooseLanguage()));
        addSettingButton(style, button(getString(R.string.text_050) + getResources().getStringArray(R.array.theme_modes)[appearance.mode.ordinal()], false, v -> chooseTheme()));
        addSettingButton(style, button(getString(R.string.text_051), false, v -> chooseAccent()));

        LinearLayout help = panel();
        text(help, getString(R.string.help_title), 19, appearance.text, true);
        addSettingButton(help, button(getString(R.string.help_notifications_title), false, v -> {
            dialog = new AlertDialog.Builder(this).setTitle(getString(R.string.help_notifications_title))
                    .setMessage(getString(R.string.help_notifications_message))
                    .setPositiveButton(android.R.string.ok, null).create();
            showDialog(dialog);
        }));
        addSettingButton(help, button(getString(R.string.help_use_title), false, v -> {
            dialog = new AlertDialog.Builder(this).setTitle(getString(R.string.help_use_title))
                    .setMessage(getString(R.string.help_use_message))
                    .setPositiveButton(android.R.string.ok, null).create();
            showDialog(dialog);
        }));
        addSettingButton(help, button(getString(R.string.help_groups_title), false, v -> {
            dialog = new AlertDialog.Builder(this).setTitle(getString(R.string.help_groups_title))
                    .setMessage(getString(R.string.help_groups_message))
                    .setPositiveButton(android.R.string.ok, null).create();
            showDialog(dialog);
        }));
        addSettingButton(help, button(getString(R.string.help_snooze_limit_title), false, v -> {
            dialog = new AlertDialog.Builder(this).setTitle(getString(R.string.help_snooze_limit_title))
                    .setMessage(getString(R.string.help_snooze_limit_message))
                    .setPositiveButton(android.R.string.ok, null).create();
            showDialog(dialog);
        }));
    }

    private void showHelpMenu() {
        int[] titles = {R.string.help_notifications_title, R.string.help_use_title,
                R.string.help_groups_title, R.string.help_snooze_limit_title};
        int[] messages = {R.string.help_notifications_message, R.string.help_use_message,
                R.string.help_groups_message, R.string.help_snooze_limit_message};
        String[] labels = new String[titles.length];
        for (int i = 0; i < titles.length; i++) labels[i] = getString(titles[i]);
        dialog = new AlertDialog.Builder(this).setTitle(getString(R.string.help_title))
                .setItems(labels, (d, index) -> {
                    dialog = new AlertDialog.Builder(this).setTitle(getString(titles[index]))
                            .setMessage(getString(messages[index]))
                            .setPositiveButton(android.R.string.ok, null).create();
                    showDialog(dialog);
                }).setNegativeButton(getString(R.string.text_031), null).create();
        showDialog(dialog);
    }

    private void chooseLanguage() {
        android.app.LocaleManager manager = getSystemService(android.app.LocaleManager.class);
        android.os.LocaleList current = manager.getApplicationLocales();
        String[] tags = getResources().getStringArray(R.array.language_tags);
        int selected = languageSelection(tags, current);
        dialog = new AlertDialog.Builder(this).setTitle(getString(R.string.language))
                .setSingleChoiceItems(getResources().getStringArray(R.array.languages), selected, (d, index) -> {
                    d.dismiss();
                    manager.setApplicationLocales(index == 0 ? android.os.LocaleList.getEmptyLocaleList()
                            : android.os.LocaleList.forLanguageTags(tags[index]));
                }).setNegativeButton(getString(R.string.text_031), null).create();
        showDialog(dialog);
    }

    static int languageSelection(String[] tags, android.os.LocaleList current) {
        int selected = 0;
        if (!current.isEmpty()) {
            Locale locale = current.get(0);
            for (int i = 1; i < tags.length; i++) {
                if (Locale.forLanguageTag(tags[i]).toLanguageTag().equalsIgnoreCase(locale.toLanguageTag())) return i;
            }
            for (int i = 1; i < tags.length; i++) {
                if (Locale.forLanguageTag(tags[i]).getLanguage().equals(locale.getLanguage())) return i;
            }
        }
        return selected;
    }

    private void addSettingButton(LinearLayout section, Button action) {
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-1, -2);
        size.topMargin = dp(6);
        section.addView(action, size);
    }

    private void chooseTheme() {
        Appearance.Mode[] modes = Appearance.Mode.values();
        String[] labels = new String[modes.length];
        labels = getResources().getStringArray(R.array.theme_modes);
        dialog = new AlertDialog.Builder(this).setTitle(getString(R.string.text_052))
                .setSingleChoiceItems(labels, appearance.mode.ordinal(), (d, i) -> {
                    d.dismiss();
                    if (modes[i] != appearance.mode) {
                        Appearance.save(this, modes[i], appearance.accent);
                        recreate();
                    }
                }).setNegativeButton(getString(R.string.text_031), null).create();
        showDialog(dialog);
    }

    private void chooseAccent() {
        LinearLayout content = column(10);
        LinearLayout hexRow = row();
        content.addView(hexRow);
        EditText preview = new EditText(this);
        preview.setSingleLine(true);
        preview.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        preview.setContentDescription(getString(R.string.text_053));
        preview.setHint("#RRGGBB");
        preview.setTextSize(18);
        preview.setGravity(Gravity.CENTER);
        preview.setMinHeight(dp(48));
        preview.setSelectAllOnFocus(true);
        hexRow.addView(preview, new LinearLayout.LayoutParams(0, -2, 1));
        Button copy = button(getString(R.string.text_054), false, v -> {
            Integer color = readAccentCode(preview);
            if (color != null) getSystemService(ClipboardManager.class)
                    .setPrimaryClip(ClipData.newPlainText(getString(R.string.text_051), accentCode(color)));
        });
        copy.setContentDescription(getString(R.string.text_055));
        LinearLayout.LayoutParams copySize = new LinearLayout.LayoutParams(-2, -2);
        copySize.setMarginStart(dp(8));
        hexRow.addView(copy, copySize);
        String[] names = {getString(R.string.text_056), getString(R.string.text_057), getString(R.string.text_058)};
        SeekBar[] sliders = new SeekBar[names.length];
        Button[] swatches = accentSwatches(content, color -> preview.setText(accentCode(color)));
        int[] savedColors = Appearance.personalColors(this);
        Button[] personalSwatches = personalSwatches(content, preview, savedColors);
        text(content, getString(R.string.text_059), 15, appearance.text, true).setAccessibilityHeading(true);
        TextView[] values = new TextView[names.length];
        for (int i = 0; i < names.length; i++) {
            LinearLayout channel = row();
            content.addView(channel);
            values[i] = text(channel, names[i], 15, appearance.text, true);
            values[i].setMinWidth(dp(92));
            SeekBar slider = new SeekBar(this);
            slider.setMax(255);
            slider.setMinHeight(dp(48));
            slider.setContentDescription(names[i]);
            slider.setProgressTintList(ColorStateList.valueOf(appearance.accentText));
            slider.setThumbTintList(ColorStateList.valueOf(appearance.accentText));
            channel.addView(slider, new LinearLayout.LayoutParams(0, -2, 1));
            sliders[i] = slider;
        }
        Runnable updatePreview = () -> {
            int rgb = sliderColor(sliders);
            Appearance previewColors = new Appearance(appearance.mode, rgb, appearance.dark);
            preview.setTextColor(previewColors.onAccent);
            GradientDrawable background = shape(rgb, 10);
            background.setStroke(dp(1), appearance.outline);
            preview.setBackground(background);
            for (int i = 0; i < swatches.length; i++) {
                markSwatch(swatches[i], ACCENT_PRESETS[i], rgb);
            }
            for (int i = 0; i < personalSwatches.length; i++) markSwatch(personalSwatches[i], savedColors[i], rgb);
            for (int i = 0; i < names.length; i++) {
                values[i].setText(names[i] + " · " + sliders[i].getProgress());
            }
        };
        setSliderColor(sliders, appearance.accent);
        preview.setText(accentCode(appearance.accent));
        boolean[] updatingSliders = {false};
        preview.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable input) {
                preview.setError(null);
                Integer color = parseAccentCode(input.toString());
                if (color == null || color == sliderColor(sliders)) return;
                updatingSliders[0] = true;
                setSliderColor(sliders, color);
                updatingSliders[0] = false;
                updatePreview.run();
            }
        });
        SeekBar.OnSeekBarChangeListener listener = new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                if (updatingSliders[0]) return;
                preview.setText(accentCode(sliderColor(sliders)));
                updatePreview.run();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        };
        for (SeekBar slider : sliders) slider.setOnSeekBarChangeListener(listener);
        updatePreview.run();
        ScrollView form = new ScrollView(this);
        form.addView(content);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.addView(form, new LinearLayout.LayoutParams(-1, -2, 1));
        LinearLayout actions = row();
        if (getResources().getConfiguration().fontScale > 1.15f
                || getResources().getConfiguration().screenWidthDp < 360) {
            actions.setOrientation(LinearLayout.VERTICAL);
        }
        actions.setPadding(dp(10), dp(6), dp(10), dp(8));
        layout.addView(actions);
        AlertDialog picker = new AlertDialog.Builder(this).setTitle(getString(R.string.text_051))
                .setView(layout).create();
        picker.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        content.setFocusableInTouchMode(true);
        content.requestFocus();
        dialog = picker;
        addAccentAction(actions, getString(R.string.text_031), false, v -> picker.dismiss());
        addAccentAction(actions, getString(R.string.text_060), false, v -> preview.setText(accentCode(Appearance.DEFAULT_ACCENT)));
        addAccentAction(actions, getString(R.string.text_061), true, v -> {
            Integer color = readAccentCode(preview);
            if (color == null) return;
            Appearance.save(this, appearance.mode, color);
            appearance = Appearance.read(this);
            picker.dismiss();
            render();
        });
        showDialog(picker);
    }

    private void addAccentAction(LinearLayout row, String label, boolean primary, View.OnClickListener action) {
        Button button = button(label, primary, action);
        button.setPadding(dp(3), 0, dp(3), 0);
        boolean stacked = row.getOrientation() == LinearLayout.VERTICAL;
        LinearLayout.LayoutParams size = stacked ? new LinearLayout.LayoutParams(-1, -2)
                : new LinearLayout.LayoutParams(0, -2, 1);
        if (row.getChildCount() > 0) {
            if (stacked) size.topMargin = dp(6); else size.setMarginStart(dp(6));
        }
        row.addView(button, size);
    }

    private static String accentCode(int color) {
        return String.format(Locale.ROOT, "#%06X", color & 0xffffff);
    }

    private static Integer parseAccentCode(String input) {
        String hex = input.trim();
        if (!hex.matches("#?[0-9a-fA-F]{6}")) return null;
        return Color.parseColor(hex.startsWith("#") ? hex : "#" + hex);
    }

    private static Integer readAccentCode(EditText preview) {
        Integer color = parseAccentCode(preview.getText().toString());
        if (color == null) {
            preview.requestFocus();
            preview.setError(preview.getContext().getString(R.string.text_062));
        }
        return color;
    }

    private Button[] accentSwatches(LinearLayout content, java.util.function.IntConsumer selectColor) {
        text(content, getString(R.string.text_063), 15, appearance.text, true).setAccessibilityHeading(true);
        Button[] swatches = new Button[ACCENT_PRESETS.length];
        int columns = 4;
        for (int start = 0; start < swatches.length; start += columns) {
            LinearLayout colors = row();
            LinearLayout.LayoutParams rowSize = new LinearLayout.LayoutParams(-1, -2);
            rowSize.bottomMargin = dp(6);
            content.addView(colors, rowSize);
            for (int i = start; i < start + columns; i++) {
                int color = ACCENT_PRESETS[i];
                Button swatch = button("", false, v -> selectColor.accept(color));
                swatch.setContentDescription(accentPresetNames()[i]);
                placeSwatch(colors, swatch, i > start);
                tintSwatch(swatch, color);
                swatches[i] = swatch;
            }
        }
        return swatches;
    }

    private Button[] personalSwatches(LinearLayout content, EditText preview, int[] colors) {
        text(content, getString(R.string.text_064), 15, appearance.text, true).setAccessibilityHeading(true);
        LinearLayout slots = row();
        content.addView(slots);
        Button[] swatches = new Button[colors.length];
        Runnable refresh = () -> {
            Integer selected = parseAccentCode(preview.getText().toString());
            for (int i = 0; i < colors.length; i++) {
                int color = colors[i];
                tintSwatch(swatches[i], color);
                markSwatch(swatches[i], color, selected == null ? 0 : selected);
                swatches[i].setContentDescription(getString(R.string.text_065) + (i + 1)
                        + (color == 0 ? getString(R.string.text_066) : " · " + accentCode(color)));
            }
        };
        for (int i = 0; i < colors.length; i++) {
            int slot = i;
            Button swatch = button("", false, v -> {
                if (colors[slot] == 0) saveSwatch(preview, colors, slot, refresh);
                else preview.setText(accentCode(colors[slot]));
            });
            placeSwatch(slots, swatch, i > 0);
            swatches[i] = swatch;
        }
        refresh.run();
        content.addView(quietButton(getString(R.string.text_067), v -> {
            if (readAccentCode(preview) == null) return;
            PopupMenu choices = new PopupMenu(this, v);
            for (int i = 0; i < colors.length; i++) {
                String label = colors[i] == 0 ? getString(R.string.text_068) + (i + 1)
                        : getString(R.string.text_069) + (i + 1) + " · " + accentCode(colors[i]);
                choices.getMenu().add(0, i, i, label);
            }
            choices.setOnMenuItemClickListener(item -> {
                saveSwatch(preview, colors, item.getItemId(), refresh);
                return true;
            });
            choices.show();
        }));
        content.addView(quietButton(getString(R.string.text_070), v -> confirmPaletteChange(
                getString(R.string.text_071),
                getString(R.string.text_072),
                getString(R.string.text_073), () -> {
                    Appearance.clearPersonalColors(this);
                    Arrays.fill(colors, 0);
                    refresh.run();
                })));
        return swatches;
    }

    private void saveSwatch(EditText preview, int[] colors, int slot, Runnable refresh) {
        Integer color = readAccentCode(preview);
        if (color == null || color == colors[slot]) return;
        Runnable save = () -> {
            Appearance.savePersonalColor(this, slot, color);
            colors[slot] = color;
            refresh.run();
        };
        if (colors[slot] == 0) {
            save.run();
        } else {
            confirmPaletteChange(getString(R.string.text_074),
                    getString(R.string.text_075) + (slot + 1) + getString(R.string.text_076) + accentCode(colors[slot])
                            + getString(R.string.text_077) + accentCode(color) + ".",
                    getString(R.string.text_078), save);
        }
    }

    private void confirmPaletteChange(String title, String message, String action, Runnable onConfirm) {
        paletteConfirmation = new AlertDialog.Builder(this).setTitle(title).setMessage(message)
                .setNegativeButton(getString(R.string.text_031), null)
                .setPositiveButton(action, (d, which) -> onConfirm.run()).create();
        paletteConfirmation.setOnDismissListener(d -> paletteConfirmation = null);
        showDialog(paletteConfirmation);
    }

    private void placeSwatch(LinearLayout row, Button swatch, boolean gap) {
        swatch.setTextSize(21);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, dp(48), 1);
        if (gap) size.setMarginStart(dp(6));
        row.addView(swatch, size);
    }

    private void tintSwatch(Button swatch, int color) {
        int foreground = color == 0 ? appearance.accentText
                : new Appearance(appearance.mode, color, appearance.dark).onAccent;
        GradientDrawable fill = shape(color == 0 ? appearance.subtle : color, 10);
        fill.setStroke(dp(1), appearance.outline);
        int ripple = (foreground & 0xffffff) | 0x28000000;
        swatch.setTextColor(foreground);
        swatch.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple), fill, shape(Color.WHITE, 10)));
    }

    private void markSwatch(Button swatch, int color, int selectedColor) {
        boolean selected = color != 0 && color == selectedColor;
        swatch.setSelected(selected);
        swatch.setText(color == 0 ? "+" : selected ? "✓" : "");
        swatch.setStateDescription(selected ? getString(R.string.text_079) : null);
    }

    private int sliderColor(SeekBar[] sliders) {
        return Color.rgb(sliders[0].getProgress(), sliders[1].getProgress(), sliders[2].getProgress());
    }

    private void setSliderColor(SeekBar[] sliders, int color) {
        sliders[0].setProgress(Color.red(color));
        sliders[1].setProgress(Color.green(color));
        sliders[2].setProgress(Color.blue(color));
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                                      int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == SHORTCUT_PERMISSION) {
            boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            setShadeShortcut(granted);
        }
    }

    private void setShadeShortcut(boolean enabled) {
        ShadeShortcut.setRequested(this, enabled);
        if (ReportService.connected != null) ReportService.connected.shortcutChanged();
        render();
    }

    private String nameOf(String app) {
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(app, 0)).toString();
        } catch (PackageManager.NameNotFoundException ignored) {
            return app;
        }
    }

    private void chooseApps(boolean grouped) {
        AppChoices rules = new AppChoices(this);
        List<String> apps = new ArrayList<>(grouped ? rules.apps : rules.candidates(this));
        Map<String, String> labels = new HashMap<>();
        for (String app : apps) labels.put(app, nameOf(app));
        Collator collator = Collator.getInstance(getResources().getConfiguration().getLocales().get(0));
        apps.sort((a, b) -> collator.compare(labels.get(a), labels.get(b)));
        Set<String> selected = new HashSet<>(grouped ? rules.groups : rules.apps);
        List<String> visibleApps = new ArrayList<>();
        Map<String, String> searchKeys = new HashMap<>();
        for (String app : apps) searchKeys.put(app, searchable(labels.get(app) + " " + app));
        LinearLayout header = column(14);
        text(header, grouped ? getString(R.string.text_080) : getString(R.string.text_081), 20, appearance.text, true);
        String help = grouped ? getString(R.string.text_082)
                : getString(R.string.text_083);
        text(header, apps.isEmpty() ? getString(R.string.text_084) : help, 14, appearance.muted, false);
        EditText search = new EditText(this);
        search.setSingleLine(true);
        search.setHint(getString(R.string.text_085));
        search.setInputType(InputType.TYPE_CLASS_TEXT);
        search.setBackgroundTintList(ColorStateList.valueOf(appearance.accentText));
        header.addView(search);
        LinearLayout bulk = row();
        bulk.setOrientation(LinearLayout.VERTICAL);
        header.addView(bulk);
        TextView empty = text(header, getString(R.string.text_086), 14, appearance.muted, false);
        AlertDialog picker = new AlertDialog.Builder(this).setCustomTitle(header)
                .setMultiChoiceItems(new String[0], null, (d, index, enabled) -> {
                    String app = visibleApps.get(index);
                    if (enabled) selected.add(app);
                    else selected.remove(app);
                }).setNegativeButton(getString(R.string.text_031), null)
                .setPositiveButton(getString(R.string.text_061), (d, which) -> {
                    if (grouped) rules.saveGroups(selected);
                    else rules.saveApps(selected);
                    if (ReportService.connected != null) ReportService.connected.permissionsChanged();
                    render();
                }).create();
        ListView list = picker.getListView();
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_multiple_choice) {
            @Override public View getView(int position, View view, ViewGroup parent) {
                CheckedTextView row = (CheckedTextView) super.getView(position, view, parent);
                row.setCheckMarkTintList(ColorStateList.valueOf(appearance.accentText));
                return row;
            }
        };
        int queryIndex = grouped ? 1 : 0;
        search.setText(appQueries[queryIndex]);
        adapter.setNotifyOnChange(false);
        Runnable applySearch = () -> {
            String query = searchable(search.getText().toString().trim());
            appQueries[queryIndex] = search.getText().toString();
            visibleApps.clear();
            adapter.clear();
            list.clearChoices();
            for (String app : apps) {
                if (!searchKeys.get(app).contains(query)) continue;
                visibleApps.add(app);
                String name = labels.get(app);
                adapter.add(name.equals(app) ? app : name + "\n" + app);
            }
            adapter.notifyDataSetChanged();
            for (int i = 0; i < visibleApps.size(); i++) {
                list.setItemChecked(i, selected.contains(visibleApps.get(i)));
            }
            empty.setVisibility(visibleApps.isEmpty() ? View.VISIBLE : View.GONE);
            ((Button) bulk.getChildAt(0)).setText(query.isEmpty() ? getString(R.string.text_087) : getString(R.string.text_088));
            ((Button) bulk.getChildAt(1)).setText(query.isEmpty() ? getString(R.string.text_089) : getString(R.string.text_090));
            for (int i = 0; i < bulk.getChildCount(); i++) bulk.getChildAt(i).setEnabled(!visibleApps.isEmpty());
        };
        for (boolean enable : new boolean[]{true, false}) {
            Button button = button(enable ? getString(R.string.text_087) : getString(R.string.text_089), false, v -> {
                if (enable) selected.addAll(visibleApps);
                else selected.removeAll(visibleApps);
                for (int i = 0; i < visibleApps.size(); i++) list.setItemChecked(i, enable);
            });
            LinearLayout.LayoutParams spacing = new LinearLayout.LayoutParams(-1, -2);
            if (bulk.getChildCount() > 0) spacing.topMargin = dp(6);
            bulk.addView(button, spacing);
        }
        dialog = picker;
        showDialog(picker);
        WindowManager.LayoutParams window = picker.getWindow().getAttributes();
        // AlertDialog can mark a custom title as non-editable before its views are installed.
        window.flags &= ~WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM;
        window.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
        picker.getWindow().setAttributes(window);
        search.setOnClickListener(v -> {
            search.requestFocus();
            if (search.getWindowInsetsController() != null) {
                search.getWindowInsetsController().show(WindowInsets.Type.ime());
            }
        });
        list.setAdapter(adapter);
        list.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);
        applySearch.run();
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                applySearch.run();
            }
            @Override public void afterTextChanged(Editable text) {}
        });
    }

    private String searchable(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
    }

    private void chooseDurations() {
        LinearLayout content = column(16);
        text(content, getString(R.string.text_091), 15, appearance.muted, false);
        ReportDurations.Preset[] current = ReportDurations.read(this);
        EditText[] fields = new EditText[current.length];
        Spinner[] units = new Spinner[current.length];
        ArrayAdapter<String> options = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, getResources().getStringArray(R.array.duration_units));
        options.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        for (int i = 0; i < fields.length; i++) {
            EditText field = new EditText(this);
            field.setId(View.generateViewId());
            TextView label = text(content, getString(R.string.text_092) + (i + 1), 15, appearance.text, true);
            label.setLabelFor(field.getId());
            field.setInputType(InputType.TYPE_CLASS_NUMBER);
            field.setBackgroundTintList(ColorStateList.valueOf(appearance.accentText));
            field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
            field.setText(Integer.toString(current[i].value));
            Spinner unit = new Spinner(this, Spinner.MODE_DROPDOWN);
            unit.setContentDescription(getString(R.string.text_093) + (i + 1));
            unit.setMinimumHeight(dp(48));
            unit.setAdapter(options);
            unit.setSelection(current[i].unit.ordinal());
            LinearLayout duration = row();
            duration.addView(field, new LinearLayout.LayoutParams(0, -2, 1));
            duration.addView(unit, new LinearLayout.LayoutParams(0, -2, 2));
            content.addView(duration);
            fields[i] = field;
            units[i] = unit;
        }
        ScrollView form = new ScrollView(this);
        form.addView(content);
        AlertDialog picker = new AlertDialog.Builder(this).setTitle(getString(R.string.text_039)).setView(form)
                .setNegativeButton(getString(R.string.text_031), null)
                .setNeutralButton(getString(R.string.text_060), null)
                .setPositiveButton(getString(R.string.text_061), null).create();
        dialog = picker;
        showDialog(picker);
        picker.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            ReportDurations.Preset[] defaults = ReportDurations.defaults();
            for (int i = 0; i < fields.length; i++) {
                fields[i].setText(Integer.toString(defaults[i].value));
                units[i].setSelection(defaults[i].unit.ordinal());
            }
        });
        picker.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            ReportDurations.Preset[] presets = new ReportDurations.Preset[fields.length];
            for (int i = 0; i < fields.length; i++) {
                ReportDurations.Unit unit = ReportDurations.Unit.values()[units[i].getSelectedItemPosition()];
                presets[i] = ReportDurations.parse(fields[i].getText().toString(), unit);
                if (presets[i] == null) {
                    fields[i].setError(getString(R.string.text_094) + unit.maximumValue() + ".");
                    fields[i].requestFocus();
                    return;
                }
            }
            ReportDurations.save(this, presets);
            picker.dismiss();
            render();
        });
    }

    private void notificationCard(StatusBarNotification item, Selection choice, ReportDurations.Preset[] presets) {
        String app = nameOf(choice.app);
        LinearLayout card = panel();
        String time = CLOCK.format(Instant.ofEpochMilli(item.getPostTime()).atZone(ZoneId.systemDefault()));
        text(card, app + "  ·  " + time, 14, appearance.accentText, true).setMaxLines(1);
        Notification n = item.getNotification();
        String title = preview(n, Notification.EXTRA_TITLE);
        String message = preview(n, Notification.EXTRA_TEXT);
        if (title.isEmpty() && message.isEmpty()) title = getString(R.string.text_020);
        if (!title.isEmpty()) text(card, title, 18, appearance.text, true).setMaxLines(2);
        if (!message.isEmpty()) text(card, message, 15, appearance.muted, false).setMaxLines(2);
        reportActions(card, choice, presets);
    }

    private void applicationCard(String app, int count, Selection batch, ReportDurations.Preset[] presets) {
        LinearLayout card = panel();
        String title = nameOf(app) + " · " + notificationCount(count);
        Button details = quietButton(title + "  ›", v -> navigate(false, app));
        details.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        details.setContentDescription(getString(R.string.text_095) + title);
        card.addView(details);
        if (batch == null) {
            text(card, getString(R.string.text_096), 14, appearance.muted, false);
            return;
        }
        text(card, getString(R.string.text_097) + notificationCount(batch.members.size()), 14, appearance.muted, true);
        reportActions(card, batch, presets);
    }

    private String notificationCount(long count) {
        return count + (count == 1 ? getString(R.string.text_098) : getString(R.string.text_099));
    }

    private void reportActions(LinearLayout card, Selection choice, ReportDurations.Preset[] presets) {
        LinearLayout durations = row();
        boolean stacked = getResources().getConfiguration().fontScale > 1.15f
                || getResources().getConfiguration().screenWidthDp < 360;
        if (stacked) durations.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < presets.length; i++) {
            ReportDurations.Preset duration = presets[i];
            String durationLabel = duration.value + " " + getResources().getStringArray(R.array.duration_abbreviations)[duration.unit.ordinal()];
            boolean nearThreeDays = duration.millis() == ReportService.MAX_DELAY_MS;
            final String actualDuration = nearThreeDays ? "71 h 30" : durationLabel;
            String buttonLabel = nearThreeDays ? "3 " + getResources().getStringArray(R.array.duration_abbreviations)[ReportDurations.Unit.DAYS.ordinal()] : durationLabel;
            Button preset = button(buttonLabel, false, v ->
                    confirm(choice, duration.millis(), null, actualDuration, false));
            LinearLayout.LayoutParams params = stacked ? new LinearLayout.LayoutParams(-1, -2)
                    : new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) { if (stacked) params.topMargin = dp(8); else params.setMarginStart(dp(8)); }
            durations.addView(preset, params);
        }
        card.addView(durations);
        LinearLayout.LayoutParams dateSize = new LinearLayout.LayoutParams(-1, -2);
        dateSize.topMargin = dp(12);
        card.addView(button(getString(R.string.text_100), true, v -> pickDay(choice, false)), dateSize);
    }

    private String preview(Notification notification, String field) {
        CharSequence value = notification.extras.getCharSequence(field);
        if (value == null) return "";
        return value.subSequence(0, Math.min(value.length(), 200)).toString().trim();
    }

    private Schedule.Window reportWindow(Selection choice, ZonedDateTime now) {
        return new Schedule.Window(now, choice.maximumDelay(now.toInstant().toEpochMilli()));
    }

    private void pickDay(Selection choice, boolean rescheduling) {
        ZonedDateTime now = ZonedDateTime.now();
        Schedule.Window window = reportWindow(choice, now);
        List<LocalDate> dates = window.days();
        if (dates.isEmpty()) {
            showReportLimit(choice.maximumDelay(System.currentTimeMillis()));
            return;
        }
        String[] labels = new String[dates.size()];
        for (int i = 0; i < dates.size(); i++) {
            LocalDate date = dates.get(i);
            labels[i] = returnDay().format(date);
            if (date.equals(now.toLocalDate())) labels[i] = getString(R.string.text_101) + labels[i];
            else if (date.equals(now.toLocalDate().plusDays(1))) labels[i] = getString(R.string.text_102) + labels[i];
            if (date.equals(window.last.toLocalDate())) labels[i] += getString(R.string.text_103) + CLOCK.format(window.last);
        }
        dialog = new AlertDialog.Builder(this).setTitle(getString(R.string.text_104))
                .setItems(labels, (d, index) -> pickTime(choice, dates.get(index), rescheduling))
                .setNegativeButton(getString(R.string.text_031), null).create();
        showDialog(dialog);
    }

    private void pickTime(Selection choice, LocalDate day, boolean rescheduling) {
        ZonedDateTime now = ZonedDateTime.now();
        Schedule.Window window = reportWindow(choice, now);
        if (!window.days().contains(day)) {
            pickDay(choice, rescheduling);
            return;
        }
        ZonedDateTime start = window.startOf(day);
        ZonedDateTime end = window.endOf(day);
        ZonedDateTime initial = day.atTime(now.plusHours(1).toLocalTime()).atZone(now.getZone());
        if (initial.isBefore(start)) initial = start;
        if (initial.isAfter(end)) initial = end;
        TimePickerDialog picker = new TimePickerDialog(this, (view, hour, minute) -> {
            Schedule.Window updated = reportWindow(choice, ZonedDateTime.now());
            List<ZonedDateTime> times = updated.times(day, hour, minute);
            if (times.size() == 1) {
                confirm(choice, 0, times.get(0), null, rescheduling);
            } else if (!times.isEmpty()) {
                String[] labels = times.stream().map(returnTime()::format).toArray(String[]::new);
                dialog = new AlertDialog.Builder(this).setTitle(getString(R.string.text_105))
                        .setItems(labels, (d, index) -> confirm(choice, 0, times.get(index), null, rescheduling))
                        .setNegativeButton(getString(R.string.text_031), null).create();
                showDialog(dialog);
            } else {
                String message = updated.days().contains(day)
                        ? getString(R.string.text_106) + CLOCK.format(updated.startOf(day))
                            + getString(R.string.text_107) + CLOCK.format(updated.endOf(day)) + "."
                        : getString(R.string.text_108);
                dialog = new AlertDialog.Builder(this).setTitle(getString(R.string.text_109))
                        .setMessage(message).setPositiveButton(getString(R.string.text_110), (d, which) -> pickTime(choice, day, rescheduling))
                        .setNeutralButton(getString(R.string.text_111), (d, which) -> pickDay(choice, rescheduling))
                        .setNegativeButton(getString(R.string.text_031), null).create();
                showDialog(dialog);
            }
        }, initial.getHour(), initial.getMinute(), true);
        picker.setTitle(returnDay().format(day) + " · " + CLOCK.format(start) + getString(R.string.text_112) + CLOCK.format(end));
        picker.setButton(AlertDialog.BUTTON_NEUTRAL, getString(R.string.text_111), (d, which) -> pickDay(choice, rescheduling));
        dialog = picker;
        showDialog(picker);
    }

    private void confirm(Selection choice, long duration, ZonedDateTime target, String label, boolean rescheduling) {
        LinearLayout content = column(22);
        String pretty = target == null ? getString(R.string.text_113) + label :
                getString(R.string.text_114) + target.format(returnTime());
        String heading = rescheduling
                ? getString(choice.grouped() ? R.string.confirm_reschedule_group : R.string.confirm_reschedule_single)
                : choice.grouped() ? getString(R.string.confirm_snooze_group, choice.members.size())
                : getString(R.string.confirm_snooze_single);
        text(content, heading, 21, appearance.text, true);
        text(content, nameOf(choice.app), 16, appearance.accentText, true);
        text(content, getString(R.string.text_118), 15, appearance.muted, false);
        CheckBox sound = new CheckBox(this);
        sound.setButtonTintList(ColorStateList.valueOf(appearance.accentText));
        sound.setText(getString(R.string.text_119));
        sound.setTextColor(appearance.text);
        sound.setMinHeight(dp(48));
        content.addView(sound);
        text(content, getString(R.string.text_120), 14, appearance.muted, false);
        text(content, getString(R.string.text_121) + pretty, 16, appearance.text, true);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        dialog = new AlertDialog.Builder(this).setView(scroll)
                .setNegativeButton(getString(R.string.text_031), null)
                .setPositiveButton(rescheduling ? getString(R.string.text_122) : getString(R.string.action_snooze), (d, which) -> {
                    long delay = target == null ? duration : target.toInstant().toEpochMilli() - System.currentTimeMillis();
                    ReportService service = ReportService.connected;
                    long[] limit = {-1};
                    try {
                        if (service != null) {
                            boolean submitted = rescheduling
                                    ? service.reschedule(choice, delay, sound.isChecked(), maximum -> limit[0] = maximum)
                                    : service.request(choice, delay, sound.isChecked(), maximum -> limit[0] = maximum);
                            if (submitted) return;
                        }
                    } catch (RuntimeException unavailable) {
                        // The notification or the listener may have disappeared since selection.
                    }
                    if (limit[0] >= 0) {
                        showReportLimit(limit[0]);
                        return;
                    }
                    toast(getString(R.string.text_123));
                    render();
                }).create();
        showDialog(dialog);
    }

    private void showReportLimit(long maximum) {
        String message;
        if (maximum == 0) {
            message = getString(R.string.text_124);
        } else {
            int minutes = (int) (maximum / 60000);
            String length = minutes > 0 ? ReportDurations.label(minutes)
                    : maximum >= 1000 ? (maximum / 1000) + " s" : getString(R.string.text_125);
            message = getString(R.string.maximum_delay, length);
        }
        dialog = new AlertDialog.Builder(this).setTitle(getString(R.string.text_127))
                .setMessage(message).setPositiveButton("OK", null).create();
        showDialog(dialog);
    }

    private void settings() {
        try {
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        } catch (RuntimeException unavailable) {
            toast(getString(R.string.text_128));
        }
    }

    private void addTile() {
        try {
            getSystemService(StatusBarManager.class).requestAddTileService(
                    new ComponentName(this, ReportTile.class), getString(R.string.app_name),
                    Icon.createWithResource(this, R.drawable.ic_tile), getMainExecutor(),
                    result -> {
                        if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED) toast(getString(R.string.text_129));
                        else if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) toast(getString(R.string.text_130));
                        else toast(getString(R.string.text_131));
                    });
        } catch (RuntimeException unavailable) {
            toast(getString(R.string.text_132));
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout column(int padding) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(padding), dp(padding), dp(padding), dp(padding));
        return layout;
    }

    private LinearLayout row() {
        LinearLayout layout = new LinearLayout(this);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    private LinearLayout panel() {
        LinearLayout layout = column(13);
        GradientDrawable background = shape(appearance.surface, 16);
        background.setStroke(dp(1), appearance.outline);
        layout.setBackground(background);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, dp(7), 0, dp(7));
        body.addView(layout, params);
        return layout;
    }

    private TextView text(LinearLayout parent, String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(size);
        view.setPadding(0, dp(2), 0, dp(5));
        view.setEllipsize(TextUtils.TruncateAt.END);
        if (bold) view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        parent.addView(view);
        return view;
    }

    private Button button(String title, boolean primary, View.OnClickListener listener) {
        return control(title, primary ? appearance.onAccent : appearance.accentText,
                primary ? appearance.accent : appearance.subtle, listener);
    }

    private Button quietButton(String title, View.OnClickListener listener) {
        return control(title, appearance.accentText, Color.TRANSPARENT, listener);
    }

    private Button control(String title, int foreground, int fill, View.OnClickListener listener) {
        Button view = new Button(this);
        view.setAllCaps(false);
        view.setText(title);
        view.setTextSize(15);
        view.setTextColor(new ColorStateList(
                new int[][]{new int[]{-android.R.attr.state_enabled}, new int[0]},
                new int[]{appearance.muted, foreground}));
        GradientDrawable background = shape(fill, 10);
        if (fill == appearance.accent) background.setStroke(dp(1), appearance.outline);
        int ripple = (foreground & 0xffffff) | 0x28000000;
        view.setStateListAnimator(null);
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple), background, shape(Color.WHITE, 10)));
        view.setPadding(dp(9), dp(5), dp(9), dp(5));
        view.setMinWidth(0);
        view.setMinHeight(dp(48));
        view.setOnClickListener(listener);
        return view;
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(radius));
        return background;
    }

    private void showDialog(AlertDialog picker) {
        picker.show();
        for (int role : new int[]{AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE,
                AlertDialog.BUTTON_NEUTRAL}) {
            Button action = picker.getButton(role);
            if (action != null) action.setTextColor(appearance.accentText);
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
