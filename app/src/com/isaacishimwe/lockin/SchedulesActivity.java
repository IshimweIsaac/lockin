package com.isaacishimwe.lockin;

import android.app.Activity;
import android.app.TimePickerDialog;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.ToggleButton;

import com.isaacishimwe.lockin.core.Rules;
import com.isaacishimwe.lockin.core.Schedule;

/** Weekly lock times, like "Mon to Fri, 08:00 to 17:00". */
public final class SchedulesActivity extends Activity implements Store.Listener {
    private Store store;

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
    }

    @Override
    protected void onPause() {
        store.removeListener(this);
        super.onPause();
    }

    @Override
    public void onChanged() {
        build();
    }

    private void build() {
        Rules r = store.rules;
        boolean locked = store.locked();
        LinearLayout col = Ui.page(this);
        col.addView(Ui.title(this, "Schedules"));
        col.addView(Ui.text(this, "Your chosen apps lock by themselves at these times, every week.", 15, Ui.MUTED));
        if (r.blocked.isEmpty()) {
            col.addView(Ui.text(this, "\nChoose apps to lock first, or schedules won't lock anything.", 15, Ui.AMBER));
        }
        if (locked) {
            col.addView(Ui.text(this, "\nA lock is running. You can add schedules, but not change, switch off or delete them until it ends.", 15, Ui.AMBER));
        }
        col.addView(Ui.gap(this, 12));
        for (Schedule s : r.schedules) col.addView(row(s, locked));
        col.addView(Ui.button(this, "Add a schedule", true, v -> edit(null)));
        col.addView(Ui.button(this, "Back", false, v -> finish()));
    }

    private LinearLayout row(Schedule s, boolean locked) {
        LinearLayout c = Ui.card(this);
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView name = Ui.text(this, s.name, 17, Ui.TEXT);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        text.addView(name);
        boolean on = s.activeAt(java.time.LocalDateTime.now(store.zone())) && store.rules.pauseUntil <= store.now();
        text.addView(Ui.text(this, s.describe() + (on ? "\nLocked now" : ""), 14, on ? Ui.AMBER : Ui.MUTED));
        top.addView(text, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        Switch sw = new Switch(this);
        sw.setChecked(s.enabled);
        sw.setOnCheckedChangeListener((v, checked) -> {
            String err = store.rules.setScheduleEnabled(s.id, checked, store.now(), store.zone());
            if (err != null) {
                Ui.toast(this, err);
                v.setChecked(!checked);
                return;
            }
            store.changed();
        });
        top.addView(sw);
        c.addView(top);
        c.setOnClickListener(v -> {
            if (locked) Ui.toast(this, "You can't change schedules while a lock is running.");
            else edit(s);
        });
        return c;
    }

    private void edit(Schedule old) {
        Schedule s = old == null
                ? new Schedule(store.rules.nextScheduleId(), "Focus time", 0x1f, 8 * 60, 17 * 60, true)
                : old.copy();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 20);
        box.setPadding(p, p / 2, p, 0);

        EditText name = new EditText(this);
        name.setText(s.name);
        name.setSingleLine(true);
        name.setHint("Name");
        box.addView(name);

        LinearLayout days = new LinearLayout(this);
        days.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 4));
        String[] letters = {"M", "T", "W", "T", "F", "S", "S"};
        ToggleButton[] toggles = new ToggleButton[7];
        for (int i = 0; i < 7; i++) {
            ToggleButton t = new ToggleButton(this);
            t.setText(letters[i]);
            t.setTextOn(letters[i]);
            t.setTextOff(letters[i]);
            t.setChecked((s.days & (1 << i)) != 0);
            t.setMinWidth(0);
            t.setMinimumWidth(0);
            t.setPadding(0, 0, 0, 0);
            toggles[i] = t;
            days.addView(t, new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1));
        }
        box.addView(days);

        Button start = Ui.button(this, "Starts " + Schedule.hhmm(s.startMin), false, null);
        Button end = Ui.button(this, "Ends " + Schedule.hhmm(s.endMin), false, null);
        start.setOnClickListener(v -> new TimePickerDialog(this, android.R.style.Theme_DeviceDefault_Dialog_Alert, (tp, h, m) -> {
            s.startMin = h * 60 + m;
            start.setText("Starts " + Schedule.hhmm(s.startMin));
        }, s.startMin / 60, s.startMin % 60, true).show());
        end.setOnClickListener(v -> new TimePickerDialog(this, android.R.style.Theme_DeviceDefault_Dialog_Alert, (tp, h, m) -> {
            s.endMin = h * 60 + m;
            end.setText("Ends " + Schedule.hhmm(s.endMin));
        }, s.endMin / 60, s.endMin % 60, true).show());
        box.addView(start);
        box.addView(end);
        box.addView(Ui.text(this, "\nIf it ends before it starts, it runs overnight.", 13, Ui.MUTED));

        android.app.AlertDialog.Builder d = Ui.dialog(this)
                .setTitle(old == null ? "New schedule" : "Edit schedule")
                .setView(box)
                .setPositiveButton("Save", (dlg, w) -> {
                    s.name = name.getText().toString().trim().isEmpty() ? "Schedule" : name.getText().toString().trim();
                    int bits = 0;
                    for (int i = 0; i < 7; i++) if (toggles[i].isChecked()) bits |= 1 << i;
                    s.days = bits;
                    String problem = s.problem();
                    if (problem != null) {
                        Ui.toast(this, problem);
                        return;
                    }
                    boolean startsNow = !store.rules.blocked.isEmpty() && s.activeAt(java.time.LocalDateTime.now(store.zone()));
                    if (startsNow) {
                        Ui.dialog(this).setTitle("This locks your apps now")
                                .setMessage("This schedule covers the time right now. Your apps lock as soon as you save, "
                                        + "and you can't change it until the lock ends.")
                                .setPositiveButton("Save and lock", (x, y) -> save(s))
                                .setNegativeButton("Cancel", null).show();
                    } else {
                        save(s);
                    }
                })
                .setNegativeButton("Cancel", null);
        if (old != null) {
            d.setNeutralButton("Delete", (dlg, w) -> {
                String err = store.rules.deleteSchedule(old.id, store.now(), store.zone());
                store.changed();
                if (err != null) Ui.toast(this, err);
            });
        }
        d.show();
    }

    private void save(Schedule s) {
        String err = store.rules.saveSchedule(s, store.now(), store.zone());
        store.changed();
        if (err != null) Ui.toast(this, err);
    }
}
