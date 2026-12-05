package com.isaacishimwe.lockin;

import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.Switch;
import android.widget.TextView;

import com.isaacishimwe.lockin.core.Pin;
import com.isaacishimwe.lockin.core.Rules;

import java.util.ArrayList;
import java.util.List;

public final class MainActivity extends Activity implements Store.Listener {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Store store;
    private TextView status, statusSub;
    private boolean wasLocked;
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            boolean now = store.locked();
            if (now != wasLocked) build();
            else showStatus();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = Store.get(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        store.addListener(this);
        build();
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        store.removeListener(this);
        handler.removeCallbacks(tick);
        super.onPause();
    }

    @Override
    public void onChanged() {
        build();
    }

    private void build() {
        wasLocked = store.locked();
        Rules r = store.rules;
        LinearLayout col = Ui.page(this);
        col.addView(Ui.title(this, "Lock In"));
        TextView sub = Ui.text(this, "Lock the apps that steal your time.", 15, Ui.MUTED);
        col.addView(sub);

        LinearLayout card = Ui.card(this);
        status = Ui.text(this, "", 22, Ui.TEXT);
        status.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        statusSub = Ui.text(this, "", 15, Ui.MUTED);
        card.addView(status);
        card.addView(statusSub);
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) card.getLayoutParams();
        lp.topMargin = Ui.dp(this, 20);
        col.addView(card);
        showStatus();

        boolean service = Phone.serviceOn(this);
        boolean admin = Phone.adminOn(this);
        boolean battery = Phone.batteryOk(this);
        if (!service || !admin || !battery) setup(col, service, admin, battery);

        col.addView(Ui.label(this, "Your locks"));
        int n = r.blocked.size();
        col.addView(Ui.button(this, n == 0 ? "Choose apps to lock" : "Apps to lock (" + n + ")", n == 0,
                v -> startActivity(new Intent(this, AppsActivity.class))));
        col.addView(Ui.button(this, wasLocked ? "Lock for longer" : "Lock now", n > 0, v -> lockNow()));
        int s = r.schedules.size();
        col.addView(Ui.button(this, s == 0 ? "Schedules" : "Schedules (" + s + ")", false,
                v -> startActivity(new Intent(this, SchedulesActivity.class))));

        col.addView(Ui.label(this, "Safety"));
        col.addView(Ui.button(this, r.hasPin() ? "Emergency PIN: set" : "Emergency PIN: not set", false, v -> pin()));
        col.addView(strictRow());

        col.addView(Ui.label(this, "Remove"));
        col.addView(Ui.button(this, "Uninstall Lock In", false, v -> uninstall()));

