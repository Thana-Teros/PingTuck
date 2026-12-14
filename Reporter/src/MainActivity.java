package ch.local.reporter;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.StatusBarManager;
import android.app.TimePickerDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.*;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.text.Collator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final int SHORTCUT_PERMISSION = 20;
    private static final int INK = 0xff152f2c, MUTED = 0xff49635d, GREEN = 0xff00695e;
    private static final int MINT = 0xffd9f2e9, WHITE = 0xffffffff;
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable render = this::render;
    private LinearLayout body;
    private AlertDialog dialog;
    private ComponentName listener;
    private boolean askedRebind;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        listener = new ComponentName(this, ReportService.class);
        ScrollView scroll = new ScrollView(this);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        body = column(20);
        body.setSaveEnabled(false);
        body.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        body.setImportantForContentCapture(View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS);
        scroll.addView(body);
        setContentView(scroll);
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
        if (dialog != null) dialog.dismiss();
        dialog = null;
        body.removeAllViews();
        super.onPause();
    }

    private void render() {
        body.removeAllViews();
        if (getSystemService(KeyguardManager.class).isKeyguardLocked()) {
            text(body, "Déverrouillez pour continuer", 20, INK, true);
            handler.postDelayed(render, 500);
            return;
        }
        LinearLayout top = row();
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_report);
        top.addView(icon, dp(34), dp(34));
        text(top, "  Reporter", 26, INK, true);
        body.addView(top);
        AppChoices rules = new AppChoices(this);
        if (rules.apps.isEmpty()) {
            text(body, "Choisissez les applications à autoriser. Chaque report se fait ensuite sur votre demande.", 16, MUTED, false);
        }
        body.addView(button("Applications autorisées · " + rules.apps.size(), rules.apps.isEmpty(),
                v -> chooseApps(false)));
        Button groups = button("Report groupé · " + rules.groups.size(), false, v -> chooseApps(true));
        groups.setEnabled(!rules.apps.isEmpty());
        if (rules.apps.isEmpty()) groups.setAlpha(0.55f);
        body.addView(groups);
        boolean granted = getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(listener);
        if (!granted) {
            askedRebind = false;
            LinearLayout intro = panel();
            text(intro, "Choisir quand la revoir", 22, INK, true);
            text(intro, "L’accès aux notifications permet de lire les cartes du volet et de demander à Android de reporter celle que vous choisissez.", 16, MUTED, false);
            text(intro, "Android peut transmettre des messages privés de toutes les applications. Reporter filtre la liste selon vos choix et ne conserve aucun contenu. Seules les autorisations par application sont mémorisées sur ce téléphone.", 15, MUTED, false);
            intro.addView(button("Ouvrir les réglages d’accès", true, v -> settings()));
            text(body, "Dans les réglages, sélectionnez Reporter puis autorisez l’accès. Vous pourrez le retirer au même endroit.", 15, MUTED, false);
            return;
        }
        ReportService service = ReportService.connected;
        if (service == null) {
            if (!askedRebind) {
                askedRebind = true;
                try { ReportService.requestRebind(listener); } catch (RuntimeException ignored) {}
            }
            text(body, "Connexion à Android en attente…", 17, INK, false);
            body.addView(button("Réessayer", true, v -> { askedRebind = false; render(); }));
        } else if (!rules.apps.isEmpty()) {
            askedRebind = false;
            try {
                Map<StatusBarNotification, Selection> items = service.visible();
                text(body, items.isEmpty() ? "Aucune notification à reporter" : "Dans le volet", 18, INK, true);
                items.forEach(this::notificationCard);
                if (items.isEmpty()) {
                    text(body, "Les nouvelles notifications compatibles apparaîtront ici. Les appels, alarmes et tâches en cours sont exclus.", 15, MUTED, false);
                }
                if (service.hasSound()) body.addView(button("Couper les rappels sonores en attente", false,
                        v -> service.disableSounds()));
            } catch (RuntimeException unavailable) {
                text(body, "Liste momentanément indisponible.", 16, INK, false);
                body.addView(button("Actualiser", false, v -> render()));
            }
        }
        LinearLayout shortcuts = panel();
        text(shortcuts, "Depuis le volet", 18, INK, true);
        Switch shadeShortcut = new Switch(this);
        shadeShortcut.setText("Notification de raccourci");
        shadeShortcut.setMinHeight(dp(48));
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
        text(shortcuts, "Ouvre cette liste depuis une notification silencieuse quand un report est possible.", 15, MUTED, false);
        if (ShadeShortcut.requested(this)
                && !getSystemService(NotificationManager.class).areNotificationsEnabled()) {
            shortcuts.addView(button("Autoriser les notifications de Reporter", false, v ->
                    startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()))));
        }
        shortcuts.addView(button("Ajouter le bouton Reporter", false, v -> addTile()));
        body.addView(button("Gérer l’accès aux notifications", false, v -> settings()));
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
        Collator collator = Collator.getInstance(Locale.FRENCH);
        apps.sort((a, b) -> collator.compare(labels.get(a), labels.get(b)));
        Set<String> selected = new HashSet<>(grouped ? rules.groups : rules.apps);
        String[] rows = new String[apps.size()];
        boolean[] checked = new boolean[apps.size()];
        for (int i = 0; i < apps.size(); i++) {
            String app = apps.get(i);
            String name = labels.get(app);
            rows[i] = name.equals(app) ? app : name + "\n" + app;
            checked[i] = selected.contains(app);
        }
        LinearLayout header = column(14);
        text(header, grouped ? "Report groupé" : "Applications autorisées", 20, INK, true);
        String help = grouped ? "Autoriser aussi les groupes de ces applications. Un élément exclu ou déjà reporté bloque son groupe."
                : "Décochez une application pour retirer aussi le report groupé. Les nouvelles applications resteront décochées.";
        text(header, apps.isEmpty() ? "Aucune application disponible." : help, 14, MUTED, false);
        LinearLayout bulk = row();
        header.addView(bulk);
        AlertDialog picker = new AlertDialog.Builder(this).setCustomTitle(header)
                .setMultiChoiceItems(rows, checked, (d, index, enabled) -> {
                    if (enabled) selected.add(apps.get(index));
                    else selected.remove(apps.get(index));
                }).setNegativeButton("Annuler", null)
                .setPositiveButton("Enregistrer", (d, which) -> {
                    if (grouped) rules.saveGroups(selected);
                    else rules.saveApps(selected);
                    if (ReportService.connected != null) ReportService.connected.permissionsChanged();
                    render();
                }).create();
        for (boolean enable : new boolean[]{true, false}) {
            Button button = button(enable ? "Tout sélectionner" : "Tout désélectionner", false, v -> {
                selected.clear();
                if (enable) selected.addAll(apps);
                for (int i = 0; i < apps.size(); i++) {
                    checked[i] = enable;
                    picker.getListView().setItemChecked(i, enable);
                }
            });
            button.setTextSize(14);
            bulk.addView(button, new LinearLayout.LayoutParams(0, -2, 1));
        }
        dialog = picker;
        picker.show();
    }

    private void notificationCard(StatusBarNotification item, Selection choice) {
        String app = nameOf(choice.app);
        LinearLayout card = panel();
        if (choice.group != null) {
            text(card, "Groupe · " + choice.members.size() + " notifications", 18, GREEN, true);
        }
        String time = CLOCK.format(Instant.ofEpochMilli(item.getPostTime()).atZone(ZoneId.systemDefault()));
        text(card, app + "  ·  " + time, 14, GREEN, true).setMaxLines(1);
        Notification n = item.getNotification();
        String title = preview(n, Notification.EXTRA_TITLE);
        String message = preview(n, Notification.EXTRA_TEXT);
        if (title.isEmpty() && message.isEmpty()) title = "Aperçu indisponible";
        if (!title.isEmpty()) text(card, title, 18, INK, true).setMaxLines(2);
        if (!message.isEmpty()) text(card, message, 15, MUTED, false).setMaxLines(2);
        LinearLayout durations = row();
        for (int minutes : new int[]{15, 60, 180}) {
            String label = minutes == 15 ? "15 min" : (minutes / 60) + " h";
            Button preset = button(label, false, v ->
                    confirm(choice, minutes * 60000L, null, label));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
            if (minutes != 15) params.setMarginStart(dp(8));
            durations.addView(preset, params);
        }
        card.addView(durations);
        card.addView(button("Choisir une heure", true, v -> pickTime(choice)));
    }

    private String preview(Notification notification, String field) {
        CharSequence value = notification.extras.getCharSequence(field);
        if (value == null) return "";
        return value.subSequence(0, Math.min(value.length(), 200)).toString().trim();
    }

    private void pickTime(Selection choice) {
        ZonedDateTime initial = ZonedDateTime.now().plusHours(1);
        TimePickerDialog picker = new TimePickerDialog(this, (view, hour, minute) -> {
            ZonedDateTime next = Schedule.next(ZonedDateTime.now(), hour, minute);
            if (next.toInstant().toEpochMilli() - System.currentTimeMillis() > ReportService.MAX_DELAY_MS) {
                toast("Choisissez une heure dans les prochaines 24 heures.");
                pickTime(choice);
                return;
            }
            confirm(choice, 0, next, null);
        }, initial.getHour(), initial.getMinute(), true);
        dialog = picker;
        picker.show();
    }

    private void confirm(Selection choice, long duration, ZonedDateTime target, String label) {
        LinearLayout content = column(22);
        String pretty = target == null ? "dans " + label :
                "le " + target.format(DateTimeFormatter.ofPattern("EEE d MMM 'à' HH:mm (z)", Locale.FRENCH));
        String subject = choice.group == null ? "cette notification" :
                "les " + choice.members.size() + " notifications du groupe";
        text(content, "Revoir " + subject + " " + pretty + " ?", 21, INK, true);
        text(content, nameOf(choice.app), 16, GREEN, true);
        text(content, "Android gère le retour. La notification peut être perdue si l’application la retire ou si le téléphone redémarre.", 15, MUTED, false);
        CheckBox sound = new CheckBox(this);
        sound.setText("Son de rappel si le retour est silencieux");
        sound.setTextColor(INK);
        sound.setMinHeight(dp(48));
        content.addView(sound);
        text(content, "Facultatif, même pour un canal silencieux. Une vibration peut suffire à éviter le rappel. Respecte le mode silencieux et Ne pas déranger.", 14, MUTED, false);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        dialog = new AlertDialog.Builder(this).setView(scroll)
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Reporter", (d, which) -> {
                    long delay = target == null ? duration : target.toInstant().toEpochMilli() - System.currentTimeMillis();
                    ReportService service = ReportService.connected;
                    try {
                        if (service != null && service.request(choice, delay, sound.isChecked())) return;
                    } catch (RuntimeException unavailable) {
                        // The notification or the listener may have disappeared since selection.
                    }
                    toast("Report impossible. Vérifiez l’heure et la sélection.");
                    render();
                }).create();
        dialog.show();
    }

    private void settings() {
        try {
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        } catch (RuntimeException unavailable) {
            toast("Recherchez « Accès aux notifications » dans les paramètres.");
        }
    }

    private void addTile() {
        try {
            getSystemService(StatusBarManager.class).requestAddTileService(
                    new ComponentName(this, ReportTile.class), "Reporter",
                    Icon.createWithResource(this, R.drawable.ic_tile), getMainExecutor(),
                    result -> {
                        if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED) toast("Bouton ajouté");
                        else if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) toast("Bouton déjà présent");
                        else toast("Vous pouvez modifier les boutons du volet manuellement.");
                    });
        } catch (RuntimeException unavailable) {
            toast("Ajoutez Reporter en modifiant les boutons du volet.");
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
        LinearLayout layout = column(16);
        GradientDrawable background = new GradientDrawable();
        background.setCornerRadius(dp(22));
        background.setColor(WHITE);
        layout.setBackground(background);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, dp(12), 0, dp(10));
        body.addView(layout, params);
        return layout;
    }

    private TextView text(LinearLayout parent, String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(size);
        view.setPadding(0, dp(4), 0, dp(8));
        view.setEllipsize(TextUtils.TruncateAt.END);
        if (bold) view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        parent.addView(view);
        return view;
    }

    private Button button(String title, boolean primary, View.OnClickListener listener) {
        Button view = new Button(this);
        view.setAllCaps(false);
        view.setText(title);
        view.setTextSize(15);
        view.setTextColor(primary ? WHITE : GREEN);
        view.setBackgroundTintList(ColorStateList.valueOf(primary ? GREEN : MINT));
        view.setMinHeight(dp(52));
        view.setOnClickListener(listener);
        return view;
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
