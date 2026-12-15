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
        TextView title = text(top, "Reporter", 25, appearance.text, true);
        LinearLayout.LayoutParams titleSize = new LinearLayout.LayoutParams(0, -2, 1);
        titleSize.setMarginStart(dp(10));
        title.setLayoutParams(titleSize);
        top.addView(quietButton(getString(R.string.text_001), v -> showSettings(true)));
        body.addView(top);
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
            items.forEach((item, choice) -> {
                LinearLayout card = panel();
                long deadline = service.requestedDeadline(item, choice);
                String when = deadline == 0 ? getString(R.string.text_017) : getString(R.string.text_018) +
                        snoozedTime().format(Instant.ofEpochMilli(deadline).atZone(ZoneId.systemDefault()));
                text(card, nameOf(item.getPackageName()) + "  ·  " + when, 14, appearance.accentText, true);
                if (choice != null && choice.grouped()) {
                    text(card, getString(R.string.text_019) + notificationCount(choice.members.size()),
                            14, appearance.muted, true);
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
            });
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
    }

    private void chooseLanguage() {
        android.app.LocaleManager manager = getSystemService(android.app.LocaleManager.class);
        android.os.LocaleList current = manager.getApplicationLocales();
        int selected = current.isEmpty() ? 0 : current.get(0).getLanguage().equals("fr") ? 1 : 2;
        dialog = new AlertDialog.Builder(this).setTitle(getString(R.string.language))
                .setSingleChoiceItems(getResources().getStringArray(R.array.languages), selected, (d, index) -> {
                    d.dismiss();
                    manager.setApplicationLocales(index == 0 ? android.os.LocaleList.getEmptyLocaleList()
                            : android.os.LocaleList.forLanguageTags(index == 1 ? "fr" : "en"));
                }).setNegativeButton(getString(R.string.text_031), null).create();
        showDialog(dialog);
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
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, -2, 1);
        if (row.getChildCount() > 0) size.setMarginStart(dp(6));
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
            bulk.addView(button, new LinearLayout.LayoutParams(-1, -2));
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
            for (int i = 0; i < fields.length; i++…12252 tokens truncated…string name="text_083">Décochez une application pour retirer aussi le report groupé. Les nouvelles applications resteront décochées.</string>
    <string name="text_084">Aucune application disponible.</string>
    <string name="text_085">Rechercher une application</string>
    <string name="text_086">Aucun résultat</string>
    <string name="text_087">Tout sélectionner</string>
    <string name="text_088">Cocher les résultats</string>
    <string name="text_089">Tout désélectionner</string>
    <string name="text_090">Décocher les résultats</string>
    <string name="text_091">De 1 seconde à 3 jours par bouton</string>
    <string name="text_092">"Bouton "</string>
    <string name="text_093">"Unité du bouton "</string>
    <string name="text_094">"Saisissez une valeur de 1 à "</string>
    <string name="text_095">"Ouvrir le détail de "</string>
    <string name="text_096">Report individuel uniquement</string>
    <string name="text_097">"Reporter "</string>
    <string name="text_098">" notification"</string>
    <string name="text_099">" notifications"</string>
    <string name="text_100">Choisir une date et une heure</string>
    <string name="text_101">"Aujourd’hui · "</string>
    <string name="text_102">"Demain · "</string>
    <string name="text_103">" · jusqu’à "</string>
    <string name="text_104">Choisir la date du retour</string>
    <string name="text_105">Choisir le fuseau du retour</string>
    <string name="text_106">"Choisissez une heure valide entre "</string>
    <string name="text_107">" et "</string>
    <string name="text_108">Cette date est hors du délai disponible pour cette notification.</string>
    <string name="text_109">Heure indisponible</string>
    <string name="text_110">Changer l’heure</string>
    <string name="text_111">Changer la date</string>
    <string name="text_112">" à "</string>
    <string name="text_113">"dans "</string>
    <string name="text_114">"le "</string>
    <string name="text_115">"les "</string>
    <string name="text_116">" notifications sélectionnées"</string>
    <string name="text_117">"Modifier le report de "</string>
    <string name="text_118">Android gère le retour. La notification peut être perdue si l’application la retire ou si le téléphone redémarre.</string>
    <string name="text_119">Son de rappel si le retour est silencieux</string>
    <string name="text_120">Facultatif, même pour un canal silencieux. Une vibration peut suffire à éviter le rappel. Respecte le mode silencieux et Ne pas déranger.</string>
    <string name="text_121">"Retour "</string>
    <string name="text_122">Modifier</string>
    <string name="text_123">Report impossible. Vérifiez l’heure et la sélection.</string>
    <string name="text_124">Aucun délai de report n’est encore disponible pour cette sélection.</string>
    <string name="text_125">moins d’une seconde</string>
    <string name="text_126">Délai maximal disponible au moment du refus\\n</string>
    <string name="text_127">Durée de report indisponible</string>
    <string name="text_128">Recherchez « Accès aux notifications » dans les paramètres.</string>
    <string name="text_129">Bouton ajouté</string>
    <string name="text_130">Bouton déjà présent</string>
    <string name="text_131">Vous pouvez modifier les boutons du volet manuellement.</string>
    <string name="text_132">Ajoutez Reporter en modifiant les boutons du volet.</string>
    <string name="text_133">Vert d’origine</string>
    <string name="text_134">Vert forêt</string>
    <string name="text_135">Cyan</string>
    <string name="text_136">Indigo</string>
    <string name="text_137">Violet</string>
    <string name="text_138">Orange</string>
    <string name="text_139">Jaune</string>
    <string name="text_140">Gris ardoise</string>
    <string name="text_141">Nouvelle échéance demandée à Android</string>
    <string name="text_142">Retour demandé à Android</string>
    <string name="text_143">Report partiel. Vérifiez les notifications restantes.</string>
    <string name="text_144">Report incomplet ou non confirmé. Vérifiez le volet.</string>
    <string name="text_145">Report confirmé par Android</string>
    <string name="text_146">Notification modifiée. Vérifiez le volet.</string>
    <string name="return_time_pattern">EEE d MMM \'à\' HH:mm (z)</string>
    <string name="snoozed_time_pattern">dd/MM \'à\' HH:mm:ss</string>
    <string-array name="theme_modes"><item>Suivre le système</item><item>Clair</item><item>Sombre</item></string-array>
    <string-array name="duration_units"><item>Secondes</item><item>Minutes</item><item>Heures</item><item>Jours</item></string-array>
    <string-array name="duration_abbreviations"><item>s</item><item>min</item><item>h</item><item>j</item></string-array>
    <string name="action_snooze">Reporter</string>
    <string name="maximum_delay">Délai maximal disponible au moment du refus\n%1$s</string>
    <string name="language">Langue</string>
    <string-array name="languages"><item>Suivre le système</item><item>Français</item><item>English</item></string-array>
</resources>