        TextView foot = Ui.text(this, "Version " + version() + ". Free and open source.\ngithub.com/IshimweIsaac/lockin", 13, Ui.MUTED);
        foot.setPadding(0, Ui.dp(this, 28), 0, Ui.dp(this, 8));
        foot.setOnClickListener(v -> open("https://github.com/IshimweIsaac/lockin"));
        col.addView(foot);
    }

    private void showStatus() {
        if (status == null) return;
        long now = store.now();
        long end = store.rules.lockedUntil(now, store.zone());
        if (end > 0) {
            status.setText("Locked until " + Ui.when(end, store.zone()));
            status.setTextColor(Ui.AMBER);
            statusSub.setText(Ui.left(end - now) + " left. " + store.rules.blocked.size() + " apps closed.");
        } else {
            status.setText("Unlocked");
            status.setTextColor(Ui.TEXT);
            statusSub.setText(store.rules.blocked.isEmpty() ? "Pick the apps you want to lock, then lock now or set a schedule."
                    : "Your apps are open. Lock now or wait for a schedule.");
        }
        if (!Phone.serviceOn(this)) {
            statusSub.setText("Lock In is switched off, so nothing is locked. Finish the setup below.");
            statusSub.setTextColor(Ui.RED);
        } else {
            statusSub.setTextColor(Ui.MUTED);
        }
    }

    // ---- setup ----

    private void setup(LinearLayout col, boolean service, boolean admin, boolean battery) {
        col.addView(Ui.label(this, "Setup"));
        LinearLayout c = Ui.card(this);
        int step = 1;
        if (!service) {
            c.addView(Ui.text(this, step++ + ". Turn on Lock In", 17, Ui.TEXT));
            c.addView(Ui.text(this, "Lock In needs Accessibility to see which app is open, so it can close the ones you locked. "
                    + "It reads nothing else and sends nothing anywhere.", 14, Ui.MUTED));
            c.addView(Ui.button(this, "Open Accessibility", true, v -> openAccessibility()));
            if (Build.VERSION.SDK_INT >= 33) {
                c.addView(Ui.text(this, "\nIs the switch grey? Android blocks it for apps installed from a website. "
                        + "Open App info, tap the ⋮ menu at the top right, then \"Allow restricted settings\". Then try again.", 14, Ui.MUTED));
                c.addView(Ui.button(this, "Open App info", false, v -> appInfo()));
            }
        }
        if (!admin) {
            if (step > 1) c.addView(Ui.gap(this, 18));
            c.addView(Ui.text(this, step++ + ". Uninstall protection", 17, Ui.TEXT));
            c.addView(Ui.text(this, "Stops Lock In from being uninstalled in a weak moment. You can switch it off any time you are unlocked.", 14, Ui.MUTED));
            c.addView(Ui.button(this, "Turn on", service, v -> askAdmin()));
        }
        if (!battery) {
            if (step > 1) c.addView(Ui.gap(this, 18));
            c.addView(Ui.text(this, step + ". Keep Lock In running", 17, Ui.TEXT));
            c.addView(Ui.text(this, "Some phones stop apps to save battery. Choose \"Allow\" or \"Don't optimise\" for Lock In. "
                    + "On TECNO, Infinix, Xiaomi and Oppo phones also allow Auto-start for Lock In in the phone manager app.", 14, Ui.MUTED));
            c.addView(Ui.button(this, "Battery settings", false, v -> askBattery()));
        }
        col.addView(c);
    }

    private void openAccessibility() {
        try {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            Ui.toast(this, "Find Lock In in the list (sometimes under \"Installed apps\" or \"Downloaded apps\") and turn it on.");
        } catch (ActivityNotFoundException e) {
            Ui.toast(this, "Open Settings, then Accessibility, and turn on Lock In.");
        }
    }

    private void appInfo() {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
        } catch (ActivityNotFoundException ignored) {
        }
    }

    private void askAdmin() {
        Intent i = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, Phone.admin(this))
                .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                        "Lock In can't be uninstalled while this is on. It gives Lock In no other powers.");
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            Ui.toast(this, "This phone doesn't support uninstall protection.");
        }
    }

    private void askBattery() {
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName())));
        } catch (RuntimeException e) {
            try {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (RuntimeException ignored) {
            }
        }
    }

    // ---- lock now ----

    private static final String[] NAMES = {"30 minutes", "1 hour", "2 hours", "4 hours", "8 hours", "1 day", "3 days", "1 week", "Pick a time..."};
    private static final long[] TIMES = {30 * Rules.MINUTE, Rules.HOUR, 2 * Rules.HOUR, 4 * Rules.HOUR, 8 * Rules.HOUR,
            Rules.DAY, 3 * Rules.DAY, 7 * Rules.DAY, -1};

    private void lockNow() {
        if (store.rules.blocked.isEmpty()) {
            startActivity(new Intent(this, AppsActivity.class));
            return;
        }
        if (!Phone.serviceOn(this)) {
            Ui.dialog(this).setTitle("Turn on Lock In first")
                    .setMessage("Lock In can't close apps until it is on in Accessibility.")
                    .setPositiveButton("Open Accessibility", (d, w) -> openAccessibility())
                    .setNegativeButton("Cancel", null).show();
            return;
        }
        Ui.dialog(this).setTitle("Lock for how long?")
                .setItems(NAMES, (d, w) -> {
                    if (TIMES[w] < 0) customTime();
                    else confirm(TIMES[w], NAMES[w]);
                }).show();
    }

    private void customTime() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER);
        NumberPicker days = picker(0, 30), hours = picker(0, 23), mins = picker(0, 59);
        hours.setValue(1);
        row.addView(col("Days", days));
        row.addView(col("Hours", hours));
        row.addView(col("Minutes", mins));
        Ui.dialog(this).setTitle("Lock for").setView(row)
                .setPositiveButton("Next", (d, w) -> {
                    long ms = days.getValue() * Rules.DAY + hours.getValue() * Rules.HOUR + mins.getValue() * Rules.MINUTE;
                    if (ms > Rules.MAX_TIMER) ms = Rules.MAX_TIMER;
                    confirm(ms, Ui.left(ms));
                })
                .setNegativeButton("Cancel", null).show();
    }

    private NumberPicker picker(int min, int max) {
        NumberPicker p = new NumberPicker(this);
        p.setMinValue(min);
        p.setMaxValue(max);
        return p;
    }

    private LinearLayout col(String name, View v) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        c.setPadding(Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10), 0);
        c.addView(Ui.text(this, name, 13, Ui.MUTED));
        c.addView(v);
        return c;
    }

    private void confirm(long ms, String name) {
        long now = store.now();
        long end = now + ms;
        List<String> labels = new ArrayList<>();
        for (String p : store.rules.blocked) labels.add(Phone.label(this, p));
        String apps = String.join(", ", labels);
        String extra = store.rules.timerEnd > end
                ? "\n\nYour current lock already ends later, so nothing changes." : "";
        Ui.dialog(this).setTitle("Lock for " + name + "?")
                .setMessage("Locked: " + apps + "\n\nUntil " + Ui.when(end, store.zone()) + ".\n\n"
                        + "You can't undo this. " + (store.rules.hasPin()
                        ? "Only your emergency PIN can end it early." : "You have no emergency PIN, so nothing can end it early.") + extra)
                .setPositiveButton("Lock", (d, w) -> {
                    String err = store.rules.startTimer(ms, store.now());
                    store.changed();
                    if (err != null) Ui.toast(this, err);
                    else Ui.toast(this, "Locked. You've got this.");
                })
                .setNegativeButton("Cancel", null).show();
    }

    // ---- safety ----

    private void pin() {
        Rules r = store.rules;
        if (store.locked()) {
            Ui.toast(this, "You can't change the PIN while a lock is running.");
            return;
        }
        if (r.hasPin()) {
            Ui.dialog(this).setTitle("Emergency PIN")
                    .setMessage("A PIN is set. Changing or removing it is only possible while unlocked.")
                    .setPositiveButton("Change", (d, w) -> newPin())
                    .setNeutralButton("Remove", (d, w) -> {
                        String err = r.clearPin(store.now(), store.zone());
                        store.changed();
                        if (err != null) Ui.toast(this, err);
                    })
                    .setNegativeButton("Close", null).show();
        } else {
            newPin();
        }
    }

    private void newPin() {
        EditText in = new EditText(this);
        in.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        in.setHint("4 to 8 numbers");
        LinearLayout box = new LinearLayout(this);
        int p = Ui.dp(this, 20);
        box.setPadding(p, p / 2, p, 0);
        box.addView(in, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        Ui.dialog(this).setTitle("Set an emergency PIN")
                .setMessage("Give your phone to someone you trust and let them type a PIN you don't know. "
                        + "In a real emergency they can end a lock early. If you know the PIN, the lock won't work.")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    String err = store.rules.setPin(in.getText().toString(), Pin.newSalt(), store.now(), store.zone());
                    store.changed();
                    Ui.toast(this, err != null ? err : "PIN saved.");
                })
                .setNegativeButton("Cancel", null).show();
    }

    private View strictRow() {
        LinearLayout c = Ui.card(this);
        Switch sw = new Switch(this);
        sw.setText("Protect Lock In while locked");
        sw.setTextColor(Ui.TEXT);
        sw.setTextSize(16);
        sw.setChecked(store.rules.strict);
        sw.setOnCheckedChangeListener((v, on) -> {
            String err = store.rules.setStrict(on, store.now(), store.zone());
            if (err != null) {
                Ui.toast(this, err);
                v.setChecked(store.rules.strict);
                return;
            }
            store.changed();
        });
        c.addView(sw);
        c.addView(Ui.text(this, "During a lock, Settings screens that could switch off or uninstall Lock In are closed. The rest of Settings works.", 14, Ui.MUTED));
        return c;
    }

    private void uninstall() {
        if (store.locked()) {
            Ui.toast(this, "You can uninstall Lock In when the lock is over.");
            return;
        }
        Ui.dialog(this).setTitle("Uninstall Lock In?")
                .setMessage("This removes Lock In and all your locks. Your other apps are not touched.")
                .setPositiveButton("Uninstall", (d, w) -> {
                    DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
                    if (dpm != null && Phone.adminOn(this)) dpm.removeActiveAdmin(Phone.admin(this));
                    // Removing protection takes a moment to apply.
                    handler.postDelayed(() -> {
                        try {
                            startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + getPackageName())));
                        } catch (ActivityNotFoundException e) {
                            appInfo();
                        }
                    }, 600);
                })
                .setNegativeButton("Cancel", null).show();
    }

    private void open(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException ignored) {
        }
    }

    private String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "";
        }
    }
}
